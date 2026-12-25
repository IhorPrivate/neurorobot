package ua.nure.neurorobot.scores.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.UUID;
import ua.nure.neurorobot.participants.dto.AvatarDto;

/**
 * Schema {@code NominationRowDto} of the REST contract.
 *
 * @param position required
 * @param participantId required
 * @param alias required
 * @param robotName required
 * @param avatar required
 * @param value Sum of the value over the best attempts of the levels run divided by their number L (see
 *              {@code LeaderboardView.stage}); a level without success counts as 0
 */
@Schema(description = "Schema `NominationRowDto` of the REST contract.")
public record NominationRowDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(100L)
        Integer position,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID participantId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 20)
        String alias,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 20)
        String robotName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        AvatarDto avatar,
        @Schema(description = "Sum of the value over the best attempts of the levels run divided by their number L (see `LeaderboardView.stage`); a level without success counts as 0.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("0") @DecimalMax("100")
        BigDecimal value) {
}
