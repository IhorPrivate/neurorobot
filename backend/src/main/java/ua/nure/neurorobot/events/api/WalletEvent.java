package ua.nure.neurorobot.events.api;

/** Events about currency. */
public sealed interface WalletEvent extends DomainEvent permits WalletChanged, UpgradePurchased {}
