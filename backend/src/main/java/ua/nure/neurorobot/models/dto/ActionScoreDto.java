package ua.nure.neurorobot.models.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Schema {@code ActionScoreDto} of the REST contract.
 *
 * @param actionKey required
 * @param value Q(s, a) - an estimate, not a probability
 */
@Schema(description = "Schema `ActionScoreDto` of the REST contract.")
public record ActionScoreDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 40)
        String actionKey,
        @Schema(description = "Q(s, a) - an estimate, not a probability.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Double value) {
}
