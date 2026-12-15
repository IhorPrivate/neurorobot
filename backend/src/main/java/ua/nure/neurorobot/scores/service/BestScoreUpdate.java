package ua.nure.neurorobot.scores.service;

/** What a settled attempt changed. */
public record BestScoreUpdate(boolean firstSuccessOfStage, boolean newBest, boolean improvedPreviousBest) {}
