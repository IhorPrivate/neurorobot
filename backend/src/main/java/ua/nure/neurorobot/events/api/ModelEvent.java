package ua.nure.neurorobot.events.api;

/** Events about model versions. */
public sealed interface ModelEvent extends DomainEvent permits ModelVersionCreated {}
