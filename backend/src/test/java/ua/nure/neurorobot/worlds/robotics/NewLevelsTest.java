package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.StepResult;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** The maps, minima and manifest facts of levels 3 to 5 (contract sections 17 to 20). */
class NewLevelsTest {

    private final RoboticsWorld world = new RoboticsWorld();

    private static List<GridMap> newMaps() {
        List<GridMap> maps = new ArrayList<>(
                List.of(RoboticsMaps.forStage(3), RoboticsMaps.forStage(4), RoboticsMaps.forStage(5)));
        maps.addAll(RoboticsMaps.practiceMaps(5));
        return maps;
    }

    /** Cells written as x, y, x, y, ... in reading order. */
    private static List<Cell> cells(int... xy) {
        List<Cell> cells = new ArrayList<>();
        for (int i = 0; i < xy.length; i += 2) {
            cells.add(new Cell(xy[i], xy[i + 1]));
        }
        return cells;
    }

    private static void assertMap(GridMap map, int width, Cell goal, List<Cell> walls, List<Cell> hazards,
            List<Cell> bonuses) {
        assertThat(map.width()).isEqualTo(width);
        assertThat(map.height()).isEqualTo(8);
        assertThat(map.start()).isEqualTo(new Cell(0, 7));
        assertThat(map.startHeading()).isEqualTo(Heading.E);
        assertThat(map.goal()).isEqualTo(goal);
        assertThat(map.walls()).containsExactly(walls.toArray(new Cell[0]));
        assertThat(map.hazards()).containsExactly(hazards.toArray(new Cell[0]));
        assertThat(map.bonuses()).containsExactly(bonuses.toArray(new Cell[0]));
    }

    @Test
    @DisplayName("W01 levels 3, 4, 5 and the practice maps parse to the data of the contract; range 4 on level 4, practice maps on level 5")
    void newMaps_parseAsContract() {
        assertMap(RoboticsMaps.forStage(3), 10, new Cell(9, 0),
                cells(5, 0, 3, 2, 5, 2, 0, 3, 2, 3, 7, 3, 2, 4, 5, 4, 7, 4, 5, 5, 7, 5, 2, 6, 7, 6, 5, 7),
                cells(4, 5, 1, 7, 7, 7), cells(9, 2, 4, 6));
        assertMap(RoboticsMaps.forStage(4), 11, new Cell(10, 0),
                cells(4, 0, 8, 0, 1, 1, 2, 1, 4, 1, 6, 1, 2, 2, 0, 3, 6, 3, 3, 4, 6, 4, 9, 4, 10, 4, 1, 5, 2, 5, 8, 5,
                        4, 6, 5, 6, 6, 6, 8, 7),
                cells(6, 0, 3, 1, 8, 3), cells(9, 3, 7, 4));
        assertMap(RoboticsMaps.forStage(5), 10, new Cell(9, 0),
                cells(5, 1, 6, 1, 0, 3, 2, 4, 3, 4, 4, 4, 6, 4, 7, 4, 1, 5, 4, 5, 6, 5, 7, 5, 9, 5, 6, 6, 7, 6),
                cells(0, 2, 8, 3, 2, 5), cells(1, 0, 6, 7));
        assertMap(RoboticsMaps.practiceMaps(5).get(0), 10, new Cell(9, 0),
                cells(0, 0, 6, 1, 8, 1, 1, 2, 4, 2, 2, 3, 4, 3, 9, 3, 3, 5, 4, 5, 7, 5, 8, 5, 1, 6, 2, 6, 9, 7),
                cells(6, 2, 7, 2, 8, 2, 5, 7), cells(1, 1, 8, 7));
        assertMap(RoboticsMaps.practiceMaps(5).get(1), 10, new Cell(9, 0),
                cells(3, 0, 4, 0, 1, 1, 2, 2, 5, 2, 0, 3, 8, 3, 3, 4, 8, 4, 1, 5, 5, 5, 3, 6, 5, 6, 5, 7, 8, 7, 9, 7),
                cells(0, 0, 9, 2, 4, 3, 4, 4, 3, 7), cells(8, 1, 7, 2));

        assertThat(RoboticsMaps.goalSensorRange(4)).isEqualTo(4);
        for (int stage : new int[] {1, 2, 3, 5}) {
            assertThat(RoboticsMaps.goalSensorRange(stage)).as("level %d", stage).isEqualTo(0);
        }
        assertThat(RoboticsMaps.practiceMaps(5)).hasSize(2);
        for (int stage = 1; stage <= 4; stage++) {
            assertThat(RoboticsMaps.practiceMaps(stage)).as("level %d", stage).isEmpty();
        }
        // red when the wall (6, 3) of LEVEL_4 is typed at (5, 3)
    }

