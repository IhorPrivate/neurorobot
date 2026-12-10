package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** A participant returned with the recovery code; the previous token was revoked. */
public record ParticipantRecovered(UUID sessionId, UUID participantId, Instant occurredAt) implements ParticipantEvent {}
