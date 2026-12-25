package ua.nure.neurorobot.wallet.service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.service.ModelCommands;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.participants.service.PlayerCommand;
import ua.nure.neurorobot.participants.service.PlayerCommandExecutor;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.sessions.service.GuardResult;
import ua.nure.neurorobot.sessions.service.SessionLevels;
import ua.nure.neurorobot.sessions.service.SessionStateMachine;
import ua.nure.neurorobot.wallet.dto.PurchaseDto;
import ua.nure.neurorobot.wallet.dto.PurchaseRequest;
import ua.nure.neurorobot.wallet.dto.PurchaseResponse;
import ua.nure.neurorobot.wallet.dto.ShopCatalogueResponse;
import ua.nure.neurorobot.wallet.dto.ShopItemDto;
import ua.nure.neurorobot.wallet.dto.WalletHistoryResponse;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;
import ua.nure.neurorobot.wallet.model.Purchase;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;

/**
 * Shop routes of a participant. The catalogue comes only from the world manifest; a sensor purchase is a player
 * command run by the pipeline of {@code participants}, which owns the transaction, the replay and the state version.
 */
@Service
public class DefaultShopService implements ShopService {

    private static final String PURCHASE_COMMAND = "PURCHASE_UPGRADE";
    private static final String SENSOR_ONCE_CONSTRAINT = "uq_sensor_once";

    private final PlayerCommandExecutor executor;
    private final ParticipantDirectory directory;
    private final SessionStateMachine stateMachine;
    private final WalletCatalogue catalogue;
    private final PurchaseBook book;
    private final LedgerWalletService ledger;
    private final ModelCommands modelCommands;

    /**
     * @param executor     player command pipeline
     * @param directory    reads the participant context
     * @param stateMachine session guards
     * @param catalogue    world shop
     * @param book         purchases
     * @param ledger       the ledger
     * @param modelCommands applies a bought sensor to the model
     */
    public DefaultShopService(PlayerCommandExecutor executor, ParticipantDirectory directory, SessionStateMachine stateMachine,
            WalletCatalogue catalogue, PurchaseBook book, LedgerWalletService ledger, ModelCommands modelCommands) {
        this.executor = executor;
        this.directory = directory;
        this.stateMachine = stateMachine;
        this.catalogue = catalogue;
        this.book = book;
        this.ledger = ledger;
        this.modelCommands = modelCommands;
    }

    @Override
    @Transactional(readOnly = true)
    public ShopCatalogueResponse getShopCatalogue(UUID participantId) {
        PlayerContext context = directory.context(participantId);
        int stage = context.activity().stage();
        Set<String> soldNow = SessionLevels.isOver(context.session().status())
                ? catalogue.catalogue(context.worldKey(), context.worldVersion()).stream().map(UpgradeDefinition::key).collect(java.util.stream.Collectors.toSet()) // SABOTAGE B17
                : catalogue.soldKeysAt(context.worldKey(), context.worldVersion(), stage);
        Set<String> ownedSensors = new HashSet<>();
        for (Purchase purchase : book.all(participantId)) {
            if (purchase.getKind() == UpgradeKind.SENSOR) {
                ownedSensors.add(purchase.getUpgradeKey());
            }
        }
        List<ShopItemDto> items = catalogue.catalogue(context.worldKey(), context.worldVersion()).stream()
                .map(item -> toItem(participantId, stage, item, soldNow, ownedSensors))
                .toList();
        return new ShopCatalogueResponse(stage, context.walletBalance(), items);
    }

    @Override
    public CommandOutcome<PurchaseResponse> purchaseUpgrade(UUID participantId, PurchaseRequest request) {
        PlayerCommand command = new PlayerCommand(participantId, request.commandId(), request.expectedStateVersion(),
                PURCHASE_COMMAND, request, 200);
        try {
            return executor.execute(command, PurchaseResponse.class, context -> purchase(context, request));
        } catch (DataIntegrityViolationException e) {
            if (namesSensorOnce(e)) {
                throw new ApiException(ProblemCode.UPGRADE_ALREADY_OWNED, "This sensor is already owned.");
            }
            throw e;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public WalletHistoryResponse getWalletHistory(UUID participantId) {
        return new WalletHistoryResponse(ledger.balance(participantId), ledger.history(participantId));
    }

    private PurchaseResponse purchase(PlayerContext context, PurchaseRequest request) {
        GuardResult guard = stateMachine.canBuy(context.session(), context.activity());
        if (!guard.allowed()) {
            throw new ApiException(ProblemCode.valueOf(guard.reason().name()), "Buying is not allowed now: " + guard.reason() + ".");
        }
        UUID participantId = context.participantId();
        int stage = context.activity().stage();
        UpgradeDefinition item = catalogue.soldAt(context.worldKey(), context.worldVersion(), stage, request.upgradeKey())
                .filter(found -> found.kind() == UpgradeKind.SENSOR)
                .orElseThrow(() -> new ApiException(ProblemCode.UPGRADE_NOT_AVAILABLE, "This upgrade is not sold now."));
        if (book.ownsSensor(participantId, item.key())) {
            throw new ApiException(ProblemCode.UPGRADE_ALREADY_OWNED, "This sensor is already owned.");
        }
        if (item.price() > context.walletBalance()) {
            throw new ApiException(ProblemCode.INSUFFICIENT_BALANCE, "The balance does not cover the price.");
        }
        UUID purchaseId = UUID.randomUUID();
        String key = "purchase:" + request.commandId();
        WalletTransactionDto charge = null;
        int balance = context.walletBalance();
        if (item.price() > 0) {
            charge = ledger.write(context.sessionId(), participantId, -item.price(), WalletReason.UPGRADE_PURCHASE,
                    WalletSourceType.PURCHASE, purchaseId, key).transaction();
            balance = charge.balanceAfter();
        }
        ModelDto model = modelCommands.extendObservations(participantId, List.of(item.observationKey()));
        PurchaseDto purchase = book.record(purchaseId, context.sessionId(), participantId, stage, item, charge, model.id(),
                request.params(), key);
        return new PurchaseResponse(context.nextStateVersion(), purchase, balance, model);
    }

    private ShopItemDto toItem(UUID participantId, int stage, UpgradeDefinition item, Set<String> soldNow, Set<String> ownedSensors) {
        int purchasedAtStage = soldNow.contains(item.key()) && stage <= 2 /* SABOTAGE B16 */ ? book.countAtStage(participantId, stage, item.key()) : 0;
        boolean sensor = item.kind() == UpgradeKind.SENSOR;
        ProblemCode reason = null;
        if (sensor && ownedSensors.contains(item.key())) {
            reason = ProblemCode.UPGRADE_ALREADY_OWNED;
        } else if (!soldNow.contains(item.key())) {
            reason = sensor ? ProblemCode.UPGRADE_NOT_AVAILABLE : ProblemCode.PACK_NOT_AVAILABLE;
        } else if (!sensor && item.maxPurchasesPerStage() != null && purchasedAtStage >= item.maxPurchasesPerStage()) {
            reason = ProblemCode.PACK_LIMIT_REACHED;
        }
        return new ShopItemDto(item.key(), item.kind(), item.title(), item.description(), item.price(), item.stages(),
                item.episodes(), item.observationKey(), item.maxPurchasesPerStage(), purchasedAtStage, reason == null, reason);
    }

    private static boolean namesSensorOnce(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause() == cause ? null : cause.getCause()) {
            String message = cause.getMessage();
            if (message != null && message.contains(SENSOR_ONCE_CONSTRAINT)) {
                return true;
            }
        }
        return false;
    }
}
