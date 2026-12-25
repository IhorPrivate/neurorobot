package ua.nure.neurorobot.worlds.robotics;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;
import ua.nure.neurorobot.worlds.sdk.ArchitectureSpec;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.Observation;
import ua.nure.neurorobot.worlds.sdk.RunMode;
import ua.nure.neurorobot.worlds.sdk.ScoreResult;
import ua.nure.neurorobot.worlds.sdk.ScoredRun;
import ua.nure.neurorobot.worlds.sdk.StepResult;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;
import ua.nure.neurorobot.worlds.sdk.WorldRuleViolationException;

/**
 * The robotics pilot world, version 1.1.0, as fixed by {@code docs/contracts/robotics-world-v1.md}.
 * Immutable, thread-safe and deterministic; depends on the JDK and {@code worlds.sdk} only.
 */
public final class RoboticsWorld implements WorldAdapter {

    private static final long MAX_SEED = (1L << 53) - 1;
    private static final String RULES = "rules-1";

    private final WorldManifest manifest;
    private final List<GridMap> maps;
    private final List<List<GridMap>> practiceMaps;
    private final List<Integer> minTicks;

    /** Creates the world; computes the theoretical minimum of every level of the manifest once. */
    public RoboticsWorld() {
        this.manifest = RoboticsManifest.create();
        List<GridMap> scored = new ArrayList<>();
        List<List<GridMap>> practice = new ArrayList<>();
        List<Integer> minima = new ArrayList<>();
        for (LevelDefinition level : manifest.levels()) {
            GridMap map = RoboticsMaps.forStage(level.stageNo());
            scored.add(map);
            practice.add(RoboticsMaps.practiceMaps(level.stageNo()));
            minima.add(ShortestPath.minTicks(map));
        }
        this.maps = List.copyOf(scored);
        this.practiceMaps = List.copyOf(practice);
        this.minTicks = List.copyOf(minima);
    }

    private GridMap map(int stage) {
        if (stage < 1 || stage > maps.size()) {
            throw new IllegalArgumentException("unknown stage: " + stage);
        }
        return maps.get(stage - 1);
    }

    /**
     * The map a state is on.
     *
     * @param mapNo 0 for the scored map of the stage, 1 or more for its practice map of that number
     * @throws IllegalArgumentException for an unknown stage or a map number the stage does not have
     */
    private GridMap map(int stage, int mapNo) {
        GridMap scored = map(stage);
        if (mapNo == 0) {
            return scored;
        }
        List<GridMap> practice = practiceMaps.get(stage - 1);
        if (mapNo < 0 || mapNo > practice.size()) {
            throw new IllegalArgumentException("unknown map " + mapNo + " of stage " + stage);
        }
        return practice.get(mapNo - 1);
    }

    /**
     * The map of a state; a scored run never uses a practice map.
     *
     * @throws IllegalArgumentException for a SCORED state on a practice map, an unknown stage or an unknown map number
     */
    private GridMap mapOf(GridState s) {
        if (s.mode() == RunMode.SCORED && s.map() != 0) {
            throw new IllegalArgumentException("scored state of stage " + s.stage() + " on practice map " + s.map());
        }
        return map(s.stage(), s.map());
    }

    private LevelDefinition level(int stage) {
        map(stage);
        return manifest.levels().get(stage - 1);
    }

    /** {@inheritDoc} */
    @Override
    public WorldManifest manifest() {
        return manifest;
    }

