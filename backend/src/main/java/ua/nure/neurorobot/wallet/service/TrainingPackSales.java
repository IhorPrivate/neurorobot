package ua.nure.neurorobot.wallet.service;

import java.util.UUID;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;

/** Sales of training packs, used by {@code training} inside the startTraining command. */
public interface TrainingPackSales {

    /**
     * Checks the catalogue, the stage and the per-stage limit, charges the price and records the purchase.
     *
     * @throws ua.nure.neurorobot.infra.error.ApiException PACK_NOT_AVAILABLE, PACK_LIMIT_REACHED, INSUFFICIENT_BALANCE
     */
    PackPurchase buy(PlayerContext context, String packKey, UUID commandId);

    /** Returns the price of a failed job (reason REFUND, key {@code refund:<jobId>}); null when the price was 0. */
    WalletTransactionDto refund(UUID participantId, UUID trainingJobId, int amount);
}
