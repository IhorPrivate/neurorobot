package ua.nure.neurorobot.wallet.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import ua.nure.neurorobot.wallet.model.Purchase;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;

/**
 * Database access to {@link Purchase} (table {@code purchases}). Used only by the service layer of this module;
 * custom queries use bound parameters only. Owner: {@code feature/09-wallet-upgrades}.
 */
public interface PurchaseRepository extends JpaRepository<Purchase, UUID> {

    /**
     * Finds the purchase of an idempotency key.
     *
     * @param participantId the buyer
     * @param idempotencyKey the key
     * @return the row, if the key was used
     */
    Optional<Purchase> findByParticipantIdAndIdempotencyKey(UUID participantId, String idempotencyKey);

    /**
     * Counts purchases of one item at one stage (free ones included).
     *
     * @param participantId the buyer
     * @param stageNo the stage
     * @param upgradeKey the item
     * @return the count
     */
    long countByParticipantIdAndStageNoAndUpgradeKey(UUID participantId, int stageNo, String upgradeKey);

    /**
     * All purchases of a participant.
     *
     * @param participantId the buyer
     * @return the rows
     */
    List<Purchase> findByParticipantId(UUID participantId);

    /**
     * Whether the participant bought an item of a kind.
     *
     * @param participantId the buyer
     * @param kind the kind
     * @param upgradeKey the item
     * @return true when a row exists
     */
    boolean existsByParticipantIdAndKindAndUpgradeKey(UUID participantId, UpgradeKind kind, String upgradeKey);
}
