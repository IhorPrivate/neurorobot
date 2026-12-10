package ua.nure.neurorobot.infra.error;

import java.util.List;
import java.util.Locale;

/** Builds the problem-details bodies of the contract: one shape for REST errors and for security errors. */
public final class Problems {

    /** Prefix of the {@code type} member; the code in kebab-case follows. */
    public static final String TYPE_PREFIX = "urn:neurorobot:problem:";

    /** Media type of every error answer. */
    public static final String MEDIA_TYPE = "application/problem+json";

    private static final int MAX_DETAIL = 500;

    private Problems() {
    }

    /**
     * Problem for a code, with the status of the code.
     *
     * @param code     machine-readable code
     * @param detail   safe human-readable text, or null
     * @param instance request path, or null
     * @return the body
     */
    public static ProblemDetail of(ProblemCode code, String detail, String instance) {
        return of(code, code.httpStatus(), detail, instance);
    }

    /**
     * Problem for a code answered with another status than the code's own (framework errors such as 404, 405, 413,
     * 415 and the 501 of a skeleton stub).
     *
     * @param code     machine-readable code
     * @param status   HTTP status of the answer
     * @param detail   safe human-readable text, or null
     * @param instance request path, or null
     * @return the body
     */
    public static ProblemDetail of(ProblemCode code, int status, String detail, String instance) {
        return new ProblemDetail(typeOf(code), titleOf(code), status, clip(detail), instance, code, null, null, null);
    }

    /**
     * {@code VALIDATION_FAILED} with field errors.
     *
     * @param errors   rejected fields
     * @param instance request path, or null
     * @return the body
     */
    public static ProblemDetail validation(List<FieldErrorDto> errors, String instance) {
        ProblemCode code = ProblemCode.VALIDATION_FAILED;
        return new ProblemDetail(typeOf(code), titleOf(code), code.httpStatus(), "The request is not valid.", instance, code,
                List.copyOf(errors), null, null);
    }

    /**
     * Problem of an {@link ApiException}; adds {@code currentStateVersion} and {@code retryAfterSeconds} when the
     * exception carries them.
     *
     * @param exception the failure
     * @param instance  request path, or null
     * @return the body
     */
    public static ProblemDetail of(ApiException exception, String instance) {
        ProblemCode code = exception.code();
        Integer retryAfter = exception instanceof RateLimitedException limited ? limited.retryAfterSeconds() : null;
        return new ProblemDetail(typeOf(code), titleOf(code), code.httpStatus(), clip(exception.getMessage()), instance, code,
                null, exception.currentStateVersion(), retryAfter);
    }

    /**
     * Problem of a route whose module is still a skeleton stub: status 501.
     *
     * @param detail   which operation is missing
     * @param instance request path, or null
     * @return the body
     */
    public static ProblemDetail notImplemented(String detail, String instance) {
        return new ProblemDetail(TYPE_PREFIX + "not-implemented", "Not implemented", 501, clip(detail), instance,
                ProblemCode.INTERNAL_ERROR, null, null, null);
    }

    /**
     * The {@code type} member of a code.
     *
     * @param code machine-readable code
     * @return {@code urn:neurorobot:problem:<code in kebab-case>}
     */
    public static String typeOf(ProblemCode code) {
        return TYPE_PREFIX + code.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /**
     * The {@code title} member of a code.
     *
     * @param code machine-readable code
     * @return the code as words, for example {@code State version conflict}
     */
    public static String titleOf(ProblemCode code) {
        String words = code.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    private static String clip(String text) {
        if (text == null || text.length() <= MAX_DETAIL) {
            return text;
        }
        return text.substring(0, MAX_DETAIL);
    }
}
