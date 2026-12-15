package ua.nure.neurorobot.scores.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;

/**
 * Schema {@code PlayerScoresDto} of the REST contract.
 *
 * @param stages One entry per stage that has a best successful attempt
 * @param overallScore (best of stage 1 + best of stage 2) / 2; a stage without success counts as 0
 * @param finalStanding The participant's own places; present only after the session is FINISHED; may be null
 */
@Schema(description = "Schema `PlayerScoresDto` of the REST contract.")
public record PlayerScoresDto(
        @Schema(description = "One entry per stage that has a best successful attempt.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 2)
        List<@Valid StageScoreDto> stages,
        @Schema(description = "(best of stage 1 + best of stage 2) / 2; a stage without success counts as 0.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("0") @DecimalMax("100")
        BigDecimal overallScore,
        @Schema(description = "The participant's own places; present only after the session is FINISHED.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Valid
        FinalStandingDto finalStanding) {
}
