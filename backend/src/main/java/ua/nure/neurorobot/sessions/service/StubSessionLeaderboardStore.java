package ua.nure.neurorobot.sessions.service;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Skeleton stand-in for {@link SessionLeaderboardStore} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/06-sessions} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubSessionLeaderboardStore implements SessionLeaderboardStore {

    @Override
    public long nextLeaderboardVersion(UUID sessionId) {
        throw new UnsupportedOperationException("SessionLeaderboardStore.nextLeaderboardVersion is not implemented yet (feature/06-sessions)");
    }

    @Override
    public void storeFinalLeaderboard(UUID sessionId, String leaderboardJson) {
        throw new UnsupportedOperationException("SessionLeaderboardStore.storeFinalLeaderboard is not implemented yet (feature/06-sessions)");
    }

    @Override
    public Optional<String> finalLeaderboard(UUID sessionId) {
        return Optional.empty();
    }
}
