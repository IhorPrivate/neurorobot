package ua.nure.neurorobot.auth.service;

import java.util.UUID;

/** One participant of one session. Name: the participant id (also the STOMP user name). */
public record ParticipantPrincipal(UUID participantId, UUID sessionId) implements NrPrincipal {
    @Override public Role role() { return Role.PARTICIPANT; }
    @Override public String getName() { return participantId.toString(); }
}
