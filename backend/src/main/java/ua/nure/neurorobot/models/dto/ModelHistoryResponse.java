package ua.nure.neurorobot.models.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Schema {@code ModelHistoryResponse} of the REST contract.
 *
 * @param items required
 */
@Schema(description = "Schema `ModelHistoryResponse` of the REST contract.")
public record ModelHistoryResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 200)
        List<@Valid ModelVersionSummaryDto> items) {
}
