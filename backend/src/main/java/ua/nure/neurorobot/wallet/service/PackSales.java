package ua.nure.neurorobot.wallet.service;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;
import ua.nure.neurorobot.wallet.model.Purchase;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;

/**
 * Sells training packs inside the {@code startTraining} command of {@code training} and refunds failed jobs.
 * Runs in the command transaction under the participant lock.
 */
@Service
@Transactional
public class PackSales implements TrainingPackSales {

    private static final String KEY_PREFIX = "purchase:";

    private final LedgerWalletService ledger;
    private final PurchaseBook book;
    private final WalletCatalogue catalogue;

    /**
     * @param ledger    the ledger
     * @param book      purchases
     * @param catalogue world shop
     */
    public PackSales(LedgerWalletService ledger, PurchaseBook book, WalletCatalogue catalogue) {
        this.ledger = ledger;
        this.book = book;
        this.catalogue = catalogue;
    }

    @Override
    public PackPurchase buy(PlayerContext context, String packKey, UUID commandId) {
        UUID participantId = context.participantId();
        int stage = context.activity().stage();
        UpgradeDefinition pack = catalogue.soldAt(context.worldKey(), context.worldVersion(), stage, packKey)
                .filter(item -> item.kind() == UpgradeKind.TRAINING_PACK)
                .orElseThrow(() -> new ApiException(ProblemCode.PACK_NOT_AVAILABLE, "The training pack is not sold at this stage."));
        String key = KEY_PREFIX + commandId;
        Optional<Purchase> existing = book.byKey(participantId, key);
        if (existing.isPresent()) {
            return replay(context, pack, existing.get(), key);
        }
        Integer limit = pack.maxPurchasesPerStage();
        if (limit != null && book.countAtStage(participantId, stage, packKey) >= limit) {
            throw new ApiException(ProblemCode.PACK_LIMIT_REACHED, "The limit of this pack at this stage is reached.");
        }
        UUID purchaseId = UUID.randomUUID();
        WalletTransactionDto charge = null;
        int balance = context.walletBalance();
        if (pack.price() > 0) {
            charge = ledger.write(context.sessionId(), participantId, -pack.price(), WalletReason.TRAINING_PURCHASE,
                    WalletSourceType.PURCHASE, purchaseId, key).transaction();
            balance = charge.balanceAfter();
        }
        book.record(purchaseId, context.sessionId(), participantId, stage, pack, charge, null, Map.of(), key);
        return new PackPurchase(purchaseId, pack.key(), pack.episodes(), pack.price(), charge, balance);
    }

    @Override
    public WalletTransactionDto refund(UUID participantId, UUID trainingJobId, int amount) {
        if (amount <= 0) {
            return null;
        }
        return ledger.grant(participantId, amount, WalletReason.REFUND, WalletSourceType.TRAINING_JOB, trainingJobId,
                "refund:" + trainingJobId);
    }

    private PackPurchase replay(PlayerContext context, UpgradeDefinition pack, Purchase existing, String key) {
        WalletTransactionDto charge = ledger.find(context.participantId(), key).orElse(null);
        int balance = charge == null ? context.walletBalance() : charge.balanceAfter();
        return new PackPurchase(existing.getId(), pack.key(), pack.episodes(), existing.getPrice(), charge, balance);
    }
}
