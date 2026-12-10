package ua.nure.neurorobot.sessions.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Schema {@code AdminSessionListResponse} of the REST contract.
 *
 * @param items required
 */
@Schema(description = "Schema `AdminSessionListResponse` of the REST contract.")
public record AdminSessionListResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 20)
        List<@Valid AdminSessionSummaryDto> items) {
}
