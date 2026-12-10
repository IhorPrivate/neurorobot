package ua.nure.neurorobot.participants.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

/**
 * Schema {@code ParticipantDto} of the REST contract.
 *
 * @param participantId required
 * @param alias required
 * @param robotName required
 * @param avatar required
 * @param status required
 * @param online A socket is connected or a heartbeat arrived within 45 s
 * @param joinedAt required
 * @param lastSeenAt required; may be null
 */
@Schema(description = "Schema `ParticipantDto` of the REST contract.")
public record ParticipantDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID participantId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 2, max = 20)
        String alias,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 2, max = 20)
        String robotName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        AvatarDto avatar,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        ParticipantStatus status,
        @Schema(description = "A socket is connected or a heartbeat arrived within 45 s.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Boolean online,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Instant joinedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        Instant lastSeenAt) {
}
