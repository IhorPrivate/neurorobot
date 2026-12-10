package ua.nure.neurorobot.worlds.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Schema {@code ArchitectureOptionDto} of the REST contract.
 *
 * @param hiddenLayerSizes required
 */
@Schema(description = "Schema `ArchitectureOptionDto` of the REST contract.")
public record ArchitectureOptionDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 4)
        List<@Min(1L) @Max(16L) Integer> hiddenLayerSizes) {
}
