package ua.nure.neurorobot.wallet.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Schema {@code WalletHistoryResponse} of the REST contract.
 *
 * @param balance required
 * @param transactions required
 */
@Schema(description = "Schema `WalletHistoryResponse` of the REST contract.")
public record WalletHistoryResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(1000000L)
        Integer balance,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 200)
        List<@Valid WalletTransactionDto> transactions) {
}
