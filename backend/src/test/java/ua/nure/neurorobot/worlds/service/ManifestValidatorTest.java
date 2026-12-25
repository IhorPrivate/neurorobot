package ua.nure.neurorobot.worlds.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.worlds.repository.WorldModuleRepository;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.CtaConfig;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.ObservationKey;
import ua.nure.neurorobot.worlds.sdk.OutcomeCategory;
import ua.nure.neurorobot.worlds.sdk.OutcomeRule;
import ua.nure.neurorobot.worlds.sdk.RewardPolicy;
import ua.nure.neurorobot.worlds.sdk.ScoringPolicy;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.TrainingDefaults;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** The rules a manifest must satisfy to be installed. */
class ManifestValidatorTest {

    private static final long MAX_SEED = (1L << 53) - 1;

    private final WorldManifest robotics = new RoboticsWorld().manifest();

    private static String joined(WorldManifest manifest) {
        return String.join("; ", ManifestValidator.violations(manifest));
    }

    @Test
    @DisplayName("T02 the robotics manifest has no violation")
    void violations_ofRoboticsManifest_areEmpty() {
        assertThat(ManifestValidator.violations(robotics)).isEmpty();
        // red when the validator requires a cta (the manifest has none)
    }

    @Test
    @DisplayName("V01 the manifest cut to its first 2, 3, 4 and all 5 levels has no violation")
    void violations_ofTwoToFiveLevels_areEmpty() {
        for (int count = 2; count <= 5; count++) {
            int kept = count;
            ManifestBuilder builder = ManifestBuilder.from(robotics);
            builder.levels = robotics.levels().subList(0, kept);
            List<UpgradeDefinition> upgrades = new ArrayList<>();
            for (UpgradeDefinition u : robotics.upgrades()) {
                List<Integer> stages = u.stages().stream().filter(stage -> stage <= kept).toList();
                if (!stages.isEmpty()) {
                    upgrades.add(new UpgradeDefinition(u.key(), u.kind(), u.title(), u.description(), u.price(), stages,
                            u.episodes(), u.observationKey(), u.maxPurchasesPerStage()));
                }
            }
            builder.upgrades = upgrades;

            assertThat(ManifestValidator.violations(builder.build())).as("%d levels", kept).isEmpty();
        }
        // red when the validator asks for list.size() != 5
    }

    @Test
    @DisplayName("T45 a manifest with five faults is refused with one IllegalArgumentException that names all five")
    void validateManifest_collectsEveryViolation() {
        ManifestBuilder builder = ManifestBuilder.from(robotics);
        List<ObservationKey> observations = new ArrayList<>(robotics.observations());
        observations.add(robotics.observations().get(0));
        builder.observations = observations;
        builder.firstLevel(new LevelDefinition(1, "Architect", 3, 30, 400,
                List.of("wall_ahead", "goal_ahead", "goal_left", "mystery_key"), robotics.levels().get(0).allowedArchitectures(),
                List.of(), List.of(), List.of("train.demo"), List.of(TrainingStrategy.EXPLORER), 1001L));
        builder.scoringPolicy = new ScoringPolicy(12, 6, 3, 0.6, 0.5);
        List<UpgradeDefinition> upgrades = new ArrayList<>(robotics.upgrades());
        UpgradeDefinition sensor = upgrades.get(5);
        upgrades.set(5, new UpgradeDefinition(sensor.key(), UpgradeKind.SENSOR, sensor.title(), sensor.description(),
                sensor.price(), sensor.stages(), null, "ghost", sensor.maxPurchasesPerStage()));
        builder.upgrades = upgrades;
        List<StrategyProfile> strategies = new ArrayList<>(robotics.strategies());
        strategies.removeIf(s -> s.strategy() == TrainingStrategy.CAUTIOUS);
        builder.strategies = strategies;
        WorldManifest broken = builder.build();
        DefaultWorldRegistry registry = new DefaultWorldRegistry(
                mock(WorldModuleRepository.class), WorldTestSupport.clock());

        assertThatThrownBy(() -> registry.validateManifest(broken))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("duplicate observation key wall_ahead")
                .hasMessageContaining("base observation key is unknown: mystery_key")
                .hasMessageContaining("scoring weights must sum to 1")
                .hasMessageContaining("unknown observation key ghost")
                .hasMessageContaining("no profile for strategy CAUTIOUS");
        // red when validation throws at the first violation (only the duplicate key would be named)
    }

