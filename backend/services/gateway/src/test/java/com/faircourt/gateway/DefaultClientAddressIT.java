package com.faircourt.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.faircourt.gateway.ratelimit.ClientAddress;
import com.faircourt.gateway.security.SecurityHeadersProperties;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

/**
 * The configuration that ships for client addresses (the test only lowers the authentication limit): no trusted proxy, so a forwarded address is ignored and a
 * client cannot choose its own rate-limit key (Security baseline design 5.4).
 */
@TestPropertySource(properties = "faircourt.rate-limit.auth.limit=3")
@Import(FrozenClockConfig.class)
class DefaultClientAddressIT extends LoginTestBase {

    @Autowired
    SecurityHeadersProperties properties;

    @Autowired
    ClientAddress clientAddress;

    private HttpResponse<String> loginWithForwardedFor(String forwarded) throws Exception {
        Map<String, String> headers = new HashMap<>(bootstrap());
        headers.put("X-Forwarded-For", forwarded);
        HttpRequest.Builder request = HttpRequest.newBuilder(
                        URI.create("http://localhost:" + port + "/api/v1/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(loginJson(uniqueEmail(), "wrong")));
        headers.forEach(request::header);
        return browser.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void theShippedConfigurationTrustsNoProxy() {
        assertThat(properties.trustedProxies()).isEmpty();
        assertThat(clientAddress.resolve("127.0.0.1", "203.0.113.9")).isEqualTo("127.0.0.1");
    }

    @Test
    void aClientThatSendsAFreshForwardedAddressEveryTimeStillSharesOneCounter() throws Exception {
        // The authentication limit is lowered to 3 to keep the test short; only the trusted-proxy default is shipped.
        for (int i = 0; i < 3; i++) {
            assertThat(loginWithForwardedFor("203.0.113." + i).statusCode()).isNotEqualTo(429);
        }

        assertThat(loginWithForwardedFor("203.0.113.200").statusCode()).isEqualTo(429);
    }
}
