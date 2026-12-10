package ua.nure.neurorobot.scores.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Primary key of {@link BestStageScore} (table {@code best_stage_scores}). */
@Embeddable
public class BestStageScoreId implements Serializable {

    private static final long serialVersionUID = 1L;

    @Column(name = "participant_id", nullable = false, updatable = false)
    private UUID participantId;

    @Column(name = "stage_no", nullable = false, updatable = false)
    private Integer stageNo;

    /** For JPA. */
    protected BestStageScoreId() {
    }

    /**
     * @param participantId column {@code participant_id}
     * @param stageNo column {@code stage_no}
     */
    public BestStageScoreId(UUID participantId, Integer stageNo) {
        this.participantId = participantId;
        this.stageNo = stageNo;
    }

    public UUID getParticipantId() {
        return participantId;
    }

    public Integer getStageNo() {
        return stageNo;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof BestStageScoreId that)) {
            return false;
        }
        return Objects.equals(participantId, that.participantId) && Objects.equals(stageNo, that.stageNo);
    }

    @Override
    public int hashCode() {
        return Objects.hash(participantId, stageNo);
    }
}
