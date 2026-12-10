package ua.nure.neurorobot.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

/**
 * Schema {@code ScreenAccessResponse} of the REST contract.
 *
 * @param sessionId required
 * @param expiresAt required
 */
@Schema(description = "Schema `ScreenAccessResponse` of the REST contract.")
public record ScreenAccessResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID sessionId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Instant expiresAt) {
}
