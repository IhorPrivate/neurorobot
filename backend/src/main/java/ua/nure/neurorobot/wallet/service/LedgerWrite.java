package ua.nure.neurorobot.wallet.service;

import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;

/**
 * Result of one ledger write.
 *
 * @param transaction the ledger row, new or found by its key
 * @param created     true when this call wrote the row, false when the key was used before
 */
record LedgerWrite(WalletTransactionDto transaction, boolean created) {}
