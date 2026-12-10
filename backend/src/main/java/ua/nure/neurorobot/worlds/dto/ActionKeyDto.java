package ua.nure.neurorobot.worlds.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Schema {@code ActionKeyDto} of the REST contract.
 *
 * @param key required
 * @param title required
 * @param description required
 */
@Schema(description = "Schema `ActionKeyDto` of the REST contract.")
public record ActionKeyDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,39}$")
        String key,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 60)
        String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 200)
        String description) {
}
