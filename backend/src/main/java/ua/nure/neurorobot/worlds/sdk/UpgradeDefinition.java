package ua.nure.neurorobot.worlds.sdk;

import java.util.List;

/**
 * One shop item.
 *
 * @param key                  stable identifier, for example {@code train.small}
 * @param kind                 TRAINING_PACK or SENSOR
 * @param title                display name
 * @param description          honest effect, no promise of improvement
 * @param price                currency, 0 for a free item
 * @param stages               stages at which the item is sold
 * @param episodes             TRAINING_PACK: episodes of the job; otherwise null
 * @param observationKey       SENSOR: the input it adds; otherwise null
 * @param maxPurchasesPerStage limit per participant and stage, null for no limit (a SENSOR is always once per participant)
 */
public record UpgradeDefinition(
        String key,
        UpgradeKind kind,
        String title,
        String description,
        int price,
        List<Integer> stages,
        Integer episodes,
        String observationKey,
        Integer maxPurchasesPerStage) {}
