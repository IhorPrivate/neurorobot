package ua.nure.neurorobot.sessions.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Schema {@code CreateSessionRequest} of the REST contract.
 *
 * @param commandId required
 * @param worldKey required
 * @param worldVersion required
 */
@Schema(description = "Schema `CreateSessionRequest` of the REST contract.")
public record CreateSessionRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID commandId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^[a-z][a-z0-9-]{1,63}$")
        String worldKey,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 32) @Pattern(regexp = "^\\d+\\.\\d+\\.\\d+$")
        String worldVersion) {
}
