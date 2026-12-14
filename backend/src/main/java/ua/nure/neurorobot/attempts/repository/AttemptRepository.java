package ua.nure.neurorobot.attempts.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ua.nure.neurorobot.attempts.dto.AttemptStatus;
import ua.nure.neurorobot.attempts.model.Attempt;

/**
 * Database access to {@link Attempt} (table {@code attempts}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/10-attempts}.
 */
public interface AttemptRepository extends JpaRepository<Attempt, UUID> {

    /** An attempt of the given participant; empty for an unknown or foreign attempt. */
    Optional<Attempt> findByIdAndParticipantId(UUID id, UUID participantId);

    /** All attempts of a participant ordered by stage and attempt number. */
    List<Attempt> findByParticipantIdOrderByStageNoAscAttemptNoAsc(UUID participantId);

    /** Attempts of a participant at one stage ordered by attempt number. */
    List<Attempt> findByParticipantIdAndStageNoOrderByAttemptNoAsc(UUID participantId, int stageNo);

    /** The attempt of a participant that has the given status (at most one RUNNING). */
    Optional<Attempt> findByParticipantIdAndStatus(UUID participantId, AttemptStatus status);

    /** Attempts with the given status of any of the participants. */
    List<Attempt> findByParticipantIdInAndStatus(Collection<UUID> participantIds, AttemptStatus status);

    /** Every attempt with the given status, oldest first. */
    List<Attempt> findByStatusOrderByStartedAtAsc(AttemptStatus status);

    /** True when the participant has an attempt at the stage whose status is one of the given. */
    boolean existsByParticipantIdAndStageNoAndStatusIn(UUID participantId, int stageNo, Collection<AttemptStatus> statuses);

    /**
     * Counts over every attempt row of the participants (RUNNING and ABORTED included).
     *
     * @param participantIds a non-empty collection of participant ids
     * @return one row with the sums
     */
    @Query("""
            select count(a) as total,
                   coalesce(sum(case when a.status = ua.nure.neurorobot.attempts.dto.AttemptStatus.SUCCESS then 1 else 0 end), 0) as successful,
                   coalesce(sum(a.collisions), 0) as collisions,
                   coalesce(sum(a.dangerousDecisions), 0) as dangerousDecisions,
                   coalesce(sum(a.otherMistakes), 0) as otherMistakes
            from Attempt a
            where a.participantId in :participantIds
            """)
    AttemptTotalsRow totalsOf(@Param("participantIds") Collection<UUID> participantIds);

    /** Projection of {@link #totalsOf(Collection)}. */
    interface AttemptTotalsRow {

        /** Number of attempt rows. */
        long getTotal();

        /** Number of SUCCESS rows. */
        long getSuccessful();

        /** Sum of collisions. */
        long getCollisions();

        /** Sum of dangerous decisions. */
        long getDangerousDecisions();

        /** Sum of other mistakes. */
        long getOtherMistakes();
    }
}
