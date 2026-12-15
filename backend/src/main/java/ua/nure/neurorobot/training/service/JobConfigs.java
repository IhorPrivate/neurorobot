package ua.nure.neurorobot.training.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.TrainingConfig;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.TrainingDefaults;
import ua.nure.neurorobot.worlds.sdk.TrainingLimits;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** Builds and converts {@link JobConfig}; pure functions. */
public final class JobConfigs {

    private static final int SCHEMA_VERSION = 1;

    private JobConfigs() {
    }

    /**
     * The configuration of a new job: defaults and limits of the manifest, exploration of the strategy, the level's tick limit.
     *
     * @param manifest the world manifest
     * @param level    the stage the job trains on
     * @param strategy the chosen strategy
     * @param episodes episodes of the job (already capped by the world's limit)
     * @return a config with schema version 1 and {@code spentMs} 0
     */
    public static JobConfig build(WorldManifest manifest, LevelDefinition level, StrategyProfile strategy, int episodes) {
        TrainingDefaults defaults = manifest.trainingDefaults();
        TrainingLimits limits = manifest.trainingLimits();
        TrainingConfig training = new TrainingConfig(
                episodes,
                level.tickLimit(),
                defaults.learningRate(),
                defaults.gamma(),
                strategy.epsilonStart(),
                strategy.epsilonEnd(),
                strategy.epsilonDecayFraction(),
                defaults.replayCapacity(),
                defaults.batchSize(),
                defaults.targetSyncEvery(),
                defaults.learnStartTransitions(),
                defaults.huberDelta(),
                defaults.parameterClip(),
                defaults.randomStartEvery(),
                limits.checkpointEveryEpisodes(),
                limits.timeLimitMs());
        return new JobConfig(SCHEMA_VERSION, defaults.algorithmKey(), training, 0L);
    }

    /**
     * The profile of a strategy in a manifest.
     *
     * @throws IllegalArgumentException when the manifest has no profile for the strategy
     */
    public static StrategyProfile strategy(WorldManifest manifest, TrainingStrategy strategy) {
        return manifest.strategies().stream()
                .filter(profile -> profile.strategy() == strategy)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("the world has no strategy " + strategy));
    }

    /** The config as the JSON stored in the job row. */
    public static JsonNode toJson(JobConfig config, JsonMapper mapper) {
        return mapper.valueToTree(config);
    }

    /** The config read back from the job row. */
    public static JobConfig fromJson(JsonNode json, JsonMapper mapper) {
        return mapper.treeToValue(json, JobConfig.class);
    }

    /** A copy with another {@code spentMs}. */
    public static JobConfig withSpentMs(JobConfig config, long spentMs) {
        return new JobConfig(config.schemaVersion(), config.algorithmKey(), config.training(), spentMs);
    }

    /** A copy of the trainer config with another time limit (the remaining budget of a resumed job). */
    public static TrainingConfig withTimeLimit(TrainingConfig config, long timeLimitMs) {
        return new TrainingConfig(config.episodes(), config.maxStepsPerEpisode(), config.learningRate(), config.gamma(),
                config.epsilonStart(), config.epsilonEnd(), config.epsilonDecayFraction(), config.replayCapacity(),
                config.batchSize(), config.targetSyncEvery(), config.learnStartTransitions(), config.huberDelta(),
                config.parameterClip(), config.randomStartEvery(), config.checkpointEveryEpisodes(), timeLimitMs);
    }
}
