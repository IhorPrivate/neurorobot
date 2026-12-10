package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.sdk.RunMode;

/** Digest format, scene shape and reward ids of a fresh state. */
class DigestAndSceneTest {

    private final RoboticsWorld world = new RoboticsWorld();

    @Test
    @DisplayName("T30 environmentDigest of both scored variants equals the SHA-256 of the contract string")
    void environmentDigest_matchesContractFormat() {
        assertThat(world.environmentDigest(1001L, 1))
                .isEqualTo("44e342f1e1e76e48f260b1fea7dbf848790cb915f279bbbf8304903a4b695359");
        assertThat(world.environmentDigest(2002L, 2))
                .isEqualTo("7f3dd77e62b03780cbb704c8b818711d4bc8fb50916afd4a1bd2be72d0eff031");
        // red when the trailing |rules-1 is dropped from the hashed string
    }

    @Test
    @DisplayName("T31 scene of level 2 has 8 x 7, rows, start, goal, walls, 3 hazards and bonuses b1, b2; level 1 has no hazards or bonuses")
    void scene_hasGridSceneShape() {
        Map<String, Object> two = world.scene(2002L, 2);

        assertThat(two.get("width")).isEqualTo(8);
        assertThat(two.get("height")).isEqualTo(7);
        assertThat(two.get("rows")).isEqualTo(
                List.of(".......G", ".#...#..", "!..#..*.", "........", "..#.*#..", "........", "S..!..!."));
        assertThat(two.get("start")).isEqualTo(Map.of("x", 0, "y", 6, "heading", "E"));
        assertThat(two.get("goal")).isEqualTo(Map.of("x", 7, "y", 0));
        assertThat(two.get("walls")).isEqualTo(List.of(
                Map.of("x", 1, "y", 1), Map.of("x", 5, "y", 1), Map.of("x", 3, "y", 2),
                Map.of("x", 2, "y", 4), Map.of("x", 5, "y", 4)));
        assertThat((List<?>) two.get("hazards")).hasSize(3);
        assertThat(two.get("bonuses")).isEqualTo(List.of(
                Map.of("id", "b1", "x", 6, "y", 2), Map.of("id", "b2", "x", 4, "y", 4)));

        Map<String, Object> one = world.scene(1001L, 1);
        assertThat(one.get("width")).isEqualTo(6);
        assertThat(one.get("hazards")).isEqualTo(List.of());
        assertThat(one.get("bonuses")).isEqualTo(List.of());
        // red when the walls are listed in column order
    }

    @Test
    @DisplayName("T32 collectedRewardIds of a fresh state is empty")
    void collectedRewardIds_ofFreshState_isEmpty() {
        assertThat(world.collectedRewardIds(world.initialState(2002L, 2, RunMode.SCORED))).isEmpty();
        assertThat(world.collectedRewardIds(world.initialState(1001L, 1, RunMode.SCORED))).isEmpty();
        // red when it returns the visited cells as ids
    }
}
