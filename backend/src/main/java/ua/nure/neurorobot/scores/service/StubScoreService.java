package ua.nure.neurorobot.scores.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.scores.dto.LeaderboardView;

/**
 * Skeleton stand-in for {@link ScoreService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/12-scores} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubScoreService implements ScoreService {

    @Override
    public BestScoreUpdate updateBest(SettledAttempt attempt) {
        throw new UnsupportedOperationException("ScoreService.updateBest is not implemented yet (feature/12-scores)");
    }

    @Override
    public LeaderboardView sessionLeaderboard(UUID sessionId) {
        throw new UnsupportedOperationException("ScoreService.sessionLeaderboard is not implemented yet (feature/12-scores)");
    }

    @Override
    public LeaderboardView freezeFinal(UUID sessionId) {
        throw new UnsupportedOperationException("ScoreService.freezeFinal is not implemented yet (feature/12-scores)");
    }
}
