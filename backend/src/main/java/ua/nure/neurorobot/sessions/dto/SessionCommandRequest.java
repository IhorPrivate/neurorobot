package ua.nure.neurorobot.sessions.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Schema {@code SessionCommandRequest} of the REST contract.
 *
 * @param commandId required
 * @param expectedStateVersion Monotonic version of a mutable state (session or participant)
 */
@Schema(description = "Schema `SessionCommandRequest` of the REST contract.")
public record SessionCommandRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID commandId,
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long expectedStateVersion) {
}
