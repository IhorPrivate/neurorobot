package ua.nure.neurorobot.models.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Schema {@code TraceEdgeDto} of the REST contract.
 *
 * @param layer Index into {@code parameters.weights}
 * @param from required
 * @param to required
 * @param weight required
 * @param input Activation of the source neuron
 * @param contribution required
 */
@Schema(description = "Schema `TraceEdgeDto` of the REST contract.")
public record TraceEdgeDto(
        @Schema(description = "Index into `parameters.weights`.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(4L)
        Integer layer,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(15L)
        Integer from,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(15L)
        Integer to,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("-1") @DecimalMax("1")
        Double weight,
        @Schema(description = "Activation of the source neuron.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Double input,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Double contribution) {
}
