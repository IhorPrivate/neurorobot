package ua.nure.neurorobot.attempts.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;

/**
 * One tick of a scored run: observation, action, Q-values, reward and the resulting state. Append-only.
 * Table {@code attempt_steps} of {@code V1__init.sql}; the mapping is proved by Hibernate {@code validate} at start-up.
 * Columns that the SQL fills by default ({@code now()}) are set by the owning service from the application clock.
 * Never leaves the service layer of this module. Owner: {@code feature/10-attempts}.
 */
@Entity
@Table(name = "attempt_steps")
@Immutable
public class AttemptStep {

    @EmbeddedId
    private AttemptStepId id;

    /** JSON array of feature values. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "observation", nullable = false)
    private JsonNode observation;

    @Column(name = "action", nullable = false, length = 60)
    private String action;

    /** JSON array of Q-values in action-key order. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "q_values", nullable = false)
    private JsonNode qValues;

    @Column(name = "reward", nullable = false, precision = 12, scale = 4)
    private BigDecimal reward;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "resulting_state", nullable = false)
    private EnvironmentState resultingState;

    /** JSON array of world outcome keys. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "events", nullable = false)
    private JsonNode events;

    @Column(name = "mistakes_delta", nullable = false)
    private int mistakesDelta;

    /** For JPA and for the owning service, which fills the fields through the setters. */
    public AttemptStep() {
    }

    public AttemptStepId getId() {
        return id;
    }

    public void setId(AttemptStepId id) {
        this.id = id;
    }

    public JsonNode getObservation() {
        return observation;
    }

    public void setObservation(JsonNode observation) {
        this.observation = observation;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public JsonNode getQValues() {
        return qValues;
    }

    public void setQValues(JsonNode qValues) {
        this.qValues = qValues;
    }

    public BigDecimal getReward() {
        return reward;
    }

    public void setReward(BigDecimal reward) {
        this.reward = reward;
    }

    public EnvironmentState getResultingState() {
        return resultingState;
    }

    public void setResultingState(EnvironmentState resultingState) {
        this.resultingState = resultingState;
    }

    public JsonNode getEvents() {
        return events;
    }

    public void setEvents(JsonNode events) {
        this.events = events;
    }

    public int getMistakesDelta() {
        return mistakesDelta;
    }

    public void setMistakesDelta(int mistakesDelta) {
        this.mistakesDelta = mistakesDelta;
    }
}
