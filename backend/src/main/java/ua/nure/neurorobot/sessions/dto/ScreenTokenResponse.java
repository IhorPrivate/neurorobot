package ua.nure.neurorobot.sessions.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Schema {@code ScreenTokenResponse} of the REST contract.
 *
 * @param sessionId required
 * @param screenUrl required
 * @param screenToken required
 */
@Schema(description = "Schema `ScreenTokenResponse` of the REST contract.")
public record ScreenTokenResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID sessionId,
        @Schema(format = "uri", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        String screenUrl,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 32, max = 128)
        String screenToken) {
}
