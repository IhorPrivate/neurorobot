package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.sdk.RunMode;

/** Digest format, scene shape and reward ids of a fresh state. */
class DigestAndSceneTest {

    private final RoboticsWorld world = new RoboticsWorld();

    /** The five strings of contract section 3, one per level of version 1.1.0. */
    private static final List<String> CANONICAL = List.of(
            "robotics|1.1.0|1|0|.....G/.#..../...#../...#../S.....|E|30|rules-1",
            "robotics|1.1.0|2|0|.......G/.#...#../!..#..*./......../..#.*#../......../S..!..!.|E|50|rules-1",
            "robotics|1.1.0|3|0|.....#...G/........../...#.#...*/#.#....#../..#..#.#../....!#.#../..#.*..#../S!...#.!.."
                    + "|E|60|rules-1",
            "robotics|1.1.0|4|0|....#.!.#.G/.##!#.#..../..#......../#.....#.!*./...#..#*.##/.##.....#../....###..../S.......#.."
                    + "|E|70|rules-1|range-4",
            "robotics|1.1.0|5|0|.*.......G/.....##.../!........./#.......!./..###.##../.#!.#.##.#/......##../S.....*..."
                    + "|E|60|rules-1|practice-#........G/.*....#.#./.#..#.!!!./..#.#....#/........../...##..##./.##......."
                    + "/S....!..*#~!..##....G/.#......*./..#..#.*.!/#...!...#./...#!...#./.#...#..../...#.#..../S..!.#..##");

    private static final List<String> DIGESTS = List.of(
            "190f2b37000516f3089e3247f5616b65d88db60ce74b65d0c14dc3788419f278",
            "c94af0ff01d0cc6a62c21b2e723d2f267e2a70528eab6d3074c06e0654d596f3",
            "e8f35090551c83d79aa91a600820e3038c6667055792f067b5ffe4067a2557fb",
            "ed8064b9819172c6c407ae90a02567eeaf03b7a4199b2ba4a61bdd1d3ca24a65",
            "312a570777d27c539b511e112c2ed48a241c460badf0c8e48fadcad683220b6c");

    private static final List<String> SCENE_KEYS =
            List.of("width", "height", "rows", "start", "goal", "walls", "hazards", "bonuses");

    private static String sha256(String text) throws NoSuchAlgorithmException {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    @DisplayName("W06 T30 environmentDigest of the five levels equals the SHA-256 of the contract strings of version 1.1.0")
    void environmentDigest_matchesContractFormat() throws NoSuchAlgorithmException {
        for (int stage = 1; stage <= 5; stage++) {
            String digest = world.environmentDigest(Play.challengeSeed(stage), stage);
            assertThat(digest).as("level %d", stage).isEqualTo(sha256(CANONICAL.get(stage - 1)));
            assertThat(digest).as("level %d", stage).isEqualTo(DIGESTS.get(stage - 1));
        }
        // red when |range-<R> is not appended
    }

    @Test
    @DisplayName("W07 scene keys: levels 1 to 3 the eight of 1.0.0, level 4 adds goalSensorRange 4, level 5 adds two practiceScenes")
    void scene_keysPerLevel() {
        for (int stage = 1; stage <= 3; stage++) {
            assertThat(new ArrayList<>(world.scene(Play.challengeSeed(stage), stage).keySet())).as("level %d", stage)
                    .containsExactly(SCENE_KEYS.toArray(new String[0]));
        }
        List<String> four = new ArrayList<>(SCENE_KEYS);
        four.add("goalSensorRange");
        Map<String, Object> levelFour = world.scene(4004L, 4);
        assertThat(new ArrayList<>(levelFour.keySet())).containsExactly(four.toArray(new String[0]));
        assertThat(levelFour.get("goalSensorRange")).isEqualTo(Integer.valueOf(4));

        List<String> five = new ArrayList<>(SCENE_KEYS);
        five.add("practiceScenes");
        Map<String, Object> levelFive = world.scene(5005L, 5);
        assertThat(new ArrayList<>(levelFive.keySet())).containsExactly(five.toArray(new String[0]));
        List<?> practice = (List<?>) levelFive.get("practiceScenes");
        assertThat(practice).hasSize(2);
        List<List<String>> rows = List.of(RoboticsMaps.LEVEL_5_PRACTICE_1, RoboticsMaps.LEVEL_5_PRACTICE_2);
        List<List<Map<String, Object>>> bonuses = List.of(
                List.of(Map.of("id", "b1", "x", 1, "y", 1), Map.of("id", "b2", "x", 8, "y", 7)),
                List.of(Map.of("id", "b1", "x", 8, "y", 1), Map.of("id", "b2", "x", 7, "y", 2)));
        for (int i = 0; i < 2; i++) {
            Map<?, ?> scene = (Map<?, ?>) practice.get(i);
            assertThat(new ArrayList<Object>(scene.keySet())).containsExactly(SCENE_KEYS.toArray());
            assertThat(scene.get("rows")).as("practice map %d", i + 1).isEqualTo(rows.get(i));
            assertThat(scene.get("start")).isEqualTo(Map.of("x", 0, "y", 7, "heading", "E"));
            assertThat(scene.get("bonuses")).isEqualTo(bonuses.get(i));
        }
        // red when practiceScenes is listed as map 2, map 1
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
