package ua.nure.neurorobot.wallet.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;
import tools.jackson.databind.JsonNode;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;

/**
 * One shop purchase (training pack or sensor) with its ledger row and resulting model.
 * Table {@code purchases} of {@code V1__init.sql}; the mapping is proved by Hibernate {@code validate} at start-up.
 * Columns that the SQL fills by default ({@code now()}) are set by the owning service from the application clock.
 * The id is assigned by the service before the insert (the ledger row needs it as its source), hence {@link Persistable}.
 * Never leaves the service layer of this module. Owner: {@code feature/09-wallet-upgrades}.
 */
@Entity
@Table(name = "purchases")
public class Purchase implements Persistable<UUID> {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "participant_id", nullable = false)
    private UUID participantId;

    @Column(name = "stage_no", nullable = false)
    private int stageNo;

    @Column(name = "upgrade_key", nullable = false, length = 80)
    private String upgradeKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 16)
    private UpgradeKind kind;

    @Column(name = "price", nullable = false)
    private int price;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "params", nullable = false)
    private JsonNode params;

    @Column(name = "wallet_transaction_id")
    private UUID walletTransactionId;

    @Column(name = "resulting_model_id")
    private UUID resultingModelId;

    @Column(name = "idempotency_key", nullable = false, length = 80)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Transient
    private boolean isNew = true;

    /** For JPA and for the owning service, which fills the fields through the setters. */
    public Purchase() {
    }

    @Override
    public UUID getId() {
        return id;
    }

    /**
     * Assigns the id before the first save.
     *
     * @param id the purchase id
     */
    public void setId(UUID id) {
        this.id = id;
    }

    /** True until the row was loaded or inserted; tells Spring Data to persist instead of merge. */
    @Override
    public boolean isNew() {
        return isNew;
    }

    @PostLoad
    @PostPersist
    void markNotNew() {
        this.isNew = false;
    }

    public UUID getParticipantId() {
        return participantId;
    }

    public void setParticipantId(UUID participantId) {
        this.participantId = participantId;
    }

    public int getStageNo() {
        return stageNo;
    }

    public void setStageNo(int stageNo) {
        this.stageNo = stageNo;
    }

    public String getUpgradeKey() {
        return upgradeKey;
    }

    public void setUpgradeKey(String upgradeKey) {
        this.upgradeKey = upgradeKey;
    }

    public UpgradeKind getKind() {
        return kind;
    }

    public void setKind(UpgradeKind kind) {
        this.kind = kind;
    }

    public int getPrice() {
        return price;
    }

    public void setPrice(int price) {
        this.price = price;
    }

    public JsonNode getParams() {
        return params;
    }

    public void setParams(JsonNode params) {
        this.params = params;
    }

    public UUID getWalletTransactionId() {
        return walletTransactionId;
    }

    public void setWalletTransactionId(UUID walletTransactionId) {
        this.walletTransactionId = walletTransactionId;
    }

    public UUID getResultingModelId() {
        return resultingModelId;
    }

    public void setResultingModelId(UUID resultingModelId) {
        this.resultingModelId = resultingModelId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
