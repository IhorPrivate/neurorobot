package ua.nure.neurorobot.events.service;

import java.time.Instant;
import java.util.UUID;

/** One stored row of game_events. */
public record GameEventRecord(long id, UUID sessionId, UUID participantId, String actor, String eventType, String payloadJson, Instant createdAt) {}
