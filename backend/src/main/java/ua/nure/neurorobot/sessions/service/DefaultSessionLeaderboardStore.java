package ua.nure.neurorobot.sessions.service;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;

/**
 * Leaderboard facts of {@code game_sessions}, written with native statements so that a stale entity never overwrites
 * them (the two columns are not updatable through the entity).
 */
@Service
public class DefaultSessionLeaderboardStore implements SessionLeaderboardStore {

    private final GameSessionRepository sessions;

    /**
     * @param sessions session rows
     */
    public DefaultSessionLeaderboardStore(GameSessionRepository sessions) {
        this.sessions = sessions;
    }

    @Override
    @Transactional(readOnly = true)
    public long leaderboardVersion(UUID sessionId) {
        return sessions.findLeaderboardVersionById(sessionId)
                .orElseThrow(() -> new ApiException(ProblemCode.SESSION_NOT_FOUND, "Session not found."));
    }

    @Override
    @Transactional
    public long nextLeaderboardVersion(UUID sessionId) {
        if (sessions.incrementLeaderboardVersion(sessionId) == 0) {
            throw new ApiException(ProblemCode.SESSION_NOT_FOUND, "Session not found.");
        }
        return sessions.findLeaderboardVersionById(sessionId)
                .orElseThrow(() -> new ApiException(ProblemCode.SESSION_NOT_FOUND, "Session not found."));
    }

    @Override
    @Transactional
    public void storeFinalLeaderboard(UUID sessionId, String leaderboardJson) {
        if (sessions.storeFinalLeaderboard(sessionId, leaderboardJson) == 0) {
            throw new IllegalStateException("The final leaderboard can be stored once, for a FINISHED session");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> finalLeaderboard(UUID sessionId) {
        return sessions.findFinalLeaderboard(sessionId);
    }
}
