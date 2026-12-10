package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** A shop item was bought. */
public record UpgradePurchased(UUID sessionId, UUID participantId, UUID purchaseId, String upgradeKey, int price, Instant occurredAt)
        implements WalletEvent {}
