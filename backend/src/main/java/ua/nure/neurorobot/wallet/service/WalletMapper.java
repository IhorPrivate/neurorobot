package ua.nure.neurorobot.wallet.service;

import ua.nure.neurorobot.wallet.dto.PurchaseDto;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;
import ua.nure.neurorobot.wallet.model.Purchase;
import ua.nure.neurorobot.wallet.model.WalletTransaction;

/** Entity to DTO conversion of this module; entities never leave the service layer. */
final class WalletMapper {

    private WalletMapper() {
    }

    /**
     * Converts a ledger row.
     *
     * @param row the entity
     * @return the DTO
     */
    static WalletTransactionDto toDto(WalletTransaction row) {
        return new WalletTransactionDto(row.getId(), row.getAmount(), row.getBalanceAfter(), row.getReason(),
                row.getSourceType(), row.getSourceId(), row.getCreatedAt());
    }

    /**
     * Converts a purchase row.
     *
     * @param row the entity
     * @return the DTO
     */
    static PurchaseDto toDto(Purchase row) {
        return new PurchaseDto(row.getId(), row.getStageNo(), row.getUpgradeKey(), row.getPrice(),
                row.getWalletTransactionId(), row.getResultingModelId(), row.getCreatedAt());
    }
}
