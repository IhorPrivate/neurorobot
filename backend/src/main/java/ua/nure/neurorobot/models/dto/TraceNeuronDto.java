package ua.nure.neurorobot.models.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Schema {@code TraceNeuronDto} of the REST contract.
 *
 * @param index required
 * @param key Observation key (INPUT) or action key (OUTPUT); null for DENSE; may be null
 * @param weightedSum For INPUT - the feature value
 * @param bias 0 for INPUT
 * @param activation required
 */
@Schema(description = "Schema `TraceNeuronDto` of the REST contract.")
public record TraceNeuronDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(15L)
        Integer index,
        @Schema(description = "Observation key (INPUT) or action key (OUTPUT); null for DENSE.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Size(max = 40)
        String key,
        @Schema(description = "For INPUT - the feature value.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Double weightedSum,
        @Schema(description = "0 for INPUT.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("-1") @DecimalMax("1")
        Double bias,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Double activation) {
}
