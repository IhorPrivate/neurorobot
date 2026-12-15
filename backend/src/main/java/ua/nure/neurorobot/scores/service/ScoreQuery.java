package ua.nure.neurorobot.scores.service;

import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.scores.dto.PlayerScoresDto;
import ua.nure.neurorobot.scores.dto.StageScoreDto;

/** Read access to scores for other modules. */
public interface ScoreQuery {

    /** A participant's own scores; finalStanding is filled only after the finish. */
    PlayerScoresDto playerScores(UUID participantId);

    /** Best attempts per stage of a participant. */
    List<StageScoreDto> stageScores(UUID participantId);
}
