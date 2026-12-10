package ua.nure.neurorobot.wallet.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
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
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import ua.nure.neurorobot.events.api.WalletChanged;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.participants.service.ParticipantStateService;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.wallet.RoboticsShop;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;
import ua.nure.neurorobot.wallet.model.Purchase;
import ua.nure.neurorobot.wallet.model.WalletTransaction;
import ua.nure.neurorobot.wallet.repository.WalletTransactionRepository;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;

/** The ledger on mocks of its collaborators: rows, head, idempotency, validation, event, reads (rows U01 to U08, U42). */
class LedgerWalletServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00.123456789Z");
    private static final Instant NOW_MICROS = Instant.parse("2026-12-10T10:00:00.123456Z");
    private static final UUID SAVED_ID = UUID.randomUUID();

    private final UUID participantId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();

    private WalletTransactionRepository transactions;
    private ParticipantStateService participantState;
    private ParticipantDirectory directory;
    private PurchaseBook purchaseBook;
    private WalletCatalogue catalogue;
    private ApplicationEventPublisher events;
    private LedgerWalletService ledger;

    @BeforeEach
    void setUp() {
        transactions = mock(WalletTransactionRepository.class);
        participantState = mock(ParticipantStateService.class);
        directory = mock(ParticipantDirectory.class);
        purchaseBook = mock(PurchaseBook.class);
        catalogue = mock(WalletCatalogue.class);
        events = mock(ApplicationEventPublisher.class);
        ledger = new LedgerWalletService(transactions, participantState, directory, purchaseBook, catalogue, events,
                Clock.fixed(NOW, ZoneOffset.UTC));
        when(directory.sessionIdOf(participantId)).thenReturn(sessionId);
        when(transactions.saveAndFlush(any(WalletTransaction.class))).thenAnswer(invocation -> {
            WalletTransaction row = invocation.getArgument(0);
            ReflectionTestUtils.setField(row, "id", SAVED_ID);
            return row;
        });
    }

    private static WalletTransaction row(UUID id, UUID owner, int amount, int after, WalletReason reason,
            WalletSourceType sourceType, UUID sourceId, String key, Instant at) {
        WalletTransaction row = new WalletTransaction();
        ReflectionTestUtils.setField(row, "id", id);
        row.setParticipantId(owner);
        row.setAmount(amount);
        row.setBalanceAfter(after);
        row.setReason(reason);
        row.setSourceType(sourceType);
        row.setSourceId(sourceId);
        row.setIdempotencyKey(key);
        row.setCreatedAt(at);
        return row;
    }

    @Test
    @DisplayName("U01 grant with a new key adjusts the head and stores balance_after = the head")
    void U01_grant_withNewKey_storesTheHeadAsBalanceAfter() {
        // red when balance_after is stored as the amount (100) instead of the head the balance port returned (130)
        UUID sourceId = UUID.randomUUID();
        when(participantState.adjustBalance(participantId, 100)).thenReturn(130);

        WalletTransactionDto dto = ledger.grant(participantId, 100, WalletReason.START_BUDGET, WalletSourceType.SESSION,
                sourceId, "start");

        ArgumentCaptor<WalletTransaction> saved = ArgumentCaptor.forClass(WalletTransaction.class);
        verify(transactions).saveAndFlush(saved.capture());
        WalletTransaction row = saved.getValue();
        assertThat(row.getParticipantId()).isEqualTo(participantId);
        assertThat(row.getAmount()).isEqualTo(100);
        assertThat(row.getBalanceAfter()).isEqualTo(130);
        assertThat(row.getReason()).isEqualTo(WalletReason.START_BUDGET);
        assertThat(row.getSourceType()).isEqualTo(WalletSourceType.SESSION);
        assertThat(row.getSourceId()).isEqualTo(sourceId);
        assertThat(row.getIdempotencyKey()).isEqualTo("start");
        assertThat(row.getCreatedAt()).isEqualTo(NOW_MICROS);
        assertThat(dto).isEqualTo(new WalletTransactionDto(SAVED_ID, 100, 130, WalletReason.START_BUDGET,
                WalletSourceType.SESSION, sourceId, NOW_MICROS));
    }

    @Test
    @DisplayName("U02 grant with a known key returns the stored row and changes nothing")
    void U02_grant_withKnownKey_returnsTheStoredRowAndChangesNothing() {
        // red when the key lookup is skipped: the head is adjusted again and a second row is saved
        UUID storedId = UUID.randomUUID();
        UUID sourceId = UUID.randomUUID();
        WalletTransaction stored = row(storedId, participantId, 100, 100, WalletReason.START_BUDGET,
                WalletSourceType.SESSION, sourceId, "start", NOW_MICROS);
        when(transactions.findByParticipantIdAndIdempotencyKey(participantId, "start")).thenReturn(Optional.of(stored));
        WalletTransactionDto expected = new WalletTransactionDto(storedId, 100, 100, WalletReason.START_BUDGET,
                WalletSourceType.SESSION, sourceId, NOW_MICROS);

        WalletTransactionDto dto = ledger.grant(participantId, 100, WalletReason.START_BUDGET, WalletSourceType.SESSION,
                sourceId, "start");

        assertThat(dto).isEqualTo(expected);
        verifyNoInteractions(participantState, events);
        verify(transactions, never()).saveAndFlush(any(WalletTransaction.class));
        assertThat(ledger.find(participantId, "start")).contains(expected);
        assertThat(ledger.find(participantId, "unknown")).isEmpty();
    }

    @Test
    @DisplayName("U03 spend with a new key stores a negative amount")
    void U03_spend_withNewKey_storesANegativeAmount() {
        // red when a spend is stored with +amount, or the head is adjusted by +amount
        String key = "k".repeat(80);
        UUID sourceId = UUID.randomUUID();
        when(participantState.adjustBalance(participantId, -40)).thenReturn(60);

        WalletTransactionDto dto = ledger.spend(participantId, 40, WalletReason.UPGRADE_PURCHASE, WalletSourceType.PURCHASE,
                sourceId, key);

        ArgumentCaptor<WalletTransaction> saved = ArgumentCaptor.forClass(WalletTransaction.class);
        verify(transactions).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getAmount()).isEqualTo(-40);
        assertThat(saved.getValue().getBalanceAfter()).isEqualTo(60);
        assertThat(saved.getValue().getIdempotencyKey()).isEqualTo(key);
        assertThat(dto.amount()).isEqualTo(-40);
        assertThat(dto.balanceAfter()).isEqualTo(60);
        assertThat(dto.reason()).isEqualTo(WalletReason.UPGRADE_PURCHASE);
    }

    @Test
    @DisplayName("U04 spend with a known key returns the stored row and charges nothing")
    void U04_spend_withKnownKey_chargesNothing() {
        // red when the key lookup exists only in grant: the spend is charged a second time
        UUID storedId = UUID.randomUUID();
        WalletTransaction stored = row(storedId, participantId, -40, 60, WalletReason.UPGRADE_PURCHASE,
                WalletSourceType.PURCHASE, null, "purchase:x", NOW_MICROS);
        when(transactions.findByParticipantIdAndIdempotencyKey(participantId, "purchase:x")).thenReturn(Optional.of(stored));

        WalletTransactionDto dto = ledger.spend(participantId, 40, WalletReason.UPGRADE_PURCHASE, WalletSourceType.PURCHASE,
                null, "purchase:x");

        assertThat(dto.id()).isEqualTo(storedId);
        assertThat(dto.amount()).isEqualTo(-40);
        verifyNoInteractions(participantState, events);
        verify(transactions, never()).saveAndFlush(any(WalletTransaction.class));
    }

    @Test
    @DisplayName("U05 INSUFFICIENT_BALANCE from the balance port propagates and nothing is saved or published")
    void U05_spend_whenBalanceRefuses_savesNothing() {
        // red when the row is saved before the head is adjusted
        when(participantState.adjustBalance(participantId, -40))
                .thenThrow(new ApiException(ProblemCode.INSUFFICIENT_BALANCE, "no"));

        assertThatThrownBy(() -> ledger.spend(participantId, 40, WalletReason.UPGRADE_PURCHASE, WalletSourceType.PURCHASE,
                null, "purchase:y"))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.code()).isEqualTo(ProblemCode.INSUFFICIENT_BALANCE));

        verify(transactions, never()).saveAndFlush(any(WalletTransaction.class));
        verifyNoInteractions(events);
    }

    static Stream<Arguments> invalidCalls() {
        UUID owner = UUID.randomUUID();
        UUID source = UUID.randomUUID();
        return Stream.of(
                Arguments.of("grant amount 0", (Case) l -> l.grant(owner, 0, WalletReason.REFUND, WalletSourceType.TRAINING_JOB, source, "k")),
                Arguments.of("grant amount -5", (Case) l -> l.grant(owner, -5, WalletReason.REFUND, WalletSourceType.TRAINING_JOB, source, "k")),
                Arguments.of("spend amount 0", (Case) l -> l.spend(owner, 0, WalletReason.UPGRADE_PURCHASE, WalletSourceType.PURCHASE, source, "k")),
                Arguments.of("spend amount -1", (Case) l -> l.spend(owner, -1, WalletReason.UPGRADE_PURCHASE, WalletSourceType.PURCHASE, source, "k")),
                Arguments.of("grant null key", (Case) l -> l.grant(owner, 5, WalletReason.REFUND, WalletSourceType.TRAINING_JOB, source, null)),
                Arguments.of("grant empty key", (Case) l -> l.grant(owner, 5, WalletReason.REFUND, WalletSourceType.TRAINING_JOB, source, "")),
                Arguments.of("spend key of 81 chars", (Case) l -> l.spend(owner, 5, WalletReason.UPGRADE_PURCHASE, WalletSourceType.PURCHASE, source, "k".repeat(81))),
                Arguments.of("grant null reason", (Case) l -> l.grant(owner, 5, null, WalletSourceType.TRAINING_JOB, source, "k")),
                Arguments.of("grant with TRAINING_PURCHASE", (Case) l -> l.grant(owner, 5, WalletReason.TRAINING_PURCHASE, WalletSourceType.PURCHASE, source, "k")),
                Arguments.of("grant with UPGRADE_PURCHASE", (Case) l -> l.grant(owner, 5, WalletReason.UPGRADE_PURCHASE, WalletSourceType.PURCHASE, source, "k")),
                Arguments.of("spend with REFUND", (Case) l -> l.spend(owner, 5, WalletReason.REFUND, WalletSourceType.TRAINING_JOB, source, "k")),
                Arguments.of("spend with START_BUDGET", (Case) l -> l.spend(owner, 5, WalletReason.START_BUDGET, WalletSourceType.SESSION, source, "k")));
    }

    /** One invalid call of the service. */
    @FunctionalInterface
    interface Case {
        void call(LedgerWalletService ledger);
    }

    @ParameterizedTest(name = "U06 {0}")
    @MethodSource("invalidCalls")
    @DisplayName("U06 invalid amount, key, reason or sign is rejected before anything is touched")
    void U06_invalidInput_isRejected(String name, Case invalid) {
        // red when the amount, key length, null reason or the reason/sign check is dropped
        assertThatThrownBy(() -> invalid.call(ledger)).isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(participantState, events);
        verify(transactions, never()).saveAndFlush(any(WalletTransaction.class));
    }

    @Test
    @DisplayName("U07 WalletChanged is published once with the saved row's id, the signed amount and the head")
    void U07_spend_publishesWalletChangedOnce() {
        // red when the event is published before the save (no transaction id) or with an unsigned amount
        when(participantState.adjustBalance(participantId, -40)).thenReturn(60);

        ledger.spend(participantId, 40, WalletReason.UPGRADE_PURCHASE, WalletSourceType.PURCHASE, null, "purchase:z");

        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events, times(1)).publishEvent(published.capture());
        assertThat(published.getValue()).isEqualTo(new WalletChanged(sessionId, participantId, SAVED_ID, -40,
                "UPGRADE_PURCHASE", 60, NOW_MICROS));
    }

    @Test
    @DisplayName("U08 balance is the sum of the ledger; history keeps the repository's order")
    void U08_balanceAndHistory_readTheRepository() {
        // red when history reverses the list or balance reads another source
        WalletTransaction third = row(UUID.randomUUID(), participantId, 20, 90, WalletReason.REFUND,
                WalletSourceType.TRAINING_JOB, null, "c", NOW_MICROS);
        WalletTransaction second = row(UUID.randomUUID(), participantId, -30, 70, WalletReason.TRAINING_PURCHASE,
                WalletSourceType.PURCHASE, null, "b", NOW_MICROS);
        WalletTransaction first = row(UUID.randomUUID(), participantId, 100, 100, WalletReason.START_BUDGET,
                WalletSourceType.SESSION, null, "a", NOW_MICROS);
        when(transactions.sumAmount(participantId)).thenReturn(90L);
        when(transactions.findTop200ByParticipantIdOrderByCreatedAtDescBalanceAfterDesc(participantId))
                .thenReturn(List.of(third, second, first));

        assertThat(ledger.balance(participantId)).isEqualTo(90);
        assertThat(ledger.history(participantId)).extracting(WalletTransactionDto::id)
                .containsExactly(third.getId(), second.getId(), first.getId());
        assertThat(ledger.history(participantId)).extracting(WalletTransactionDto::balanceAfter)
                .containsExactly(90, 70, 100);
    }

    private static Purchase purchase(String key, UpgradeKind kind) {
        Purchase purchase = new Purchase();
        purchase.setId(UUID.randomUUID());
        purchase.setUpgradeKey(key);
        purchase.setKind(kind);
        return purchase;
    }

    @Test
    @DisplayName("U42 ownedUpgradeKeys lists the bought sensors in manifest order, packs excluded, empty when none")
    void U42_ownedUpgradeKeys_followsManifestOrder() {
        // red when the keys come back in purchase order or a pack key is included
        when(catalogue.worldOfSession(sessionId)).thenReturn(new SessionWorld("robotics", "1.0.0", 1L));
        when(catalogue.catalogue("robotics", "1.0.0")).thenReturn(RoboticsShop.UPGRADES);
        when(purchaseBook.all(participantId)).thenReturn(List.of(
                purchase("sensor.bonus_side", UpgradeKind.SENSOR),
                purchase("train.small", UpgradeKind.TRAINING_PACK),
                purchase("sensor.hazard_ahead", UpgradeKind.SENSOR)));

        assertThat(ledger.ownedUpgradeKeys(participantId)).containsExactly("sensor.hazard_ahead", "sensor.bonus_side");

        UUID packsOnly = UUID.randomUUID();
        when(purchaseBook.all(packsOnly)).thenReturn(List.of(purchase("train.small", UpgradeKind.TRAINING_PACK)));
        assertThat(ledger.ownedUpgradeKeys(packsOnly)).isEmpty();
        assertThat(ledger.ownedUpgradeKeys(UUID.randomUUID())).isEmpty();
    }
}
