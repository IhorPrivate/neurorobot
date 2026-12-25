package ua.nure.neurorobot.sessions.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Schema {@code UnlockStageRequest} of the REST contract.
 *
 * @param commandId required
 * @param expectedStateVersion Monotonic version of a mutable state (session or participant)
 * @param stage The stage to open; must be the current stage plus one. At the last level of the session's world the
 *              command is refused with {@code 409 ILLEGAL_TRANSITION}
 */
@Schema(description = "Schema `UnlockStageRequest` of the REST contract.")
public record UnlockStageRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID commandId,
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long expectedStateVersion,
        @Schema(description = "The stage to open; must be the current stage plus one. At the last level of the session's world the command is refused with `409 ILLEGAL_TRANSITION`.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(2L) @Max(2L) // SABOTAGE U04
        Integer stage) {
}
