package com.faircourt.gateway.ratelimit;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalLong;
import org.springframework.stereotype.Component;

/**
 * The global failed-login budget (Security baseline design 5.3, decision D-2; absorbs L-26). The per-email
 * {@code LoginThrottle} cannot see one password tried against many emails; this counts every failed login in the
 * gateway. When the budget is spent, only client addresses that have <em>not</em> had a successful login in the last
 * {@code knownGoodFor} are refused, so a real user who signed in from their address recently is not locked out by
 * someone else's guessing.
 *
 * <p>The known-good map holds truncated addresses only (IPv4 /24, IPv6 /48; {@link ClientAddress#truncate}), is
 * bounded (least recently used dropped first) and, like the counters, lives in memory and is cleared by a restart. The
 * budget can be used to annoy new visitors, which is the accepted trade-off of D-2.
 */
@Component
public class GlobalLoginBudget {

    private static final String KEY = "global-failed-logins";

    private final Clock clock;
    private final RateLimitProperties.FailedLogins settings;
    private final RateLimiter failures;
    private final Map<String, Instant> knownGood;

    public GlobalLoginBudget(Clock clock, RateLimitProperties properties) {
        this.clock = clock;
        this.settings = properties.failedLogins();
        this.failures = new RateLimiter(clock, 1);
        int maxKnownGood = properties.maxTrackedKeys();
        this.knownGood = new LinkedHashMap<>(256, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Instant> eldest) {
                return size() > maxKnownGood;
            }
        };
    }

    /**
     * Asks whether a login attempt from {@code clientAddress} must be refused now. Empty: allowed. Not empty: refused,
     * and the value is the seconds until the budget window ends.
     */
    public OptionalLong refusalFor(String clientAddress) {
        OptionalLong spent = failures.exceeded(KEY, settings.limit(), settings.window());
        if (spent.isEmpty() || hasRecentSuccess(clientAddress)) {
            return OptionalLong.empty();
        }
        return spent;
    }

    /** One login failed on wrong credentials. */
    public void recordFailure() {
        failures.record(KEY, settings.window());
    }

    /** A login from this address succeeded: the address is spared while the budget is spent. */
    public void recordSuccess(String clientAddress) {
        String key = ClientAddress.truncate(clientAddress);
        synchronized (knownGood) {
            knownGood.put(key, clock.instant());
        }
    }

    private boolean hasRecentSuccess(String clientAddress) {
        String key = ClientAddress.truncate(clientAddress);
        synchronized (knownGood) {
            Instant at = knownGood.get(key);
            return at != null && at.plus(settings.knownGoodFor()).isAfter(clock.instant());
        }
    }
}
