package ua.nure.neurorobot.participants.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;

/**
 * Schema {@code JoinResponse} of the REST contract.
 *
 * @param participantId required
 * @param sessionId required
 * @param recoveryCode Personal recovery code, shown once after joining
 * @param stateVersion Monotonic version of a mutable state (session or participant)
 */
@Schema(description = "Schema `JoinResponse` of the REST contract.")
public record JoinResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID participantId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID sessionId,
        @Schema(description = "Personal recovery code, shown once after joining.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}$")
        String recoveryCode,
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long stateVersion) {
}
