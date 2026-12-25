package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.StepResult;

/** Training of level 5 runs on two practice maps, and the state carries the number of its map (contract section 9). */
class PracticeMapsTest {

    private static final List<String> KEYS = List.of("stage", "mode", "x", "y", "heading", "collectedBonusIds",
            "visited", "collisions", "dangerousDecisions", "otherMistakes", "seen");

    private final RoboticsWorld world = new RoboticsWorld();

    private static EnvironmentState stateAt(int stage, RunMode mode, int x, int y, Heading heading, int map) {
        GridState state = new GridState(stage, mode, x, y, heading, List.of(), List.of(), 0, 0, 0, List.of(), map);
        return new EnvironmentState(0, false, state.toData());
    }

    private static List<String> keysOf(EnvironmentState state) {
        return new ArrayList<>(state.data().keySet());
    }

    private static Object widened(Object value) {
        if (value instanceof Integer i) {
            return i.longValue();
        }
        if (value instanceof List<?> list) {
            List<Object> out = new ArrayList<>();
            list.forEach(e -> out.add(widened(e)));
            return out;
        }
        return value;
    }

    @Test
    @DisplayName("W12 seed 0 of level 5 trains on practice map 1 and carries map 1; a scored state has the 11 keys only")
    void initialState_ofLevelFive() {
        EnvironmentState training = world.initialState(0L, 5, RunMode.TRAINING);

        List<String> withMap = new ArrayList<>(KEYS);
        withMap.add("map");
        assertThat(keysOf(training)).containsExactly(withMap.toArray(new String[0]));
        assertThat(training.data().get("map")).isEqualTo(1);
        assertThat(training.data().get("x")).isEqualTo(0);
        assertThat(training.data().get("y")).isEqualTo(7);
        assertThat(training.data().get("heading")).isEqualTo("E");
        assertThat(training.data().get("visited")).isEqualTo(List.of(70));
        assertThat(training.data().get("seen")).isEqualTo(List.of());

        EnvironmentState scored = world.initialState(5005L, 5, RunMode.SCORED);
        assertThat(keysOf(scored)).containsExactly(KEYS.toArray(new String[0]));
        assertThat(scored.data().get("seen")).isEqualTo(List.of(1124));
        // red when seed 0 starts on practice map 2
    }

    @Test
    @DisplayName("W13 seeds 1 to 200 use both practice maps, start on a free cell of their map and repeat for the same seed")
    void training_usesBothPracticeMaps() {
        int[] count = new int[2];
        for (long seed = 1; seed <= 200; seed++) {
            EnvironmentState state = world.initialState(seed, 5, RunMode.TRAINING);
            int number = (Integer) state.data().get("map");
            assertThat(number).as("seed %d", seed).isBetween(1, 2);
            count[number - 1]++;
            GridMap map = RoboticsMaps.practiceMaps(5).get(number - 1);
            Cell cell = new Cell((Integer) state.data().get("x"), (Integer) state.data().get("y"));
            assertThat(map.blocked(cell)).as("seed %d is on a wall", seed).isFalse();
            assertThat(map.hazard(cell)).as("seed %d is on a hazard", seed).isFalse();
            assertThat(cell.equals(map.goal())).as("seed %d is on the goal", seed).isFalse();
            assertThat(map.bonusIndex(cell)).as("seed %d is on a bonus", seed).isEqualTo(-1);
            assertThat(state.data().get("visited")).isEqualTo(List.of(cell.index(map.width())));
            assertThat(world.initialState(seed, 5, RunMode.TRAINING)).isEqualTo(state);
        }
        assertThat(count[0]).isGreaterThanOrEqualTo(60);
        assertThat(count[1]).isGreaterThanOrEqualTo(60);
        // red when the map of a random start is always 1
    }

    @Test
    @DisplayName("W14 a random start of level 5 draws the map first, then the cell, then the heading")
    void training_drawsMapThenCellThenHeading() {
        for (long seed = 1; seed <= 50; seed++) {
            RandomGenerator rng = RandomGeneratorFactory.of("L64X128MixRandom").create(seed);
            int number = rng.nextInt(2) + 1;
            GridMap map = RoboticsMaps.practiceMaps(5).get(number - 1);
            List<Cell> cells = map.freeStartCells();
            Cell cell = cells.get(rng.nextInt(cells.size()));
            Heading heading = Heading.values()[rng.nextInt(4)];
            GridState expected = new GridState(5, RunMode.TRAINING, cell.x(), cell.y(), heading, List.of(),
                    List.of(cell.index(map.width())), 0, 0, 0, List.of(), number);

            assertThat(world.initialState(seed, 5, RunMode.TRAINING)).as("seed %d", seed)
                    .isEqualTo(new EnvironmentState(0, false, expected.toData()));
        }
        // red when the cell is drawn before the map
    }

