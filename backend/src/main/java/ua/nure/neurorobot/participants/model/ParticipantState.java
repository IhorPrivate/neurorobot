package ua.nure.neurorobot.participants.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * The mutable head of a player: stage, current model, balance, busy flags and the state version.
 * Table {@code participant_state} of {@code V1__init.sql}; the mapping is proved by Hibernate {@code validate} at start-up.
 * Columns that the SQL fills by default ({@code now()}) are set by the owning service from the application clock.
 * Never leaves the service layer of this module. Owner: {@code feature/07-participants}.
 */
@Entity
@Table(name = "participant_state")
public class ParticipantState {

    @Id
    @Column(name = "participant_id", nullable = false, updatable = false)
    private UUID participantId;

    @Column(name = "current_stage", nullable = false)
    private int currentStage;

    @Column(name = "current_model_id")
    private UUID currentModelId;

    @Column(name = "wallet_balance", nullable = false)
    private int walletBalance;

    @Column(name = "active_attempt_id")
    private UUID activeAttemptId;

    @Column(name = "active_training_job_id")
    private UUID activeTrainingJobId;

    @Column(name = "state_version", nullable = false)
    private long stateVersion;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** For JPA and for the owning service, which fills the fields through the setters. */
    public ParticipantState() {
    }

    public UUID getParticipantId() {
        return participantId;
    }

    public void setParticipantId(UUID participantId) {
        this.participantId = participantId;
    }

    public int getCurrentStage() {
        return currentStage;
    }

    public void setCurrentStage(int currentStage) {
        this.currentStage = currentStage;
    }

    public UUID getCurrentModelId() {
        return currentModelId;
    }

    public void setCurrentModelId(UUID currentModelId) {
        this.currentModelId = currentModelId;
    }

    public int getWalletBalance() {
        return walletBalance;
    }

    public void setWalletBalance(int walletBalance) {
        this.walletBalance = walletBalance;
    }

    public UUID getActiveAttemptId() {
        return activeAttemptId;
    }

    public void setActiveAttemptId(UUID activeAttemptId) {
        this.activeAttemptId = activeAttemptId;
    }

    public UUID getActiveTrainingJobId() {
        return activeTrainingJobId;
    }

    public void setActiveTrainingJobId(UUID activeTrainingJobId) {
        this.activeTrainingJobId = activeTrainingJobId;
    }

    public long getStateVersion() {
        return stateVersion;
    }

    public void setStateVersion(long stateVersion) {
        this.stateVersion = stateVersion;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
