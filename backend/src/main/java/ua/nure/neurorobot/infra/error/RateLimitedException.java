package ua.nure.neurorobot.infra.error;

/** A request was refused by a rate limit; answered as 429 {@code RATE_LIMITED} with {@code Retry-After}. */
public class RateLimitedException extends ApiException {

    private static final long serialVersionUID = 1L;

    private final int retryAfterSeconds;

    /**
     * @param retryAfterSeconds seconds after which the same request can succeed, at least 1
     */
    public RateLimitedException(int retryAfterSeconds) {
        super(ProblemCode.RATE_LIMITED, "Too many requests. Try again in " + retryAfterSeconds + " s.");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    /** Seconds to wait. */
    public int retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
