package ua.nure.neurorobot.worlds.sdk;

/** Thrown by a world when a request breaks one of its rules. */
public class WorldRuleViolationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String rule;

    /**
     * @param rule    short machine-readable rule name, for example {@code ARCHITECTURE_NOT_ALLOWED}
     * @param message human-readable explanation
     */
    public WorldRuleViolationException(String rule, String message) {
        super(message);
        this.rule = rule;
    }

    /** The broken rule. */
    public String rule() {
        return rule;
    }
}
