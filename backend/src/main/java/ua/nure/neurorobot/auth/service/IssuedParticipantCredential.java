package ua.nure.neurorobot.auth.service;

import java.time.Instant;
import java.util.UUID;

/** A freshly issued participant credential; the raw values exist only in this object. */
public record IssuedParticipantCredential(UUID participantId, UUID sessionId, String rawToken, String recoveryCode, Instant expiresAt) {}