    @Test
    @DisplayName("V02 T46 boundaries: maxAttempts 3/4, tickIntervalMs 50/49, challengeSeed 2^53-1 / 2^53, NaN reward, 1, 6 and no levels, weightStep 0")
    void violations_atTheBoundaries() {
        LevelDefinition level = robotics.levels().get(0);

        // inside the range: nothing to report
        assertThat(joined(ManifestBuilder.from(robotics)
                .firstLevel(ManifestBuilder.level(level, 3, 50, MAX_SEED)).build())).isEmpty();

        assertThat(joined(ManifestBuilder.from(robotics).firstLevel(ManifestBuilder.level(level, 4, 400, 1001L)).build()))
                .contains("maxAttempts must be in 1..3");
        assertThat(joined(ManifestBuilder.from(robotics).firstLevel(ManifestBuilder.level(level, 3, 49, 1001L)).build()))
                .contains("tickIntervalMs must be in 50..2000");
        assertThat(joined(ManifestBuilder.from(robotics).firstLevel(ManifestBuilder.level(level, 3, 400, MAX_SEED + 1)).build()))
                .contains("challengeSeed must be in 0..2^53-1");

        ManifestBuilder nan = ManifestBuilder.from(robotics);
        List<OutcomeRule> rules = new ArrayList<>(robotics.rewardPolicy().outcomes());
        rules.set(0, new OutcomeRule("GOAL", OutcomeCategory.GOAL, Double.NaN));
        nan.rewardPolicy = new RewardPolicy(rules);
        assertThat(joined(nan.build())).contains("reward outcome GOAL must be a finite number");

        ManifestBuilder oneLevel = ManifestBuilder.from(robotics);
        oneLevel.levels = List.of(level);
        assertThat(joined(oneLevel.build())).contains("levels must hold 2..5 entries");

        List<LevelDefinition> sixLevels = new ArrayList<>(robotics.levels());
        LevelDefinition five = robotics.levels().get(4);
        sixLevels.add(new LevelDefinition(6, five.name(), five.maxAttempts(), five.tickLimit(), five.tickIntervalMs(),
                five.baseObservationKeys(), five.allowedArchitectures(), five.defaultArchitecture(),
                five.editableWeightSelectors(), five.availableUpgradeKeys(), five.allowedStrategies(), five.challengeSeed()));
        ManifestBuilder six = ManifestBuilder.from(robotics);
        six.levels = sixLevels;
        assertThat(joined(six.build())).contains("levels must hold 2..5 entries");

        ManifestBuilder none = ManifestBuilder.from(robotics);
        none.levels = null;
        assertThat(joined(none.build())).contains("levels must hold 2..5 entries");

        ManifestBuilder noStep = ManifestBuilder.from(robotics);
        noStep.weightStep = 0;
        assertThat(joined(noStep.build())).contains("weightStep must be in (0, 1]");
        // red when the upper bound of the level count is removed
    }

    // ----- T61: one broken field per case, edited in the contract JSON and read back into a WorldManifest -----

    /** One fault: the violation text it must produce and the path/value pairs that break the valid manifest. */
    private record Fault(String expected, Object[] edits) {}

    private static Fault fault(String expected, Object... pathAndValuePairs) {
        return new Fault(expected, pathAndValuePairs);
    }

