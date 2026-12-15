package ua.nure.neurorobot.participants.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Primary key of {@link CommandReceipt} (table {@code command_receipts}). */
@Embeddable
public class CommandReceiptId implements Serializable {

    private static final long serialVersionUID = 1L;

    @Column(name = "participant_id", nullable = false, updatable = false)
    private UUID participantId;

    @Column(name = "command_id", nullable = false, updatable = false)
    private UUID commandId;

    /** For JPA. */
    protected CommandReceiptId() {
    }

    /**
     * @param participantId column {@code participant_id}
     * @param commandId column {@code command_id}
     */
    public CommandReceiptId(UUID participantId, UUID commandId) {
        this.participantId = participantId;
        this.commandId = commandId;
    }

    public UUID getParticipantId() {
        return participantId;
    }

    public UUID getCommandId() {
        return commandId;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof CommandReceiptId that)) {
            return false;
        }
        return Objects.equals(participantId, that.participantId) && Objects.equals(commandId, that.commandId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(participantId, commandId);
    }
}
