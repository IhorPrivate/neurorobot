package ua.nure.neurorobot.worlds.sdk;

import java.util.List;
import java.util.Map;

/**
 * Versioned declaration of a world: everything that is a number or a text, nothing that is code.
 * Stored as JSON in {@code world_modules.manifest}; open product values live here, not in code.
 *
 * @param key              stable world identifier
 * @param version          immutable version, MAJOR.MINOR.PATCH
 * @param title            display name
 * @param description      educational goal
 * @param type             renderer family
 * @param observations     every observation key, base and purchasable, in the order worlds report them
 * @param actions          every action key, in output-neuron order
 * @param levels           level definitions, index 0 is stage 1
 * @param rewardPolicy     training rewards
 * @param scoringPolicy    scoring coefficients
 * @param strategies       one profile per training strategy
 * @param economy          currency rules
 * @param upgrades         shop catalogue
 * @param trainingDefaults hyperparameters
 * @param trainingLimits   resource limits of a job
 * @param weightStep       slider step of the weight editor
 * @param presenterNotes   teacher material: examples, moments for a pause
 * @param cta              call to action, may be null
 * @param assets           logical asset name to URL
 */
public record WorldManifest(
        String key,
        String version,
        String title,
        String description,
        WorldType type,
        List<ObservationKey> observations,
        List<ActionKey> actions,
        List<LevelDefinition> levels,
        RewardPolicy rewardPolicy,
        ScoringPolicy scoringPolicy,
        List<StrategyProfile> strategies,
        EconomyPolicy economy,
        List<UpgradeDefinition> upgrades,
        TrainingDefaults trainingDefaults,
        TrainingLimits trainingLimits,
        double weightStep,
        List<String> presenterNotes,
        CtaConfig cta,
        Map<String, String> assets) {}
