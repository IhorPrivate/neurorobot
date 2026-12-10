package ua.nure.neurorobot.participants.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ua.nure.neurorobot.participants.model.ParticipantState;

/**
 * Database access to {@link ParticipantState} (table {@code participant_state}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/07-participants}.
 */
public interface ParticipantStateRepository extends JpaRepository<ParticipantState, UUID> {
}
