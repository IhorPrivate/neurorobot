package ua.nure.neurorobot.attempts.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ua.nure.neurorobot.attempts.model.AttemptStep;
import ua.nure.neurorobot.attempts.model.AttemptStepId;

/**
 * Database access to {@link AttemptStep} (table {@code attempt_steps}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/10-attempts}.
 */
public interface AttemptStepRepository extends JpaRepository<AttemptStep, AttemptStepId> {

    /** Every recorded step of an attempt in step order. */
    List<AttemptStep> findByIdAttemptIdOrderByIdStepNoAsc(UUID attemptId);
}
