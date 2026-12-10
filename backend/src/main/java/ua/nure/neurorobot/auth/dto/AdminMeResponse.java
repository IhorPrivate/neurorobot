package ua.nure.neurorobot.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

/**
 * Schema {@code AdminMeResponse} of the REST contract.
 *
 * @param adminId required
 * @param username required
 * @param sessionExpiresAt When the cookie nr_admin stops working
 */
@Schema(description = "Schema `AdminMeResponse` of the REST contract.")
public record AdminMeResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID adminId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 3, max = 80)
        String username,
        @Schema(description = "When the cookie nr_admin stops working.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Instant sessionExpiresAt) {
}
