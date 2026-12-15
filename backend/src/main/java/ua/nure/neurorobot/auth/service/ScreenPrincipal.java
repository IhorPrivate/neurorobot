package ua.nure.neurorobot.auth.service;

import java.util.UUID;

/** The read-only projector of one session. Name: {@code screen:<sessionId>}. */
public record ScreenPrincipal(UUID sessionId) implements NrPrincipal {
    @Override public Role role() { return Role.SCREEN; }
    @Override public String getName() { return "screen:" + sessionId; }
}
