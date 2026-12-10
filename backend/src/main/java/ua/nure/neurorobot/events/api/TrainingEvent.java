package ua.nure.neurorobot.events.api;

/** Events about training jobs. */
public sealed interface TrainingEvent extends DomainEvent permits TrainingStarted, TrainingFinished {}
