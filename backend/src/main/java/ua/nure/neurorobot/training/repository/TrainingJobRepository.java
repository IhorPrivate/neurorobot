package ua.nure.neurorobot.training.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ua.nure.neurorobot.training.model.TrainingJob;

/**
 * Database access to {@link TrainingJob} (table {@code training_jobs}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/11-training}.
 */
public interface TrainingJobRepository extends JpaRepository<TrainingJob, UUID> {
}
