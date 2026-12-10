package ua.nure.neurorobot.attempts.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ua.nure.neurorobot.attempts.model.Attempt;

/**
 * Database access to {@link Attempt} (table {@code attempts}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/10-attempts}.
 */
public interface AttemptRepository extends JpaRepository<Attempt, UUID> {
}
