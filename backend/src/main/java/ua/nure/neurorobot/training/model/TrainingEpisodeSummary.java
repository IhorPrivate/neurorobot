package ua.nure.neurorobot.training.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

/**
 * Per-episode reward, steps and success of a training job, for the learning curve. Append-only.
 * Table {@code training_episode_summaries} of {@code V1__init.sql}; the mapping is proved by Hibernate {@code validate} at start-up.
 * Columns that the SQL fills by default ({@code now()}) are set by the owning service from the application clock.
 * Never leaves the service layer of this module. Owner: {@code feature/11-training}.
 */
@Entity
@Table(name = "training_episode_summaries")
@Immutable
public class TrainingEpisodeSummary {

    @EmbeddedId
    private TrainingEpisodeSummaryId id;

    @Column(name = "total_reward", nullable = false, precision = 12, scale = 4)
    private BigDecimal totalReward;

    @Column(name = "steps", nullable = false)
    private int steps;

    @Column(name = "success", nullable = false)
    private boolean success;

    @Column(name = "recorded_at", nullable = false)
    private Instant recordedAt;

    /** For JPA and for the owning service, which fills the fields through the setters. */
    public TrainingEpisodeSummary() {
    }

    public TrainingEpisodeSummaryId getId() {
        return id;
    }

    public void setId(TrainingEpisodeSummaryId id) {
        this.id = id;
    }

    public BigDecimal getTotalReward() {
        return totalReward;
    }

    public void setTotalReward(BigDecimal totalReward) {
        this.totalReward = totalReward;
    }

    public int getSteps() {
        return steps;
    }

    public void setSteps(int steps) {
        this.steps = steps;
    }

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }

    public void setRecordedAt(Instant recordedAt) {
        this.recordedAt = recordedAt;
    }
}
