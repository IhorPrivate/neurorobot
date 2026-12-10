package ua.nure.neurorobot.infra.error;

/** The only exception a service throws for an expected failure; turned into problem details by the advice. */
public class ApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final ProblemCode code;
    private final Long currentStateVersion;

    /**
     * @param code   machine-readable code, decides the HTTP status
     * @param detail safe human-readable text
     */
    public ApiException(ProblemCode code, String detail) {
        this(code, detail, null);
    }

    /** For STATE_VERSION_CONFLICT: also reports the version the server has. */
    public ApiException(ProblemCode code, String detail, Long currentStateVersion) {
        super(detail);
        this.code = code;
        this.currentStateVersion = currentStateVersion;
    }

    /** The problem code. */
    public ProblemCode code() {
        return code;
    }

    /** The server's state version, or null. */
    public Long currentStateVersion() {
        return currentStateVersion;
    }
}
