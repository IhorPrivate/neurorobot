package ua.nure.neurorobot.participants.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ua.nure.neurorobot.participants.model.StageProgress;
import ua.nure.neurorobot.participants.model.StageProgressId;

/**
 * Database access to {@link StageProgress} (table {@code stage_progress}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/07-participants}.
 */
public interface StageProgressRepository extends JpaRepository<StageProgress, StageProgressId> {

    /** The stage rows of a participant, one per level, stage 1 first. */
    List<StageProgress> findByIdParticipantIdOrderByIdStageNo(UUID participantId);
}
