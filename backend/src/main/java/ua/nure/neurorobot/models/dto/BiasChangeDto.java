package ua.nure.neurorobot.models.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Schema {@code BiasChangeDto} of the REST contract.
 *
 * @param layer Index into {@code parameters.biases} (target layer index minus one)
 * @param index required
 * @param value required
 */
@Schema(description = "Schema `BiasChangeDto` of the REST contract.")
public record BiasChangeDto(
        @Schema(description = "Index into `parameters.biases` (target layer index minus one).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(4L)
        Integer layer,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(15L)
        Integer index,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("-1") @DecimalMax("1")
        Double value) {
}
