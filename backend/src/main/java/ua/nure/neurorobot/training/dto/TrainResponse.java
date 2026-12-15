package ua.nure.neurorobot.training.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;

/**
 * Schema {@code TrainResponse} of the REST contract.
 *
 * @param stateVersion Monotonic version of a mutable state (session or participant)
 * @param job required
 * @param walletBalance required
 * @param transaction The charge; null for a free pack; may be null
 */
@Schema(description = "Schema `TrainResponse` of the REST contract.")
public record TrainResponse(
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long stateVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        TrainingJobDto job,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(1000000L)
        Integer walletBalance,
        @Schema(description = "The charge; null for a free pack.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Valid
        WalletTransactionDto transaction) {
}
