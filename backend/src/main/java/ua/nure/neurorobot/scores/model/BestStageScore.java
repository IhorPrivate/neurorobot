package ua.nure.neurorobot.scores.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * The one best successful attempt per participant and stage (quality and speed from the same attempt).
 * Table {@code best_stage_scores} of {@code V1__init.sql}; the mapping is proved by Hibernate {@code validate} at start-up.
 * Columns that the SQL fills by default ({@code now()}) are set by the owning service from the application clock.
 * Never leaves the service layer of this module. Owner: {@code feature/12-scores}.
 */
@Entity
@Table(name = "best_stage_scores")
public class BestStageScore {

    @EmbeddedId
    private BestStageScoreId id;

    @Column(name = "attempt_id", nullable = false)
    private UUID attemptId;

    @Column(name = "attempt_no", nullable = false)
    private int attemptNo;

    @Column(name = "quality_score", nullable = false, precision = 6, scale = 3)
    private BigDecimal qualityScore;

    @Column(name = "speed_score", nullable = false, precision = 6, scale = 3)
    private BigDecimal speedScore;

    @Column(name = "combined_score", nullable = false, precision = 6, scale = 3)
    private BigDecimal combinedScore;

    @Column(name = "simulated_ticks", nullable = false)
    private int simulatedTicks;

    @Column(name = "achieved_at", nullable = false)
    private Instant achievedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** For JPA and for the owning service, which fills the fields through the setters. */
    public BestStageScore() {
    }

    public BestStageScoreId getId() {
        return id;
    }

    public void setId(BestStageScoreId id) {
        this.id = id;
    }

    public UUID getAttemptId() {
        return attemptId;
    }

    public void setAttemptId(UUID attemptId) {
        this.attemptId = attemptId;
    }

    public int getAttemptNo() {
        return attemptNo;
    }

    public void setAttemptNo(int attemptNo) {
        this.attemptNo = attemptNo;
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

    public int getSimulatedTicks() {
        return simulatedTicks;
    }

    public void setSimulatedTicks(int simulatedTicks) {
        this.simulatedTicks = simulatedTicks;
    }

    public Instant getAchievedAt() {
        return achievedAt;
    }

    public void setAchievedAt(Instant achievedAt) {
        this.achievedAt = achievedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