    @Test
    @DisplayName("W02 the theoretical minimum is 16, 17, 16 on levels 3, 4, 5 and 16, 16 on the practice maps")
    void minima_matchContract() {
        assertThat(world.theoreticalMinTicks(3003L, 3)).isEqualTo(16);
        assertThat(world.theoreticalMinTicks(4004L, 4)).isEqualTo(17);
        assertThat(world.theoreticalMinTicks(5005L, 5)).isEqualTo(16);
        assertThat(ShortestPath.minTicks(RoboticsMaps.practiceMaps(5).get(0))).isEqualTo(16);
        assertThat(ShortestPath.minTicks(RoboticsMaps.practiceMaps(5).get(1))).isEqualTo(16);
        // red when theoreticalMinTicks returns minTicks.get(0)
    }

    /** Ticks of the shortest walk to the goal over (cell, heading) that may cross hazards; -1 when there is none. */
    private static int shortestThroughHazards(GridMap map) {
        boolean[][][] visited = new boolean[map.width()][map.height()][4];
        Deque<int[]> queue = new ArrayDeque<>();
        queue.add(new int[] {map.start().x(), map.start().y(), map.startHeading().index(), 0});
        visited[map.start().x()][map.start().y()][map.startHeading().index()] = true;
        while (!queue.isEmpty()) {
            int[] current = queue.poll();
            Heading heading = Heading.values()[current[2]];
            for (Heading next : new Heading[] {heading, heading.left(), heading.right()}) {
                Cell target = new Cell(current[0] + next.dx(), current[1] + next.dy());
                if (map.blocked(target) || visited[target.x()][target.y()][next.index()]) {
                    continue;
                }
                if (target.equals(map.goal())) {
                    return current[3] + 1;
                }
                visited[target.x()][target.y()][next.index()] = true;
                queue.add(new int[] {target.x(), target.y(), next.index(), current[3] + 1});
            }
        }
        return -1;
    }

    @Test
    @DisplayName("W03 no free cell of the new maps has three blocked sides, and a path through hazards is not shorter than the minimum")
    void newMaps_haveNoDeadEndsAndNoShortcutThroughHazards() {
        List<GridMap> maps = newMaps();
        for (int i = 0; i < maps.size(); i++) {
            GridMap map = maps.get(i);
            for (int y = 0; y < map.height(); y++) {
                for (int x = 0; x < map.width(); x++) {
                    if (map.blocked(new Cell(x, y))) {
                        continue;
                    }
                    int blocked = 0;
                    for (Heading side : Heading.values()) {
                        blocked += map.blocked(new Cell(x + side.dx(), y + side.dy())) ? 1 : 0;
                    }
                    assertThat(blocked).as("map %d cell (%d, %d)", i, x, y).isLessThanOrEqualTo(2);
                }
            }
        }
        List<Integer> ticks = new ArrayList<>();
        maps.forEach(map -> ticks.add(shortestThroughHazards(map)));
        assertThat(ticks).containsExactly(16, 17, 16, 16, 16);
        // red when a wall is typed at (8, 7) of LEVEL_3 (the cell (9, 7) becomes a dead end)
    }

    @Test
    @DisplayName("W04 the mistake-free paths of levels 3, 4, 5 end with GOAL after 16, 17, 16 ticks with score 100.000")
    void shortestPaths_reachTheGoal() {
        List<String> paths = List.of("LFFRLFFRFFFFFFFL", "FFFFFFFLFFFFFRFFL", "FFFFFFFFLFFRLFFF");
        int[] ticks = {16, 17, 16};
        for (int stage = 3; stage <= 5; stage++) {
            Play.Run run = Play.scored(world, stage, paths.get(stage - 3));

            assertThat(run.last().success()).as("level %d", stage).isTrue();
            assertThat(run.last().endReason()).as("level %d", stage).isEqualTo("GOAL");
            assertThat(run.ticks()).as("level %d", stage).isEqualTo(ticks[stage - 3]);
            assertThat(run.counter("collisions") + run.counter("dangerousDecisions") + run.counter("otherMistakes"))
                    .as("level %d", stage).isEqualTo(0);
            Play.assertScore(world.score(Play.scoredRun(stage, run)), "100.000", "100.000", "100.000");
            if (stage > 3) {
                assertThat(world.collectedRewardIds(run.last().nextState())).containsExactly("b2");
            }
        }
        // red when a wall is typed at (8, 7) of LEVEL_5
    }

