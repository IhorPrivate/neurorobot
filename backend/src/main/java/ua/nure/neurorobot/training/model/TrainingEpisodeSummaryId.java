package ua.nure.neurorobot.training.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Primary key of {@link TrainingEpisodeSummary} (table {@code training_episode_summaries}). */
@Embeddable
public class TrainingEpisodeSummaryId implements Serializable {

    private static final long serialVersionUID = 1L;

    @Column(name = "job_id", nullable = false, updatable = false)
    private UUID jobId;

    @Column(name = "episode_no", nullable = false, updatable = false)
    private Integer episodeNo;

    /** For JPA. */
    protected TrainingEpisodeSummaryId() {
    }

    /**
     * @param jobId column {@code job_id}
     * @param episodeNo column {@code episode_no}
     */
    public TrainingEpisodeSummaryId(UUID jobId, Integer episodeNo) {
        this.jobId = jobId;
        this.episodeNo = episodeNo;
    }

    public UUID getJobId() {
        return jobId;
    }

    public Integer getEpisodeNo() {
        return episodeNo;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof TrainingEpisodeSummaryId that)) {
            return false;
        }
        return Objects.equals(jobId, that.jobId) && Objects.equals(episodeNo, that.episodeNo);
    }

    @Override
    public int hashCode() {
        return Objects.hash(jobId, episodeNo);
    }
}
