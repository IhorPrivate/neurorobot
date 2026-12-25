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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.events.api.UpgradePurchased;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.wallet.RoboticsShop;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;
import ua.nure.neurorobot.wallet.model.Purchase;
import ua.nure.neurorobot.wallet.repository.PurchaseRepository;
import ua.nure.neurorobot.worlds.dto.WorldLevelSummaryDto;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;
import ua.nure.neurorobot.worlds.sdk.WorldType;
import ua.nure.neurorobot.worlds.service.WorldConfigService;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/** Training-pack sales and refunds on a mocked ledger, with a real purchase book over a mocked repository (rows U21 to U28). */
class PackSalesTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00.123456789Z");
    private static final Instant NOW_MICROS = Instant.parse("2026-12-10T10:00:00.123456Z");

    private final UUID participantId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();

    private LedgerWalletService ledger;
    private PurchaseRepository purchases;
    private ApplicationEventPublisher events;
    private WorldConfigService worldConfig;
    private PackSales packSales;

    private static WorldSummaryDto world(int levels) {
        return new WorldSummaryDto(RoboticsShop.WORLD_KEY, RoboticsShop.WORLD_VERSION, "Robotics", "d", WorldType.GRID_NAVIGATION,
                IntStream.rangeClosed(1, levels).mapToObj(i -> new WorldLevelSummaryDto(i, "Level " + i)).toList());
    }

    private static final UpgradeDefinition STARTER = new UpgradeDefinition("train.starter", UpgradeKind.TRAINING_PACK,
            "Starter training", "60 free training episodes.", 0, List.of(3, 4, 5), 60, null, 1);

    @BeforeEach
    void setUp() {
        ledger = mock(LedgerWalletService.class);
        purchases = mock(PurchaseRepository.class);
        events = mock(ApplicationEventPublisher.class);
        worldConfig = mock(WorldConfigService.class);
        PurchaseBook book = new PurchaseBook(purchases, events, Clock.fixed(NOW, ZoneOffset.UTC), JsonMapper.builder().build());
        WalletCatalogue catalogue = new WalletCatalogue(mock(WorldRegistry.class), worldConfig, mock(SessionQuery.class));
        when(worldConfig.worldSummary(anyString(), anyString())).thenReturn(world(2));
        when(worldConfig.getAllowedUpgrades(anyString(), anyString(), anyInt())).thenAnswer(invocation -> {
            Integer stage = invocation.getArgument(2);
            return RoboticsShop.soldAt(stage);
        });
        when(purchases.saveAndFlush(any(Purchase.class))).thenAnswer(invocation -> invocation.getArgument(0));
        doAnswer(invocation -> {
            Integer amount = invocation.getArgument(2);
            WalletReason reason = invocation.getArgument(3);
            WalletSourceType sourceType = invocation.getArgument(4);
            UUID sourceId = invocation.getArgument(5);
            return new LedgerWrite(new WalletTransactionDto(UUID.randomUUID(), amount, 70, reason, sourceType, sourceId, NOW_MICROS), true);
        }).when(ledger).write(any(), any(), anyInt(), any(), any(), any(), any());
        packSales = new PackSales(ledger, book, catalogue);
    }

    private PlayerContext context(int stage, int balance) {
        return RoboticsShop.context(participantId, sessionId, stage, balance);
    }

    @Test
    @DisplayName("U21 a paid pack is charged at the manifest price, recorded and announced")
    void U21_buy_paidPack_chargesRecordsAndAnnounces() {
        // red when the price comes from a constant: the charge, the row price or the event price differ from 30
        UUID commandId = UUID.randomUUID();
        WalletTransactionDto charge = new WalletTransactionDto(UUID.randomUUID(), -30, 70, WalletReason.TRAINING_PURCHASE,
                WalletSourceType.PURCHASE, null, NOW_MICROS);
        doReturn(new LedgerWrite(charge, true)).when(ledger).write(eq(sessionId), eq(participantId), eq(-30),
                eq(WalletReason.TRAINING_PURCHASE), eq(WalletSourceType.PURCHASE), any(), eq("purchase:" + commandId));

        PackPurchase result = packSales.buy(context(2, 100), "train.small", commandId);

        assertThat(result).isEqualTo(new PackPurchase(result.purchaseId(), "train.small", 30, 30, charge, 70));
        ArgumentCaptor<UUID> sourceId = ArgumentCaptor.forClass(UUID.class);
        verify(ledger).write(eq(sessionId), eq(participantId), eq(-30), eq(WalletReason.TRAINING_PURCHASE),
                eq(WalletSourceType.PURCHASE), sourceId.capture(), eq("purchase:" + commandId));
        assertThat(sourceId.getValue()).isEqualTo(result.purchaseId());
        ArgumentCaptor<Purchase> row = ArgumentCaptor.forClass(Purchase.class);
        verify(purchases).saveAndFlush(row.capture());
        assertThat(row.getValue().getId()).isEqualTo(result.purchaseId());
        assertThat(row.getValue().getParticipantId()).isEqualTo(participantId);
        assertThat(row.getValue().getStageNo()).isEqualTo(2);
        assertThat(row.getValue().getUpgradeKey()).isEqualTo("train.small");
        assertThat(row.getValue().getKind()).isEqualTo(UpgradeKind.TRAINING_PACK);
        assertThat(row.getValue().getPrice()).isEqualTo(30);
        assertThat(row.getValue().getWalletTransactionId()).isEqualTo(charge.id());
        assertThat(row.getValue().getResultingModelId()).isNull();
        assertThat(row.getValue().getIdempotencyKey()).isEqualTo("purchase:" + commandId);
        assertThat(row.getValue().getParams().isObject()).isTrue();
        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        assertThat(published.getValue()).isEqualTo(new UpgradePurchased(sessionId, participantId, result.purchaseId(),
                "train.small", 30, NOW_MICROS));
    }

    @Test
    @DisplayName("U22 a free pack is recorded without a charge and keeps the context balance")
    void U22_buy_freePack_isNotCharged() {
        // red when a free pack spends 0: the ledger is called, a row with a transaction id is written
        PackPurchase result = packSales.buy(context(1, 100), "train.demo", UUID.randomUUID());

        verifyNoInteractions(ledger);
        assertThat(result.transaction()).isNull();
        assertThat(result.balance()).isEqualTo(100);
        assertThat(result.price()).isZero();
        assertThat(result.episodes()).isEqualTo(30);
        assertThat(result.packKey()).isEqualTo("train.demo");
        ArgumentCaptor<Purchase> row = ArgumentCaptor.forClass(Purchase.class);
        verify(purchases).saveAndFlush(row.capture());
        assertThat(row.getValue().getPrice()).isZero();
        assertThat(row.getValue().getWalletTransactionId()).isNull();
        assertThat(row.getValue().getId()).isEqualTo(result.purchaseId());
    }

    private void assertPackNotAvailable(PlayerContext context, String key) {
        assertThatThrownBy(() -> packSales.buy(context, key, UUID.randomUUID()))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.PACK_NOT_AVAILABLE));
    }

    @Test
    @DisplayName("U23 an unknown key, a sensor key and a pack of another stage are PACK_NOT_AVAILABLE")
    void U23_buy_notAPackOfThisStage_isRefused() {
        // red when any key of the manifest is accepted
        assertPackNotAvailable(context(2, 100), "no.such.pack");
        assertPackNotAvailable(context(2, 100), "sensor.hazard_ahead");
        assertPackNotAvailable(context(1, 100), "train.small");
        assertPackNotAvailable(context(2, 100), "train.demo");

        verifyNoInteractions(ledger);
        verify(purchases, never()).saveAndFlush(any(Purchase.class));
    }

    @Test
    @DisplayName("U24 B14 stage 0 and a stage above the levels of the world are PACK_NOT_AVAILABLE and no upgrades are asked")
    void U24_buy_outsideTheShopStages_doesNotAskTheWorld() {
        // red when the upper bound of the shop is removed (the upgrades of stage 3 or 6 are asked, and the real service throws there)
        assertPackNotAvailable(context(0, 100), "train.small");
        assertPackNotAvailable(context(3, 100), "train.small");
        when(worldConfig.worldSummary(anyString(), anyString())).thenReturn(world(5));
        assertPackNotAvailable(context(6, 100), "train.small");

        verify(worldConfig, never()).getAllowedUpgrades(anyString(), anyString(), anyInt());
        verifyNoInteractions(ledger);
    }

    @Test
    @DisplayName("U25 the per-stage limit sells below it and refuses at it; no limit sells at any count")
    void U25_buy_respectsThePerStageLimit() {
        // red when the comparison is count > max: the third purchase is wrongly sold again
        when(purchases.countByParticipantIdAndStageNoAndUpgradeKey(participantId, 1, "train.demo")).thenReturn(2L, 3L);
        when(purchases.countByParticipantIdAndStageNoAndUpgradeKey(participantId, 2, "train.small")).thenReturn(50L);

        assertThat(packSales.buy(context(1, 10), "train.demo", UUID.randomUUID()).packKey()).isEqualTo("train.demo");
        assertThatThrownBy(() -> packSales.buy(context(1, 10), "train.demo", UUID.randomUUID()))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.PACK_LIMIT_REACHED));
        assertThat(packSales.buy(context(2, 100), "train.small", UUID.randomUUID()).packKey()).isEqualTo("train.small");
    }

    @Test
    @DisplayName("U26 a known purchase key returns the stored purchase and charges nothing")
    void U26_buy_withKnownKey_replaysTheStoredPurchase() {
        // red when the purchase lookup is skipped: a second charge and a second row follow
        UUID commandId = UUID.randomUUID();
        String key = "purchase:" + commandId;
        Purchase stored = new Purchase();
        stored.setId(UUID.randomUUID());
        stored.setPrice(30);
        when(purchases.findByParticipantIdAndIdempotencyKey(participantId, key)).thenReturn(Optional.of(stored));
        WalletTransactionDto charge = new WalletTransactionDto(UUID.randomUUID(), -30, 70, WalletReason.TRAINING_PURCHASE,
                WalletSourceType.PURCHASE, stored.getId(), NOW_MICROS);
        doReturn(Optional.of(charge)).when(ledger).find(participantId, key);

        PackPurchase paid = packSales.buy(context(2, 100), "train.small", commandId);

        assertThat(paid).isEqualTo(new PackPurchase(stored.getId(), "train.small", 30, 30, charge, 70));

        UUID freeCommand = UUID.randomUUID();
        Purchase freeStored = new Purchase();
        freeStored.setId(UUID.randomUUID());
        freeStored.setPrice(0);
        when(purchases.findByParticipantIdAndIdempotencyKey(participantId, "purchase:" + freeCommand))
                .thenReturn(Optional.of(freeStored));
        PackPurchase free = packSales.buy(context(1, 55), "train.demo", freeCommand);

        assertThat(free).isEqualTo(new PackPurchase(freeStored.getId(), "train.demo", 30, 0, null, 55));
        verify(ledger, never()).write(any(), any(), anyInt(), any(), any(), any(), any());
        verify(purchases, never()).saveAndFlush(any(Purchase.class));
    }

    @Test
    @DisplayName("U27 INSUFFICIENT_BALANCE from the charge leaves no purchase row and no event")
    void U27_buy_whenTheChargeIsRefused_recordsNothing() {
        // red when the purchase row is recorded before the charge
        doThrow(new ApiException(ProblemCode.INSUFFICIENT_BALANCE, "no")).when(ledger)
                .write(any(), any(), anyInt(), any(), any(), any(), any());

        assertThatThrownBy(() -> packSales.buy(context(2, 5), "train.small", UUID.randomUUID()))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.INSUFFICIENT_BALANCE));

        verify(purchases, never()).saveAndFlush(any(Purchase.class));
        verifyNoInteractions(events);
    }

    @Test
    @DisplayName("U28 a refund grants REFUND keyed by the job; an amount of 0 grants nothing")
    void U28_refund_grantsOncePerJob() {
        // red when the key is refund without the job id, or a zero refund reaches the ledger
        UUID jobId = UUID.randomUUID();
        WalletTransactionDto refund = new WalletTransactionDto(UUID.randomUUID(), 30, 100, WalletReason.REFUND,
                WalletSourceType.TRAINING_JOB, jobId, NOW_MICROS);
        when(ledger.grant(participantId, 30, WalletReason.REFUND, WalletSourceType.TRAINING_JOB, jobId, "refund:" + jobId))
                .thenReturn(refund);

        assertThat(packSales.refund(participantId, jobId, 30)).isEqualTo(refund);
        assertThat(packSales.refund(participantId, jobId, 0)).isNull();
        assertThat(packSales.refund(participantId, jobId, -5)).isNull();

        verify(ledger).grant(participantId, 30, WalletReason.REFUND, WalletSourceType.TRAINING_JOB, jobId, "refund:" + jobId);
        verify(ledger, times(1)).grant(any(), anyInt(), any(), any(), any(), any());
    }

    // red when: the upper bound of the shop is the constant 2
    @Test
    @DisplayName("B15 U29 the starter pack of a five-level world is sold free once per level from level 3")
    void B15_buy_starterPack_oncePerLevel() {
        when(worldConfig.worldSummary(anyString(), anyString())).thenReturn(world(5));
        doAnswer(invocation -> {
            Integer stage = invocation.getArgument(2);
            return stage >= 3 ? List.of(STARTER) : RoboticsShop.soldAt(stage);
        }).when(worldConfig).getAllowedUpgrades(anyString(), anyString(), anyInt());
        when(purchases.countByParticipantIdAndStageNoAndUpgradeKey(participantId, 3, "train.starter")).thenReturn(0L, 1L);
        UUID commandId = UUID.randomUUID();

        PackPurchase first = packSales.buy(context(3, 100), "train.starter", commandId);

        assertThat(first).isEqualTo(new PackPurchase(first.purchaseId(), "train.starter", 60, 0, null, 100));
        ArgumentCaptor<Purchase> row = ArgumentCaptor.forClass(Purchase.class);
        verify(purchases).saveAndFlush(row.capture());
        assertThat(row.getValue().getStageNo()).isEqualTo(3);
        assertThat(row.getValue().getPrice()).isZero();
        assertThatThrownBy(() -> packSales.buy(context(3, 100), "train.starter", UUID.randomUUID()))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.PACK_LIMIT_REACHED));
        assertThat(packSales.buy(context(4, 100), "train.starter", UUID.randomUUID()).packKey()).isEqualTo("train.starter");
        assertPackNotAvailable(context(2, 100), "train.starter");

        when(purchases.findByParticipantIdAndIdempotencyKey(participantId, "purchase:" + commandId))
                .thenReturn(Optional.of(row.getValue()));
        assertThat(packSales.buy(context(3, 100), "train.starter", commandId)).isEqualTo(first);
        verify(ledger, never()).write(any(), any(), anyInt(), any(), any(), any(), any());
    }
}
