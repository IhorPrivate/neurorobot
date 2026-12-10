package ua.nure.neurorobot.wallet.service;

import java.util.List;
import java.util.UUID;

/**
 * Facts of a settled attempt the earning rules need.
 *
 * @param attemptId             the attempt
 * @param stageNo               its stage
 * @param success               goal reached
 * @param firstSettledOfStage   no earlier attempt of this stage was settled
 * @param firstSuccessOfStage   no earlier attempt of this stage succeeded
 * @param improvedPreviousBest  it beats an existing best of the stage
 * @param collectedRewardIds    bonus items collected in this run
 */
public record AttemptRewardInput(
        UUID attemptId,
        int stageNo,
        boolean success,
        boolean firstSettledOfStage,
        boolean firstSuccessOfStage,
        boolean improvedPreviousBest,
        List<String> collectedRewardIds) {}
