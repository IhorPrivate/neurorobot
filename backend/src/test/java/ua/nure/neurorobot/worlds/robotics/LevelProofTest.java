package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/** Numeric proofs of levels 3 to 5: the level is hard for the model that arrives and learnable with the free pack. */
class LevelProofTest {

    private static final int STARTER_EPISODES = 60;

    @Test
    @Timeout(value = 120, unit = TimeUnit.SECONDS)
    @DisplayName("N03 level 3: at most 8 of 20 arriving pupils reach the finish, at least 15 after REWARD_SEEKER 60")
    void levelThree_isHarderAndLearnable() {
        int before = ProofPupils.arrivingGoals(3);
        int after = ProofPupils.goalsAfterPack(3, TrainingStrategy.REWARD_SEEKER, STARTER_EPISODES);
        System.out.printf("N03 level 3: arriving %d, trained %d of 20%n", before, after);

        assertThat(before).as("arriving %d, trained %d", before, after).isLessThanOrEqualTo(8);
        assertThat(after).as("arriving %d, trained %d", before, after).isGreaterThanOrEqualTo(15);
        // red when forStage(3) gives the map of level 2
    }

    @Test
    @Timeout(value = 120, unit = TimeUnit.SECONDS)
    @DisplayName("N04 level 4: at most 12 of 20 arriving pupils reach the finish, at least 14 after CAUTIOUS 60")
    void levelFour_isHardByTheRangeAndLearnable() {
        int before = ProofPupils.arrivingGoals(4);
        int after = ProofPupils.goalsAfterPack(4, TrainingStrategy.CAUTIOUS, STARTER_EPISODES);
        System.out.printf("N04 level 4: arriving %d, trained %d of 20%n", before, after);

        assertThat(before).as("arriving %d, trained %d", before, after).isLessThanOrEqualTo(12);
        assertThat(after).as("arriving %d, trained %d", before, after).isGreaterThanOrEqualTo(14);
        // red when goalSensorRange(4) answers 0
    }

    @Test
    @Timeout(value = 120, unit = TimeUnit.SECONDS)
    @DisplayName("N05 level 5: at most 4 of 20 arriving pupils reach the finish, at least 14 after EXPLORER 60 on practice maps")
    void levelFive_learnsFromPracticeMaps() {
        int before = ProofPupils.arrivingGoals(5);
        int after = ProofPupils.goalsAfterPack(5, TrainingStrategy.EXPLORER, STARTER_EPISODES);
        System.out.printf("N05 level 5: arriving %d, trained %d of 20%n", before, after);

        assertThat(before).as("arriving %d, trained %d", before, after).isLessThanOrEqualTo(4);
        assertThat(after).as("arriving %d, trained %d", before, after).isGreaterThanOrEqualTo(14);
        // red when TRAINING on level 5 starts on the scored map
    }
}
