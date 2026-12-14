package ua.nure.neurorobot.training.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ua.nure.neurorobot.training.model.TrainingEpisodeSummary;
import ua.nure.neurorobot.training.model.TrainingEpisodeSummaryId;

/**
 * Database access to {@link TrainingEpisodeSummary} (table {@code training_episode_summaries}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/11-training}.
 */
public interface TrainingEpisodeSummaryRepository extends JpaRepository<TrainingEpisodeSummary, TrainingEpisodeSummaryId> {

    /** The job's episode rows in episode order. */
    List<TrainingEpisodeSummary> findByIdJobIdOrderByIdEpisodeNoAsc(UUID jobId);

    /**
     * Deletes the rows of episodes numbered above {@code episodeNo}.
     *
     * @return rows deleted
     */
    @Modifying(clearAutomatically = true)
    @Query("delete from TrainingEpisodeSummary s where s.id.jobId = :jobId and s.id.episodeNo > :episodeNo")
    int deleteAfter(@Param("jobId") UUID jobId, @Param("episodeNo") int episodeNo);
}
