package ua.nure.neurorobot.auth.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ua.nure.neurorobot.auth.model.ParticipantCredential;

/**
 * Database access to {@link ParticipantCredential} (table {@code participant_credentials}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/07-participants}.
 */
public interface ParticipantCredentialRepository extends JpaRepository<ParticipantCredential, UUID> {

    Optional<ParticipantCredential> findByTokenHash(String tokenHash);

    Optional<ParticipantCredential> findBySessionIdAndRecoveryHashAndRevokedAtIsNull(UUID sessionId, String recoveryHash);

    @Modifying(flushAutomatically = true) @Query("update ParticipantCredential c set c.revokedAt = :now where c.participantId = :participantId and c.revokedAt is null")
    int revokeAllOfParticipant(@Param("participantId") UUID participantId, @Param("now") Instant now);

    @Modifying(flushAutomatically = true) @Query("update ParticipantCredential c set c.revokedAt = :now where c.sessionId = :sessionId and c.revokedAt is null")
    int revokeAllOfSession(@Param("sessionId") UUID sessionId, @Param("now") Instant now);
}
