package ua.nure.neurorobot.infra.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class TokenBucketRateLimiterTest {

    /** A clock the test moves by hand. */
    private static final class MutableClock extends Clock {

        private Instant now = Instant.parse("2026-12-10T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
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

    private final MutableClock clock = new MutableClock();
    private final TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(clock);

    @Test
    void tryAcquire_allowsTheLimitThenRefuses() {
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.tryAcquire("login:a", 5)).as("request " + (i + 1)).isZero();
        }

        assertThat(limiter.tryAcquire("login:a", 5)).isEqualTo(12);
    }

    @Test
    void tryAcquire_refillsContinuously() {
        for (int i = 0; i < 5; i++) {
            limiter.tryAcquire("login:a", 5);
        }

        clock.advance(Duration.ofSeconds(11));
        assertThat(limiter.tryAcquire("login:a", 5)).isEqualTo(1);
        clock.advance(Duration.ofSeconds(1));
        assertThat(limiter.tryAcquire("login:a", 5)).isZero();
        assertThat(limiter.tryAcquire("login:a", 5)).isPositive();
    }

    @Test
    void tryAcquire_neverHoldsMoreThanOneMinuteOfPermits() {
        limiter.tryAcquire("join:a", 2);
        clock.advance(Duration.ofHours(1));

        assertThat(limiter.tryAcquire("join:a", 2)).isZero();
        assertThat(limiter.tryAcquire("join:a", 2)).isZero();
        assertThat(limiter.tryAcquire("join:a", 2)).isPositive();
    }

    @Test
    void tryAcquire_keepsKeysApart() {
        assertThat(limiter.tryAcquire("login:a", 1)).isZero();
        assertThat(limiter.tryAcquire("login:a", 1)).isPositive();

        assertThat(limiter.tryAcquire("login:b", 1)).isZero();
        assertThat(limiter.size()).isEqualTo(2);
    }

    @Test
    void tryAcquire_dropsIdleBucketsOnASweep() {
        limiter.tryAcquire("old", 1);
        clock.advance(Duration.ofMinutes(5));

        for (int i = 0; i < 1100; i++) {
            limiter.tryAcquire("busy", 1000);
        }

        assertThat(limiter.size()).isEqualTo(1);
    }

    @Test
    void tryAcquire_rejectsANonPositiveLimit() {
        assertThatThrownBy(() -> limiter.tryAcquire("x", 0)).isInstanceOf(IllegalArgumentException.class);
    }
}
