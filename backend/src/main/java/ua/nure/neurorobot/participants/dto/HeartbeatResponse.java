package ua.nure.neurorobot.participants.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;

/**
 * Schema {@code HeartbeatResponse} of the REST contract.
 *
 * @param serverTime required
 * @param sessionVersion Monotonic version of a mutable state (session or participant)
 * @param stateVersion Monotonic version of a mutable state (session or participant)
 */
@Schema(description = "Schema `HeartbeatResponse` of the REST contract.")
public record HeartbeatResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Instant serverTime,
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long sessionVersion,
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long stateVersion) {
}
