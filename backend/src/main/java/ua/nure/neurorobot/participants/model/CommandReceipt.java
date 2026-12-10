package ua.nure.neurorobot.participants.model;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;

/**
 * Stored answer of a player command, returned again when the command is repeated.
 * Table {@code command_receipts} of {@code V1__init.sql}; the mapping is proved by Hibernate {@code validate} at start-up.
 * Columns that the SQL fills by default ({@code now()}) are set by the owning service from the application clock.
 * Never leaves the service layer of this module. Owner: {@code feature/07-participants}.
 */
@Entity
@Table(name = "command_receipts")
public class CommandReceipt {

    @EmbeddedId
    private CommandReceiptId id;

    @Column(name = "command_type", nullable = false, length = 60)
    private String commandType;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Column(name = "response_status", nullable = false)
    private int responseStatus;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "result_payload", nullable = false)
    private JsonNode resultPayload;

    @Column(name = "state_version_after", nullable = false)
    private long stateVersionAfter;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** For JPA and for the owning service, which fills the fields through the setters. */
    public CommandReceipt() {
    }

    public CommandReceiptId getId() {
        return id;
    }

    public void setId(CommandReceiptId id) {
        this.id = id;
    }

    public String getCommandType() {
        return commandType;
    }

    public void setCommandType(String commandType) {
        this.commandType = commandType;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public void setRequestHash(String requestHash) {
        this.requestHash = requestHash;
    }

    public int getResponseStatus() {
        return responseStatus;
    }

    public void setResponseStatus(int responseStatus) {
        this.responseStatus = responseStatus;
    }

    public JsonNode getResultPayload() {
        return resultPayload;
    }

    public void setResultPayload(JsonNode resultPayload) {
        this.resultPayload = resultPayload;
    }

    public long getStateVersionAfter() {
        return stateVersionAfter;
    }

    public void setStateVersionAfter(long stateVersionAfter) {
        this.stateVersionAfter = stateVersionAfter;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
