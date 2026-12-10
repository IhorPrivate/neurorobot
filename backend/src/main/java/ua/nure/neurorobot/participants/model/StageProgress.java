package ua.nure.neurorobot.participants.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import ua.nure.neurorobot.sessions.dto.StageStatus;

/**
 * Per participant and stage: open or closed, and the scored attempts used (limit 3).
 * Table {@code stage_progress} of {@code V1__init.sql}; the mapping is proved by Hibernate {@code validate} at start-up.
 * Columns that the SQL fills by default ({@code now()}) are set by the owning service from the application clock.
 * Never leaves the service layer of this module. Owner: {@code feature/07-participants}.
 */
@Entity
@Table(name = "stage_progress")
public class StageProgress {

    @EmbeddedId
    private StageProgressId id;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    private StageStatus status = StageStatus.LOCKED;

    @Column(name = "attempts_used", nullable = false)
    private int attemptsUsed;

    @Column(name = "unlocked_at")
    private Instant unlockedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "version", nullable = false)
    private long version;

    /** For JPA and for the owning service, which fills the fields through the setters. */
    public StageProgress() {
    }

    public StageProgressId getId() {
        return id;
    }

    public void setId(StageProgressId id) {
        this.id = id;
    }

    public StageStatus getStatus() {
        return status;
    }

    public void setStatus(StageStatus status) {
        this.status = status;
    }

    public int getAttemptsUsed() {
        return attemptsUsed;
    }

    public void setAttemptsUsed(int attemptsUsed) {
        this.attemptsUsed = attemptsUsed;
    }

    public Instant getUnlockedAt() {
        return unlockedAt;
    }

    public void setUnlockedAt(Instant unlockedAt) {
        this.unlockedAt = unlockedAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public void setClosedAt(Instant closedAt) {
        this.closedAt = closedAt;
    }

    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }
}
