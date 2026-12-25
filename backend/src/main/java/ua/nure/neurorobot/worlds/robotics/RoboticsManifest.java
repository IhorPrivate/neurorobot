package ua.nure.neurorobot.worlds.robotics;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ua.nure.neurorobot.worlds.sdk.ActionKey;
import ua.nure.neurorobot.worlds.sdk.EconomyPolicy;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.ObservationKey;
import ua.nure.neurorobot.worlds.sdk.OutcomeCategory;
import ua.nure.neurorobot.worlds.sdk.OutcomeRule;
import ua.nure.neurorobot.worlds.sdk.RewardPolicy;
import ua.nure.neurorobot.worlds.sdk.ScoringPolicy;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.TrainingDefaults;
import ua.nure.neurorobot.worlds.sdk.TrainingLimits;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;
import ua.nure.neurorobot.worlds.sdk.WorldType;

/** The manifest of robotics 1.1.0, field by field as contract section 17 (English texts). */
final class RoboticsManifest {

    private static final List<String> BASE_KEYS = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right");

    private RoboticsManifest() {}

    /** Builds the manifest. */
    static WorldManifest create() {
        List<ObservationKey> observations = List.of(
                new ObservationKey(
                        "wall_ahead",
                        "Wall ahead",
                        "1 when the next cell ahead is a wall or the edge of the map.",
                        0,
                        1,
                        true),
                new ObservationKey(
                        "goal_ahead",
                        "Finish in front",
                        "1 when the finish is somewhere in front of the robot.",
                        0,
                        1,
                        true),
                new ObservationKey(
                        "goal_left",
                        "Finish to the left",
                        "1 when the finish is to the left of the robot.",
                        0,
                        1,
                        true),
                new ObservationKey(
                        "goal_right",
                        "Finish to the right",
                        "1 when the finish is to the right of the robot.",
                        0,
                        1,
                        true),
                new ObservationKey(
                        "hazard_ahead",
                        "Danger ahead",
                        "1 when the next cell ahead is a danger zone.",
                        0,
                        1,
                        false),
                new ObservationKey(
                        "bonus_side",
                        "Bonus beside",
                        "-1 when a bonus lies in the cell to the left, 1 when to the right, 0 when neither.",
                        -1,
                        1,
                        false));
        List<ActionKey> actions = List.of(
                new ActionKey("MOVE_FORWARD", "Forward", "Go one cell straight ahead."),
                new ActionKey("MOVE_LEFT", "Left", "Turn left and go one cell."),
                new ActionKey("MOVE_RIGHT", "Right", "Turn right and go one cell."));
        List<List<Integer>> architectures = List.of(List.of(), List.of(2), List.of(3));
        List<String> laterUpgradeKeys = List.of(
                "train.starter",
                "train.small",
                "train.medium",
                "train.large",
                "sensor.hazard_ahead",
                "sensor.bonus_side");
        List<LevelDefinition> levels = List.of(
                new LevelDefinition(
                        1,
                        "Architect",
                        3,
                        30,
                        400,
                        BASE_KEYS,
                        architectures,
                        List.of(),
                        List.of(),
                        List.of("train.demo"),
                        List.of(TrainingStrategy.EXPLORER),
                        1001L),
                new LevelDefinition(
                        2,
                        "Trainer",
                        3,
                        50,
                        350,
                        BASE_KEYS,
                        architectures,
                        List.of(),
                        List.of("w:*:*:*", "b:*:*"),
                        List.of(
                                "train.small",
                                "train.medium",
                                "train.large",
                                "sensor.hazard_ahead",
                                "sensor.bonus_side"),
                        List.of(
                                TrainingStrategy.EXPLORER,
                                TrainingStrategy.CAUTIOUS,
                                TrainingStrategy.REWARD_SEEKER),
                        2002L),
                new LevelDefinition(
                        3,
                        "Navigator",
                        3,
                        60,
                        300,
                        BASE_KEYS,
                        architectures,
                        List.of(),
                        List.of("w:*:*:*", "b:*:*"),
                        laterUpgradeKeys,
                        List.of(
                                TrainingStrategy.EXPLORER,
                                TrainingStrategy.CAUTIOUS,
                                TrainingStrategy.REWARD_SEEKER),
                        3003L),
                new LevelDefinition(
                        4,
                        "Pathfinder",
                        3,
                        70,
                        300,
                        BASE_KEYS,
                        architectures,
                        List.of(),
                        List.of("w:*:*:*", "b:*:*"),
                        laterUpgradeKeys,
                        List.of(
                                TrainingStrategy.EXPLORER,
                                TrainingStrategy.CAUTIOUS,
                                TrainingStrategy.REWARD_SEEKER),
                        4004L),
                new LevelDefinition(
                        5,
                        "Traveller",
                        3,
                        60,
                        300,
                        BASE_KEYS,
                        architectures,
                        List.of(),
                        List.of("w:*:*:*", "b:*:*"),
                        laterUpgradeKeys,
                        List.of(
                                TrainingStrategy.EXPLORER,
                                TrainingStrategy.CAUTIOUS,
                                TrainingStrategy.REWARD_SEEKER),
                        5005L));
        RewardPolicy rewardPolicy = new RewardPolicy(List.of(
                new OutcomeRule("GOAL", OutcomeCategory.GOAL, 1.0),
                new OutcomeRule("STEP", OutcomeCategory.NEUTRAL, -0.02),
                new OutcomeRule("PROGRESS", OutcomeCategory.NEUTRAL, 0.05),
                new OutcomeRule("REGRESS", OutcomeCategory.NEUTRAL, -0.05),
                new OutcomeRule("COLLISION", OutcomeCategory.COLLISION, -0.3),
                new OutcomeRule("HAZARD", OutcomeCategory.DANGER, -0.3),
                new OutcomeRule("REVISIT", OutcomeCategory.OTHER_MISTAKE, -0.05),
                new OutcomeRule("BONUS", OutcomeCategory.BONUS, 0.2)));
        List<StrategyProfile> strategies = List.of(
                new StrategyProfile(
                        TrainingStrategy.EXPLORER,
                        "Explorer",
                        "Tries random moves more often and for longer. Sees more situations, makes more mistakes"
                                + " while learning.",
                        1.0,
                        0.15,
                        0.8,
                        1.0,
                        1.0,
                        1.0),
                new StrategyProfile(
                        TrainingStrategy.CAUTIOUS,
                        "Cautious",
                        "Collisions and danger zones cost twice as much or more during training. Learns to keep"
                                + " away from risk; the route may get longer.",
                        0.6,
                        0.05,
                        0.5,
                        2.0,
                        2.5,
                        1.0),
                new StrategyProfile(
                        TrainingStrategy.REWARD_SEEKER,
                        "Reward seeker",
                        "Bonus items are worth three times more during training. Learns to pick them up, sometimes"
                                + " at the price of a longer route.",
                        0.6,
                        0.05,
                        0.5,
                        1.0,
                        1.0,
                        3.0));
        String notGuaranteed = " The result is not guaranteed to be better.";
        String weightsStart = " Its weights start at 0, so train or tune the model after buying.";
        List<UpgradeDefinition> upgrades = List.of(
                new UpgradeDefinition(
                        "train.demo",
                        UpgradeKind.TRAINING_PACK,
                        "Demo training",
                        "30 free training episodes." + notGuaranteed,
                        0,
                        List.of(1),
                        30,
                        null,
                        3),
                new UpgradeDefinition(
                        "train.starter",
                        UpgradeKind.TRAINING_PACK,
                        "Starter training",
                        "60 free training episodes, once per level." + notGuaranteed,
                        0,
                        List.of(3, 4, 5),
                        60,
                        null,
                        1),
                new UpgradeDefinition(
                        "train.small",
                        UpgradeKind.TRAINING_PACK,
                        "Short training",
                        "30 training episodes." + notGuaranteed,
                        30,
                        List.of(2, 3, 4, 5),
                        30,
                        null,
                        null),
                new UpgradeDefinition(
                        "train.medium",
                        UpgradeKind.TRAINING_PACK,
                        "Training",
                        "60 training episodes." + notGuaranteed,
                        50,
                        List.of(2, 3, 4, 5),
                        60,
                        null,
                        null),
                new UpgradeDefinition(
                        "train.large",
                        UpgradeKind.TRAINING_PACK,
                        "Long training",
                        "120 training episodes." + notGuaranteed,
                        80,
                        List.of(2, 3, 4, 5),
                        120,
                        null,
                        null),
                new UpgradeDefinition(
                        "sensor.hazard_ahead",
                        UpgradeKind.SENSOR,
                        "Danger sensor",
                        "A new input: is there a danger zone ahead." + weightsStart,
                        40,
                        List.of(2, 3, 4, 5),
                        null,
                        "hazard_ahead",
                        1),
                new UpgradeDefinition(
                        "sensor.bonus_side",
                        UpgradeKind.SENSOR,
                        "Bonus sensor",
                        "A new input: is there a bonus in the cell to the left or right." + weightsStart,
                        30,
                        List.of(2, 3, 4, 5),
                        null,
                        "bonus_side",
                        1));
        List<String> presenterNotes = List.of(
                "Level 1: ask who chose which architecture and compare results. More neurons did not win by"
                        + " themselves.",
                "Pause before level 2: show one pupil's weights and a decision with 'show the math'.",
                "Level 2: a robot without the danger sensor cannot learn to avoid danger zones. Why?",
                "Level 3: a brain trained for one map fails on another. Retrain it and give it the sensor it needs.",
                "Level 4: far from the finish the goal sensors are silent. What does the robot do when it senses"
                        + " nothing? Its biases decide.",
                "Level 5: the robot trains on two practice maps and is scored on a third. Training data against a"
                        + " test: memorising a route does not help.",
                "Three kinds of numbers: training reward teaches the robot, coins buy training, rating points"
                        + " decide the table.");
        return new WorldManifest(
                "robotics",
                "1.1.0",
                "Robotics",
                "A robot finds its way across a map to the finish, avoiding walls and danger zones.",
                WorldType.GRID_NAVIGATION,
                observations,
                actions,
                levels,
                rewardPolicy,
                new ScoringPolicy(10, 6, 3, 0.5, 0.5), // SABOTAGE W20
                strategies,
                new EconomyPolicy(100, 20, 40, 15, 10),
                upgrades,
                new TrainingDefaults("dqn-simple", 0.05, 0.9, 2000, 16, 50, 32, 1.0, 1.0, 0.5, 2),
                new TrainingLimits(120, 20000L, 5, 10),
                0.05,
                presenterNotes,
                null,
                java.util.Collections.unmodifiableMap(new LinkedHashMap<String, String>()));
    }
}
