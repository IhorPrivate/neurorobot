package ua.nure.neurorobot.training.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;
import ua.nure.neurorobot.ai.TrainingCheckpoint;
import ua.nure.neurorobot.training.dto.TrainingJobStatus;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/**
 * Queue entry and result of a reinforcement-learning run: pack, strategy, cost and checkpoint.
 * Table {@code training_jobs} of {@code V1__init.sql}; the mapping is proved by Hibernate {@code validate} at start-up.
 * Columns that the SQL fills by default ({@code now()}) are set by the owning service from the application clock.
 * Never leaves the service layer of this module. Owner: {@code feature/11-training}.
 */
@Entity
@Table(name = "training_jobs")
public class TrainingJob {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "participant_id", nullable = false)
    private UUID participantId;

    @Column(name = "stage_no", nullable = false)
    private int stageNo;

    @Column(name = "input_model_id", nullable = false)
    private UUID inputModelId;

    @Column(name = "output_model_id")
    private UUID outputModelId;

    @Column(name = "pack_key", nullable = false, length = 80)
    private String packKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "strategy", nullable = false, length = 24)
    private TrainingStrategy strategy;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private TrainingJobStatus status = TrainingJobStatus.QUEUED;

    @Column(name = "requested_episodes", nullable = false)
    private int requestedEpisodes;

    @Column(name = "completed_episodes", nullable = false)
    private int completedEpisodes;

    @Column(name = "cost", nullable = false)
    private int cost;

    @Column(name = "seed", nullable = false)
    private long seed;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "config", nullable = false)
    private JsonNode config;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "checkpoint")
    private TrainingCheckpoint checkpoint;

    @Column(name = "idempotency_key", nullable = false, length = 80)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    @Column(name = "error_code", length = 80)
    private String errorCode;

    /** For JPA and for the owning service, which fills the fields through the setters. */
    public TrainingJob() {
    }

    public UUID getId() {
        return id;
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

    public UUID getInputModelId() {
        return inputModelId;
    }

    public void setInputModelId(UUID inputModelId) {
        this.inputModelId = inputModelId;
    }

    public UUID getOutputModelId() {
        return outputModelId;
    }

    public void setOutputModelId(UUID outputModelId) {
        this.outputModelId = outputModelId;
    }

    public String getPackKey() {
        return packKey;
    }

    public void setPackKey(String packKey) {
        this.packKey = packKey;
    }

    public TrainingStrategy getStrategy() {
        return strategy;
    }

    public void setStrategy(TrainingStrategy strategy) {
        this.strategy = strategy;
    }

    public TrainingJobStatus getStatus() {
        return status;
    }

    public void setStatus(TrainingJobStatus status) {
        this.status = status;
    }

    public int getRequestedEpisodes() {
        return requestedEpisodes;
    }

    public void setRequestedEpisodes(int requestedEpisodes) {
        this.requestedEpisodes = requestedEpisodes;
    }

    public int getCompletedEpisodes() {
        return completedEpisodes;
    }

    public void setCompletedEpisodes(int completedEpisodes) {
        this.completedEpisodes = completedEpisodes;
    }

    public int getCost() {
        return cost;
    }

    public void setCost(int cost) {
        this.cost = cost;
    }

    public long getSeed() {
        return seed;
    }

    public void setSeed(long seed) {
        this.seed = seed;
    }

    public JsonNode getConfig() {
        return config;
    }

    public void setConfig(JsonNode config) {
        this.config = config;
    }

    public TrainingCheckpoint getCheckpoint() {
        return checkpoint;
    }

    public void setCheckpoint(TrainingCheckpoint checkpoint) {
        this.checkpoint = checkpoint;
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

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(Instant finishedAt) {
        this.finishedAt = finishedAt;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public void setErrorCode(String errorCode) {
        this.errorCode = errorCode;
    }
}
