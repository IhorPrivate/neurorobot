package ua.nure.neurorobot.worlds.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Schema {@code ObservationKeyDto} of the REST contract.
 *
 * @param key required
 * @param title required
 * @param description required
 * @param min required
 * @param max required
 * @param base True - every model has this input. False - it is added by a SENSOR upgrade
 */
@Schema(description = "Schema `ObservationKeyDto` of the REST contract.")
public record ObservationKeyDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^[a-z][a-z0-9_]{1,39}$")
        String key,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 60)
        String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 200)
        String description,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("-1") @DecimalMax("1")
        Double min,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @DecimalMin("-1") @DecimalMax("1")
        Double max,
        @Schema(description = "True - every model has this input. False - it is added by a SENSOR upgrade.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Boolean base) {
}
