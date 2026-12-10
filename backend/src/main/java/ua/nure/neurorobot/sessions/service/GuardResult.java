package ua.nure.neurorobot.sessions.service;

/** Answer of a guard. */
public record GuardResult(boolean allowed, DenialReason reason) {

    /** The action is allowed. */
    public static GuardResult allow() {
        return new GuardResult(true, null);
    }

    /** The action is refused for the given reason. */
    public static GuardResult deny(DenialReason reason) {
        return new GuardResult(false, reason);
    }
}
