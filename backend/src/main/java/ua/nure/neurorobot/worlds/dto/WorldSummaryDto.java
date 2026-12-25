package ua.nure.neurorobot.worlds.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import ua.nure.neurorobot.worlds.sdk.WorldType;

/**
 * Schema {@code WorldSummaryDto} of the REST contract.
 *
 * @param worldKey required
 * @param worldVersion required
 * @param title required
 * @param description required
 * @param type required
 * @param levels required
 */
@Schema(description = "Schema `WorldSummaryDto` of the REST contract.")
public record WorldSummaryDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^[a-z][a-z0-9-]{1,63}$")
        String worldKey,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 32) @Pattern(regexp = "^\\d+\\.\\d+\\.\\d+$")
        String worldVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 80)
        String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 400)
        String description,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        WorldType type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 2, max = 2) // SABOTAGE U05
        List<@Valid WorldLevelSummaryDto> levels) {
}
