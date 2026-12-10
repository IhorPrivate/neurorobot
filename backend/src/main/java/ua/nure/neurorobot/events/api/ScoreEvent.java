package ua.nure.neurorobot.events.api;

/** Events about the rating. */
public sealed interface ScoreEvent extends DomainEvent permits LeaderboardChanged {}
