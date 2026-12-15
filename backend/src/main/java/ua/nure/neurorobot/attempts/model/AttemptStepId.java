package ua.nure.neurorobot.attempts.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Primary key of {@link AttemptStep} (table {@code attempt_steps}). */
@Embeddable
public class AttemptStepId implements Serializable {

    private static final long serialVersionUID = 1L;

    @Column(name = "attempt_id", nullable = false, updatable = false)
    private UUID attemptId;

    @Column(name = "step_no", nullable = false, updatable = false)
    private Integer stepNo;

    /** For JPA. */
    protected AttemptStepId() {
    }

    /**
     * @param attemptId column {@code attempt_id}
     * @param stepNo column {@code step_no}
     */
    public AttemptStepId(UUID attemptId, Integer stepNo) {
        this.attemptId = attemptId;
        this.stepNo = stepNo;
    }

    public UUID getAttemptId() {
        return attemptId;
    }

    public Integer getStepNo() {
        return stepNo;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof AttemptStepId that)) {
            return false;
        }
        return Objects.equals(attemptId, that.attemptId) && Objects.equals(stepNo, that.stepNo);
    }

    @Override
    public int hashCode() {
        return Objects.hash(attemptId, stepNo);
    }
}
