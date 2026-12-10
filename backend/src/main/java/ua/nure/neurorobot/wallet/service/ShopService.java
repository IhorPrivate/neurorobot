package ua.nure.neurorobot.wallet.service;

import java.util.UUID;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.wallet.dto.PurchaseRequest;
import ua.nure.neurorobot.wallet.dto.PurchaseResponse;
import ua.nure.neurorobot.wallet.dto.ShopCatalogueResponse;
import ua.nure.neurorobot.wallet.dto.WalletHistoryResponse;

/**
 * Shop and wallet routes of a participant (routes of the tag Wallet).
 * Called by the controllers of this module only. Owner: {@code feature/09-wallet-upgrades}.
 */
public interface ShopService {

    /**
     * Shop items of the caller's current stage with availability.
     *
     * @param participantId the caller
     * @return the catalogue and the balance
     */
    ShopCatalogueResponse getShopCatalogue(UUID participantId);

    /**
     * Buys a sensor upgrade; a player command.
     *
     * @param participantId the caller
     * @param request       command id, expected state version and the upgrade
     * @return outcome of the command pipeline
     * @throws ua.nure.neurorobot.infra.error.ApiException INSUFFICIENT_BALANCE, UPGRADE_NOT_AVAILABLE, UPGRADE_ALREADY_OWNED, MODEL_VERSION_LIMIT, STATE_VERSION_CONFLICT, COMMAND_ID_REUSED or a guard reason
     */
    CommandOutcome<PurchaseResponse> purchaseUpgrade(UUID participantId, PurchaseRequest request);

    /**
     * The caller's ledger, newest first.
     *
     * @param participantId the caller
     * @return balance and at most 200 transactions
     */
    WalletHistoryResponse getWalletHistory(UUID participantId);
}
