package ua.nure.neurorobot.sessions.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ua.nure.neurorobot.sessions.model.SessionControlEvent;

/**
 * Database access to {@link SessionControlEvent} (table {@code session_control_events}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/06-sessions}.
 */
public interface SessionControlEventRepository extends JpaRepository<SessionControlEvent, Long> {

    /** Replay lookup of an admin command. */
    Optional<SessionControlEvent> findBySessionIdAndCommandId(UUID sessionId, UUID commandId);
}
