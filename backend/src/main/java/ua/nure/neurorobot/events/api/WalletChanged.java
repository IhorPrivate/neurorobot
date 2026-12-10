package ua.nure.neurorobot.events.api;

import java.time.Instant;
import java.util.UUID;

/** One ledger row was written. {@code reason} is a WalletReason name. */
public record WalletChanged(
        UUID sessionId, UUID participantId, UUID transactionId, int amount, String reason, int balanceAfter, Instant occurredAt)
        implements WalletEvent {}
