package ua.nure.neurorobot.attempts.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.DenseNetwork;
import ua.nure.neurorobot.attempts.dto.AttemptStepDto;
import ua.nure.neurorobot.attempts.model.Attempt;
import ua.nure.neurorobot.attempts.model.AttemptStep;
import ua.nure.neurorobot.simulation.GreedySimulationRunner;
import ua.nure.neurorobot.simulation.ReferenceModels;
import ua.nure.neurorobot.simulation.SimulationState;
import ua.nure.neurorobot.simulation.SimulationStep;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;

/** Row T33: the hand mapping between simulation records, entities and DTOs. */
class AttemptMapperTest {

    private final JsonMapper json = JsonMapper.builder().build();
    private final RoboticsWorld world = new RoboticsWorld();
    private final GreedySimulationRunner runner = new GreedySimulationRunner(new DenseNetwork());

    @Test
    @DisplayName("T33 applyTick, restore, newStep and toStepDto round-trip every step of a run; money4 rounds half up to 4 places")
    void mapper_roundTripsAStepAndRoundsHalfUp() {
        // red when money4 rounds HALF_EVEN (0.12345 would become 0.1234)
        UUID attemptId = UUID.randomUUID();
        Attempt attempt = AttemptTestData.attempt(attemptId, UUID.randomUUID(), 2, 1);
        SimulationState state = runner.start(world, 2002L, 2);
        List<SimulationStep> played = new ArrayList<>();
        var model = ReferenceModels.both().snapshot();
        while (!state.environment().ended()) {
            SimulationStep step = runner.advance(world, model, state);
            played.add(step);

            AttemptMapper.applyTick(attempt, step);
            SimulationState restored = AttemptMapper.restore(attempt);
            assertThat(restored.environment()).isEqualTo(step.after().environment());
            assertThat(restored.stepNo()).isEqualTo(step.after().stepNo());
            assertThat(restored.collisions()).isEqualTo(step.after().collisions());
            assertThat(restored.dangerousDecisions()).isEqualTo(step.after().dangerousDecisions());
            assertThat(restored.otherMistakes()).isEqualTo(step.after().otherMistakes());
            assertThat(restored.bonusesCollected()).isEqualTo(step.after().bonusesCollected());
            assertThat(restored.rewardSum()).isEqualTo(AttemptMapper.money4(step.after().rewardSum()).doubleValue());
            assertThat(attempt.getMistakes()).isEqualTo(step.after().collisions() + step.after().dangerousDecisions()
                    + step.after().otherMistakes());

            AttemptStep row = AttemptMapper.newStep(attemptId, step, json);
            assertThat(row.getId().getAttemptId()).isEqualTo(attemptId);
            assertThat(row.getId().getStepNo()).isEqualTo(step.stepNo());
            AttemptStepDto dto = AttemptMapper.toStepDto(row, json);
            assertThat(dto.stepNo()).isEqualTo(step.stepNo());
            assertThat(dto.action()).isEqualTo(step.action());
            assertThat(dto.observation()).containsExactly(box(step.observation()));
            assertThat(dto.qValues()).containsExactly(box(step.qValues()));
            assertThat(dto.reward()).isEqualTo(AttemptMapper.money4(step.reward()).doubleValue());
            assertThat(dto.events()).isEqualTo(step.outcomes());
            assertThat(dto.mistakesDelta()).isEqualTo(step.mistakeDelta());
            assertThat(dto.state()).isEqualTo(AttemptMapper.toStateDto(step.after().environment()));
            state = step.after();
        }
        assertThat(played).hasSize(13);
        assertThat(AttemptMapper.toStateDto(played.get(12).after().environment()).ended()).isTrue();

        assertThat(AttemptMapper.money4(0.15000000000000002)).isEqualTo(new BigDecimal("0.1500"));
        assertThat(AttemptMapper.money4(0.12345)).isEqualTo(new BigDecimal("0.1235"));
        assertThat(AttemptMapper.money4(-0.12345)).isEqualTo(new BigDecimal("-0.1235"));
        assertThat(AttemptMapper.money4(2.0).scale()).isEqualTo(4);
    }

    private static Double[] box(double[] values) {
        Double[] boxed = new Double[values.length];
        for (int i = 0; i < values.length; i++) {
            boxed[i] = values[i];
        }
        return boxed;
    }
}
