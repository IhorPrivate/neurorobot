package ua.nure.neurorobot.training.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ua.nure.neurorobot.training.model.TrainingEpisodeSummary;
import ua.nure.neurorobot.training.model.TrainingEpisodeSummaryId;

/**
 * Database access to {@link TrainingEpisodeSummary} (table {@code training_episode_summaries}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/11-training}.
 */
public interface TrainingEpisodeSummaryRepository extends JpaRepository<TrainingEpisodeSummary, TrainingEpisodeSummaryId> {
}
