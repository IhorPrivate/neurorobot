package ua.nure.neurorobot.attempts.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Schema {@code AttemptStepDto} of the REST contract.
 *
 * @param stepNo required
 * @param observation Feature values before the action, in the order of the model's {@code observationKeys}
 * @param action The chosen action key
 * @param qValues Q(s, a) for every action, in the order of the model's {@code actionKeys}
 * @param reward Neutral training reward of the step; diagnostic only
 * @param events World outcome keys of the step, in the world's order (for robotics v1 - GOAL, COLLISION, HAZARD, REVISIT, BONUS, PROGRESS, REGRESS, STEP)
 * @param mistakesDelta required
 * @param state required
 */
@Schema(description = "Schema `AttemptStepDto` of the REST contract.")
public record AttemptStepDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(500L)
        Integer stepNo,
        @Schema(description = "Feature values before the action, in the order of the model's `observationKeys`.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 1, max = 16)
        List<@DecimalMin("-1") @DecimalMax("1") Double> observation,
        @Schema(description = "The chosen action key.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 60)
        String action,
        @Schema(description = "Q(s, a) for every action, in the order of the model's `actionKeys`.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 2, max = 8)
        List<Double> qValues,
        @Schema(description = "Neutral training reward of the step; diagnostic only.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Double reward,
        @Schema(description = "World outcome keys of the step, in the world's order (for robotics v1 - GOAL, COLLISION, HAZARD, REVISIT, BONUS, PROGRESS, REGRESS, STEP).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 8)
        List<@Size(max = 40) String> events,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(3L)
        Integer mistakesDelta,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        EnvironmentStateDto state) {
}
