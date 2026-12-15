package com.faircourt.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.faircourt.gateway.ratelimit.RateLimitFilter;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/**
 * Per-address rate limit (Security baseline design 5.3). The authentication group is set to 3 per minute and the
 * loopback addresses are trusted proxies, so a test can act as different client addresses with {@code X-Forwarded-For}.
 */
@TestPropertySource(
        properties = {
            "faircourt.rate-limit.auth.limit=3",
            "faircourt.rate-limit.guest-check-in.limit=2",
            "faircourt.rate-limit.signup-code.limit=2",
            "faircourt.security.trusted-proxies=127.0.0.1/32,::1/128"
        })
@Import(FrozenClockConfig.class)
class RateLimitIT extends LoginTestBase {

    private HttpResponse<String> loginFrom(String clientAddress, String password) throws Exception {
        return loginAt("/api/v1/auth/login", clientAddress, uniqueEmail(), password);
    }

    private HttpResponse<String> loginAt(String path, String clientAddress, String email, String password)
            throws Exception {
        Map<String, String> headers = new HashMap<>(bootstrap());
        headers.put("X-Forwarded-For", clientAddress);
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(loginJson(email, password)));
        headers.forEach(request::header);
        return browser.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private long verifyCalls() {
        return STUB.received().stream()
                .filter(r -> r.path().equals(StubService.VERIFY_PATH))
                .count();
    }

    /** Public signup TC-31: code requests have their own slower limit on top of the authentication limit. */
    @Test
    void signupCodeRequestsHaveTheirOwnLimitPerAddressAndTheFinishUsesTheAuthenticationLimit() throws Exception {
        String path = "/api/v1/auth/signup/code";
        String client = "198.51.100.50";
        for (int i = 0; i < 2; i++) {
            assertThat(loginAt(path, client, uniqueEmail(), "x").statusCode()).isEqualTo(200);
        }

        HttpResponse<String> limited = loginAt(path, client, uniqueEmail(), "x");
        HttpResponse<String> otherAddress = loginAt(path, "198.51.100.51", uniqueEmail(), "x");

        assertThat(limited.statusCode()).isEqualTo(429);
        assertThat(limited.body()).contains("\"code\":\"TOO_MANY_REQUESTS\"").contains("\"requestId\"");
        assertThat(limited.headers().firstValue("Retry-After"))
                .hasValueSatisfying(v -> assertThat(Integer.parseInt(v)).isBetween(1, 3600));
        assertThat(otherAddress.statusCode())
                .as("a second address is still forwarded")
                .isEqualTo(200);
        assertThat(STUB.received().stream().filter(r -> r.path().equals(path)).count())
                .as("the limited request is not forwarded")
                .isEqualTo(3);

        String finisher = "198.51.100.52";
        for (int i = 0; i < 3; i++) {
            assertThat(loginAt("/api/v1/auth/signup", finisher, uniqueEmail(), "x")
                            .statusCode())
                    .isEqualTo(200);
        }
        assertThat(loginAt("/api/v1/auth/signup", finisher, uniqueEmail(), "x").statusCode())
                .isEqualTo(429);
    }

    @Test
    void theRequestOverTheAuthenticationLimitAnswers429WithRetryAfterAndTheStandardBody() throws Exception {
        String client = "198.51.100.10";
        for (int i = 0; i < 3; i++) {
            assertThat(loginFrom(client, "wrong-" + i).statusCode()).isEqualTo(401);
        }

        HttpResponse<String> limited = loginFrom(client, StubService.ACCOUNT_PASSWORD);

        assertThat(limited.statusCode()).isEqualTo(429);
        assertThat(limited.body())
                .contains("\"code\":\"TOO_MANY_REQUESTS\"")
                .contains("\"message\":\"Too many attempts. Try again later.\"")
                .contains("\"requestId\"");
        assertThat(limited.headers().firstValue("Retry-After"))
                .hasValueSatisfying(v -> assertThat(Integer.parseInt(v)).isBetween(1, 60));
        assertThat(limited.headers().firstValue("X-Request-Id")).isPresent();
        SecurityHeadersIT.assertSecurityHeaders(limited);
        assertThat(verifyCalls()).as("the limited attempt is not forwarded").isEqualTo(3);
        assertThat(get("/api/v1/me").statusCode()).as("no session was started").isEqualTo(401);
    }

