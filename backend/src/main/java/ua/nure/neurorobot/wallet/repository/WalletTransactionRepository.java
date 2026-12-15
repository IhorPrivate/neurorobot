package ua.nure.neurorobot.wallet.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import ua.nure.neurorobot.wallet.model.WalletTransaction;

/**
 * Database access to {@link WalletTransaction} (table {@code wallet_transactions}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/09-wallet-upgrades}.
 */
public interface WalletTransactionRepository extends JpaRepository<WalletTransaction, UUID> {

    /**
     * Finds the ledger row of an idempotency key.
     *
     * @param participantId the owner
     * @param idempotencyKey the key
     * @return the row, if the key was used
     */
    Optional<WalletTransaction> findByParticipantIdAndIdempotencyKey(UUID participantId, String idempotencyKey);

    /**
     * The 200 newest rows of a participant; rows written together share a timestamp, the balance orders them.
     *
     * @param participantId the owner
     * @return rows, newest first
     */
    List<WalletTransaction> findTop200ByParticipantIdOrderByCreatedAtDescBalanceAfterDesc(UUID participantId);

    /**
     * Sum of all amounts of a participant, which equals the balance.
     *
     * @param participantId the owner
     * @return the sum, 0 when there are no rows
     */
    @Query("select coalesce(sum(t.amount), 0L) from WalletTransaction t where t.participantId = :participantId")
    long sumAmount(@Param("participantId") UUID participantId);
}
