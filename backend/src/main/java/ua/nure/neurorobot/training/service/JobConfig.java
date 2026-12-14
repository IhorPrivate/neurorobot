package ua.nure.neurorobot.training.service;

import ua.nure.neurorobot.ai.TrainingConfig;

/**
 * The JSON stored in {@code training_jobs.config}.
 *
 * @param schemaVersion version of this layout (1)
 * @param algorithmKey  key of the {@code LearningAlgorithm} that runs the job
 * @param training      the trainer's configuration for the whole job
 * @param spentMs       milliseconds of the time budget used by earlier runs of the job (pauses and queue waits excluded)
 */
public record JobConfig(int schemaVersion, String algorithmKey, TrainingConfig training, long spentMs) {}
