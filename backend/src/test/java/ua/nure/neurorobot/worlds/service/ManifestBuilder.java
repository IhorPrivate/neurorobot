package ua.nure.neurorobot.worlds.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import ua.nure.neurorobot.worlds.sdk.ActionKey;
import ua.nure.neurorobot.worlds.sdk.CtaConfig;
import ua.nure.neurorobot.worlds.sdk.EconomyPolicy;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.ObservationKey;
import ua.nure.neurorobot.worlds.sdk.RewardPolicy;
import ua.nure.neurorobot.worlds.sdk.ScoringPolicy;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.TrainingDefaults;
import ua.nure.neurorobot.worlds.sdk.TrainingLimits;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;
import ua.nure.neurorobot.worlds.sdk.WorldType;

/** Test helper: a mutable copy of a manifest, so a test changes one field and builds a new record. */
final class ManifestBuilder {

    String key;
    String version;
    String title;
    String description;
    WorldType type;
    List<ObservationKey> observations;
    List<ActionKey> actions;
    List<LevelDefinition> levels;
    RewardPolicy rewardPolicy;
    ScoringPolicy scoringPolicy;
    List<StrategyProfile> strategies;
    EconomyPolicy economy;
    List<UpgradeDefinition> upgrades;
    TrainingDefaults trainingDefaults;
    TrainingLimits trainingLimits;
    double weightStep;
    List<String> presenterNotes;
    CtaConfig cta;
    Map<String, String> assets;

    private ManifestBuilder() {}

    static ManifestBuilder from(WorldManifest m) {
        ManifestBuilder b = new ManifestBuilder();
        b.key = m.key();
        b.version = m.version();
        b.title = m.title();
        b.description = m.description();
        b.type = m.type();
        b.observations = m.observations();
        b.actions = m.actions();
        b.levels = m.levels();
        b.rewardPolicy = m.rewardPolicy();
        b.scoringPolicy = m.scoringPolicy();
        b.strategies = m.strategies();
        b.economy = m.economy();
        b.upgrades = m.upgrades();
        b.trainingDefaults = m.trainingDefaults();
        b.trainingLimits = m.trainingLimits();
        b.weightStep = m.weightStep();
        b.presenterNotes = m.presenterNotes();
        b.cta = m.cta();
        b.assets = m.assets();
        return b;
    }

    WorldManifest build() {
        return new WorldManifest(key, version, title, description, type, observations, actions, levels, rewardPolicy,
                scoringPolicy, strategies, economy, upgrades, trainingDefaults, trainingLimits, weightStep, presenterNotes,
                cta, assets);
    }

    /** A level with the given limits; every other component is kept. */
    static LevelDefinition level(LevelDefinition l, int maxAttempts, int tickIntervalMs, long challengeSeed) {
        return new LevelDefinition(l.stageNo(), l.name(), maxAttempts, l.tickLimit(), tickIntervalMs,
                l.baseObservationKeys(), l.allowedArchitectures(), l.defaultArchitecture(), l.editableWeightSelectors(),
                l.availableUpgradeKeys(), l.allowedStrategies(), challengeSeed);
    }

    /** The base manifest with the first level replaced; the other levels are kept. */
    ManifestBuilder firstLevel(LevelDefinition replacement) {
        List<LevelDefinition> changed = new ArrayList<>(levels);
        changed.set(0, replacement);
        levels = changed;
        return this;
    }
}
