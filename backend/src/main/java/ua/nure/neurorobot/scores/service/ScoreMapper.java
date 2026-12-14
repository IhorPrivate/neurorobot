package ua.nure.neurorobot.scores.service;

import ua.nure.neurorobot.scores.dto.StageScoreDto;
import ua.nure.neurorobot.scores.model.BestStageScore;

/** Maps the stored best attempt to the rule value and to the public DTO. */
final class ScoreMapper {

    private ScoreMapper() {
    }

    /**
     * @param row stored best of one stage
     * @return the same facts as a rule value
     */
    static StageBest toStageBest(BestStageScore row) {
        return new StageBest(row.getId().getStageNo(), row.getAttemptId(), row.getAttemptNo(), row.getQualityScore(),
                row.getSpeedScore(), row.getCombinedScore(), row.getSimulatedTicks(), row.getAchievedAt());
    }

    /**
     * @param row stored best of one stage
     * @return its public form
     */
    static StageScoreDto toDto(BestStageScore row) {
        return new StageScoreDto(row.getId().getStageNo(), row.getAttemptId(), row.getAttemptNo(), row.getQualityScore(),
                row.getSpeedScore(), row.getCombinedScore(), row.getSimulatedTicks());
    }

    /**
     * @param best rule value of one stage
     * @return its public form
     */
    static StageScoreDto toDto(StageBest best) {
        return new StageScoreDto(best.stageNo(), best.attemptId(), best.attemptNo(), best.quality(), best.speed(),
                best.combined(), best.simulatedTicks());
    }
}
