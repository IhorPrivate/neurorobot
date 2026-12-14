package ua.nure.neurorobot.attempts.service;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.scores.dto.PlayerScoresDto;
import ua.nure.neurorobot.scores.dto.StageScoreDto;
import ua.nure.neurorobot.scores.service.BestScoreUpdate;
import ua.nure.neurorobot.scores.service.ScoreQuery;
import ua.nure.neurorobot.scores.service.ScoreService;
import ua.nure.neurorobot.scores.service.SettledAttempt;

/** The seam to the module {@code scores}; a failure of {@code scores} rolls the settlement back. */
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
     * @param attempt the settled attempt
     * @return the update of the participant's best
     */
    BestScoreUpdate updateBest(SettledAttempt attempt) {
        return scoreService.updateBest(attempt);
    }

    /** The participant's scores. */
    PlayerScoresDto playerScores(UUID participantId) {
        return scoreQuery.playerScores(participantId);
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
