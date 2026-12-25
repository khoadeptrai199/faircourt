package com.faircourt.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import com.faircourt.common.identity.IdentityTokenHeader;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Game visibility TC-33: a login that has ended counts as anonymous on the game list (no token, answer 200), not 401.
 * The gateway clock can be moved so the absolute login timeout can be reached.
 */
class GameListIdentityIT extends GuestTestBase {

    /** A clock a test can move forward; starts at the real time so identity tokens and the stub keep working. */
    static final class MovableClock extends Clock {

        private volatile Instant now = Instant.now();

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @TestConfiguration
    static class MovableClockConfig {

        @Bean
        @Primary
        MovableClock movableClock() {
            return new MovableClock();
        }
    }

    @Autowired
    MovableClock clock;

    private static final String LIST = "/api/v1/public/games";

    private void signIn() throws Exception {
        HttpResponse<String> login = postJson(
                "/api/v1/auth/login", loginJson("host@faircourt.local", StubService.ACCOUNT_PASSWORD), bootstrap());
        assertThat(login.statusCode()).as(login.body()).isEqualTo(200);
    }

    private List<StubService.Received> listCalls() {
        return STUB.received().stream().filter(r -> r.path().equals(LIST)).toList();
    }

    private void assertListAnsweredAsAnonymousAndLoginEnded() throws Exception {
        HttpResponse<String> list = get(LIST);

        assertThat(list.statusCode()).as(list.body()).isEqualTo(200);
        assertThat(listCalls()).hasSize(1);
        List<String> values = listCalls().getFirst().headers().get(IdentityTokenHeader.NAME);
        assertThat(values == null || values.isEmpty())
                .as("no identity token for an ended login")
                .isTrue();
        assertThat(get("/api/v1/me").statusCode()).isEqualTo(401);
    }

    @Test
    void aLoginEndedByAPasswordChangeElsewhereIsAnonymousOnTheListAndNot401() throws Exception {
        signIn();
        STUB.sessionValid(false);

        assertListAnsweredAsAnonymousAndLoginEnded();
    }

    @Test
    void aLoginPastTheAbsoluteTimeoutIsAnonymousOnTheListAndNot401() throws Exception {
        signIn();
        clock.advance(Duration.ofHours(9));

        assertListAnsweredAsAnonymousAndLoginEnded();
    }
}
