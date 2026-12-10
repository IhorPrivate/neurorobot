package ua.nure.neurorobot.models.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * One real forward pass. {@code contribution = weight * input}; {@code weightedSum = sum of contributions + bias}; {@code activation = f(weightedSum)}.
 *
 * @param modelId required
 * @param revision required
 * @param source The recorded step this trace belongs to; null for a static observation; may be null
 * @param observationKeys required
 * @param observation required
 * @param layers required
 * @param edges required
 * @param actionScores required
 * @param chosenAction The action with the highest score; ties go to the first one in {@code actionKeys} order
 */
@Schema(description = "One real forward pass. `contribution = weight * input`; `weightedSum = sum of contributions + bias`; `activation = f(weightedSum)`.")
public record DecisionTraceResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID modelId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L)
        Integer revision,
        @Schema(description = "The recorded step this trace belongs to; null for a static observation.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Valid
        TraceSourceDto source,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 1, max = 16)
        List<@Size(max = 40) String> observationKeys,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 1, max = 16)
        List<@DecimalMin("-1") @DecimalMax("1") Double> observation,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 2, max = 6)
        List<@Valid TraceLayerDto> layers,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 1280)
        List<@Valid TraceEdgeDto> edges,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 2, max = 8)
        List<@Valid ActionScoreDto> actionScores,
        @Schema(description = "The action with the highest score; ties go to the first one in `actionKeys` order.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 40)
        String chosenAction) {
}
