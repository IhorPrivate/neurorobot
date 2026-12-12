package ua.nure.neurorobot.wallet.service;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.events.api.WalletChanged;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.participants.service.ParticipantStateService;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;
import ua.nure.neurorobot.wallet.model.Purchase;
import ua.nure.neurorobot.wallet.model.WalletTransaction;
import ua.nure.neurorobot.wallet.repository.WalletTransactionRepository;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;

/**
 * The insert-only ledger. The balance head lives in {@code participant_state} and is changed by
 * {@link ParticipantStateService#adjustBalance}; every change writes one row with the balance after it, in the same
 * transaction. A repeated idempotency key changes nothing. Callers hold the participant lock (command pipeline,
 * {@code mutate} or the join transaction).
 */
@Service
public class LedgerWalletService implements WalletService {

    private static final int MAX_KEY_LENGTH = 80;

    private final WalletTransactionRepository transactions;
    private final ParticipantStateService participantState;
    private final ParticipantDirectory directory;
    private final PurchaseBook purchaseBook;
    private final WalletCatalogue catalogue;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    /**
     * @param transactions     ledger table
     * @param participantState owner of the balance head
     * @param directory        resolves the session of a participant
     * @param purchaseBook     purchases of participants
     * @param catalogue        world economy and shop
     * @param events           event publisher
     * @param clock            application clock
     */
    public LedgerWalletService(WalletTransactionRepository transactions, ParticipantStateService participantState,
            ParticipantDirectory directory, PurchaseBook purchaseBook, WalletCatalogue catalogue,
            ApplicationEventPublisher events, Clock clock) {
        this.transactions = transactions;
        this.participantState = participantState;
        this.directory = directory;
        this.purchaseBook = purchaseBook;
        this.catalogue = catalogue;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public WalletTransactionDto grant(UUID participantId, int amount, WalletReason reason, WalletSourceType sourceType,
            UUID sourceId, String idempotencyKey) {
        requireValid(amount, reason, idempotencyKey, true);
        return write(directory.sessionIdOf(participantId), participantId, amount, reason, sourceType, sourceId, idempotencyKey)
                .transaction();
    }

    @Override
    @Transactional
    public WalletTransactionDto spend(UUID participantId, int amount, WalletReason reason, WalletSourceType sourceType,
            UUID sourceId, String idempotencyKey) {
        requireValid(amount, reason, idempotencyKey, false);
        return write(directory.sessionIdOf(participantId), participantId, -amount, reason, sourceType, sourceId, idempotencyKey)
                .transaction();
    }

    @Override
    @Transactional(readOnly = true)
    public int balance(UUID participantId) {
        return (int) transactions.sumAmount(participantId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WalletTransactionDto> history(UUID participantId) {
        return transactions.findTop200ByParticipantIdOrderByCreatedAtDescBalanceAfterDesc(participantId).stream()
                .map(WalletMapper::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> ownedUpgradeKeys(UUID participantId) {
        Set<String> owned = new HashSet<>();
        for (Purchase purchase : purchaseBook.all(participantId)) {
            if (purchase.getKind() == UpgradeKind.SENSOR) {
                owned.add(purchase.getUpgradeKey());
            }
        }
        if (owned.isEmpty()) {
            return List.of();
        }
        SessionWorld world = catalogue.worldOfSession(directory.sessionIdOf(participantId));
        return catalogue.catalogue(world.worldKey(), world.worldVersion()).stream()
                .filter(item -> item.kind() == UpgradeKind.SENSOR && owned.contains(item.key()))
                .map(UpgradeDefinition::key)
                .toList();
    }

    /**
     * Finds a ledger row by its key.
     *
     * @param participantId the owner
     * @param key           idempotency key
     * @return the row, if the key was used
     */
    Optional<WalletTransactionDto> find(UUID participantId, String key) {
        return transactions.findByParticipantIdAndIdempotencyKey(participantId, key).map(WalletMapper::toDto);
    }

    /**
     * Writes one ledger row unless the key was used before: then the existing row is returned and nothing changes.
     * Otherwise the balance head moves first (it refuses a negative result with INSUFFICIENT_BALANCE), then the row is
     * inserted with the balance after, and {@link WalletChanged} is published.
     *
     * @param sessionId    session of the participant
     * @param participantId the participant
     * @param signedAmount positive for a grant, negative for a spend, never 0
     * @param reason       why
     * @param sourceType   what caused it
     * @param sourceId     the cause, may be null
     * @param key          idempotency key, 1 to 80 characters
     * @return the row and whether this call created it
     */
    LedgerWrite write(UUID sessionId, UUID participantId, int signedAmount, WalletReason reason,
            WalletSourceType sourceType, UUID sourceId, String key) {
        requireValid(Math.abs(signedAmount), reason, key, signedAmount > 0);
        Optional<WalletTransaction> existing = transactions.findByParticipantIdAndIdempotencyKey(participantId, key);
        if (existing.isPresent()) {
            return new LedgerWrite(WalletMapper.toDto(existing.get()), false);
        }
        int after = participantState.adjustBalance(participantId, signedAmount);
        WalletTransaction row = new WalletTransaction();
        row.setParticipantId(participantId);
        row.setAmount(signedAmount);
        row.setBalanceAfter(after);
        row.setReason(reason);
        row.setSourceType(sourceType);
        row.setSourceId(sourceId);
        row.setIdempotencyKey(key);
        row.setCreatedAt(clock.instant().truncatedTo(ChronoUnit.MICROS));
        WalletTransaction saved = transactions.saveAndFlush(row);
        events.publishEvent(new WalletChanged(sessionId, participantId, saved.getId(), signedAmount, reason.name(), after,
                saved.getCreatedAt()));
        return new LedgerWrite(WalletMapper.toDto(saved), true);
    }

    private static void requireValid(int amount, WalletReason reason, String key, boolean grant) {
        if (amount <= 0) {
            throw new IllegalArgumentException("amount must be positive");
        }
        if (reason == null) {
            throw new IllegalArgumentException("reason is required");
        }
        if (key == null || key.isEmpty() || key.length() > MAX_KEY_LENGTH) {
            throw new IllegalArgumentException("idempotency key must have 1 to " + MAX_KEY_LENGTH + " characters");
        }
        boolean spendReason = reason == WalletReason.TRAINING_PURCHASE || reason == WalletReason.UPGRADE_PURCHASE;
        if (spendReason == grant) {
            throw new IllegalArgumentException("reason " + reason + (grant ? " cannot be granted" : " cannot be spent"));
        }
    }
}
