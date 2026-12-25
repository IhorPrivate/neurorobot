package ua.nure.neurorobot.wallet.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Schema {@code ShopCatalogueResponse} of the REST contract.
 *
 * @param stage required
 * @param walletBalance required
 * @param items required
 */
@Schema(description = "Schema `ShopCatalogueResponse` of the REST contract.")
public record ShopCatalogueResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(6L)
        Integer stage,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(1000000L)
        Integer walletBalance,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 32)
        List<@Valid ShopItemDto> items) {
}
