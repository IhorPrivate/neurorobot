package ua.nure.neurorobot.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import ua.nure.neurorobot.worlds.sdk.ActionKey;
import ua.nure.neurorobot.worlds.sdk.ArchitectureSpec;
import ua.nure.neurorobot.worlds.sdk.EconomyPolicy;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.Observation;
import ua.nure.neurorobot.worlds.sdk.ObservationKey;
import ua.nure.neurorobot.worlds.sdk.OutcomeCategory;
import ua.nure.neurorobot.worlds.sdk.OutcomeRule;
import ua.nure.neurorobot.worlds.sdk.RewardPolicy;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.ScoreResult;
import ua.nure.neurorobot.worlds.sdk.ScoredRun;
import ua.nure.neurorobot.worlds.sdk.ScoringPolicy;
import ua.nure.neurorobot.worlds.sdk.StepResult;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.TrainingDefaults;
import ua.nure.neurorobot.worlds.sdk.TrainingLimits;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;
import ua.nure.neurorobot.worlds.sdk.WorldType;

/**
 * Test-only grid world that follows docs/contracts/robotics-world-v1.md sections 1 to 9 and 17, so the ai module is
 * proven without feature 03. Stateless and pure.
 */
final class GridWorldFixture implements WorldAdapter {

    static final List<String> ACTIONS = List.of("MOVE_FORWARD", "MOVE_LEFT", "MOVE_RIGHT");
    static final List<String> OBSERVATION_KEYS =
            List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right", "hazard_ahead", "bonus_side");

    private static final int[] DX = {0, 1, 0, -1};
    private static final int[] DY = {-1, 0, 1, 0};

    private static final Level LEVEL_1 =
            new Level(new String[] {".....G", ".#....", "...#..", "...#..", "S....."}, 30, 1001L, 9);
    private static final Level LEVEL_2 = new Level(
            new String[] {".......G", ".#...#..", "!..#..*.", "........", "..#.*#..", "........", "S..!..!."}, 50, 2002L, 13);

    private static final WorldManifest MANIFEST = buildManifest();

    /** One map with its limits. */
    private static final class Level {
        final String[] rows;
        final int width;
        final int height;
        final int tickLimit;
        final long challengeSeed;
        final int minTicks;
        int startX;
        int startY;
        int goalX;
        int goalY;
        final List<int[]> bonuses = new ArrayList<>();

