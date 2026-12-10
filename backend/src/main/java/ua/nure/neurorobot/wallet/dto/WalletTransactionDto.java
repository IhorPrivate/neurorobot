package ua.nure.neurorobot.wallet.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

/**
 * Schema {@code WalletTransactionDto} of the REST contract.
 *
 * @param id required
 * @param amount Positive - grant, negative - spend; never 0
 * @param balanceAfter required
 * @param reason required
 * @param sourceType required
 * @param sourceId required; may be null
 * @param createdAt required
 */
@Schema(description = "Schema `WalletTransactionDto` of the REST contract.")
public record WalletTransactionDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID id,
        @Schema(description = "Positive - grant, negative - spend; never 0.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(-100000L) @Max(100000L)
        Integer amount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(1000000L)
        Integer balanceAfter,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        WalletReason reason,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        WalletSourceType sourceType,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        UUID sourceId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Instant createdAt) {
}
