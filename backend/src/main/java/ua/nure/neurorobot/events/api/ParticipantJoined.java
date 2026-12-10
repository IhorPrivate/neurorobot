package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** A participant row, its state and its stage rows were created; {@code sessionStage} is the session stage at that moment. */
public record ParticipantJoined(UUID sessionId, UUID participantId, int sessionStage, Instant occurredAt) implements ParticipantEvent {}
