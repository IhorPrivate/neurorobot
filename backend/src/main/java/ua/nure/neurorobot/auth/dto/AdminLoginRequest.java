package ua.nure.neurorobot.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Schema {@code AdminLoginRequest} of the REST contract.
 *
 * @param username required
 * @param password required
 */
@Schema(description = "Schema `AdminLoginRequest` of the REST contract.")
public record AdminLoginRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 3, max = 80)
        String username,
        @Schema(format = "password", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 8, max = 200)
        String password) {
}