    /**
     * {@inheritDoc}
     *
     * <p>SCORED always starts at the level's start pose. TRAINING starts there too when {@code seed == 0}; any other
     * seed draws a random free cell and heading from a generator seeded with it. On a stage with practice maps TRAINING
     * never uses the scored map: seed 0 gives practice map 1, any other seed draws the practice map before the cell.
     *
     * @throws IllegalArgumentException for a stage the manifest does not have or a seed outside 0..2^53-1
     */
    @Override
    public EnvironmentState initialState(long seed, int stage, RunMode mode) {
        GridMap map = map(stage);
        if (seed < 0 || seed > MAX_SEED) {
            throw new IllegalArgumentException("seed out of range: " + seed);
        }
        int practiceCount = mode == RunMode.TRAINING ? practiceMaps.get(stage - 1).size() : 0;
        int mapNo = 0;
        if (practiceCount > 0) {
            mapNo = 1;
            map = map(stage, mapNo);
        }
        Cell cell = map.start();
        Heading heading = map.startHeading();
        if (mode == RunMode.TRAINING && seed != 0) {
            RandomGenerator rng = RandomGeneratorFactory.of("L64X128MixRandom").create(seed);
            if (practiceCount > 0) {
                mapNo = 1 + rng.nextInt(practiceCount);
                map = map(stage, mapNo);
            }
            List<Cell> cells = map.freeStartCells();
            cell = cells.get(rng.nextInt(cells.size()));
            heading = Heading.values()[rng.nextInt(4)];
        }
        GridState probe = new GridState(
                stage, mode, cell.x(), cell.y(), heading, List.of(), List.of(cell.index(map.width())), 0, 0, 0,
                List.of(), mapNo);
        List<Integer> seen = mode == RunMode.SCORED ? List.of(probe.code(map)) : List.of();
        GridState state = new GridState(
                stage, mode, cell.x(), cell.y(), heading, List.of(), List.of(cell.index(map.width())), 0, 0, 0, seen,
                mapNo);
        return new EnvironmentState(0, false, state.toData());
    }

    /** {@inheritDoc} */
    @Override
    public Observation observe(EnvironmentState state) {
        GridState s = GridState.fromData(state.data());
        List<String> keys = new ArrayList<>();
        manifest.observations().forEach(o -> keys.add(o.key()));
        return new Observation(
                List.copyOf(keys),
                Sensors.read(mapOf(s), s, RoboticsMaps.goalSensorRange(s.stage())));
    }

    /** {@inheritDoc} */
    @Override
    public List<String> availableActions(EnvironmentState state) {
        if (state.ended()) {
            return List.of();
        }
        return List.of("MOVE_FORWARD", "MOVE_LEFT", "MOVE_RIGHT");
    }

    /** {@inheritDoc} */
    @Override
    public StepResult step(EnvironmentState state, String actionKey) {
        GridState s = GridState.fromData(state.data());
        return StepEngine.step(mapOf(s), level(s.stage()), manifest.rewardPolicy(), state, actionKey);
    }

    /**
     * {@inheritDoc}
     *
     * <p>Every session and attempt of a level gets the level's challenge seed.
     *
     * @throws IllegalArgumentException for a stage the manifest does not have or an attempt number outside 1..3
     */
    @Override
    public long createChallengeSeed(long sessionSeed, int stage, int attemptNo) {
        LevelDefinition level = level(stage);
        if (attemptNo < 1 || attemptNo > level.maxAttempts()) {
            throw new IllegalArgumentException("attempt number out of range: " + attemptNo);
        }
        return level.challengeSeed();
    }

    /** {@inheritDoc} */
    @Override
    public ScoreResult score(ScoredRun run) {
        return RoboticsScoring.score(run, manifest.scoringPolicy(), theoreticalMinTicks(run.seed(), run.stage()));
    }

    /**
     * {@inheritDoc}
     *
     * <p>Hidden sizes must be one of the level's allowed architectures. The observation keys must be the level's
     * base keys in manifest order, followed by distinct keys of the SENSOR upgrades sold at a stage not above
     * {@code stage}, in manifest order (a model may own only some of them).
     */
    @Override
    public void validateArchitecture(ArchitectureSpec architecture, int stage) {
        LevelDefinition level = level(stage);
        if (!level.allowedArchitectures().contains(architecture.hiddenLayerSizes())) {
            throw new WorldRuleViolationException(
                    "ARCHITECTURE_NOT_ALLOWED",
                    "hidden layers " + architecture.hiddenLayerSizes() + " are not allowed on stage " + stage);
        }
        List<String> sensorKeys = new ArrayList<>();
        for (var observation : manifest.observations()) {
            for (UpgradeDefinition upgrade : manifest.upgrades()) {
                if (upgrade.kind() == UpgradeKind.SENSOR
                        && observation.key().equals(upgrade.observationKey())
                        && upgrade.stages().stream().anyMatch(st -> st <= stage)
                        && !sensorKeys.contains(observation.key())) {
                    sensorKeys.add(observation.key());
                }
            }
        }
        List<String> given = architecture.observationKeys();
        List<String> base = level.baseObservationKeys();
        boolean ok = given.size() >= base.size() && given.subList(0, base.size()).equals(base);
        int last = -1;
        for (int i = base.size(); ok && i < given.size(); i++) {
            int position = sensorKeys.indexOf(given.get(i));
            ok = position > last;
            last = position;
        }
        if (!ok) {
            throw new WorldRuleViolationException(
                    "ARCHITECTURE_NOT_ALLOWED",
                    "observation keys " + given + " are not allowed on stage " + stage);
        }
    }

