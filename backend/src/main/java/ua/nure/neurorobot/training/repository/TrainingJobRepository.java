package ua.nure.neurorobot.training.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ua.nure.neurorobot.training.dto.TrainingJobStatus;
import ua.nure.neurorobot.training.model.TrainingJob;

/**
 * Database access to {@link TrainingJob} (table {@code training_jobs}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/11-training}.
 */
public interface TrainingJobRepository extends JpaRepository<TrainingJob, UUID> {

    /** The job of a participant, if it is theirs. */
    Optional<TrainingJob> findByIdAndParticipantId(UUID id, UUID participantId);

    /** Any job of the participant with one of the statuses (at most one is unfinished). */
    Optional<TrainingJob> findFirstByParticipantIdAndStatusIn(UUID participantId, Collection<TrainingJobStatus> statuses);

    /** The participant's job with one of the statuses that finished last. */
    Optional<TrainingJob> findFirstByParticipantIdAndStatusInOrderByFinishedAtDescIdDesc(
            UUID participantId, Collection<TrainingJobStatus> statuses);

    /** The participant's newest job. */
    Optional<TrainingJob> findFirstByParticipantIdOrderByCreatedAtDescIdDesc(UUID participantId);

    /** Jobs of the participants with one of the statuses, oldest first. */
    List<TrainingJob> findByParticipantIdInAndStatusInOrderByCreatedAtAscIdAsc(
            Collection<UUID> participantIds, Collection<TrainingJobStatus> statuses);

    /** Every job with the status, oldest first. */
    List<TrainingJob> findByStatusOrderByCreatedAtAscIdAsc(TrainingJobStatus status);

    /** Every QUEUED job in claim order: {@code created_at}, then id. */
    @Query("select new ua.nure.neurorobot.training.repository.QueuedJobRef(j.id, j.participantId) from TrainingJob j "
            + "where j.status = ua.nure.neurorobot.training.dto.TrainingJobStatus.QUEUED order by j.createdAt asc, j.id asc")
    List<QueuedJobRef> findQueuedInOrder();

    /** Ids of the participants' jobs with one of the statuses, in claim order: {@code created_at}, then id. */
    @Query("select j.id from TrainingJob j where j.participantId in :participantIds and j.status in :statuses "
            + "order by j.createdAt asc, j.id asc")
    List<UUID> findIdsInClaimOrder(@Param("participantIds") Collection<UUID> participantIds,
                                   @Param("statuses") Collection<TrainingJobStatus> statuses);

    /** Jobs started per strategy by the given participants. */
    @Query("select new ua.nure.neurorobot.training.repository.StrategyCount(j.strategy, count(j)) from TrainingJob j "
            + "where j.participantId in :participantIds group by j.strategy")
    List<StrategyCount> countStrategies(@Param("participantIds") Collection<UUID> participantIds);

    /** Number of the participants' jobs with the status. */
    long countByParticipantIdInAndStatus(Collection<UUID> participantIds, TrainingJobStatus status);

    /** The job row locked {@code FOR UPDATE}. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select j from TrainingJob j where j.id = :id")
    Optional<TrainingJob> lockById(@Param("id") UUID id);

    /** The job row locked {@code FOR UPDATE SKIP LOCKED}, only while it is QUEUED; empty when taken or not queued. */
    @Query(value = "select * from training_jobs where id = :id and status = 'QUEUED' for update skip locked", nativeQuery = true)
    Optional<TrainingJob> lockQueuedSkipLocked(@Param("id") UUID id);
}
