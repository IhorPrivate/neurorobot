package ua.nure.neurorobot.scores.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ua.nure.neurorobot.scores.model.BestStageScore;
import ua.nure.neurorobot.scores.model.BestStageScoreId;

/**
 * Database access to {@link BestStageScore} (table {@code best_stage_scores}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/12-scores}.
 */
public interface BestStageScoreRepository extends JpaRepository<BestStageScore, BestStageScoreId> {

    /** Every best row of the given participants, in one statement. */
    List<BestStageScore> findByIdParticipantIdIn(Collection<UUID> participantIds);

    /** The best rows of one participant, by stage. */
    List<BestStageScore> findByIdParticipantIdOrderByIdStageNoAsc(UUID participantId);
}
