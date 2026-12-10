package ua.nure.neurorobot.wallet.service;

import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;

/** The ledger. Every change of a balance is one immutable row; a repeated idempotency key changes nothing. */
public interface WalletService {

    /** Adds currency. Returns the existing transaction when the key was used before. */
    WalletTransactionDto grant(
            UUID participantId, int amount, WalletReason reason, WalletSourceType sourceType, UUID sourceId, String idempotencyKey);

    /**
     * Removes currency.
     *
     * @throws ua.nure.neurorobot.infra.error.ApiException INSUFFICIENT_BALANCE
     */
    WalletTransactionDto spend(
            UUID participantId, int amount, WalletReason reason, WalletSourceType sourceType, UUID sourceId, String idempotencyKey);

    /** Current balance. */
    int balance(UUID participantId);

    /** Transactions, newest first. */
    List<WalletTransactionDto> history(UUID participantId);

    /** Keys of the SENSOR upgrades the participant bought, in manifest order; empty when none. */
    List<String> ownedUpgradeKeys(UUID participantId);
}
