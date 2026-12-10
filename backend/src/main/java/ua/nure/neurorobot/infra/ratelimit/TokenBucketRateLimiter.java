package ua.nure.neurorobot.infra.ratelimit;

import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory token buckets, one per key (architecture section b.6). A bucket holds at most the permits of one
 * minute and refills continuously. Thread-safe. State is lost on restart, which is acceptable for one instance.
 */
public class TokenBucketRateLimiter {

    private static final double MILLIS_PER_MINUTE = 60_000.0;
    private static final long IDLE_MILLIS = 120_000L;
    private static final long SWEEP_EVERY = 1024L;
    /** Tolerance of the floating-point refill arithmetic. */
    private static final double EPSILON = 1e-6;

    private final Clock clock;
    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final AtomicLong calls = new AtomicLong();

    /**
     * @param clock the application clock
     */
    public TokenBucketRateLimiter(Clock clock) {
        this.clock = clock;
    }

    /**
     * Takes one permit from the bucket of a key.
     *
     * @param key              what is limited, for example {@code login:203.0.113.7}
     * @param permitsPerMinute size and refill rate of the bucket, at least 1
     * @return 0 when the request may proceed; otherwise the seconds to wait, at least 1
     */
    public int tryAcquire(String key, int permitsPerMinute) {
        if (permitsPerMinute < 1) {
            throw new IllegalArgumentException("permitsPerMinute must be at least 1");
        }
        long now = clock.millis();
        if (calls.incrementAndGet() % SWEEP_EVERY == 0) {
            evictIdle(now);
        }
        double refillPerMilli = permitsPerMinute / MILLIS_PER_MINUTE;
        int[] retryAfter = new int[1];
        buckets.compute(key, (ignored, existing) -> {
            Bucket bucket = existing == null ? new Bucket(permitsPerMinute, now) : existing;
            long elapsed = Math.max(0L, now - bucket.updatedAtMillis);
            bucket.tokens = Math.min(permitsPerMinute, bucket.tokens + elapsed * refillPerMilli);
            bucket.updatedAtMillis = now;
            if (bucket.tokens >= 1.0 - EPSILON) {
                bucket.tokens = Math.max(0.0, bucket.tokens - 1.0);
                retryAfter[0] = 0;
            } else {
                long waitMillis = (long) Math.ceil((1.0 - bucket.tokens) / refillPerMilli - EPSILON);
                retryAfter[0] = (int) Math.max(1L, (waitMillis + 999L) / 1000L);
            }
            return bucket;
        });
        return retryAfter[0];
    }

    /**
     * Number of buckets currently held.
     *
     * @return the bucket count
     */
    public int size() {
        return buckets.size();
    }

    private void evictIdle(long now) {
        buckets.values().removeIf(bucket -> now - bucket.updatedAtMillis > IDLE_MILLIS);
    }

    private static final class Bucket {

        private volatile double tokens;
        private volatile long updatedAtMillis;

        private Bucket(double tokens, long updatedAtMillis) {
            this.tokens = tokens;
            this.updatedAtMillis = updatedAtMillis;
        }
    }
}
