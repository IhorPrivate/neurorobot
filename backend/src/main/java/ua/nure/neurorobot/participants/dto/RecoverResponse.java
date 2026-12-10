package ua.nure.neurorobot.participants.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Schema {@code RecoverResponse} of the REST contract.
 *
 * @param participantId required
 * @param sessionId required
 * @param stateVersion Monotonic version of a mutable state (session or participant)
 */
@Schema(description = "Schema `RecoverResponse` of the REST contract.")
public record RecoverResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID participantId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID sessionId,
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long stateVersion) {
}
