package ua.nure.neurorobot.participants.repository;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ua.nure.neurorobot.participants.model.ParticipantState;

/**
 * Database access to {@link ParticipantState} (table {@code participant_state}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/07-participants}.
 */
public interface ParticipantStateRepository extends JpaRepository<ParticipantState, UUID> {

    /** Row of the participant under {@code SELECT ... FOR UPDATE}; second step of every lock order. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ParticipantState s where s.participantId = :id")
    Optional<ParticipantState> lockById(@Param("id") UUID participantId);
}
