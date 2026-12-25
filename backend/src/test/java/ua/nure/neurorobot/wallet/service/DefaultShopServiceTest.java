package ua.nure.neurorobot.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.IntStream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.events.api.UpgradePurchased;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.models.service.ModelCommands;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.participants.service.PlayerCommand;
import ua.nure.neurorobot.participants.service.PlayerCommandExecutor;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.service.DenialReason;
import ua.nure.neurorobot.sessions.service.GuardResult;
import ua.nure.neurorobot.sessions.service.ParticipantActivity;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.sessions.service.SessionStateMachine;
import ua.nure.neurorobot.wallet.RoboticsShop;
import ua.nure.neurorobot.wallet.dto.PurchaseRequest;
import ua.nure.neurorobot.wallet.dto.PurchaseResponse;
import ua.nure.neurorobot.wallet.dto.ShopCatalogueResponse;
import ua.nure.neurorobot.wallet.dto.ShopItemDto;
import ua.nure.neurorobot.wallet.dto.WalletHistoryResponse;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;
import ua.nure.neurorobot.wallet.model.Purchase;
import ua.nure.neurorobot.wallet.repository.PurchaseRepository;
import ua.nure.neurorobot.worlds.dto.WorldLevelSummaryDto;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;
import ua.nure.neurorobot.worlds.sdk.WorldType;
import ua.nure.neurorobot.worlds.service.WorldConfigService;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/** The shop routes on mocked ports, with a real purchase book over a mocked repository (rows U29 to U41). */
class DefaultShopServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00.123456789Z");
    private static final Instant NOW_MICROS = Instant.parse("2026-12-10T10:00:00.123456Z");

    private final UUID participantId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();

    private PlayerCommandExecutor executor;
    private ParticipantDirectory directory;
    private SessionStateMachine stateMachine;
    private LedgerWalletService ledger;
    private ModelCommands modelCommands;
    private PurchaseRepository purchases;
    private ApplicationEventPublisher events;
    private WorldConfigService worldConfig;
    private DefaultShopService shop;
    private WorldRegistry registry;
    private PlayerContext handlerContext;

    private static WorldSummaryDto world(int levels) {
        return new WorldSummaryDto(RoboticsShop.WORLD_KEY, RoboticsShop.WORLD_VERSION, "Robotics", "d", WorldType.GRID_NAVIGATION,
                IntStream.rangeClosed(1, levels).mapToObj(i -> new WorldLevelSummaryDto(i, "Level " + i)).toList());
    }

    private static final UpgradeDefinition STARTER = new UpgradeDefinition("train.starter", UpgradeKind.TRAINING_PACK,
            "Starter training", "60 free training episodes.", 0, List.of(3, 4, 5), 60, null, 1);

    @BeforeEach
    void setUp() {
        executor = mock(PlayerCommandExecutor.class);
        directory = mock(ParticipantDirectory.class);
        stateMachine = mock(SessionStateMachine.class);
        ledger = mock(LedgerWalletService.class);
        modelCommands = mock(ModelCommands.class);
        purchases = mock(PurchaseRepository.class);
        events = mock(ApplicationEventPublisher.class);
        worldConfig = mock(WorldConfigService.class);
        PurchaseBook book = new PurchaseBook(purchases, events, Clock.fixed(NOW, ZoneOffset.UTC), JsonMapper.builder().build());
        registry = mock(WorldRegistry.class);
        WorldAdapter adapter = RoboticsShop.adapter(RoboticsShop.ECONOMY);
        when(registry.get(anyString(), anyString())).thenReturn(adapter);
        WalletCatalogue catalogue = new WalletCatalogue(registry, worldConfig, mock(SessionQuery.class));
        shop = new DefaultShopService(executor, directory, stateMachine, catalogue, book, ledger, modelCommands);
        when(worldConfig.worldSummary(anyString(), anyString())).thenReturn(world(2));
        when(worldConfig.getAllowedUpgrades(anyString(), anyString(), anyInt())).thenAnswer(invocation -> {
            Integer stage = invocation.getArgument(2);
            return RoboticsShop.soldAt(stage);
        });
        when(purchases.saveAndFlush(any(Purchase.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(stateMachine.canBuy(any(), any())).thenReturn(GuardResult.allow());
        when(executor.execute(any(PlayerCommand.class), eq(PurchaseResponse.class), any())).thenAnswer(invocation -> {
            Function<PlayerContext, PurchaseResponse> handler = invocation.getArgument(2);
            return new CommandOutcome<>(200, handler.apply(handlerContext), false);
        });
    }

    private PlayerContext context(int stage, int balance) {
        return RoboticsShop.context(participantId, sessionId, stage, balance);
    }

    private static ShopItemDto expected(UpgradeDefinition item, int purchased, boolean available, ProblemCode reason) {
        return new ShopItemDto(item.key(), item.kind(), item.title(), item.description(), item.price(), item.stages(),
                item.episodes(), item.observationKey(), item.maxPurchasesPerStage(), purchased, available, reason);
    }

    private static Purchase purchase(String key, UpgradeKind kind, int stage) {
        Purchase purchase = new Purchase();
        purchase.setId(UUID.randomUUID());
        purchase.setUpgradeKey(key);
        purchase.setKind(kind);
        purchase.setStageNo(stage);
        return purchase;
    }

    private PurchaseResponse buy(PlayerContext context, String upgradeKey, UUID commandId) {
        handlerContext = context;
        return shop.purchaseUpgrade(participantId, new PurchaseRequest(commandId, 7L, upgradeKey, Map.of())).body();
    }

    private static void assertProblem(ThrowingCallable call, ProblemCode code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(code));
    }

    private WalletTransactionDto stubCharge(int balanceAfter) {
        WalletTransactionDto charge = new WalletTransactionDto(UUID.randomUUID(), -40, balanceAfter,
                WalletReason.UPGRADE_PURCHASE, WalletSourceType.PURCHASE, null, NOW_MICROS);
        doReturn(new LedgerWrite(charge, true)).when(ledger).write(any(), any(), anyInt(), any(), any(), any(), any());
        return charge;
    }

    private ModelDto stubModel() {
        ModelDto model = new ModelDto(UUID.randomUUID(), 2, null, null, 2, ModelOrigin.UPGRADE, null, null, "sha", NOW_MICROS);
        doReturn(model).when(modelCommands).extendObservations(any(), any());
        return model;
    }

    @Test
    @DisplayName("U29 the catalogue lists every manifest item in order, with the sold ones available")
    void U29_getShopCatalogue_listsTheWholeManifest() {
        // red when the list is filtered to the items sold now
        when(directory.context(participantId)).thenReturn(context(2, 70));

        ShopCatalogueResponse response = shop.getShopCatalogue(participantId);

        assertThat(response.stage()).isEqualTo(2);
        assertThat(response.walletBalance()).isEqualTo(70);
        assertThat(response.items()).containsExactly(
                expected(RoboticsShop.DEMO, 0, false, ProblemCode.PACK_NOT_AVAILABLE),
                expected(RoboticsShop.SMALL, 0, true, null),
                expected(RoboticsShop.MEDIUM, 0, true, null),
                expected(RoboticsShop.LARGE, 0, true, null),
                expected(RoboticsShop.HAZARD, 0, true, null),
                expected(RoboticsShop.BONUS, 0, true, null));
    }

    @Test
    @DisplayName("U30 an owned sensor is unavailable; purchasedAtStage counts this stage only")
    void U30_getShopCatalogue_ownedSensor_isUnavailable() {
        // red when purchases of every stage are counted
        when(directory.context(participantId)).thenReturn(context(2, 70));
        when(purchases.findByParticipantId(participantId)).thenReturn(List.of(
                purchase("sensor.hazard_ahead", UpgradeKind.SENSOR, 2),
                purchase("train.small", UpgradeKind.TRAINING_PACK, 1)));
        when(purchases.countByParticipantIdAndStageNoAndUpgradeKey(participantId, 2, "sensor.hazard_ahead")).thenReturn(1L);
        when(purchases.countByParticipantIdAndStageNoAndUpgradeKey(participantId, 2, "train.small")).thenReturn(2L);
        when(purchases.countByParticipantIdAndStageNoAndUpgradeKey(participantId, 1, "train.small")).thenReturn(7L);

        ShopCatalogueResponse response = shop.getShopCatalogue(participantId);

        assertThat(response.items()).contains(
                expected(RoboticsShop.HAZARD, 1, false, ProblemCode.UPGRADE_ALREADY_OWNED),
                expected(RoboticsShop.SMALL, 2, true, null),
                expected(RoboticsShop.BONUS, 0, true, null));
    }

    @Test
    @DisplayName("U31 a pack at its limit is PACK_LIMIT_REACHED; one below it is available")
    void U31_getShopCatalogue_packLimit_isShown() {
        // red when >= is replaced by >: the pack at the limit stays available
        when(directory.context(participantId)).thenReturn(context(1, 70));
        when(purchases.countByParticipantIdAndStageNoAndUpgradeKey(participantId, 1, "train.demo")).thenReturn(3L, 2L);

        ShopItemDto atLimit = shop.getShopCatalogue(participantId).items().get(0);
        ShopItemDto belowLimit = shop.getShopCatalogue(participantId).items().get(0);

        assertThat(atLimit).isEqualTo(expected(RoboticsShop.DEMO, 3, false, ProblemCode.PACK_LIMIT_REACHED));
        assertThat(belowLimit).isEqualTo(expected(RoboticsShop.DEMO, 2, true, null));
    }

    @Test
    @DisplayName("U32 in the lobby every item is unavailable with the reason of its kind and the worlds are not asked")
    void U32_getShopCatalogue_inTheLobby_everythingIsUnavailable() {
        // red when the worlds are asked for stage 0
        when(directory.context(participantId)).thenReturn(context(0, 100));

        ShopCatalogueResponse response = shop.getShopCatalogue(participantId);

        assertThat(response.stage()).isZero();
        assertThat(response.items()).containsExactly(
                expected(RoboticsShop.DEMO, 0, false, ProblemCode.PACK_NOT_AVAILABLE),
                expected(RoboticsShop.SMALL, 0, false, ProblemCode.PACK_NOT_AVAILABLE),
                expected(RoboticsShop.MEDIUM, 0, false, ProblemCode.PACK_NOT_AVAILABLE),
                expected(RoboticsShop.LARGE, 0, false, ProblemCode.PACK_NOT_AVAILABLE),
                expected(RoboticsShop.HAZARD, 0, false, ProblemCode.UPGRADE_NOT_AVAILABLE),
                expected(RoboticsShop.BONUS, 0, false, ProblemCode.UPGRADE_NOT_AVAILABLE));
        verifyNoInteractions(worldConfig);
        verify(purchases, never()).countByParticipantIdAndStageNoAndUpgradeKey(any(), anyInt(), any());
    }

    @Test
    @DisplayName("U33 purchaseUpgrade runs the PURCHASE_UPGRADE command with the request and returns the outcome unchanged")
    void U33_purchaseUpgrade_passesTheCommandAndKeepsTheReplayFlag() {
        // red when a fresh random command id is passed instead of the request's: receipts would never match
        UUID commandId = UUID.randomUUID();
        PurchaseRequest request = new PurchaseRequest(commandId, 9L, "sensor.hazard_ahead", Map.of());
        CommandOutcome<PurchaseResponse> replayed = new CommandOutcome<>(200, null, true);
        doReturn(replayed).when(executor).execute(any(PlayerCommand.class), eq(PurchaseResponse.class), any());

        CommandOutcome<PurchaseResponse> outcome = shop.purchaseUpgrade(participantId, request);

        assertThat(outcome).isSameAs(replayed);
        assertThat(outcome.replayed()).isTrue();
        ArgumentCaptor<PlayerCommand> command = ArgumentCaptor.forClass(PlayerCommand.class);
        verify(executor).execute(command.capture(), eq(PurchaseResponse.class), any());
        assertThat(command.getValue())
                .isEqualTo(new PlayerCommand(participantId, commandId, 9L, "PURCHASE_UPGRADE", request, 200));
    }

    @ParameterizedTest(name = "U34 {0}")
    @EnumSource(value = DenialReason.class,
            names = {"SESSION_NOT_ACTIVE", "SESSION_PAUSED", "SESSION_FINISHED", "STAGE_NOT_OPEN", "ATTEMPT_RUNNING", "TRAINING_ACTIVE"})
    @DisplayName("U34 each canBuy denial becomes the problem of the same name and nothing is spent")
    void U34_handler_guardDenial_isRaised(DenialReason reason) {
        // red when the guard is skipped: the purchase goes through while paused, finished, busy or locked
        when(stateMachine.canBuy(any(), any())).thenReturn(GuardResult.deny(reason));

        assertProblem(() -> buy(context(2, 100), "sensor.hazard_ahead", UUID.randomUUID()), ProblemCode.valueOf(reason.name()));

        verifyNoInteractions(ledger, modelCommands);
    }

    @Test
    @DisplayName("U35 an unknown key, a pack key and a sensor not sold now are UPGRADE_NOT_AVAILABLE")
    void U35_handler_notASensorSoldNow_isRefused() {
        // red when pack keys are accepted as upgrades
        assertProblem(() -> buy(context(2, 100), "no.such.sensor", UUID.randomUUID()), ProblemCode.UPGRADE_NOT_AVAILABLE);
        assertProblem(() -> buy(context(2, 100), "train.small", UUID.randomUUID()), ProblemCode.UPGRADE_NOT_AVAILABLE);
        assertProblem(() -> buy(context(1, 100), "sensor.hazard_ahead", UUID.randomUUID()), ProblemCode.UPGRADE_NOT_AVAILABLE);

        verifyNoInteractions(ledger, modelCommands);
    }

    @Test
    @DisplayName("U36 an owned sensor is UPGRADE_ALREADY_OWNED and nothing is spent")
    void U36_handler_ownedSensor_isRefused() {
        // red when the owned check is skipped
        when(purchases.existsByParticipantIdAndKindAndUpgradeKey(participantId, UpgradeKind.SENSOR, "sensor.hazard_ahead"))
                .thenReturn(true);

        assertProblem(() -> buy(context(2, 100), "sensor.hazard_ahead", UUID.randomUUID()), ProblemCode.UPGRADE_ALREADY_OWNED);

        verifyNoInteractions(ledger, modelCommands);
    }

    @Test
    @DisplayName("U37 a price of 40 is refused at a balance of 39 and bought at 40")
    void U37_handler_priceAgainstBalance_boundary() {
        // red when > becomes >=: the purchase at exactly 40 is refused
        assertProblem(() -> buy(context(2, 39), "sensor.hazard_ahead", UUID.randomUUID()), ProblemCode.INSUFFICIENT_BALANCE);
        verifyNoInteractions(ledger, modelCommands);

        stubCharge(0);
        stubModel();
        PurchaseResponse response = buy(context(2, 40), "sensor.hazard_ahead", UUID.randomUUID());

        assertThat(response.walletBalance()).isZero();
        assertThat(response.purchase().price()).isEqualTo(40);
    }

    @Test
    @DisplayName("U38 a sensor purchase charges, extends the model, records the row and answers with the next state version")
    void U38_handler_success_buysTheSensor() {
        // red when the response carries the old state version, or the charge, model or row is missing
        UUID commandId = UUID.randomUUID();
        WalletTransactionDto charge = stubCharge(60);
        ModelDto model = stubModel();
        PlayerContext context = context(2, 100);
        handlerContext = context;
        PurchaseRequest request = new PurchaseRequest(commandId, 7L, "sensor.hazard_ahead", Map.of("note", "x"));

        PurchaseResponse response = shop.purchaseUpgrade(participantId, request).body();

        assertThat(response.stateVersion()).isEqualTo(context.nextStateVersion());
        assertThat(response.walletBalance()).isEqualTo(charge.balanceAfter());
        assertThat(response.model()).isSameAs(model);
        ArgumentCaptor<UUID> sourceId = ArgumentCaptor.forClass(UUID.class);
        verify(ledger).write(eq(sessionId), eq(participantId), eq(-40), eq(WalletReason.UPGRADE_PURCHASE),
                eq(WalletSourceType.PURCHASE), sourceId.capture(), eq("purchase:" + commandId));
        verify(modelCommands).extendObservations(participantId, List.of("hazard_ahead"));
        assertThat(response.purchase().id()).isEqualTo(sourceId.getValue());
        assertThat(response.purchase().stageNo()).isEqualTo(2);
        assertThat(response.purchase().upgradeKey()).isEqualTo("sensor.hazard_ahead");
        assertThat(response.purchase().price()).isEqualTo(40);
        assertThat(response.purchase().walletTransactionId()).isEqualTo(charge.id());
        assertThat(response.purchase().resultingModelId()).isEqualTo(model.id());
        assertThat(response.purchase().createdAt()).isEqualTo(NOW_MICROS);
        ArgumentCaptor<Purchase> row = ArgumentCaptor.forClass(Purchase.class);
        verify(purchases).saveAndFlush(row.capture());
        assertThat(row.getValue().getKind()).isEqualTo(UpgradeKind.SENSOR);
        assertThat(row.getValue().getIdempotencyKey()).isEqualTo("purchase:" + commandId);
        assertThat(row.getValue().getParams().has("note")).isTrue();
        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        assertThat(published.getValue()).isEqualTo(new UpgradePurchased(sessionId, participantId, sourceId.getValue(),
                "sensor.hazard_ahead", 40, NOW_MICROS));
    }

    @Test
    @DisplayName("U39 a failing extendObservations propagates and leaves no purchase row and no event")
    void U39_handler_extendObservationsFails_recordsNothing() {
        // red when the failure is caught and the purchase continues without a model
        stubCharge(60);
        doThrow(new IllegalArgumentException("unknown observation key")).when(modelCommands).extendObservations(any(), any());

        assertThatThrownBy(() -> buy(context(2, 100), "sensor.hazard_ahead", UUID.randomUUID()))
                .isInstanceOf(IllegalArgumentException.class);

        verify(purchases, never()).saveAndFlush(any(Purchase.class));
        verifyNoInteractions(events);
    }

    @Test
    @DisplayName("U40 a violation of uq_sensor_once is UPGRADE_ALREADY_OWNED; any other violation is rethrown")
    void U40_purchaseUpgrade_sensorOnceViolation_isNotA500() {
        // red when every violation is rethrown (a 500) or every violation is turned into UPGRADE_ALREADY_OWNED
        PurchaseRequest request = new PurchaseRequest(UUID.randomUUID(), 7L, "sensor.hazard_ahead", Map.of());
        DataIntegrityViolationException direct = new DataIntegrityViolationException("could not execute statement",
                new RuntimeException("ERROR: duplicate key value violates unique constraint \"uq_sensor_once\""));
        DataIntegrityViolationException behindANullMessage = new DataIntegrityViolationException("outer",
                new RuntimeException((String) null, new RuntimeException("violates unique constraint \"uq_sensor_once\"")));
        DataIntegrityViolationException other = new DataIntegrityViolationException(
                "ERROR: duplicate key value violates unique constraint \"purchases_participant_id_idempotency_key_key\"");

        doThrow(direct).when(executor).execute(any(PlayerCommand.class), eq(PurchaseResponse.class), any());
        assertProblem(() -> shop.purchaseUpgrade(participantId, request), ProblemCode.UPGRADE_ALREADY_OWNED);

        doThrow(behindANullMessage).when(executor).execute(any(PlayerCommand.class), eq(PurchaseResponse.class), any());
        assertProblem(() -> shop.purchaseUpgrade(participantId, request), ProblemCode.UPGRADE_ALREADY_OWNED);

        doThrow(other).when(executor).execute(any(PlayerCommand.class), eq(PurchaseResponse.class), any());
        assertThatThrownBy(() -> shop.purchaseUpgrade(participantId, request)).isSameAs(other);
    }

    @Test
    @DisplayName("U41 the wallet history is the caller's balance and transactions")
    void U41_getWalletHistory_readsTheCallersLedger() {
        // red when the balance is read for another participant id
        UUID other = UUID.randomUUID();
        WalletTransactionDto row = new WalletTransactionDto(UUID.randomUUID(), 100, 100, WalletReason.START_BUDGET,
                WalletSourceType.SESSION, sessionId, NOW_MICROS);
        when(ledger.balance(participantId)).thenReturn(100);
        when(ledger.balance(other)).thenReturn(5);
        when(ledger.history(participantId)).thenReturn(List.of(row));

        WalletHistoryResponse response = shop.getWalletHistory(participantId);

        assertThat(response).isEqualTo(new WalletHistoryResponse(100, List.of(row)));
    }

    /** A five-level world that sells {@code sold} at the stages 3 to 5. */
    private void fiveLevels(List<UpgradeDefinition> sold) {
        when(worldConfig.worldSummary(anyString(), anyString())).thenReturn(world(5));
        doAnswer(invocation -> {
            Integer stage = invocation.getArgument(2);
            return stage >= 3 ? sold : RoboticsShop.soldAt(stage);
        }).when(worldConfig).getAllowedUpgrades(anyString(), anyString(), anyInt());
    }

    /** The registry answers a manifest whose shop catalogue is {@code upgrades}. */
    private void catalogueOf(List<UpgradeDefinition> upgrades) {
        WorldManifest base = RoboticsShop.manifest(RoboticsShop.ECONOMY);
        WorldManifest manifest = new WorldManifest(base.key(), base.version(), base.title(), base.description(), base.type(),
                base.observations(), base.actions(), base.levels(), base.rewardPolicy(), base.scoringPolicy(),
                base.strategies(), base.economy(), upgrades, base.trainingDefaults(), base.trainingLimits(), base.weightStep(),
                base.presenterNotes(), base.cta(), base.assets());
        WorldAdapter adapter = mock(WorldAdapter.class);
        when(adapter.manifest()).thenReturn(manifest);
        when(registry.get(anyString(), anyString())).thenReturn(adapter);
    }

    // red when: an item is in the shop only at the stages 1 and 2
    @Test
    @DisplayName("B16 U32b at stage 4 of five levels the items of the level are offered and the limit of the starter pack counts")
    void B16_getShopCatalogue_atLevelFour() {
        UpgradeDefinition paid = new UpgradeDefinition("train.medium", UpgradeKind.TRAINING_PACK, "Training",
                "60 training episodes.", 50, List.of(4), 60, null, null);
        catalogueOf(List.of(STARTER, paid, RoboticsShop.SMALL));
        fiveLevels(List.of(STARTER, paid));
        when(directory.context(participantId)).thenReturn(context(4, 70));
        when(purchases.countByParticipantIdAndStageNoAndUpgradeKey(participantId, 4, "train.starter")).thenReturn(1L);

        ShopCatalogueResponse response = shop.getShopCatalogue(participantId);

        assertThat(response.stage()).isEqualTo(4);
        assertThat(response.items()).containsExactly(
                expected(STARTER, 1, false, ProblemCode.PACK_LIMIT_REACHED),
                expected(paid, 0, true, null),
                expected(RoboticsShop.SMALL, 0, false, ProblemCode.PACK_NOT_AVAILABLE));
    }

    // red when: the items sold now are asked whatever the status of the session
    @Test
    @DisplayName("B17 U32c a finished or cancelled session offers nothing and asks no upgrades")
    void B17_getShopCatalogue_afterTheEnd_nothingIsOffered() {
        fiveLevels(List.of(RoboticsShop.SMALL, RoboticsShop.HAZARD));
        when(purchases.countByParticipantIdAndStageNoAndUpgradeKey(any(), anyInt(), any())).thenReturn(1L);

        for (SessionStatus status : List.of(SessionStatus.FINISHED, SessionStatus.CANCELLED)) {
            when(directory.context(participantId)).thenReturn(new PlayerContext(participantId, sessionId,
                    new SessionState(status, 3, false, 5),
                    new ParticipantActivity(3, StageStatus.OPEN, 0, 3, false, false, true, true), RoboticsShop.WORLD_KEY,
                    RoboticsShop.WORLD_VERSION, UUID.randomUUID(), 70, 7L, 8L));

            ShopCatalogueResponse response = shop.getShopCatalogue(participantId);

            assertThat(response.items()).as(status.name()).containsExactly(
                    expected(RoboticsShop.DEMO, 0, false, ProblemCode.PACK_NOT_AVAILABLE),
                    expected(RoboticsShop.SMALL, 0, false, ProblemCode.PACK_NOT_AVAILABLE),
                    expected(RoboticsShop.MEDIUM, 0, false, ProblemCode.PACK_NOT_AVAILABLE),
                    expected(RoboticsShop.LARGE, 0, false, ProblemCode.PACK_NOT_AVAILABLE),
                    expected(RoboticsShop.HAZARD, 0, false, ProblemCode.UPGRADE_NOT_AVAILABLE),
                    expected(RoboticsShop.BONUS, 0, false, ProblemCode.UPGRADE_NOT_AVAILABLE));
        }
        verify(worldConfig, never()).getAllowedUpgrades(anyString(), anyString(), anyInt());
    }
}
