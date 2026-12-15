package ua.nure.neurorobot.models.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * Schema {@code ModelDiffResponse} of the REST contract.
 *
 * @param fromModelId required
 * @param fromRevision required
 * @param toModelId required
 * @param toRevision required
 * @param comparable False when the architectures differ; then {@code weights} and {@code biases} are empty
 * @param changedCount Number of entries whose delta is not 0
 * @param weights Every weight of the model, changed or not
 * @param biases required
 */
@Schema(description = "Schema `ModelDiffResponse` of the REST contract.")
public record ModelDiffResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID fromModelId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L)
        Integer fromRevision,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID toModelId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L)
        Integer toRevision,
        @Schema(description = "False when the architectures differ; then `weights` and `biases` are empty.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Boolean comparable,
        @Schema(description = "Number of entries whose delta is not 0.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Integer changedCount,
        @Schema(description = "Every weight of the model, changed or not.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 1280)
        List<@Valid WeightDiffDto> weights,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 80)
        List<@Valid BiasDiffDto> biases) {
}
