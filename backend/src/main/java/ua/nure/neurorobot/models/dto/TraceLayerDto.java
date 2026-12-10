package ua.nure.neurorobot.models.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import ua.nure.neurorobot.ai.Activation;
import ua.nure.neurorobot.ai.LayerKind;

/**
 * Schema {@code TraceLayerDto} of the REST contract.
 *
 * @param index required
 * @param kind required
 * @param activation required
 * @param neurons required
 */
@Schema(description = "Schema `TraceLayerDto` of the REST contract.")
public record TraceLayerDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(5L)
        Integer index,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        LayerKind kind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Activation activation,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 1, max = 16)
        List<@Valid TraceNeuronDto> neurons) {
}
