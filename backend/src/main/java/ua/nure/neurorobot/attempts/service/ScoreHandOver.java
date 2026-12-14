package ua.nure.neurorobot.attempts.service;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.scores.dto.PlayerScoresDto;
import ua.nure.neurorobot.scores.dto.StageScoreDto;
import ua.nure.neurorobot.scores.service.BestScoreUpdate;
import ua.nure.neurorobot.scores.service.ScoreQuery;
import ua.nure.neurorobot.scores.service.ScoreService;
import ua.nure.neurorobot.scores.service.SettledAttempt;

/**
 * The seam to the module {@code scores}. While {@code scores} is a skeleton stub (its methods throw
 * {@link UnsupportedOperationException}) settlement goes on with "no best" and zero scores; only that exception is
 * caught, so a real failure of {@code scores} still rolls the settlement back.
 */
@Component
class ScoreHandOver {

    private final ScoreService scoreService;
    private final ScoreQuery scoreQuery;

    ScoreHandOver(ScoreService scoreService, ScoreQuery scoreQuery) {
        this.scoreService = scoreService;
        this.scoreQuery = scoreQuery;
    }

    /**
     * Hands a settled attempt (SUCCESS or FAILURE) to {@code scores}.
     *
     * @param attempt           the settled attempt
     * @param firstSuccessOfStage the fallback value of the first-success flag when {@code scores} is a stub
     * @return the update of the participant's best
     */
    BestScoreUpdate updateBest(SettledAttempt attempt, boolean firstSuccessOfStage) {
        try {
            return scoreService.updateBest(attempt);
        } catch (UnsupportedOperationException stub) {
            return new BestScoreUpdate(firstSuccessOfStage, false, false);
        }
    }

    /** The participant's scores; empty stages and zero overall while {@code scores} is a stub. */
    PlayerScoresDto playerScores(UUID participantId) {
        try {
            return scoreQuery.playerScores(participantId);
        } catch (UnsupportedOperationException stub) {
            return new PlayerScoresDto(List.of(), new BigDecimal("0.000"), null);
        }
    }

    /** Ids of the participant's best attempts, one per stage with a success. */
    Set<UUID> bestAttemptIds(UUID participantId) {
        Set<UUID> ids = new HashSet<>();
        for (StageScoreDto stage : scoreQuery.stageScores(participantId)) {
            ids.add(stage.attemptId());
        }
        return ids;
    }
}
