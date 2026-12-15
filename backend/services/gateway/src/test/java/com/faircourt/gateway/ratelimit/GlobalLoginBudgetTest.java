package com.faircourt.gateway.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class GlobalLoginBudgetTest {

    private final MovableClock clock = new MovableClock();
    private final GlobalLoginBudget budget = new GlobalLoginBudget(
            clock,
            new RateLimitProperties(
                    null,
                    null,
                    null,
                    null,
                    null,
                    new RateLimitProperties.FailedLogins(3, Duration.ofMinutes(5), Duration.ofHours(24)),
                    100));

    private void fail(int times) {
        for (int i = 0; i < times; i++) {
            budget.recordFailure();
        }
    }

    @Test
    void nobodyIsRefusedBeforeTheBudgetIsSpent() {
        fail(2);

        assertThat(budget.refusalFor("203.0.113.9")).isEmpty();
    }

    @Test
    void whenTheBudgetIsSpentOnlyAddressesWithoutARecentSuccessAreRefused() {
        budget.recordSuccess("198.51.100.4");
        fail(3);

        assertThat(budget.refusalFor("203.0.113.9")).hasValue(300);
        assertThat(budget.refusalFor("198.51.100.200"))
                .as("same /24 as the known-good address")
                .isEmpty();
    }

    @Test
    void aSuccessOlderThanTheKnownGoodTimeNoLongerSparesTheAddress() {
        budget.recordSuccess("198.51.100.4");
        clock.advance(Duration.ofHours(25));
        fail(3);

        assertThat(budget.refusalFor("198.51.100.4")).isPresent();
    }

    @Test
    void theBudgetIsAvailableAgainWhenTheWindowEnds() {
        fail(3);
        clock.advance(Duration.ofMinutes(5));

        assertThat(budget.refusalFor("203.0.113.9")).isEmpty();
    }
}
