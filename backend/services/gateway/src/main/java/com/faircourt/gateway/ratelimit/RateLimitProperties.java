package com.faircourt.gateway.ratelimit;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The rate-limit numbers (Security baseline design 5.3, decision D-3). Defaults are in {@code application.yaml}; no
 * number is a constant in code.
 *
 * @param auth login, forgot-password, reset-password and signup writes, per client address
 * @param guestCheckIn guest check-in, per client address
 * @param signupCode asking for a signup code, per client address, checked in addition to {@code auth} (Public signup D-5)
 * @param publicReads every other public route, per client address
 * @param other all remaining routes, signed-in callers included, per client address
 * @param failedLogins the global budget of failed logins (decision D-2)
 * @param maxTrackedKeys at most this many addresses are remembered per map; the least recently used one is dropped
 */
@ConfigurationProperties("faircourt.rate-limit")
public record RateLimitProperties(
        Limit auth,
        Limit guestCheckIn,
        Limit signupCode,
        Limit publicReads,
        Limit other,
        FailedLogins failedLogins,
        int maxTrackedKeys) {

    /** At most {@code limit} requests per fixed {@code window}. */
    public record Limit(int limit, Duration window) {}

    /**
     * Global failed-login budget: after {@code limit} failed logins in one {@code window}, only client addresses
     * without a successful login in the last {@code knownGoodFor} are refused.
     */
    public record FailedLogins(int limit, Duration window, Duration knownGoodFor) {}
}
