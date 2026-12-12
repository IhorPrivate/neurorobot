package ua.nure.neurorobot.models.service;

import static org.assertj.core.api.Assertions.assertThat;
import static ua.nure.neurorobot.models.service.ModelTestData.ACTIONS;
import static ua.nure.neurorobot.models.service.ModelTestData.BASE_KEYS;
import static ua.nure.neurorobot.models.service.ModelTestData.FACTORY;
import static ua.nure.neurorobot.models.service.ModelTestData.directArchitecture;
import static ua.nure.neurorobot.models.service.ModelTestData.directWith;
import static ua.nure.neurorobot.models.service.ModelTestData.hiddenArchitecture;
import static ua.nure.neurorobot.models.service.ModelTestData.referenceDirect;
import static ua.nure.neurorobot.models.service.ModelTestData.referenceHidden;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.models.dto.BiasDiffDto;
import ua.nure.neurorobot.models.dto.ModelDiffResponse;
import ua.nure.neurorobot.models.dto.WeightDiffDto;

class ModelDifferTest {

    private static final UUID FROM_ID = UUID.fromString("00000000-0000-0000-0000-0000000000f1");
    private static final UUID TO_ID = UUID.fromString("00000000-0000-0000-0000-0000000000f2");

    private static ModelSnapshot snapshot(UUID id, int revision, ModelArchitecture a, ModelParameters p) {
        return new ModelSnapshot(id, revision, null, a, p, "h");
    }

    @Test
    @DisplayName("T12 two direct models differing in one weight: comparable, 1 change, 12 weights then 3 biases in layer,to,from order")
    void diff_oneChangedWeight_listsEveryEntryWithDelta() {
        ModelSnapshot from = snapshot(FROM_ID, 2, directArchitecture(), directWith(5, 0.5));
        ModelSnapshot to = snapshot(TO_ID, 3, directArchitecture(), directWith(5, 0.75));

        ModelDiffResponse diff = ModelDiffer.diff(from, to);

        assertThat(diff.comparable()).isTrue();
        assertThat(diff.changedCount()).isEqualTo(1);
        assertThat(diff.fromModelId()).isEqualTo(FROM_ID);
        assertThat(diff.fromRevision()).isEqualTo(2);
        assertThat(diff.toModelId()).isEqualTo(TO_ID);
        assertThat(diff.toRevision()).isEqualTo(3);
        assertThat(diff.weights()).hasSize(12);
        assertThat(diff.biases()).hasSize(3);
        for (int i = 0; i < 12; i++) {
            WeightDiffDto entry = diff.weights().get(i);
            assertThat(entry.layer()).isZero();
            assertThat(entry.to()).as("to of entry %d", i).isEqualTo(i / 4);
            assertThat(entry.from()).as("from of entry %d", i).isEqualTo(i % 4);
            assertThat(entry.before()).isEqualTo(directWith(5, 0.5).weights().get(0).values()[i]);
            assertThat(entry.after()).isEqualTo(directWith(5, 0.75).weights().get(0).values()[i]);
            assertThat(entry.delta()).isEqualTo(entry.after() - entry.before());
        }
        WeightDiffDto changed = diff.weights().get(5);
        assertThat(changed.before()).isEqualTo(0.5);
        assertThat(changed.after()).isEqualTo(0.75);
        assertThat(changed.delta()).isEqualTo(0.25);
        for (int i = 0; i < 3; i++) {
            BiasDiffDto entry = diff.biases().get(i);
            assertThat(entry.layer()).isZero();
            assertThat(entry.index()).isEqualTo(i);
            assertThat(entry.delta()).isZero();
        }

        // a changed bias counts as well
        double[] biasesAfter = {0.0, 0.05, 0.25};
        ModelParameters withBias = new ModelParameters(1, referenceDirect().weights(), List.of(biasesAfter));
        ModelDiffResponse biasDiff = ModelDiffer.diff(snapshot(FROM_ID, 2, directArchitecture(), referenceDirect()),
                snapshot(TO_ID, 3, directArchitecture(), withBias));
        assertThat(biasDiff.changedCount()).isEqualTo(1);
        assertThat(biasDiff.biases().get(2).before()).isEqualTo(0.0);
        assertThat(biasDiff.biases().get(2).after()).isEqualTo(0.25);
        assertThat(biasDiff.biases().get(2).delta()).isEqualTo(0.25);
        // red when only the changed entries are listed: the lists then hold 1 weight and 0 biases
    }

    @Test
    @DisplayName("T13 [] against [2] is not comparable with empty lists; a model against itself has no change")
    void diff_differentArchitectures_isNotComparable() {
        ModelSnapshot direct = snapshot(FROM_ID, 1, directArchitecture(), referenceDirect());
        ModelSnapshot hidden = snapshot(TO_ID, 2, hiddenArchitecture(), referenceHidden());

        ModelDiffResponse diff = ModelDiffer.diff(direct, hidden);
        assertThat(diff.comparable()).isFalse();
        assertThat(diff.weights()).isEmpty();
        assertThat(diff.biases()).isEmpty();
        assertThat(diff.changedCount()).isZero();
        assertThat(diff.toRevision()).isEqualTo(2);

        ModelDiffResponse same = ModelDiffer.diff(direct, direct);
        assertThat(same.comparable()).isTrue();
        assertThat(same.changedCount()).isZero();
        assertThat(same.weights()).hasSize(12);

        // other inputs or other actions are not comparable either
        List<String> sixKeys = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right", "hazard_ahead", "bonus_side");
        ModelArchitecture moreInputs = FACTORY.architecture(sixKeys, ACTIONS, List.of());
        ModelSnapshot wider = snapshot(TO_ID, 2, moreInputs, FACTORY.initialise(moreInputs, 3L, 0.5));
        assertThat(ModelDiffer.diff(direct, wider).comparable()).isFalse();
        ModelArchitecture otherActions = FACTORY.architecture(BASE_KEYS, List.of("MOVE_FORWARD", "MOVE_LEFT", "STOP"), List.of());
        ModelSnapshot renamed = snapshot(TO_ID, 2, otherActions, referenceDirect());
        assertThat(ModelDiffer.diff(direct, renamed).comparable()).isFalse();
        // red when only layers.size() is compared: the 6-input model has as many layers as the direct one and would be comparable
    }

    @Test
    @DisplayName("T64 delta is after - before on the decimal values: 0.1 to 0.15 gives exactly 0.05, a trained 0.123456789 to 0.1 keeps every digit")
    void diff_delta_hasNoBinaryNoise() {
        ModelSnapshot from = snapshot(FROM_ID, 2, directArchitecture(), directWith(5, 0.1));
        ModelSnapshot to = snapshot(TO_ID, 3, directArchitecture(), directWith(5, 0.15));

        ModelDiffResponse diff = ModelDiffer.diff(from, to);

        assertThat(0.15 - 0.1).isNotEqualTo(0.05);
        assertThat(diff.weights().get(5).delta()).isEqualTo(0.05);
        assertThat(diff.changedCount()).isEqualTo(1);
        assertThat(ModelDiffer.delta(0.123456789, 0.1)).isEqualTo(-0.023456789);
        assertThat(ModelDiffer.delta(-0.0, 0.0)).isZero();
        // red when delta is the raw double subtraction: 0.04999999999999999
    }
}
