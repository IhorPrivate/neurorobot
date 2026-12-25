package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** One scored variant per level (contract section 3). */
class ChallengeSeedTest {

    private final RoboticsWorld world = new RoboticsWorld();

    @Test
    @DisplayName("W23 T29 the challenge seed is 1001, 2002, 3003, 4004, 5005 on levels 1 to 5 for every session seed and attempt; stage 6 and attempt 4 throw")
    void createChallengeSeed_isOnePerLevel() {
        long[] sessionSeeds = {0L, 7L, (1L << 53) - 1};
        for (long sessionSeed : sessionSeeds) {
            for (int attempt = 1; attempt <= 3; attempt++) {
                assertThat(world.createChallengeSeed(sessionSeed, 1, attempt)).isEqualTo(1001L);
                assertThat(world.createChallengeSeed(sessionSeed, 2, attempt)).isEqualTo(2002L);
                assertThat(world.createChallengeSeed(sessionSeed, 3, attempt)).isEqualTo(3003L);
                assertThat(world.createChallengeSeed(sessionSeed, 4, attempt)).isEqualTo(4004L);
                assertThat(world.createChallengeSeed(sessionSeed, 5, attempt)).isEqualTo(5005L);
            }
        }
        assertThatThrownBy(() -> world.createChallengeSeed(7L, 6, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> world.createChallengeSeed(7L, 1, 4)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> world.createChallengeSeed(7L, 2, 0)).isInstanceOf(IllegalArgumentException.class);
        // red when the method returns the session seed
    }
}
