package ua.nure.neurorobot.events.api;

/** Events about scored attempts. */
public sealed interface AttemptEvent extends DomainEvent permits AttemptStarted, AttemptFinished {}