    @Test
    void anotherClientAddressIsServedNormallyWhileOneIsLimited() throws Exception {
        for (int i = 0; i < 4; i++) {
            loginFrom("198.51.100.20", "wrong-" + i);
        }

        HttpResponse<String> limited = loginFrom("198.51.100.20", StubService.ACCOUNT_PASSWORD);
        HttpResponse<String> other = loginFrom("203.0.113.20", StubService.ACCOUNT_PASSWORD);

        assertThat(limited.statusCode()).isEqualTo(429);
        assertThat(other.statusCode()).isEqualTo(200);
    }

    @Test
    void theAuthenticationLimitDoesNotLimitOtherGroups() throws Exception {
        for (int i = 0; i < 4; i++) {
            loginFrom("198.51.100.30", "wrong-" + i);
        }

        HttpResponse<String> publicRead = send("GET", "/api/v1/test/echo", Map.of("X-Forwarded-For", "198.51.100.30"));

        assertThat(publicRead.statusCode()).isEqualTo(200);
    }

    @Test
    void guestCheckInHasItsOwnLimitPerAddress() throws Exception {
        Map<String, String> headers = new HashMap<>(bootstrap());
        headers.put("X-Forwarded-For", "198.51.100.40");
        String path = "/api/v1/public/games/" + GuestTestBase.OPEN_CODE + "/guests";
        int[] statuses = new int[3];
        for (int i = 0; i < 3; i++) {
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(GuestTestBase.guestJson("Mai")));
            headers.forEach(request::header);
            statuses[i] = browser.send(request.build(), HttpResponse.BodyHandlers.ofString())
                    .statusCode();
        }

        assertThat(statuses[0]).isNotEqualTo(429);
        assertThat(statuses[1]).isNotEqualTo(429);
        assertThat(statuses[2]).isEqualTo(429);
    }

    /**
     * Every spelling that still reaches the login handler must land in the authentication group. Double slashes, dot
     * segments and path parameters are
     * refused by the Spring Security firewall before any filter and never reach the handler, so they are not listed.
     */
    @Test
    void everySpellingOfTheLoginPathIsInTheAuthenticationGroup() throws Exception {
        String[] spellings = {
            "/api/v1/auth/%6Cogin",
            "/api/v1/%61uth/%6c%6f%67%69%6e",
            "/api/v1/auth/login/",
            "/api/v1/auth/password/%66orgot",
        };
        int n = 0;
        for (String path : spellings) {
            String client = "198.51.100." + (100 + n++);
            for (int i = 0; i < 3; i++) {
                assertThat(loginAt(path, client, uniqueEmail(), "wrong").statusCode())
                        .as("%s attempt %d", path, i)
                        .isNotEqualTo(429);
            }

            assertThat(loginAt(path, client, uniqueEmail(), "wrong").statusCode())
                    .as("%s fourth attempt", path)
                    .isEqualTo(429);
        }
    }

    @Test
    void theRateLimitLogLineHoldsNeitherTheEmailNorTheFullClientAddress() throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger(RateLimitFilter.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            String email = uniqueEmail();
            for (int i = 0; i < 4; i++) {
                loginAt("/api/v1/auth/login", "198.51.100.77", email, "wrong");
            }

            assertThat(appender.list).hasSize(1);
            String line = appender.list.get(0).getFormattedMessage();
            assertThat(line).contains("group=auth").contains("198.51.100.0/24");
            assertThat(line).doesNotContain(email).doesNotContain("user-").doesNotContain("198.51.100.77");
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

    @Test
    void aForwardedAddressFromAnUntrustedSenderWouldBeIgnoredSoTheSocketAddressIsTheKey() throws Exception {
        // The test client connects from loopback, which is trusted here; without X-Forwarded-For the socket address
        // itself is the key, so all these requests share one counter.
        for (int i = 0; i < 3; i++) {
            Map<String, String> headers = new HashMap<>(bootstrap());
            HttpRequest.Builder request = HttpRequest.newBuilder(
                            URI.create("http://localhost:" + port + "/api/v1/auth/login"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(loginJson(uniqueEmail(), "wrong")));
            headers.forEach(request::header);
            browser.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }

        HttpRequest.Builder fourth = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/api/v1/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(loginJson(uniqueEmail(), "wrong")));
        bootstrap().forEach(fourth::header);

        assertThat(browser.send(fourth.build(), HttpResponse.BodyHandlers.ofString())
                        .statusCode())
                .isEqualTo(429);
    }
}
