package ua.nure.neurorobot.wallet.service;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.events.api.UpgradePurchased;
import ua.nure.neurorobot.wallet.dto.PurchaseDto;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;
import ua.nure.neurorobot.wallet.model.Purchase;
import ua.nure.neurorobot.wallet.repository.PurchaseRepository;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;

/** The purchases of participants: reads, and the insert of one purchase row with its event. */
@Component
class PurchaseBook {

    private final PurchaseRepository purchases;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final JsonMapper jsonMapper;

    PurchaseBook(PurchaseRepository purchases, ApplicationEventPublisher events, Clock clock, JsonMapper jsonMapper) {
        this.purchases = purchases;
        this.events = events;
        this.clock = clock;
        this.jsonMapper = jsonMapper;
    }

    /**
     * Finds a purchase by its idempotency key.
     *
     * @param participantId the buyer
     * @param key           idempotency key
     * @return the row, if any
     */
    Optional<Purchase> byKey(UUID participantId, String key) {
        return purchases.findByParticipantIdAndIdempotencyKey(participantId, key);
    }

    /**
     * Counts purchases of an item at a stage.
     *
     * @param participantId the buyer
     * @param stage         stage number
     * @param upgradeKey    item key
     * @return the count
     */
    int countAtStage(UUID participantId, int stage, String upgradeKey) {
        return (int) purchases.countByParticipantIdAndStageNoAndUpgradeKey(participantId, stage, upgradeKey);
    }

    /**
     * All purchases of a participant.
     *
     * @param participantId the buyer
     * @return the rows
     */
    List<Purchase> all(UUID participantId) {
        return purchases.findByParticipantId(participantId);
    }

    /**
     * Whether the participant already bought this sensor.
     *
     * @param participantId the buyer
     * @param key           sensor key
     * @return true when owned
     */
    boolean ownsSensor(UUID participantId, String key) {
        return purchases.existsByParticipantIdAndKindAndUpgradeKey(participantId, UpgradeKind.SENSOR, key);
    }

    /**
     * Inserts the purchase row and publishes {@link UpgradePurchased}.
     *
     * @param purchaseId    id chosen by the caller (the ledger row already refers to it)
     * @param sessionId     session of the buyer
     * @param participantId the buyer
     * @param stage         stage of the purchase
     * @param item          the manifest item bought; its price is stored
     * @param tx            the charge, null when the item was free
     * @param modelId       resulting model, null for a pack
     * @param params        request parameters, null or empty for none
     * @param key           idempotency key
     * @return the stored purchase
     */
    PurchaseDto record(UUID purchaseId, UUID sessionId, UUID participantId, int stage, UpgradeDefinition item,
            WalletTransactionDto tx, UUID modelId, Map<String, Object> params, String key) {
        Purchase row = new Purchase();
        row.setId(purchaseId);
        row.setParticipantId(participantId);
        row.setStageNo(stage);
        row.setUpgradeKey(item.key());
        row.setKind(item.kind());
        row.setPrice(item.price());
        row.setParams(paramsNode(params));
        row.setWalletTransactionId(tx == null ? null : tx.id());
        row.setResultingModelId(modelId);
        row.setIdempotencyKey(key);
        row.setCreatedAt(clock.instant().truncatedTo(ChronoUnit.MICROS));
        Purchase saved = purchases.saveAndFlush(row);
        events.publishEvent(new UpgradePurchased(sessionId, participantId, saved.getId(), item.key(), item.price(), saved.getCreatedAt()));
        return WalletMapper.toDto(saved);
    }

    private JsonNode paramsNode(Map<String, Object> params) {
        if (params == null || params.isEmpty()) {
            return jsonMapper.createObjectNode();
        }
        return jsonMapper.valueToTree(params);
    }
}
