package ua.nure.neurorobot.wallet.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;

/**
 * Schema {@code ShopItemDto} of the REST contract.
 *
 * @param key required
 * @param kind required
 * @param title required
 * @param description required
 * @param price required
 * @param stages Stages at which the item is sold
 * @param episodes For TRAINING_PACK; may be null
 * @param observationKey For SENSOR - the input it adds; may be null
 * @param maxPurchasesPerStage Null - no limit; may be null
 * @param purchasedAtStage How many times this participant bought it at the current stage
 * @param available Sold at the current stage, limit not reached, not already owned. Balance and guards are not part of it
 * @param unavailableReason required; may be null
 */
@Schema(description = "Schema `ShopItemDto` of the REST contract.")
public record ShopItemDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^[a-z][a-z0-9._-]{1,79}$")
        String key,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UpgradeKind kind,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 60)
        String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 300)
        String description,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(100000L)
        Integer price,
        @Schema(description = "Stages at which the item is sold.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 1, max = 5)
        List<@Min(1L) @Max(5L) Integer> stages,
        @Schema(description = "For TRAINING_PACK.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Min(1L) @Max(500L)
        Integer episodes,
        @Schema(description = "For SENSOR - the input it adds.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Size(max = 40)
        String observationKey,
        @Schema(description = "Null - no limit.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Min(1L) @Max(100L)
        Integer maxPurchasesPerStage,
        @Schema(description = "How many times this participant bought it at the current stage.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(100L)
        Integer purchasedAtStage,
        @Schema(description = "Sold at the current stage, limit not reached, not already owned. Balance and guards are not part of it.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Boolean available,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        ProblemCode unavailableReason) {
}
