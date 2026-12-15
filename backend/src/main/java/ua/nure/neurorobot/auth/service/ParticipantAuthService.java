package ua.nure.neurorobot.auth.service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Credentials of anonymous participants (table {@code participant_credentials}). */
public interface ParticipantAuthService {

    /** Revokes every credential of the participant and issues a new token and a new recovery code. */
    IssuedParticipantCredential issueParticipantToken(UUID participantId, UUID sessionId, Instant expiresAt);

    /** Participant principal for a token, empty when unknown, expired or revoked. Updates {@code last_used_at}. */
    Optional<ParticipantPrincipal> authenticate(String rawToken);

    /**
     * Finds the participant by recovery code inside a session, revokes the old token and issues a new one. The
     * recovery code stays the same; {@code recoveryCode} of the result is null.
     *
     * @return empty when the code does not match
     */
    Optional<IssuedParticipantCredential> recoverWithCode(UUID sessionId, String recoveryCode, Instant expiresAt);

    /** Revokes every credential of every participant of a session (finish, cancel, purge). */
    void revokeSession(UUID sessionId);
}
