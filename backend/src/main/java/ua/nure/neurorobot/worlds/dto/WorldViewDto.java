package ua.nure.neurorobot.worlds.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import ua.nure.neurorobot.worlds.sdk.WorldType;

/**
 * The part of the world manifest a client may see. Reward values, seeds and training hyperparameters are not included.
 *
 * @param worldKey required
 * @param worldVersion required
 * @param title required
 * @param description required
 * @param type required
 * @param observations Every observation key of the world, base and purchasable, in manifest order
 * @param actions required
 * @param levels required
 * @param scoring required
 * @param strategies required
 * @param weightStep Slider step of the weight editor
 * @param cta required; may be null
 */
@Schema(description = "The part of the world manifest a client may see. Reward values, seeds and training hyperparameters are not included.")
public record WorldViewDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^[a-z][a-z0-9-]{1,63}$")
        String worldKey,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 32) @Pattern(regexp = "^\\d+\\.\\d+\\.\\d+$")
        String worldVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 80)
        String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 400)
        String description,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        WorldType type,
        @Schema(description = "Every observation key of the world, base and purchasable, in manifest order.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 1, max = 16)
        List<@Valid ObservationKeyDto> observations,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 2, max = 8)
        List<@Valid ActionKeyDto> actions,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 2, max = 5)
        List<@Valid WorldLevelViewDto> levels,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        ScoringPolicyDto scoring,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 3, max = 3)
        List<@Valid StrategyViewDto> strategies,
        @Schema(description = "Slider step of the weight editor.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("1")
        Double weightStep,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Valid
        CtaDto cta) {
}
