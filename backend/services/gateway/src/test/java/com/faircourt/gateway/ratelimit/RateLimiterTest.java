package com.faircourt.gateway.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    private static final Duration MINUTE = Duration.ofMinutes(1);

    private final MovableClock clock = new MovableClock();
    private final RateLimiter limiter = new RateLimiter(clock, 100);

    @Test
    void callsOverTheLimitAreRefusedWithTheSecondsLeftAndAllowedAgainAfterTheWindow() {
        for (int i = 0; i < 3; i++) {
            assertThat(limiter.tryAcquire("a", 3, MINUTE)).isEmpty();
        }
        clock.advance(Duration.ofSeconds(20));

        assertThat(limiter.tryAcquire("a", 3, MINUTE)).hasValue(40);
        clock.advance(Duration.ofSeconds(40));

        assertThat(limiter.tryAcquire("a", 3, MINUTE)).isEmpty();
    }

    @Test
    void aRefusedCallIsNotCounted() {
        for (int i = 0; i < 3; i++) {
            limiter.tryAcquire("a", 3, MINUTE);
        }
        for (int i = 0; i < 10; i++) {
            assertThat(limiter.tryAcquire("a", 3, MINUTE)).isPresent();
        }
        clock.advance(MINUTE);

        assertThat(limiter.tryAcquire("a", 3, MINUTE)).isEmpty();
        assertThat(limiter.tryAcquire("a", 3, MINUTE)).isEmpty();
        assertThat(limiter.tryAcquire("a", 3, MINUTE)).isEmpty();
        assertThat(limiter.tryAcquire("a", 3, MINUTE)).isPresent();
    }

    @Test
    void keysAreCountedSeparately() {
        for (int i = 0; i < 3; i++) {
            limiter.tryAcquire("a", 3, MINUTE);
        }

        assertThat(limiter.tryAcquire("a", 3, MINUTE)).isPresent();
        assertThat(limiter.tryAcquire("b", 3, MINUTE)).isEmpty();
    }

    @Test
    void theLeastRecentlyUsedKeyIsDroppedAndStartsFresh() {
        RateLimiter small = new RateLimiter(clock, 2);
        for (int i = 0; i < 3; i++) {
            small.tryAcquire("a", 3, MINUTE);
        }
        small.tryAcquire("b", 3, MINUTE);
        small.tryAcquire("c", 3, MINUTE);

        assertThat(small.trackedKeys()).isEqualTo(2);
        assertThat(small.tryAcquire("a", 3, MINUTE))
                .as("a was evicted and starts fresh")
                .isEmpty();
    }

    @Test
    void recordedEventsCountTowardsExceededWithoutRefusingAnything() {
        for (int i = 0; i < 4; i++) {
            limiter.record("g", MINUTE);
        }

        assertThat(limiter.exceeded("g", 5, MINUTE)).isEmpty();

        limiter.record("g", MINUTE);

        assertThat(limiter.exceeded("g", 5, MINUTE)).hasValue(60);
        clock.advance(MINUTE);
        assertThat(limiter.exceeded("g", 5, MINUTE)).isEmpty();
    }
}
