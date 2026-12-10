package com.odyssey.fitnessapp.auth;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class LoginThrottleTest {

    static final class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-10T10:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private final MutableClock clock = new MutableClock();
    private final LoginThrottle throttle = new LoginThrottle(3, 5, Duration.ofMinutes(15), clock);

    @Test
    void blocksAnAccountAfterTooManyFailuresUntilTheOldestLeavesTheWindow() {
        throttle.recordFailure("a@x.test", "1.1.1.1");
        clock.advance(Duration.ofMinutes(5));
        throttle.recordFailure("a@x.test", "2.2.2.2");
        assertThat(throttle.retryAfter("a@x.test", "3.3.3.3")).isEmpty();
        throttle.recordFailure("a@x.test", "3.3.3.3");

        // Third failure: blocked from any client, until the first one (10 min ago... 15 min window) expires.
        assertThat(throttle.retryAfter("a@x.test", "9.9.9.9")).contains(Duration.ofMinutes(10));
        assertThat(throttle.retryAfter("A@X.test ", "9.9.9.9")).as("email is case-insensitive").isPresent();
        assertThat(throttle.retryAfter("b@x.test", "9.9.9.9")).as("other accounts unaffected").isEmpty();

        clock.advance(Duration.ofMinutes(10));
        assertThat(throttle.retryAfter("a@x.test", "9.9.9.9")).isEmpty();
    }

    @Test
    void blocksAClientTryingManyAccounts() {
        for (int i = 0; i < 5; i++) {
            throttle.recordFailure("user" + i + "@x.test", "6.6.6.6");
        }
        assertThat(throttle.retryAfter("new@x.test", "6.6.6.6")).contains(Duration.ofMinutes(15));
        assertThat(throttle.retryAfter("new@x.test", "7.7.7.7")).isEmpty();
    }

    @Test
    void successClearsTheAccountsFailures() {
        throttle.recordFailure("a@x.test", "1.1.1.1");
        throttle.recordFailure("a@x.test", "1.1.1.1");
        throttle.recordSuccess("a@x.test");
        throttle.recordFailure("a@x.test", "1.1.1.1");
        throttle.recordFailure("a@x.test", "1.1.1.1");

        assertThat(throttle.retryAfter("a@x.test", "2.2.2.2")).isEmpty();
    }

    @Test
    void failuresOlderThanTheWindowDoNotCount() {
        throttle.recordFailure("a@x.test", "1.1.1.1");
        throttle.recordFailure("a@x.test", "1.1.1.1");
        clock.advance(Duration.ofMinutes(15));
        throttle.recordFailure("a@x.test", "1.1.1.1");

        assertThat(throttle.retryAfter("a@x.test", "1.1.1.1")).isEmpty();
    }
}
