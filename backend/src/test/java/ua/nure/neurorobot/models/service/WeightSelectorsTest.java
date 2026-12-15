package ua.nure.neurorobot.models.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class WeightSelectorsTest {

    @Test
    @DisplayName("T03 w:*:*:* matches weights (0,2,3) and (1,0,0); b:*:* matches bias (1,2) and no weight")
    void wildcardSelectors_matchTheirOwnKindOnly() {
        List<String> weights = List.of("w:*:*:*");
        List<String> biases = List.of("b:*:*");

        assertThat(WeightSelectors.weightEditable(weights, 0, 2, 3)).isTrue();
        assertThat(WeightSelectors.weightEditable(weights, 1, 0, 0)).isTrue();
        assertThat(WeightSelectors.biasEditable(biases, 1, 2)).isTrue();
        assertThat(WeightSelectors.weightEditable(biases, 0, 2, 3)).isFalse();
        assertThat(WeightSelectors.weightEditable(biases, 1, 0, 0)).isFalse();
        assertThat(WeightSelectors.biasEditable(weights, 1, 2)).isFalse();
        assertThat(WeightSelectors.weightEditable(List.of("w:0:1:2"), 0, 1, 2)).isTrue();
        // red when weightEditable also accepts b selectors
    }

    @Test
    @DisplayName("T04 w:1:0:* matches (1,0,5) and neither (0,0,5) nor (1,1,5)")
    void numberedSelector_matchesEveryPartSeparately() {
        List<String> selectors = List.of("w:1:0:*");

        assertThat(WeightSelectors.weightEditable(selectors, 1, 0, 5)).isTrue();
        assertThat(WeightSelectors.weightEditable(selectors, 0, 0, 5)).isFalse();
        assertThat(WeightSelectors.weightEditable(selectors, 1, 1, 5)).isFalse();
        assertThat(WeightSelectors.weightEditable(List.of("w:*:*:7"), 0, 0, 6)).isFalse();
        assertThat(WeightSelectors.biasEditable(List.of("b:1:*"), 1, 9)).isTrue();
        assertThat(WeightSelectors.biasEditable(List.of("b:1:*"), 0, 9)).isFalse();
        // red when the "to" part is ignored: (1,1,5) would match
    }

    @Test
    @DisplayName("T05 an empty list and malformed selectors match nothing")
    void emptyOrMalformedSelectors_failClosed() {
        assertThat(WeightSelectors.weightEditable(List.of(), 0, 0, 0)).isFalse();
        assertThat(WeightSelectors.biasEditable(List.of(), 0, 0)).isFalse();
        assertThat(WeightSelectors.weightEditable(null, 0, 0, 0)).isFalse();
        assertThat(WeightSelectors.weightEditable(Arrays.asList((String) null), 0, 0, 0)).isFalse();
        for (String malformed : List.of("w:x:1", "w:x:1:2", "w:*:*", "w:*:*:*:*", "w::1:2", "w:-1:*:*", "w:1.5:*:*",
                "w:1234567890:*:*", "b:0:0:0", "x:*:*:*", "", "w:*:*:*x")) {
            assertThat(WeightSelectors.weightEditable(List.of(malformed), 0, 0, 0))
                    .as("selector '%s'", malformed).isFalse();
        }
        assertThat(WeightSelectors.biasEditable(List.of("b:x:*"), 0, 0)).isFalse();
        assertThat(WeightSelectors.biasEditable(List.of("b:*"), 0, 0)).isFalse();
        // a malformed selector never hides a valid one next to it
        assertThat(WeightSelectors.weightEditable(List.of("w:x:1", "w:*:*:*"), 0, 0, 0)).isTrue();
        // red when a malformed selector is treated as a match
    }
}
