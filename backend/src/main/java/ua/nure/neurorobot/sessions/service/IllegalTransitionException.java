package ua.nure.neurorobot.sessions.service;

/** Thrown by {@link SessionStateMachine#assertTransition}; mapped to 409 ILLEGAL_TRANSITION. */
public class IllegalTransitionException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * @param state   current state
     * @param command the refused command
     */
    public IllegalTransitionException(SessionState state, SessionCommand command) {
        super("Command " + command + " is not allowed in " + state.status() + " stage " + state.stage()
                + (state.paused() ? " (paused)" : ""));
    }
}
