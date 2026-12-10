package ua.nure.neurorobot.worlds.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Schema {@code WorldListResponse} of the REST contract.
 *
 * @param items required
 */
@Schema(description = "Schema `WorldListResponse` of the REST contract.")
public record WorldListResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 50)
        List<@Valid WorldSummaryDto> items) {
}
