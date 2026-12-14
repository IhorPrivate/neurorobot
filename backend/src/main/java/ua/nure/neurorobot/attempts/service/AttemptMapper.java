package ua.nure.neurorobot.attempts.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.attempts.dto.AttemptDto;
import ua.nure.neurorobot.attempts.dto.AttemptStepDto;
import ua.nure.neurorobot.attempts.dto.EnvironmentStateDto;
import ua.nure.neurorobot.attempts.model.Attempt;
import ua.nure.neurorobot.attempts.model.AttemptStep;
import ua.nure.neurorobot.attempts.model.AttemptStepId;
import ua.nure.neurorobot.simulation.SimulationState;
import ua.nure.neurorobot.simulation.SimulationStep;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;

/** Hand mapping between the entities {@link Attempt}, {@link AttemptStep}, the simulation records and the DTOs. */
final class AttemptMapper {

    private static final int MONEY_SCALE = 4;

    private AttemptMapper() {
    }

    /** The wire form of a world state. */
    static EnvironmentStateDto toStateDto(EnvironmentState state) {
        return new EnvironmentStateDto(state.tick(), state.ended(), state.data());
    }

    /** Rebuilds the run state from the attempt row: every tick starts here, nothing is kept in memory. */
    static SimulationState restore(Attempt attempt) {
        return new SimulationState(attempt.getCurrentState(), attempt.getSteps(), attempt.getCollisions(),
                attempt.getDangerousDecisions(), attempt.getOtherMistakes(), attempt.getBonusesCollected(),
                attempt.getRewardSum().doubleValue());
    }

    /** Copies the state after a step into the attempt row (state, steps, counters, mistakes, bonuses, reward sum). */
    static void applyTick(Attempt attempt, SimulationStep step) {
        SimulationState after = step.after();
        attempt.setCurrentState(after.environment());
        attempt.setSteps(after.stepNo());
        attempt.setCollisions(after.collisions());
        attempt.setDangerousDecisions(after.dangerousDecisions());
        attempt.setOtherMistakes(after.otherMistakes());
        attempt.setMistakes(after.collisions() + after.dangerousDecisions() + after.otherMistakes());
        attempt.setBonusesCollected(after.bonusesCollected());
        attempt.setRewardSum(money4(after.rewardSum()));
    }

    /** A new, not yet stored step row of the attempt. */
    static AttemptStep newStep(UUID attemptId, SimulationStep step, JsonMapper json) {
        AttemptStep row = new AttemptStep();
        row.setId(new AttemptStepId(attemptId, step.stepNo()));
        row.setObservation(json.valueToTree(step.observation()));
        row.setAction(step.action());
        row.setQValues(json.valueToTree(step.qValues()));
        row.setReward(money4(step.reward()));
        row.setResultingState(step.after().environment());
        row.setEvents(json.valueToTree(step.outcomes()));
        row.setMistakesDelta(step.mistakeDelta());
        return row;
    }

    /** The wire form of a stored step; live announcements and replays both come from the stored row. */
    static AttemptStepDto toStepDto(AttemptStep row, JsonMapper json) {
        return new AttemptStepDto(row.getId().getStepNo(), doubles(row.getObservation(), json), row.getAction(),
                doubles(row.getQValues(), json), row.getReward().doubleValue(), strings(row.getEvents(), json),
                row.getMistakesDelta(), toStateDto(row.getResultingState()));
    }

    /** The values of a JSON array of numbers. */
    static List<Double> doubles(JsonNode node, JsonMapper json) {
        double[] values = json.treeToValue(node, double[].class);
        List<Double> list = new ArrayList<>(values.length);
        for (double value : values) {
            list.add(value);
        }
        return list;
    }

    private static List<String> strings(JsonNode node, JsonMapper json) {
        return List.of(json.treeToValue(node, String[].class));
    }

    /** The wire form of an attempt. */
    static AttemptDto toDto(Attempt a, int modelRevision, boolean best) {
        return new AttemptDto(a.getId(), a.getStageNo(), a.getAttemptNo(), a.getModelId(), modelRevision, a.getStatus(),
                a.getEndReason(), a.getStartedAt(), a.getFinishedAt(), a.getSteps(), a.getSimulatedTicks(),
                a.getMistakes(), a.getCollisions(), a.getDangerousDecisions(), a.getOtherMistakes(),
                a.getBonusesCollected(), a.getQualityScore(), a.getSpeedScore(), a.getCombinedScore(),
                a.getRewardSum().doubleValue(), a.getCoinsEarned(), best);
    }

    /** Rounds half up to the 4 places of {@code numeric(12,4)}. */
    static BigDecimal money4(double value) {
        return BigDecimal.valueOf(value).setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
