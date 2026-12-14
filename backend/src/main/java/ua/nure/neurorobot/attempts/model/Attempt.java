package ua.nure.neurorobot.attempts.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ua.nure.neurorobot.attempts.dto.AttemptEndReason;
import ua.nure.neurorobot.attempts.dto.AttemptStatus;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;

/**
 * A scored run (at most 3 per stage): frozen model and seed, live state, mistakes and scores.
 * Table {@code attempts} of {@code V1__init.sql}; the mapping is proved by Hibernate {@code validate} at start-up.
 * Columns that the SQL fills by default ({@code now()}) are set by the owning service from the application clock.
 * Never leaves the service layer of this module. Owner: {@code feature/10-attempts}.
 */
@Entity
@Table(name = "attempts")
public class Attempt {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "participant_id", nullable = false)
    private UUID participantId;

    @Column(name = "stage_no", nullable = false)
    private int stageNo;

    @Column(name = "attempt_no", nullable = false)
    private int attemptNo;

    @Column(name = "model_id", nullable = false)
    private UUID modelId;

    @Column(name = "world_key", nullable = false, length = 64)
    private String worldKey;

    @Column(name = "world_version", nullable = false, length = 32)
    private String worldVersion;

    @Column(name = "environment_seed", nullable = false)
    private long environmentSeed;

    @Column(name = "environment_digest", nullable = false, length = 64)
    private String environmentDigest;

    @Column(name = "command_id", nullable = false)
    private UUID commandId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private AttemptStatus status = AttemptStatus.RUNNING;

    @Enumerated(EnumType.STRING)
    @Column(name = "end_reason", length = 24)
    private AttemptEndReason endReason;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    /** Last confirmed environment state. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "current_state", nullable = false)
    private EnvironmentState currentState;

    @Version
    @Column(name = "state_version", nullable = false)
    private int stateVersion;

    @Column(name = "steps", nullable = false)
    private int steps;

    @Column(name = "mistakes", nullable = false)
    private int mistakes;

    @Column(name = "collisions", nullable = false)
    private int collisions;

    @Column(name = "dangerous_decisions", nullable = false)
    private int dangerousDecisions;

    @Column(name = "other_mistakes", nullable = false)
    private int otherMistakes;

    @Column(name = "bonuses_collected", nullable = false)
    private int bonusesCollected;

    @Column(name = "simulated_ticks")
    private Integer simulatedTicks;

    @Column(name = "quality_score", precision = 6, scale = 3)
    private BigDecimal qualityScore;

    @Column(name = "speed_score", precision = 6, scale = 3)
    private BigDecimal speedScore;

    @Column(name = "combined_score", precision = 6, scale = 3)
    private BigDecimal combinedScore;

    @Column(name = "reward_sum", nullable = false, precision = 12, scale = 4)
    private BigDecimal rewardSum = BigDecimal.ZERO;

    @Column(name = "coins_earned", nullable = false)
    private int coinsEarned;

    /** For JPA and for the owning service, which fills the fields through the setters. */
    public Attempt() {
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

    public int getAttemptNo() {
        return attemptNo;
    }

    public void setAttemptNo(int attemptNo) {
        this.attemptNo = attemptNo;
    }

    public UUID getModelId() {
        return modelId;
    }

    public void setModelId(UUID modelId) {
        this.modelId = modelId;
    }

    public String getWorldKey() {
        return worldKey;
    }

    public void setWorldKey(String worldKey) {
        this.worldKey = worldKey;
    }

    public String getWorldVersion() {
        return worldVersion;
    }

    public void setWorldVersion(String worldVersion) {
        this.worldVersion = worldVersion;
    }

    public long getEnvironmentSeed() {
        return environmentSeed;
    }

    public void setEnvironmentSeed(long environmentSeed) {
        this.environmentSeed = environmentSeed;
    }

    public String getEnvironmentDigest() {
        return environmentDigest;
    }

    public void setEnvironmentDigest(String environmentDigest) {
        this.environmentDigest = environmentDigest;
    }

    public UUID getCommandId() {
        return commandId;
    }

    public void setCommandId(UUID commandId) {
        this.commandId = commandId;
    }

    public AttemptStatus getStatus() {
        return status;
    }

    public void setStatus(AttemptStatus status) {
        this.status = status;
    }

    public AttemptEndReason getEndReason() {
        return endReason;
    }

    public void setEndReason(AttemptEndReason endReason) {
        this.endReason = endReason;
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

    public EnvironmentState getCurrentState() {
        return currentState;
    }

    public void setCurrentState(EnvironmentState currentState) {
        this.currentState = currentState;
    }

    public int getStateVersion() {
        return stateVersion;
    }

    public void setStateVersion(int stateVersion) {
        this.stateVersion = stateVersion;
    }

    public int getSteps() {
        return steps;
    }

    public void setSteps(int steps) {
        this.steps = steps;
    }

    public int getMistakes() {
        return mistakes;
    }

    public void setMistakes(int mistakes) {
        this.mistakes = mistakes;
    }

    public int getCollisions() {
        return collisions;
    }

    public void setCollisions(int collisions) {
        this.collisions = collisions;
    }

    public int getDangerousDecisions() {
        return dangerousDecisions;
    }

    public void setDangerousDecisions(int dangerousDecisions) {
        this.dangerousDecisions = dangerousDecisions;
    }

    public int getOtherMistakes() {
        return otherMistakes;
    }

    public void setOtherMistakes(int otherMistakes) {
        this.otherMistakes = otherMistakes;
    }

    public int getBonusesCollected() {
        return bonusesCollected;
    }

    public void setBonusesCollected(int bonusesCollected) {
        this.bonusesCollected = bonusesCollected;
    }

    public Integer getSimulatedTicks() {
        return simulatedTicks;
    }

    public void setSimulatedTicks(Integer simulatedTicks) {
        this.simulatedTicks = simulatedTicks;
    }

    public BigDecimal getQualityScore() {
        return qualityScore;
    }

    public void setQualityScore(BigDecimal qualityScore) {
        this.qualityScore = qualityScore;
    }

    public BigDecimal getSpeedScore() {
        return speedScore;
    }

    public void setSpeedScore(BigDecimal speedScore) {
        this.speedScore = speedScore;
    }

    public BigDecimal getCombinedScore() {
        return combinedScore;
    }

    public void setCombinedScore(BigDecimal combinedScore) {
        this.combinedScore = combinedScore;
    }

    public BigDecimal getRewardSum() {
        return rewardSum;
    }

    public void setRewardSum(BigDecimal rewardSum) {
        this.rewardSum = rewardSum;
    }

    public int getCoinsEarned() {
        return coinsEarned;
    }

    public void setCoinsEarned(int coinsEarned) {
        this.coinsEarned = coinsEarned;
    }
}
