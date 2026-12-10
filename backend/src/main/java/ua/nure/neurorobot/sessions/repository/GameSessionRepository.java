package ua.nure.neurorobot.sessions.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ua.nure.neurorobot.sessions.model.GameSession;

/**
 * Database access to {@link GameSession} (table {@code game_sessions}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/06-sessions}.
 */
public interface GameSessionRepository extends JpaRepository<GameSession, UUID> {
}
