package ua.nure.neurorobot.models.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Schema {@code WeightChangeDto} of the REST contract.
 *
 * @param layer Index into {@code parameters.weights} (the source layer)
 * @param to Neuron index in the target layer
 * @param from Neuron index in the source layer
 * @param value required
 */
@Schema(description = "Schema `WeightChangeDto` of the REST contract.")
public record WeightChangeDto(
        @Schema(description = "Index into `parameters.weights` (the source layer).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(4L)
        Integer layer,
        @Schema(description = "Neuron index in the target layer.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(15L)
        Integer to,
        @Schema(description = "Neuron index in the source layer.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(15L)
        Integer from,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("-1") @DecimalMax("1")
        Double value) {
}
