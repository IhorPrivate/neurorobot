package ua.nure.neurorobot.models.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;

/**
 * Schema {@code ArchitectureRequest} of the REST contract.
 *
 * @param commandId required
 * @param expectedStateVersion Monotonic version of a mutable state (session or participant)
 * @param hiddenLayerSizes Empty - inputs connect directly to outputs. Must be one of the level's {@code allowedArchitectures}
 */
@Schema(description = "Schema `ArchitectureRequest` of the REST contract.")
public record ArchitectureRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID commandId,
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long expectedStateVersion,
        @Schema(description = "Empty - inputs connect directly to outputs. Must be one of the level's `allowedArchitectures`.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 4)
        List<@Min(1L) @Max(16L) Integer> hiddenLayerSizes) {
}
