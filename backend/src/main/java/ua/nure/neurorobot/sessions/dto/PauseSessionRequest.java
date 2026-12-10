package ua.nure.neurorobot.sessions.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Schema {@code PauseSessionRequest} of the REST contract.
 *
 * @param commandId required
 * @param expectedStateVersion Monotonic version of a mutable state (session or participant)
 * @param message Plain text for the pause overlay; may be null
 */
@Schema(description = "Schema `PauseSessionRequest` of the REST contract.")
public record PauseSessionRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID commandId,
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long expectedStateVersion,
        @Schema(description = "Plain text for the pause overlay.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        @Size(max = 200)
        String message) {
}
