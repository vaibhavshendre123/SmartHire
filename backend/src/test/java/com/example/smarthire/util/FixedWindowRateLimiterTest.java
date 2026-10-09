package com.example.smarthire.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The window arithmetic behind every 429.
 *
 * <p>Time is passed in explicitly so these tests are deterministic — no
 * sleeps, no flakiness, and the boundary conditions (the last unit in a
 * window, the rollover into the next one) can be asserted exactly.</p>
 */
class FixedWindowRateLimiterTest {

    private final FixedWindowRateLimiter limiter = new FixedWindowRateLimiter();

    private static final long T0 = 1_700_000_000_000L;

    @Test
    @DisplayName("requests within the limit are allowed")
    void allowsUpToTheLimit() {
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.tryAcquire("auth|1.2.3.4", 5, T0)).isTrue();
        }
    }

    @Test
    @DisplayName("the next request over the limit is refused")
    void rejectsBeyondTheLimit() {
        for (int i = 0; i < 5; i++) {
            limiter.tryAcquire("auth|1.2.3.4", 5, T0);
        }

        assertThat(limiter.tryAcquire("auth|1.2.3.4", 5, T0)).isFalse();
    }

    @Test
    @DisplayName("each client address gets its own counter")
    void countersArePerKey() {
        for (int i = 0; i < 5; i++) {
            limiter.tryAcquire("auth|1.2.3.4", 5, T0);
        }
        assertThat(limiter.tryAcquire("auth|1.2.3.4", 5, T0)).isFalse();

        assertThat(limiter.tryAcquire("auth|5.6.7.8", 5, T0)).isTrue();
    }

    @Test
    @DisplayName("buckets do not share a counter — search is not throttled by logins")
    void bucketsAreIndependent() {
        for (int i = 0; i < 5; i++) {
            limiter.tryAcquire("auth|1.2.3.4", 5, T0);
        }

        assertThat(limiter.tryAcquire("search|1.2.3.4", 5, T0)).isTrue();
    }

    @Test
    @DisplayName("a new window starts fresh")
    void windowRolloverResetsTheCount() {
        for (int i = 0; i < 5; i++) {
            limiter.tryAcquire("auth|1.2.3.4", 5, T0);
        }
        assertThat(limiter.tryAcquire("auth|1.2.3.4", 5, T0)).isFalse();

        long nextWindow = T0 + FixedWindowRateLimiter.WINDOW_MS;
        assertThat(limiter.tryAcquire("auth|1.2.3.4", 5, nextWindow)).isTrue();
    }

    @Test
    @DisplayName("retry-after counts down to the end of the window, then stops at zero")
    void retryAfterCountsDown() {
        limiter.tryAcquire("auth|1.2.3.4", 1, T0);

        assertThat(limiter.retryAfterMillis("auth|1.2.3.4", T0 + 15_000,
                FixedWindowRateLimiter.WINDOW_MS)).isEqualTo(45_000);
        assertThat(limiter.retryAfterMillis("auth|1.2.3.4", T0 + 60_000,
                FixedWindowRateLimiter.WINDOW_MS)).isZero();
        assertThat(limiter.retryAfterMillis("auth|unknown", T0,
                FixedWindowRateLimiter.WINDOW_MS)).isZero();
    }

    @Test
    @DisplayName("a zero limit disables throttling rather than blocking everything")
    void zeroLimitAllows() {
        assertThat(limiter.tryAcquire("auth|1.2.3.4", 0, T0)).isTrue();
    }

    @Test
    @DisplayName("reset clears every counter")
    void resetClearsCounters() {
        for (int i = 0; i < 5; i++) {
            limiter.tryAcquire("auth|1.2.3.4", 5, T0);
        }

        limiter.reset();

        assertThat(limiter.tryAcquire("auth|1.2.3.4", 5, T0)).isTrue();
    }
}
