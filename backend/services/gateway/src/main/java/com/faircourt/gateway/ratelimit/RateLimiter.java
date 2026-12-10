package com.faircourt.gateway.ratelimit;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalLong;

/**
 * Fixed-window counters per key (Security baseline design 5.3). Same shape as {@code LoginThrottle}: in memory, one
 * gateway instance in the pilot, cleared by a restart. At most {@code maxKeys} keys are tracked and the least recently
 * used one is dropped first, so flooding with random addresses cannot exhaust memory; a dropped key starts a fresh
 * window. Time comes from the injected {@link Clock}.
 *
 * <p>Known limit: a fixed window allows a burst of up to twice the limit around a window boundary.
 */
public final class RateLimiter {

    private record Window(Instant start, int count) {}

    private final Clock clock;
    private final Map<String, Window> windows;

    public RateLimiter(Clock clock, int maxKeys) {
        this.clock = clock;
        this.windows = new LinkedHashMap<>(256, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Window> eldest) {
                return size() > maxKeys;
            }
        };
    }

    /**
     * Counts one request for {@code key}. Empty: allowed. Not empty: refused, and the value is the number of seconds
     * until the window ends (at least 1). A refused request is not counted.
     */
    public synchronized OptionalLong tryAcquire(String key, int limit, Duration window) {
        Instant now = clock.instant();
        Window current = currentWindow(key, window, now);
        if (current.count() >= limit) {
            return OptionalLong.of(secondsLeft(current, window, now));
        }
        windows.put(key, new Window(current.start(), current.count() + 1));
        return OptionalLong.empty();
    }

    /** Counts one event for {@code key} without checking a limit (used for failed logins). */
    public synchronized void record(String key, Duration window) {
        Instant now = clock.instant();
        Window current = currentWindow(key, window, now);
        windows.put(key, new Window(current.start(), current.count() + 1));
    }

    /**
     * Asks whether {@code key} has already reached {@code limit} in the current window, without counting anything.
     * Empty: not reached. Not empty: reached, and the value is the seconds until the window ends (at least 1).
     */
    public synchronized OptionalLong exceeded(String key, int limit, Duration window) {
        Instant now = clock.instant();
        Window current = currentWindow(key, window, now);
        return current.count() >= limit ? OptionalLong.of(secondsLeft(current, window, now)) : OptionalLong.empty();
    }

    private Window currentWindow(String key, Duration window, Instant now) {
        Window existing = windows.get(key);
        if (existing == null || !now.isBefore(existing.start().plus(window))) {
            return new Window(now, 0);
        }
        return existing;
    }

    private static long secondsLeft(Window current, Duration window, Instant now) {
        Duration left = Duration.between(now, current.start().plus(window));
        long seconds = left.toSeconds() + (left.toNanosPart() > 0 ? 1 : 0);
        return Math.max(1, seconds);
    }

    synchronized int trackedKeys() {
        return windows.size();
    }
}
