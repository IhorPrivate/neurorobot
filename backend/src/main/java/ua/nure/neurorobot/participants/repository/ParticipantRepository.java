package ua.nure.neurorobot.participants.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ua.nure.neurorobot.participants.dto.ParticipantStatus;
import ua.nure.neurorobot.participants.model.Participant;

/**
 * Database access to {@link Participant} (table {@code participants}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/07-participants}.
 */
public interface ParticipantRepository extends JpaRepository<Participant, UUID> {

    /** Participant created by a join command (replay lookup). */
    Optional<Participant> findBySessionIdAndJoinCommandId(UUID sessionId, UUID joinCommandId);

    /** Number of participants of a session. */
    long countBySessionId(UUID sessionId);

    /** True when a participant of the session already uses the alias, compared in lower case. */
    @Query("select count(p) > 0 from Participant p where p.sessionId = :sessionId and lower(p.alias) = :aliasLower")
    boolean aliasTaken(@Param("sessionId") UUID sessionId, @Param("aliasLower") String aliasLower);

    /** Participants of a session in join order. */
    List<Participant> findBySessionIdOrderByJoinedAtAscIdAsc(UUID sessionId);

    /** Transaction-level advisory lock that serialises the joins of one session. */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtextextended(CAST(:sessionId AS text), 0))) AS l", nativeQuery = true)
    int lockJoins(@Param("sessionId") UUID sessionId);

    /** Writes the life-cycle status only, so that it never collides with presence writes. */
    @Modifying
    @Query("update Participant p set p.status = :status where p.id = :id")
    int updateStatus(@Param("id") UUID id, @Param("status") ParticipantStatus status);

    /** Records a heartbeat: writes {@code last_seen_at} only. */
    @Modifying
    @Query("update Participant p set p.lastSeenAt = :now where p.id = :id")
    int touch(@Param("id") UUID id, @Param("now") Instant now);

    /** Records a socket change: writes {@code connected} and {@code last_seen_at} only. */
    @Modifying
    @Query("update Participant p set p.connected = :connected, p.lastSeenAt = :now where p.id = :id")
    int updateConnection(@Param("id") UUID id, @Param("connected") boolean connected, @Param("now") Instant now);

    /** Disconnected participants whose last sign of life lies in the window {@code (after, upTo]}. */
    @Query("select p from Participant p where p.connected = false and p.lastSeenAt > :after and p.lastSeenAt <= :upTo")
    List<Participant> findPresenceTimedOut(@Param("after") Instant after, @Param("upTo") Instant upTo);

    /** Clears every {@code connected} flag (sockets do not survive a restart). */
    @Modifying
    @Query("update Participant p set p.connected = false where p.connected = true")
    int clearConnections();
}
