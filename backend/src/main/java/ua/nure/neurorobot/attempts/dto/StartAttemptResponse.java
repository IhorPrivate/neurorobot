package ua.nure.neurorobot.attempts.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Schema {@code StartAttemptResponse} of the REST contract.
 *
 * @param stateVersion Monotonic version of a mutable state (session or participant)
 * @param attempt required
 * @param initialState required
 * @param tickIntervalMs required
 */
@Schema(description = "Schema `StartAttemptResponse` of the REST contract.")
public record StartAttemptResponse(
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long stateVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        AttemptDto attempt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        EnvironmentStateDto initialState,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(50L) @Max(2000L)
        Integer tickIntervalMs) {
}
