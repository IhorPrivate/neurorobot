package ua.nure.neurorobot.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Schema {@code ScreenAccessRequest} of the REST contract.
 *
 * @param token Screen token from the fragment of the screen URL
 */
@Schema(description = "Schema `ScreenAccessRequest` of the REST contract.")
public record ScreenAccessRequest(
        @Schema(description = "Screen token from the fragment of the screen URL.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 32, max = 128)
        String token) {
}
