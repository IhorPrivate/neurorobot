package ua.nure.neurorobot.training.repository;

import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/**
 * Number of jobs started with one strategy.
 *
 * @param strategy the strategy
 * @param count    jobs of the counted participants that used it
 */
public record StrategyCount(TrainingStrategy strategy, long count) {}
