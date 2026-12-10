package ua.nure.neurorobot.worlds.sdk;

import java.util.List;

/**
 * One level (stage) of a world.
 *
 * @param stageNo                 1-based stage number
 * @param name                    display name ("Architect", "Trainer")
 * @param maxAttempts             scored attempts allowed, at most 3
 * @param tickLimit               a run or training episode ends as failed after this many ticks
 * @param tickIntervalMs          server pace of a scored run
 * @param baseObservationKeys     inputs of a model before any SENSOR upgrade
 * @param allowedArchitectures    allowed hidden-layer lists; an empty inner list is the direct model
 * @param defaultArchitecture     hidden layers of the model created at join (stage 1) 
 * @param editableWeightSelectors selectors of parameters a player may patch by hand: {@code w:<layer>:<to>:<from>}
 *                                and {@code b:<layer>:<index>}, each part a number or {@code *}; empty: no manual edits
 * @param availableUpgradeKeys    shop items sold at this stage
 * @param allowedStrategies       strategies selectable at this stage
 * @param challengeSeed           seed of the scored variant of this level, 0 .. 2^53-1
 */
public record LevelDefinition(
        int stageNo,
        String name,
        int maxAttempts,
        int tickLimit,
        int tickIntervalMs,
        List<String> baseObservationKeys,
        List<List<Integer>> allowedArchitectures,
        List<Integer> defaultArchitecture,
        List<String> editableWeightSelectors,
        List<String> availableUpgradeKeys,
        List<TrainingStrategy> allowedStrategies,
        long challengeSeed) {}