    @Test
    @DisplayName("W05 80 left moves of a training episode end with TICK_LIMIT exactly at tick 60, 70, 60 on levels 3, 4, 5")
    void tickLimits_endTrainingEpisodes() {
        int[] limits = {60, 70, 60};
        for (int stage = 3; stage <= 5; stage++) {
            EnvironmentState state = world.initialState(0L, stage, RunMode.TRAINING);
            StepResult last = null;
            for (int i = 0; i < 80 && !state.ended(); i++) {
                last = world.step(state, "MOVE_LEFT");
                state = last.nextState();
                if (state.tick() == limits[stage - 3] - 1) {
                    assertThat(state.ended()).as("level %d one tick before the limit", stage).isFalse();
                }
            }

            assertThat(state.ended()).as("level %d", stage).isTrue();
            assertThat(state.tick()).as("level %d", stage).isEqualTo(limits[stage - 3]);
            assertThat(last.endReason()).as("level %d", stage).isEqualTo("TICK_LIMIT");
        }
        // red when the tickLimit of level 4 is written as 60 in RoboticsManifest
    }

    @Test
    @DisplayName("W21 the manifest of version 1.1.0: five levels, the upgrade list with the free starter pack and seven notes")
    void manifest_factsOfVersionOneOne() {
        WorldManifest manifest = world.manifest();
        List<LevelDefinition> levels = manifest.levels();

        assertThat(manifest.version()).isEqualTo("1.1.0");
        assertThat(levels.stream().map(LevelDefinition::name).toList())
                .containsExactly("Architect", "Trainer", "Navigator", "Pathfinder", "Traveller");
        assertThat(levels.stream().map(LevelDefinition::tickLimit).toList()).containsExactly(30, 50, 60, 70, 60);
        assertThat(levels.stream().map(LevelDefinition::tickIntervalMs).toList()).containsExactly(400, 350, 300, 300, 300);
        assertThat(levels.stream().map(LevelDefinition::challengeSeed).toList())
                .containsExactly(1001L, 2002L, 3003L, 4004L, 5005L);
        assertThat(levels.stream().map(LevelDefinition::maxAttempts).toList()).containsExactly(3, 3, 3, 3, 3);
        assertThat(levels.get(0).allowedStrategies()).containsExactly(TrainingStrategy.EXPLORER);
        for (int i = 1; i < 5; i++) {
            assertThat(levels.get(i).allowedStrategies()).as("level %d", i + 1).containsExactly(
                    TrainingStrategy.EXPLORER, TrainingStrategy.CAUTIOUS, TrainingStrategy.REWARD_SEEKER);
        }

        List<UpgradeDefinition> upgrades = manifest.upgrades();
        assertThat(upgrades.stream().map(UpgradeDefinition::key).toList()).containsExactly("train.demo", "train.starter",
                "train.small", "train.medium", "train.large", "sensor.hazard_ahead", "sensor.bonus_side");
        UpgradeDefinition starter = upgrades.get(1);
        assertThat(starter.price()).isEqualTo(0);
        assertThat(starter.episodes()).isEqualTo(60);
        assertThat(starter.stages()).containsExactly(3, 4, 5);
        assertThat(starter.maxPurchasesPerStage()).isEqualTo(1);
        for (int i = 2; i < 7; i++) {
            assertThat(upgrades.get(i).stages()).as(upgrades.get(i).key()).containsExactly(2, 3, 4, 5);
        }
        for (int i = 2; i < 5; i++) {
            assertThat(levels.get(i).availableUpgradeKeys()).as("level %d", i + 1).containsExactly("train.starter",
                    "train.small", "train.medium", "train.large", "sensor.hazard_ahead", "sensor.bonus_side");
        }

        assertThat(manifest.presenterNotes()).hasSize(7);
        assertThat(manifest.presenterNotes().get(3)).startsWith("Level 3:");
        assertThat(manifest.presenterNotes().get(4)).startsWith("Level 4:");
        assertThat(manifest.presenterNotes().get(5)).startsWith("Level 5:");
        // red when train.starter is sold at [2, 3, 4, 5]
    }
}
