package com.faircourt.gateway;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * A clock that does not move, for tests that count requests inside one rate-limit window. The limiter is a fixed
 * window that starts at a key's first request; with the real clock a slow run (or one that spans the window length)
 * could see the counter reset between the first and the last assertion. A frozen clock makes the window impossible to
 * roll, so the assertions depend only on the request counts. Production code still takes its {@code Clock} by
 * injection; only these test contexts swap it. Starts at the real time so that identity tokens and the stub keep
 * working.
 */
@TestConfiguration
class FrozenClockConfig {

    @Bean
    @Primary
    Clock frozenClock() {
        return Clock.fixed(Instant.now(), ZoneOffset.UTC);
    }
}
