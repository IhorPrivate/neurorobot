package ua.nure.neurorobot.scores.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.scores.dto.PlayerScoresDto;
import ua.nure.neurorobot.scores.dto.StageScoreDto;

/**
 * Skeleton stand-in for {@link ScoreQuery} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/12-scores} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubScoreQuery implements ScoreQuery {

    @Override
    public PlayerScoresDto playerScores(UUID participantId) {
        throw new UnsupportedOperationException("ScoreQuery.playerScores is not implemented yet (feature/12-scores)");
    }

    @Override
    public List<StageScoreDto> stageScores(UUID participantId) {
        return List.of();
    }
}
