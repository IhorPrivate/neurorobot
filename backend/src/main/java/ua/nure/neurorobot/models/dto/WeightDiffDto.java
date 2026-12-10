package ua.nure.neurorobot.models.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Schema {@code WeightDiffDto} of the REST contract.
 *
 * @param layer required
 * @param to required
 * @param from required
 * @param before required
 * @param after required
 * @param delta required
 */
@Schema(description = "Schema `WeightDiffDto` of the REST contract.")
public record WeightDiffDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(4L)
        Integer layer,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(15L)
        Integer to,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(15L)
        Integer from,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("-1") @DecimalMax("1")
        Double before,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("-1") @DecimalMax("1")
        Double after,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("-2") @DecimalMax("2")
        Double delta) {
}