        Level(String[] rows, int tickLimit, long challengeSeed, int minTicks) {
            this.rows = rows;
            this.width = rows[0].length();
            this.height = rows.length;
            this.tickLimit = tickLimit;
            this.challengeSeed = challengeSeed;
            this.minTicks = minTicks;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    char c = rows[y].charAt(x);
                    if (c == 'S') {
                        startX = x;
                        startY = y;
                    } else if (c == 'G') {
                        goalX = x;
                        goalY = y;
                    } else if (c == '*') {
                        bonuses.add(new int[] {x, y});
                    }
                }
            }
        }

        char at(int x, int y) {
            if (x < 0 || y < 0 || x >= width || y >= height) {
                return '#';
            }
            return rows[y].charAt(x);
        }

        String bonusId(int x, int y) {
            for (int i = 0; i < bonuses.size(); i++) {
                if (bonuses.get(i)[0] == x && bonuses.get(i)[1] == y) {
                    return "b" + (i + 1);
                }
            }
            return null;
        }
    }

    /** Map rows of a stage, top row first. */
    static List<String> mapRows(int stage) {
        return List.of(level(stage).rows);
    }

    private static Level level(int stage) {
        return switch (stage) {
            case 1 -> LEVEL_1;
            case 2 -> LEVEL_2;
            default -> throw new IllegalArgumentException("unknown stage " + stage);
        };
    }

    @Override
    public WorldManifest manifest() {
        return MANIFEST;
    }

    @Override
    public EnvironmentState initialState(long seed, int stage, RunMode mode) {
        Level lv = level(stage);
        int x = lv.startX;
        int y = lv.startY;
        int heading = 1;
        if (mode == RunMode.TRAINING && seed != 0) {
            List<int[]> cells = new ArrayList<>();
            for (int cy = 0; cy < lv.height; cy++) {
                for (int cx = 0; cx < lv.width; cx++) {
                    char c = lv.at(cx, cy);
                    if (c != '#' && c != 'G') {
                        cells.add(new int[] {cx, cy});
                    }
                }
            }
            SeededRandom rng = new SeededRandom(seed);
            int[] cell = cells.get(rng.nextInt(cells.size()));
            x = cell[0];
            y = cell[1];
            heading = rng.nextInt(4);
        }
        List<Integer> visited = List.of(y * lv.width + x);
        List<Long> seen = mode == RunMode.SCORED ? List.of(code(lv, x, y, heading, List.of())) : List.of();
        return new EnvironmentState(0, false, data(stage, mode, x, y, heading, List.of(), visited, seen));
    }

    @Override
    public Observation observe(EnvironmentState state) {
        Map<String, Object> d = state.data();
        Level lv = level(num(d, "stage"));
        int x = num(d, "x");
        int y = num(d, "y");
        int h = num(d, "heading");
        List<?> collected = (List<?>) d.get("collected");
        int ax = x + DX[h];
        int ay = y + DY[h];
        int rh = (h + 1) % 4;
        int lh = (h + 3) % 4;
        int gx = lv.goalX - x;
        int gy = lv.goalY - y;
        int forward = gx * DX[h] + gy * DY[h];
        int lateral = gx * DX[rh] + gy * DY[rh];
        double bonusSide = 0.0;
        if (isUncollected(lv, x + DX[lh], y + DY[lh], collected)) {
            bonusSide = -1.0;
        } else if (isUncollected(lv, x + DX[rh], y + DY[rh], collected)) {
            bonusSide = 1.0;
        }
        double[] values = {
            lv.at(ax, ay) == '#' ? 1.0 : 0.0,
            forward > 0 ? 1.0 : 0.0,
            lateral < 0 ? 1.0 : 0.0,
            lateral > 0 ? 1.0 : 0.0,
            lv.at(ax, ay) == '!' ? 1.0 : 0.0,
            bonusSide
        };
        return new Observation(OBSERVATION_KEYS, values);
    }

    @Override
    public List<String> availableActions(EnvironmentState state) {
        return state.ended() ? List.of() : ACTIONS;
    }

    @Override
    public StepResult step(EnvironmentState state, String actionKey) {
        if (state.ended()) {
            throw new IllegalArgumentException("the run has ended");
        }
        int action = ACTIONS.indexOf(actionKey);
        if (action < 0) {
            throw new IllegalArgumentException("unknown action " + actionKey);
        }
        Map<String, Object> d = state.data();
        int stage = num(d, "stage");
        Level lv = level(stage);
        RunMode mode = RunMode.valueOf((String) d.get("mode"));
        int x = num(d, "x");
        int y = num(d, "y");
        int h = num(d, "heading");
        List<String> collected = new ArrayList<>();
        for (Object o : (List<?>) d.get("collected")) {
            collected.add((String) o);
        }
        List<Integer> visited = new ArrayList<>();
        for (Object o : (List<?>) d.get("visited")) {
            visited.add(((Number) o).intValue());
        }
        List<Long> seen = new ArrayList<>();
        for (Object o : (List<?>) d.get("seen")) {
            seen.add(((Number) o).longValue());
        }

        int newHeading = action == 0 ? h : action == 1 ? (h + 3) % 4 : (h + 1) % 4;
        int tx = x + DX[newHeading];
        int ty = y + DY[newHeading];
        char target = lv.at(tx, ty);
        List<String> outcomes = new ArrayList<>();
        int nx = x;
        int ny = y;
        boolean moved = false;
        boolean ended = false;
        boolean success = false;
        String endReason = null;
        int mistakes = 0;
        if (target == '#') {
            outcomes.add("COLLISION");
            mistakes = 1;
        } else {
            nx = tx;
            ny = ty;
            moved = true;
            int cell = ny * lv.width + nx;
            if (target == 'G') {
                outcomes.add("GOAL");
                ended = true;
                success = true;
                endReason = "GOAL";
            } else if (target == '!') {
                outcomes.add("HAZARD");
                mistakes = 1;
            } else if (visited.contains(cell)) {
                outcomes.add("REVISIT");
                mistakes = 1;
            }
            if (!visited.contains(cell)) {
                visited.add(cell);
            }
            if (target == '*') {
                String id = lv.bonusId(nx, ny);
                if (!collected.contains(id)) {
                    collected.add(id);
                    outcomes.add("BONUS");
                }
            }
        }
        if (!ended && moved) {
            int before = Math.abs(lv.goalX - x) + Math.abs(lv.goalY - y);
            int after = Math.abs(lv.goalX - nx) + Math.abs(lv.goalY - ny);
            if (after < before) {
                outcomes.add("PROGRESS");
            } else if (after > before) {
                outcomes.add("REGRESS");
            }
        }
        outcomes.add("STEP");
        int tick = state.tick() + 1;
        if (!ended) {
            if (mode == RunMode.SCORED) {
                long code = code(lv, nx, ny, newHeading, collected);
                if (seen.contains(code)) {
                    ended = true;
                    endReason = "LOOP";
                } else {
                    seen.add(code);
                }
            }
            if (!ended && tick == lv.tickLimit) {
                ended = true;
                endReason = "TICK_LIMIT";
            }
        }
        EnvironmentState next = new EnvironmentState(tick, ended, data(stage, mode, nx, ny, newHeading, collected, visited, seen));
        double reward = MANIFEST.rewardPolicy().neutralReward(outcomes);
        return new StepResult(next, List.copyOf(outcomes), reward, mistakes, success, ended, endReason);
    }

    @Override
    public long createChallengeSeed(long sessionSeed, int stage, int attemptNo) {
        return level(stage).challengeSeed;
    }

    @Override
    public ScoreResult score(ScoredRun run) {
        throw new UnsupportedOperationException("not part of the fixture");
    }

    @Override
    public void validateArchitecture(ArchitectureSpec architecture, int stage) {
        // every architecture is accepted by the fixture
    }

    @Override
    public int theoreticalMinTicks(long seed, int stage) {
        return level(stage).minTicks;
    }

    @Override
    public Map<String, Object> scene(long seed, int stage) {
        throw new UnsupportedOperationException("not part of the fixture");
    }

    @Override
    public String environmentDigest(long seed, int stage) {
        throw new UnsupportedOperationException("not part of the fixture");
    }

    @Override
    public List<String> collectedRewardIds(EnvironmentState state) {
        List<String> out = new ArrayList<>();
        for (Object o : (List<?>) state.data().get("collected")) {
            out.add((String) o);
        }
        return out;
    }

    private static boolean isUncollected(Level lv, int x, int y, List<?> collected) {
        return lv.at(x, y) == '*' && !collected.contains(lv.bonusId(x, y));
    }

    private static int num(Map<String, Object> d, String key) {
        return ((Number) d.get(key)).intValue();
    }

    private static long code(Level lv, int x, int y, int heading, List<String> collected) {
        long mask = 0;
        for (int i = 0; i < lv.bonuses.size(); i++) {
            if (collected.contains("b" + (i + 1))) {
                mask |= 1L << i;
            }
        }
        return (((long) y * lv.width + x) * 4 + heading) * (1L << lv.bonuses.size()) + mask;
    }

    private static Map<String, Object> data(
            int stage, RunMode mode, int x, int y, int heading, List<String> collected, List<Integer> visited, List<Long> seen) {
        return Map.of(
                "stage", stage,
                "mode", mode.name(),
                "x", x,
                "y", y,
                "heading", heading,
                "collected", List.copyOf(collected),
                "visited", List.copyOf(visited),
                "seen", List.copyOf(seen));
    }

    private static WorldManifest buildManifest() {
        List<ObservationKey> observations = List.of(
                new ObservationKey("wall_ahead", "Wall ahead", "1 when the next cell ahead is a wall or the edge of the map.", 0, 1, true),
                new ObservationKey("goal_ahead", "Finish in front", "1 when the finish is somewhere in front of the robot.", 0, 1, true),
                new ObservationKey("goal_left", "Finish to the left", "1 when the finish is to the left of the robot.", 0, 1, true),
                new ObservationKey("goal_right", "Finish to the right", "1 when the finish is to the right of the robot.", 0, 1, true),
                new ObservationKey("hazard_ahead", "Danger ahead", "1 when the next cell ahead is a danger zone.", 0, 1, false),
                new ObservationKey("bonus_side", "Bonus beside", "-1 when a bonus lies to the left, 1 when to the right, 0 when neither.", -1, 1, false));
        List<ActionKey> actions = List.of(
                new ActionKey("MOVE_FORWARD", "Forward", "Go one cell straight ahead."),
                new ActionKey("MOVE_LEFT", "Left", "Turn left and go one cell."),
                new ActionKey("MOVE_RIGHT", "Right", "Turn right and go one cell."));
        List<String> base = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right");
        List<LevelDefinition> levels = List.of(
                new LevelDefinition(1, "Architect", 3, 30, 400, base, List.of(List.of(), List.of(2), List.of(3)), List.of(), List.of(),
                        List.of("train.demo"), List.of(TrainingStrategy.EXPLORER), 1001L),
                new LevelDefinition(2, "Trainer", 3, 50, 350, base, List.of(List.of(), List.of(2), List.of(3)), List.of(),
                        List.of("w:*:*:*", "b:*:*"),
                        List.of("train.small", "train.medium", "train.large", "sensor.hazard_ahead", "sensor.bonus_side"),
                        List.of(TrainingStrategy.EXPLORER, TrainingStrategy.CAUTIOUS, TrainingStrategy.REWARD_SEEKER), 2002L));
        RewardPolicy rewards = new RewardPolicy(List.of(
                new OutcomeRule("GOAL", OutcomeCategory.GOAL, 1.0),
                new OutcomeRule("STEP", OutcomeCategory.NEUTRAL, -0.02),
                new OutcomeRule("PROGRESS", OutcomeCategory.NEUTRAL, 0.05),
                new OutcomeRule("REGRESS", OutcomeCategory.NEUTRAL, -0.05),
                new OutcomeRule("COLLISION", OutcomeCategory.COLLISION, -0.3),
                new OutcomeRule("HAZARD", OutcomeCategory.DANGER, -0.3),
                new OutcomeRule("REVISIT", OutcomeCategory.OTHER_MISTAKE, -0.05),
                new OutcomeRule("BONUS", OutcomeCategory.BONUS, 0.2)));
        List<StrategyProfile> strategies = List.of(
                new StrategyProfile(TrainingStrategy.EXPLORER, "Explorer", "Tries random moves more often and for longer.",
                        1.0, 0.15, 0.8, 1.0, 1.0, 1.0),
                new StrategyProfile(TrainingStrategy.CAUTIOUS, "Cautious", "Collisions and danger zones cost more.",
                        0.6, 0.05, 0.5, 2.0, 2.5, 1.0),
                new StrategyProfile(TrainingStrategy.REWARD_SEEKER, "Reward seeker", "Bonus items are worth three times more.",
                        0.6, 0.05, 0.5, 1.0, 1.0, 3.0));
        return new WorldManifest(
                "robotics", "1.0.0", "Robotics", "A robot finds its way across a map.", WorldType.GRID_NAVIGATION,
                observations, actions, levels, rewards, new ScoringPolicy(12, 6, 3, 0.5, 0.5), strategies,
                new EconomyPolicy(100, 20, 40, 15, 10), List.of(),
                new TrainingDefaults("dqn-simple", 0.05, 0.9, 2000, 16, 50, 32, 1.0, 1.0, 0.5, 2),
                new TrainingLimits(120, 20000, 5, 10), 0.05, List.of(), null, Map.of());
    }
}