    private static Map<String, Object> entry(String key, String title, String description) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("key", key);
        entry.put("title", title);
        entry.put("description", description);
        return entry;
    }

    private static List<Object> many(int count, java.util.function.IntFunction<Object> factory) {
        List<Object> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            list.add(factory.apply(i));
        }
        return list;
    }

    private static List<Fault> faults() {
        List<Fault> f = new ArrayList<>();
        // identity, texts
        f.add(fault("key is required", "key", null));
        f.add(fault("key is required", "key", " "));
        f.add(fault("key is longer than 64", "key", "a".repeat(65)));
        f.add(fault("key must match", "key", "Bad Key"));
        f.add(fault("version is required", "version", null));
        f.add(fault("version must match MAJOR.MINOR.PATCH", "version", "1.0"));
        f.add(fault("title is required", "title", ""));
        f.add(fault("title is longer than 80", "title", "t".repeat(81)));
        f.add(fault("description is required", "description", null));
        f.add(fault("type is required", "type", null));
        f.add(fault("presenterNotes is required", "presenterNotes", null));
        f.add(fault("assets is required", "assets", null));
        f.add(fault("cta.title is required", "cta", Map.of("title", "", "text", "x", "url", "https://e.org")));
        f.add(fault("cta.text is longer than 400", "cta", Map.of("title", "t", "text", "x".repeat(401), "url", "https://e.org")));
        f.add(fault("cta.url is longer than 300", "cta", Map.of("title", "t", "text", "x", "url", "u".repeat(301))));
        f.add(fault("weightStep must be in (0, 1]", "weightStep", 0));
        f.add(fault("weightStep must be in (0, 1]", "weightStep", 1.5));
        // observations
        f.add(fault("observations must hold 1..16 entries", "observations", null));
        f.add(fault("observations must hold 1..16 entries", "observations", List.of()));
        f.add(fault("observations must hold 1..16 entries", "observations",
                many(17, i -> Map.of("key", "key_" + i, "title", "t", "description", "d", "min", 0, "max", 1, "base", true))));
        f.add(fault("observations holds a null entry", "observations/0", null));
        f.add(fault("observation key must match", "observations/0/key", "Bad"));
        f.add(fault("observation key must match", "observations/0/key", null));
        f.add(fault("observation wall_ahead title is required", "observations/0/title", ""));
        f.add(fault("observation wall_ahead description is longer than 200", "observations/0/description", "d".repeat(201)));
        f.add(fault("observation wall_ahead needs -1 <= min <= max <= 1", "observations/0/min", -2));
        f.add(fault("observation wall_ahead needs -1 <= min <= max <= 1", "observations/0/max", 2));
        f.add(fault("observation wall_ahead needs -1 <= min <= max <= 1", "observations/0/min", 1, "observations/0/max", 0));
        // actions
        f.add(fault("actions must hold 2..8 entries", "actions", null));
        f.add(fault("actions must hold 2..8 entries", "actions", List.of(entry("MOVE_FORWARD", "F", "d"))));
        f.add(fault("actions must hold 2..8 entries", "actions", many(9, i -> entry("ACTION_" + i, "t", "d"))));
        f.add(fault("actions holds a null entry", "actions/0", null));
        f.add(fault("action key must match", "actions/0/key", "bad"));
        f.add(fault("action key must match", "actions/0/key", null));
        f.add(fault("duplicate action key MOVE_FORWARD", "actions/1/key", "MOVE_FORWARD"));
        f.add(fault("action MOVE_FORWARD title is required", "actions/0/title", ""));
        f.add(fault("action MOVE_FORWARD description is longer than 200", "actions/0/description", "d".repeat(201)));
        // training limits
        f.add(fault("trainingLimits is required", "trainingLimits", null));
        f.add(fault("maxEpisodesPerJob must be in 1..500", "trainingLimits/maxEpisodesPerJob", 0));
        f.add(fault("maxEpisodesPerJob must be in 1..500", "trainingLimits/maxEpisodesPerJob", 501));
        f.add(fault("timeLimitMs must be >= 1", "trainingLimits/timeLimitMs", 0));
        f.add(fault("progressEveryEpisodes must be >= 1", "trainingLimits/progressEveryEpisodes", 0));
        f.add(fault("checkpointEveryEpisodes must be >= 1", "trainingLimits/checkpointEveryEpisodes", 0));
        // upgrades
        f.add(fault("upgrades is required", "upgrades", null));
        f.add(fault("upgrades holds a null entry", "upgrades/0", null));
        f.add(fault("upgrade key is required", "upgrades/0/key", null));
        f.add(fault("upgrade key is required", "upgrades/0/key", " "));
        f.add(fault("duplicate upgrade key train.demo", "upgrades/1/key", "train.demo"));
        f.add(fault("upgrade train.demo title is required", "upgrades/0/title", ""));
        f.add(fault("upgrade train.demo description is longer than 300", "upgrades/0/description", "d".repeat(301)));
        f.add(fault("upgrade train.demo price must be in 0..100000", "upgrades/0/price", -1));
        f.add(fault("upgrade train.demo price must be in 0..100000", "upgrades/0/price", 100_001));
        f.add(fault("upgrade key must match ^[a-z][a-z0-9._-]{1,79}$: Train XL", "upgrades/0/key", "Train XL"));
        f.add(fault("upgrade key must match ^[a-z][a-z0-9._-]{1,79}$: t", "upgrades/0/key", "t"));
        f.add(fault("upgrade key must match ^[a-z][a-z0-9._-]{1,79}$: t", "upgrades/0/key", "t".repeat(81)));
        f.add(fault("upgrades must hold at most 32 entries", "upgrades",
                many(33, i -> Map.of("key", "train.x" + i, "kind", "TRAINING_PACK", "title", "Pack", "description", "Pack.",
                        "price", 1, "stages", List.of(1), "episodes", 5))));
        f.add(fault("upgrade train.demo must be sold at some stage", "upgrades/0/stages", null));
        f.add(fault("upgrade train.demo must be sold at some stage", "upgrades/0/stages", List.of()));
        f.add(fault("upgrade train.demo is sold at a stage outside the levels: 6", "upgrades/0/stages", List.of(6)));
        f.add(fault("upgrade train.demo is sold at a stage outside the levels", "upgrades/0/stages", java.util.Arrays.asList((Object) null)));
        f.add(fault("upgrade train.demo maxPurchasesPerStage must be in 1..100", "upgrades/0/maxPurchasesPerStage", 0));
        f.add(fault("upgrade train.demo maxPurchasesPerStage must be in 1..100", "upgrades/0/maxPurchasesPerStage", 101));
        f.add(fault("upgrade train.demo episodes must be in 1..maxEpisodesPerJob", "upgrades/0/episodes", null));
        f.add(fault("upgrade train.demo episodes must be in 1..maxEpisodesPerJob", "upgrades/0/episodes", 0));
        f.add(fault("upgrade train.demo episodes must be in 1..maxEpisodesPerJob", "upgrades/0/episodes", 121));
        f.add(fault("upgrade train.demo is a training pack and has no observation key", "upgrades/0/observationKey", "wall_ahead"));
        f.add(fault("upgrade sensor.hazard_ahead names an unknown observation key", "upgrades/5/observationKey", null));
        f.add(fault("upgrade sensor.hazard_ahead must name a non-base observation key", "upgrades/5/observationKey", "wall_ahead"));
        f.add(fault("upgrade sensor.hazard_ahead is a sensor and has no episodes", "upgrades/5/episodes", 5));
        f.add(fault("upgrade train.demo has no kind", "upgrades/0/kind", null));
        // strategies
        f.add(fault("strategies is required", "strategies", null));
        f.add(fault("strategies holds an entry without a strategy", "strategies/0", null));
        f.add(fault("strategies holds an entry without a strategy", "strategies/0/strategy", null));
        f.add(fault("duplicate profile of strategy EXPLORER", "strategies/1/strategy", "EXPLORER"));
        f.add(fault("strategy EXPLORER title is required", "strategies/0/title", ""));
        f.add(fault("strategy EXPLORER description is longer than 300", "strategies/0/description", "d".repeat(301)));
        f.add(fault("strategy EXPLORER needs 0 <= epsilonEnd <= epsilonStart <= 1", "strategies/0/epsilonStart", 1.5));
        f.add(fault("strategy EXPLORER needs 0 <= epsilonEnd <= epsilonStart <= 1", "strategies/0/epsilonEnd", -0.1));
        f.add(fault("strategy EXPLORER needs 0 <= epsilonEnd <= epsilonStart <= 1", "strategies/0/epsilonStart", 0.1));
        f.add(fault("strategy EXPLORER epsilonDecayFraction must be in 0..1", "strategies/0/epsilonDecayFraction", 1.5));
        f.add(fault("strategy EXPLORER epsilonDecayFraction must be in 0..1", "strategies/0/epsilonDecayFraction", -0.1));
        f.add(fault("strategy EXPLORER multipliers must be >= 0", "strategies/0/collisionMultiplier", -1));
        f.add(fault("strategy EXPLORER multipliers must be >= 0", "strategies/0/dangerMultiplier", -1));
        f.add(fault("strategy EXPLORER multipliers must be >= 0", "strategies/0/bonusMultiplier", -1));
        // levels
        f.add(fault("levels must hold 2..5 entries", "levels", null));
        f.add(fault("levels holds a null entry", "levels/0", null));
        f.add(fault("level 1 must have stageNo 1", "levels/0/stageNo", 2));
        f.add(fault("level 1 name is required", "levels/0/name", ""));
        f.add(fault("level 1 maxAttempts must be in 1..3", "levels/0/maxAttempts", 0));
        f.add(fault("level 1 tickLimit must be in 1..500", "levels/0/tickLimit", 0));
        f.add(fault("level 1 tickLimit must be in 1..500", "levels/0/tickLimit", 501));
        f.add(fault("level 1 tickIntervalMs must be in 50..2000", "levels/0/tickIntervalMs", 2001));
        f.add(fault("level 1 challengeSeed must be in 0..2^53-1", "levels/0/challengeSeed", -1));
        f.add(fault("level 1 baseObservationKeys must hold 1..16 entries", "levels/0/baseObservationKeys", null));
        f.add(fault("level 1 baseObservationKeys must hold 1..16 entries", "levels/0/baseObservationKeys", List.of()));
        f.add(fault("level 1 baseObservationKeys must hold 1..16 entries", "levels/0/baseObservationKeys",
                many(17, i -> "wall_ahead")));
        f.add(fault("level 1 base observation key is unknown: nope", "levels/0/baseObservationKeys", List.of("nope")));
        f.add(fault("level 1 base observation key is not a base key: hazard_ahead", "levels/0/baseObservationKeys",
                List.of("hazard_ahead")));
        f.add(fault("level 1 duplicate base observation key wall_ahead", "levels/0/baseObservationKeys",
                List.of("wall_ahead", "goal_ahead", "wall_ahead")));
        f.add(fault("level 1 baseObservationKeys must follow the order of observations: wall_ahead", "levels/0/baseObservationKeys",
                List.of("goal_ahead", "wall_ahead", "goal_left", "goal_right")));
        f.add(fault("level 1 allowedArchitectures must hold 1..8 entries", "levels/0/allowedArchitectures", null));
        f.add(fault("level 1 allowedArchitectures must hold 1..8 entries", "levels/0/allowedArchitectures", List.of()));
        f.add(fault("level 1 allowedArchitectures must hold 1..8 entries", "levels/0/allowedArchitectures",
                many(9, i -> List.of(2))));
        f.add(fault("level 1 architecture must hold at most 4 layer sizes", "levels/0/allowedArchitectures",
                List.of(List.of(1, 1, 1, 1, 1))));
        f.add(fault("level 1 architecture layer sizes must be in 1..16", "levels/0/allowedArchitectures", List.of(List.of(0))));
        f.add(fault("level 1 architecture layer sizes must be in 1..16", "levels/0/allowedArchitectures", List.of(List.of(17))));
        f.add(fault("level 1 architecture layer sizes must be in 1..16", "levels/0/allowedArchitectures",
                List.of(java.util.Arrays.asList((Object) null))));
        f.add(fault("level 1 defaultArchitecture must be one of allowedArchitectures", "levels/0/defaultArchitecture", List.of(5)));
        f.add(fault("level 1 defaultArchitecture must hold at most 4 layer sizes", "levels/0/defaultArchitecture", null));
        f.add(fault("level 1 editableWeightSelectors is required", "levels/0/editableWeightSelectors", null));
        f.add(fault("level 1 has a malformed weight selector: x:1", "levels/0/editableWeightSelectors", List.of("x:1")));
        f.add(fault("level 1 has a malformed weight selector: null", "levels/0/editableWeightSelectors",
                java.util.Arrays.asList((Object) null)));
        f.add(fault("level 1 availableUpgradeKeys is required", "levels/0/availableUpgradeKeys", null));
        f.add(fault("level 1 lists an unknown upgrade ghost", "levels/0/availableUpgradeKeys", List.of("ghost")));
        f.add(fault("level 1 lists upgrade train.small that is not sold at this stage", "levels/0/availableUpgradeKeys",
                List.of("train.small")));
        f.add(fault("level 1 allowedStrategies must not be empty", "levels/0/allowedStrategies", null));
        f.add(fault("level 1 allowedStrategies must not be empty", "levels/0/allowedStrategies", List.of()));
        // reward policy
        f.add(fault("rewardPolicy.outcomes is required", "rewardPolicy", null));
        f.add(fault("rewardPolicy.outcomes is required", "rewardPolicy/outcomes", null));
        f.add(fault("reward outcome key is required", "rewardPolicy/outcomes/0", null));
        f.add(fault("reward outcome key is required", "rewardPolicy/outcomes/0/key", " "));
        f.add(fault("duplicate reward outcome GOAL", "rewardPolicy/outcomes/1/key", "GOAL"));
        f.add(fault("reward outcome GOAL has no category", "rewardPolicy/outcomes/0/category", null));
        // scoring
        f.add(fault("scoringPolicy is required", "scoringPolicy", null));
        f.add(fault("scoring penalties must be in 0..100", "scoringPolicy/collisionPenalty", -1));
        f.add(fault("scoring penalties must be in 0..100", "scoringPolicy/dangerPenalty", 101));
        f.add(fault("scoring weights must be in 0..1", "scoringPolicy/qualityWeight", 1.5, "scoringPolicy/speedWeight", -0.5));
        f.add(fault("scoring weights must be in 0..1", "scoringPolicy/qualityWeight", -0.5, "scoringPolicy/speedWeight", 1.5));
        f.add(fault("scoring weights must be in 0..1", "scoringPolicy/speedWeight", 1.5));
        f.add(fault("scoring weights must be in 0..1", "scoringPolicy/speedWeight", -0.5));
        // economy
        f.add(fault("economy is required", "economy", null));
        f.add(fault("economy values must be >= 0", "economy/startBudget", -1));
        f.add(fault("economy values must be >= 0", "economy/attemptParticipationGrant", -1));
        f.add(fault("economy values must be >= 0", "economy/firstSuccessGrant", -1));
        f.add(fault("economy values must be >= 0", "economy/personalBestGrant", -1));
        f.add(fault("economy values must be >= 0", "economy/bonusGrant", -1));
        // training defaults
        f.add(fault("trainingDefaults is required", "trainingDefaults", null));
        f.add(fault("trainingDefaults.algorithmKey is required", "trainingDefaults/algorithmKey", null));
        f.add(fault("trainingDefaults.algorithmKey is required", "trainingDefaults/algorithmKey", " "));
        f.add(fault("trainingDefaults.learningRate must be > 0", "trainingDefaults/learningRate", 0));
        f.add(fault("trainingDefaults.gamma must be in 0..1", "trainingDefaults/gamma", 1.5));
        f.add(fault("trainingDefaults.gamma must be in 0..1", "trainingDefaults/gamma", -0.1));
        f.add(fault("trainingDefaults.replayCapacity must be >= 1", "trainingDefaults/replayCapacity", 0));
        f.add(fault("trainingDefaults.batchSize must be in 1..replayCapacity", "trainingDefaults/batchSize", 0));
        f.add(fault("trainingDefaults.batchSize must be in 1..replayCapacity", "trainingDefaults/batchSize", 3000));
        f.add(fault("trainingDefaults.targetSyncEvery must be >= 1", "trainingDefaults/targetSyncEvery", 0));
        f.add(fault("trainingDefaults.learnStartTransitions must be >= 1", "trainingDefaults/learnStartTransitions", 0));
        f.add(fault("trainingDefaults.huberDelta must be > 0", "trainingDefaults/huberDelta", 0));
        f.add(fault("trainingDefaults needs 0 < initWeightRange <= parameterClip", "trainingDefaults/initWeightRange", 0));
        f.add(fault("trainingDefaults needs 0 < initWeightRange <= parameterClip", "trainingDefaults/initWeightRange", 2));
        f.add(fault("trainingDefaults.randomStartEvery must be >= 0", "trainingDefaults/randomStartEvery", -1));
        return f;
    }

    /** The contract JSON as a tree of maps and lists, edited in place and read back as a manifest. */
    private static WorldManifest edited(Fault fault) throws IOException {
        JsonMapper mapper = JsonMapper.builder().build();
        Map<String, Object> root;
        try (InputStream json = ManifestValidatorTest.class.getResourceAsStream("/worlds/robotics-1.1.0-manifest.json")) {
            root = mapper.readValue(new String(json.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8),
                    new TypeReference<LinkedHashMap<String, Object>>() {});
        }
        for (int i = 0; i < fault.edits().length; i += 2) {
            String[] path = ((String) fault.edits()[i]).split("/");
            Object node = root;
            for (int p = 0; p < path.length - 1; p++) {
                node = child(node, path[p]);
            }
            String last = path[path.length - 1];
            if (node instanceof List<?> list) {
                @SuppressWarnings("unchecked")
                List<Object> mutable = (List<Object>) list;
                mutable.set(Integer.parseInt(last), fault.edits()[i + 1]);
            } else {
                @SuppressWarnings("unchecked")
                Map<String, Object> map = (Map<String, Object>) node;
                map.put(last, fault.edits()[i + 1]);
            }
        }
        return mapper.readValue(mapper.writeValueAsString(root), WorldManifest.class);
    }

    private static Object child(Object node, String segment) {
        if (node instanceof List<?> list) {
            return list.get(Integer.parseInt(segment));
        }
        return ((Map<?, ?>) node).get(segment);
    }

    @Test
    @DisplayName("V03 T61 every single broken field of the manifest yields its own violation text; a manifest with a cta and a null manifest are handled")
    void violations_namedForEveryBrokenField() throws IOException {
        for (Fault fault : faults()) {
            String joined = joined(edited(fault));

            assertThat(joined).as("fault %s %s", fault.expected(), java.util.Arrays.toString(fault.edits())).contains(fault.expected());
        }

        WorldManifest withCta = ManifestBuilder.from(robotics).build();
        ManifestBuilder builder = ManifestBuilder.from(withCta);
        builder.cta = new CtaConfig("Learn more", "Visit the course page.", "https://example.org/course");
        assertThat(joined(builder.build())).isEmpty();

        // R1-I1, R1-I2: the upper or lower ends of the contract ranges are valid
        TrainingDefaults d = robotics.trainingDefaults();
        ManifestBuilder edges = ManifestBuilder.from(robotics);
        edges.trainingDefaults = new TrainingDefaults(d.algorithmKey(), d.learningRate(), d.gamma(), d.replayCapacity(),
                d.batchSize(), d.targetSyncEvery(), d.learnStartTransitions(), d.huberDelta(), d.parameterClip(),
                d.initWeightRange(), 0);
        List<UpgradeDefinition> upgrades = new ArrayList<>(robotics.upgrades());
        UpgradeDefinition demo = upgrades.get(0);
        upgrades.set(0, new UpgradeDefinition(demo.key(), demo.kind(), demo.title(), "d".repeat(300), 100_000,
                demo.stages(), demo.episodes(), demo.observationKey(), 100));
        upgrades.add(new UpgradeDefinition("t" + "x".repeat(79), UpgradeKind.TRAINING_PACK, "Pack", "Pack.", 1,
                List.of(1), 5, null, null));
        while (upgrades.size() < 32) {
            upgrades.add(new UpgradeDefinition("train.extra" + upgrades.size(), UpgradeKind.TRAINING_PACK, "Pack", "Pack.", 1,
                    List.of(1), 5, null, null));
        }
        edges.upgrades = upgrades;
        assertThat(joined(edges.build())).isEmpty();

        assertThat(ManifestValidator.violations(null)).containsExactly("manifest is null");
        // red when a check is removed from the validator: its fault case no longer names the violation;
        // red when randomStartEvery must be >= 1 again, or an upper bound is one lower than the REST contract (R1-I1, R1-I2)
    }
}
