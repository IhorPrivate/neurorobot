package ua.nure.neurorobot.wallet.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import ua.nure.neurorobot.models.dto.ModelDto;

/**
 * Schema {@code PurchaseResponse} of the REST contract.
 *
 * @param stateVersion Monotonic version of a mutable state (session or participant)
 * @param purchase required
 * @param walletBalance required
 * @param model The new current model when the upgrade changed it; may be null
 */
@Schema(description = "Schema `PurchaseResponse` of the REST contract.")
public record PurchaseResponse(
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long stateVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        PurchaseDto purchase,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(1000000L)
        Integer walletBalance,
        @Schema(description = "The new current model when the upgrade changed it.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Valid
        ModelDto model) {
}
