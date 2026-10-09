package com.example.smarthire.util;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory fixed-window rate limiter.
 *
 * <p>One counter per (bucket, client) pair, reset every minute. Deliberately
 * dependency-free: SmartHire runs as a single instance, so a shared store
 * would be complexity without a benefit. The class knows nothing about HTTP,
 * which is what makes it directly unit-testable — drive it with an explicit
 * timestamp and the windows advance deterministically.</p>
 *
 * <p>Fixed windows are chosen over a sliding log because they are O(1) in
 * memory and time; the trade-off (up to 2× the limit across a window
 * boundary) is acceptable for the endpoints protected here.</p>
 *
 * <p>Instances are created by the component that uses them — there is no
 * shared bean, so a test that trips a limit never bleeds into another.</p>
 */
public class FixedWindowRateLimiter {

    /** Window length: one minute. */
    public static final long WINDOW_MS = 60_000L;

    /** Counter state for one window. */
    private record Window(long startedAt, int count) {
    }

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicLong calls = new AtomicLong();

    /** Attempts to consume one unit from {@code key}'s window. */
    public boolean tryAcquire(String key, int limit, long nowMillis) {
        return tryAcquire(key, limit, nowMillis, WINDOW_MS);
    }

    /**
     * @return {@code true} when the request is within the limit
     */
    public boolean tryAcquire(String key, int limit, long nowMillis, long windowMillis) {
        if (limit <= 0) {
            return true;
        }
        Window updated = windows.compute(key, (k, current) -> {
            if (current == null || nowMillis - current.startedAt() >= windowMillis) {
                return new Window(nowMillis, 1);
            }
            return new Window(current.startedAt(), current.count() + 1);
        });

        maybePurge(nowMillis, windowMillis);
        return updated.count() <= limit;
    }

    /**
     * Milliseconds until {@code key}'s current window resets — the value the
     * {@code Retry-After} header should carry. {@code 0} when nothing is
     * known about the key (the caller was allowed through anyway).
     */
    public long retryAfterMillis(String key, long nowMillis, long windowMillis) {
        Window current = windows.get(key);
        if (current == null) {
            return 0;
        }
        long remaining = current.startedAt() + windowMillis - nowMillis;
        return Math.max(0, Math.min(windowMillis, remaining));
    }

    public void reset() {
        windows.clear();
    }

    /**
     * Opportunistic cleanup so a scanner hitting thousands of distinct paths
     * cannot grow the map without bound. Runs every 512 calls — cheap, and
     * the threshold is far below any memory concern.
     */
    private void maybePurge(long nowMillis, long windowMillis) {
        if (calls.incrementAndGet() % 512 != 0) {
            return;
        }
        long staleBefore = nowMillis - 2 * windowMillis;
        windows.entrySet().removeIf(entry -> entry.getValue().startedAt() < staleBefore);
    }
}
