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
 * @param overallScore Sum of the best combined scores of the levels run divided by their number L; a level without
 *                     success counts as 0. L by the session: ACTIVE {@code stage}, FINISHED {@code stage - 1},
 *                     CANCELLED {@code stage}, LOBBY 0 (the score is then 0)
 * @param finalStanding The participant's own places; present only after the session is FINISHED; may be null
 */
@Schema(description = "Schema `PlayerScoresDto` of the REST contract.")
public record PlayerScoresDto(
        @Schema(description = "One entry per stage that has a best successful attempt.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 5)
        List<@Valid StageScoreDto> stages,
        @Schema(description = "Sum of the best combined scores of the levels run divided by their number L; a level without success counts as 0. L by the session: ACTIVE `stage`, FINISHED `stage - 1`, CANCELLED `stage`, LOBBY 0 (the score is then 0).",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("0") @DecimalMax("100")
        BigDecimal overallScore,
        @Schema(description = "The participant's own places; present only after the session is FINISHED.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Valid
        FinalStandingDto finalStanding) {
}