    @Test
    @DisplayName("W15 a step uses the map of the state: FFFFF meets a hazard on practice map 1 and none on the scored map")
    void step_usesTheStateMap() {
        Play.Run practice = Play.play(world, 5, RunMode.TRAINING, 0L, "FFFFF");

        StepResult fifth = practice.last();
        assertThat(fifth.outcomes()).contains("HAZARD");
        assertThat(fifth.nextState().data().get("x")).isEqualTo(5);
        assertThat(fifth.nextState().data().get("y")).isEqualTo(7);
        assertThat(practice.counter("dangerousDecisions")).isEqualTo(1);
        for (StepResult result : practice.steps()) {
            assertThat(result.nextState().data().get("map")).isEqualTo(1);
        }

        Play.Run scored = Play.scored(world, 5, "FFFFF");
        for (StepResult result : scored.steps()) {
            assertThat(result.outcomes()).doesNotContain("HAZARD");
            assertThat(keysOf(result.nextState())).doesNotContain("map");
        }
        // red when step takes map(stage)
    }

    @Test
    @DisplayName("W16 an observation uses the map of the state: the hazard ahead differs between practice and scored map")
    void observe_usesTheStateMap() {
        assertThat(world.observe(stateAt(5, RunMode.TRAINING, 4, 7, Heading.E, 1)).featureValues())
                .containsExactly(0, 1, 1, 0, 1, 0);
        assertThat(world.observe(stateAt(5, RunMode.TRAINING, 2, 7, Heading.E, 2)).featureValues())
                .containsExactly(0, 1, 1, 0, 1, 0);
        assertThat(world.observe(stateAt(5, RunMode.SCORED, 4, 7, Heading.E, 0)).featureValues())
                .containsExactly(0, 1, 1, 0, 0, 0);
        assertThat(world.observe(stateAt(5, RunMode.SCORED, 2, 7, Heading.E, 0)).featureValues())
                .containsExactly(0, 1, 1, 0, 0, 0);
        // red when observe takes map(stage)
    }

    @Test
    @DisplayName("W17 an unknown map number, or a practice map in a SCORED state, is refused by observe and step; a state read back with Long numbers steps the same")
    void unknownMapIsRefused_andLongNumbersAreRead() {
        int[][] bad = {{5, 3}, {5, -1}, {3, 1}};
        for (int[] pair : bad) {
            EnvironmentState state = stateAt(pair[0], RunMode.TRAINING, 0, 7, Heading.E, pair[1]);
            assertThatThrownBy(() -> world.observe(state)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> world.step(state, "MOVE_FORWARD")).isInstanceOf(IllegalArgumentException.class);
        }

        for (int number = 1; number <= 2; number++) {
            EnvironmentState scoredOnPractice = stateAt(5, RunMode.SCORED, 0, 7, Heading.E, number);
            assertThatThrownBy(() -> world.observe(scoredOnPractice)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> world.step(scoredOnPractice, "MOVE_FORWARD"))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        EnvironmentState original = world.initialState(0L, 5, RunMode.TRAINING);
        Map<String, Object> longs = new LinkedHashMap<>();
        original.data().forEach((key, value) -> longs.put(key, widened(value)));
        EnvironmentState copy = new EnvironmentState(original.tick(), original.ended(), longs);
        assertThat(world.step(copy, "MOVE_FORWARD")).isEqualTo(world.step(original, "MOVE_FORWARD"));
        // red when an unknown map number gives the scored map, or a SCORED state may be on a practice map
    }

    @Test
    @DisplayName("W18 levels 1 to 4 and every scored start keep the 11 keys without map, also after three steps")
    void stateOfTheScoredMap_hasNoMapKey() {
        List<EnvironmentState> starts = new ArrayList<>();
        for (int stage = 1; stage <= 4; stage++) {
            for (long seed = 0; seed <= 200; seed++) {
                starts.add(world.initialState(seed, stage, RunMode.TRAINING));
            }
        }
        for (int stage = 1; stage <= 5; stage++) {
            starts.add(world.initialState(Play.challengeSeed(stage), stage, RunMode.SCORED));
        }
        for (EnvironmentState start : starts) {
            EnvironmentState state = start;
            assertThat(keysOf(state)).containsExactly(KEYS.toArray(new String[0]));
            for (int i = 0; i < 3 && !state.ended(); i++) {
                state = world.step(state, "MOVE_LEFT").nextState();
                assertThat(keysOf(state)).containsExactly(KEYS.toArray(new String[0]));
            }
        }
        // red when toData always writes map
    }
}
