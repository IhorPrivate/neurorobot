package ua.nure.neurorobot.models.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Schema {@code ModelVersionSummaryDto} of the REST contract.
 *
 * @param id required
 * @param revision required
 * @param parentModelId required; may be null
 * @param sourceModelId required; may be null
 * @param stageNo required
 * @param origin required
 * @param hiddenLayerSizes required
 * @param observationKeys required
 * @param current required
 * @param createdAt required
 */
@Schema(description = "Schema `ModelVersionSummaryDto` of the REST contract.")
public record ModelVersionSummaryDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L)
        Integer revision,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        UUID parentModelId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        UUID sourceModelId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(2L)
        Integer stageNo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        ModelOrigin origin,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 4)
        List<@Min(1L) @Max(16L) Integer> hiddenLayerSizes,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 1, max = 16)
        List<@Size(max = 40) String> observationKeys,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Boolean current,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Instant createdAt) {
}
