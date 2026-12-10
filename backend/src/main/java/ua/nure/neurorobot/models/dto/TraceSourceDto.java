package ua.nure.neurorobot.models.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Schema {@code TraceSourceDto} of the REST contract.
 *
 * @param attemptId required
 * @param stepNo required
 */
@Schema(description = "Schema `TraceSourceDto` of the REST contract.")
public record TraceSourceDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID attemptId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(500L)
        Integer stepNo) {
}