    /** {@inheritDoc} */
    @Override
    public int theoreticalMinTicks(long seed, int stage) {
        map(stage);
        return minTicks.get(stage - 1);
    }

    /**
     * {@inheritDoc}
     *
     * <p>A level with a goal-sensor range adds {@code goalSensorRange}; a level with practice maps adds
     * {@code practiceScenes}, the scenes of those maps in order.
     */
    @Override
    public Map<String, Object> scene(long seed, int stage) {
        Map<String, Object> scene = sceneOf(map(stage));
        int range = RoboticsMaps.goalSensorRange(stage);
        if (range > 0) {
            scene.put("goalSensorRange", range);
        }
        List<GridMap> practice = practiceMaps.get(stage - 1);
        if (!practice.isEmpty()) {
            List<Map<String, Object>> practiceScenes = new ArrayList<>();
            practice.forEach(p -> practiceScenes.add(Collections.unmodifiableMap(sceneOf(p))));
            scene.put("practiceScenes", List.copyOf(practiceScenes));
        }
        return Collections.unmodifiableMap(scene);
    }

    /** The eight scene keys of one map, in a mutable map. */
    private static Map<String, Object> sceneOf(GridMap map) {
        Map<String, Object> scene = new LinkedHashMap<>();
        scene.put("width", map.width());
        scene.put("height", map.height());
        scene.put("rows", map.rows());
        Map<String, Object> start = new LinkedHashMap<>();
        start.put("x", map.start().x());
        start.put("y", map.start().y());
        start.put("heading", map.startHeading().name());
        scene.put("start", Collections.unmodifiableMap(start));
        scene.put("goal", cell(map.goal()));
        scene.put("walls", cells(map.walls()));
        scene.put("hazards", cells(map.hazards()));
        List<Map<String, Object>> bonuses = new ArrayList<>();
        for (int i = 0; i < map.bonuses().size(); i++) {
            Map<String, Object> bonus = new LinkedHashMap<>();
            bonus.put("id", "b" + (i + 1));
            bonus.put("x", map.bonuses().get(i).x());
            bonus.put("y", map.bonuses().get(i).y());
            bonuses.add(Collections.unmodifiableMap(bonus));
        }
        scene.put("bonuses", List.copyOf(bonuses));
        return scene;
    }

    private static Map<String, Object> cell(Cell cell) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("x", cell.x());
        m.put("y", cell.y());
        return Collections.unmodifiableMap(m);
    }

    private static List<Map<String, Object>> cells(List<Cell> cells) {
        List<Map<String, Object>> list = new ArrayList<>();
        cells.forEach(c -> list.add(cell(c)));
        return List.copyOf(list);
    }

    /**
     * {@inheritDoc}
     *
     * <p>The goal-sensor range and the practice maps of a level are part of the digest when the level has them.
     */
    @Override
    public String environmentDigest(long seed, int stage) {
        GridMap map = map(stage);
        long variant = Math.floorMod(seed, 1L);
        String canonical = "robotics|" + manifest.version() + "|" + stage + "|" + variant + "|"
                + String.join("/", map.rows()) + "|" + map.startHeading().name() + "|"
                + level(stage).tickLimit() + "|" + RULES;
        int range = RoboticsMaps.goalSensorRange(stage);
        if (range > 0) {
            canonical += "|range-" + range;
        }
        List<GridMap> practice = practiceMaps.get(stage - 1);
        if (!practice.isEmpty()) {
            List<String> practiceRows = new ArrayList<>();
            practice.forEach(p -> practiceRows.add(String.join("/", p.rows())));
            canonical += "|practice-" + String.join("~", practiceRows);
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /** {@inheritDoc} */
    @Override
    public List<String> collectedRewardIds(EnvironmentState state) {
        return GridState.fromData(state.data()).collectedBonusIds();
    }
}
