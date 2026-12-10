package ua.nure.neurorobot.worlds.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Schema {@code WorldLevelSummaryDto} of the REST contract.
 *
 * @param stageNo required
 * @param name required
 */
@Schema(description = "Schema `WorldLevelSummaryDto` of the REST contract.")
public record WorldLevelSummaryDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(2L)
        Integer stageNo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 60)
        String name) {
}
