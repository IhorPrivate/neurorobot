package ua.nure.neurorobot.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Schema {@code CsrfTokenResponse} of the REST contract.
 *
 * @param token required
 * @param headerName required
 * @param cookieName required
 */
@Schema(description = "Schema `CsrfTokenResponse` of the REST contract.")
public record CsrfTokenResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 16, max = 128)
        String token,
        @Schema(allowableValues = "X-XSRF-TOKEN", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        String headerName,
        @Schema(allowableValues = "XSRF-TOKEN", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        String cookieName) {
}
