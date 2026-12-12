package ua.nure.neurorobot.sessions.repository;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.model.GameSession;

/**
 * Database access to {@link GameSession} (table {@code game_sessions}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/06-sessions}.
 */
public interface GameSessionRepository extends JpaRepository<GameSession, UUID> {

    /** The session row under {@code SELECT ... FOR UPDATE}: first step of every admin command. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from GameSession s where s.id = :id")
    Optional<GameSession> findForUpdate(@Param("id") UUID id);

    /** The session row under {@code SELECT ... FOR SHARE}: first step of every player command. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select s from GameSession s where s.id = :id")
    Optional<GameSession> findForShare(@Param("id") UUID id);

    /**
     * Replay lookup of {@code createSession}: the id only, so that the entity is first loaded under the lock
     * of {@link #findForUpdate} and not served stale from the persistence context.
     */
    @Query("select s.id from GameSession s where s.adminId = :adminId and s.createCommandId = :commandId")
    Optional<UUID> findIdByAdminIdAndCreateCommandId(@Param("adminId") UUID adminId, @Param("commandId") UUID commandId);

    /** True when the admin has a session in one of the statuses. */
    boolean existsByAdminIdAndStatusIn(UUID adminId, Collection<SessionStatus> statuses);

    /** True when the join code is taken. */
    boolean existsByCode(String code);

    /** Session with this join code. */
    Optional<GameSession> findByCode(String code);

    /** True when the session exists and belongs to the admin. */
    boolean existsByIdAndAdminId(UUID id, UUID adminId);

    /** Id of the session whose screen token has this hash. */
    @Query("select s.id from GameSession s where s.screenTokenHash = :hash")
    Optional<UUID> findIdByScreenTokenHash(@Param("hash") String hash);

    /** Expiry instant of a session. */
    @Query("select s.expiresAt from GameSession s where s.id = :id")
    Optional<Instant> findExpiresAtById(@Param("id") UUID id);

    /** Committed or flushed {@code state_version} of a session. */
    @Query("select s.stateVersion from GameSession s where s.id = :id")
    Optional<Long> findStateVersionById(@Param("id") UUID id);

    /** Sessions of an admin, live ones first, then newest first. */
    @Query("select s from GameSession s where s.adminId = :adminId order by case when s.status in "
            + "(ua.nure.neurorobot.sessions.dto.SessionStatus.LOBBY, ua.nure.neurorobot.sessions.dto.SessionStatus.ACTIVE) "
            + "then 0 else 1 end, s.createdAt desc, s.id")
    List<GameSession> findForAdminList(@Param("adminId") UUID adminId, Pageable page);

    /** Ids of sessions in the statuses whose {@code expires_at} lies before {@code now}, oldest first. */
    @Query("select s.id from GameSession s where s.status in :statuses and s.expiresAt < :now order by s.expiresAt, s.id")
    List<UUID> findExpiredIds(@Param("statuses") Collection<SessionStatus> statuses, @Param("now") Instant now);

    /** Adds one to {@code leaderboard_version} without touching the entity. */
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE game_sessions SET leaderboard_version = leaderboard_version + 1 WHERE id = :id", nativeQuery = true)
    int incrementLeaderboardVersion(@Param("id") UUID id);

    /** Current {@code leaderboard_version}. */
    @Query("select s.leaderboardVersion from GameSession s where s.id = :id")
    Optional<Long> findLeaderboardVersionById(@Param("id") UUID id);

    /** Stores the frozen final table once, only when FINISHED; answers the number of rows changed. */
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE game_sessions SET final_leaderboard = CAST(:json AS jsonb) "
            + "WHERE id = :id AND status = 'FINISHED' AND final_leaderboard IS NULL", nativeQuery = true)
    int storeFinalLeaderboard(@Param("id") UUID id, @Param("json") String json);

    /** The frozen final table as text, when FINISHED and stored. */
    @Query(value = "SELECT CAST(final_leaderboard AS text) FROM game_sessions "
            + "WHERE id = :id AND status = 'FINISHED' AND final_leaderboard IS NOT NULL", nativeQuery = true)
    Optional<String> findFinalLeaderboard(@Param("id") UUID id);
}
