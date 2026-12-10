package ua.nure.neurorobot.sync.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Number of training jobs started per strategy.
 *
 * @param EXPLORER required
 * @param CAUTIOUS required
 * @param REWARD_SEEKER required
 */
@Schema(description = "Number of training jobs started per strategy.")
public record StrategyCountsDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("EXPLORER")
        @NotNull @Min(0L)
        Integer EXPLORER,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("CAUTIOUS")
        @NotNull @Min(0L)
        Integer CAUTIOUS,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("REWARD_SEEKER")
        @NotNull @Min(0L)
        Integer REWARD_SEEKER) {
}
