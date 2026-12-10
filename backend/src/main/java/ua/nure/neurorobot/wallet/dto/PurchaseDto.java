package ua.nure.neurorobot.wallet.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

/**
 * Schema {@code PurchaseDto} of the REST contract.
 *
 * @param id required
 * @param stageNo required
 * @param upgradeKey required
 * @param price required
 * @param walletTransactionId required; may be null
 * @param resultingModelId required; may be null
 * @param createdAt required
 */
@Schema(description = "Schema `PurchaseDto` of the REST contract.")
public record PurchaseDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(2L)
        Integer stageNo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 80)
        String upgradeKey,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(100000L)
        Integer price,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        UUID walletTransactionId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        UUID resultingModelId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Instant createdAt) {
}
