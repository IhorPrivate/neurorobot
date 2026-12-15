package ua.nure.neurorobot.worlds.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Schema {@code CtaDto} of the REST contract.
 *
 * @param title required
 * @param text required
 * @param url required
 */
@Schema(description = "Schema `CtaDto` of the REST contract.")
public record CtaDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 80)
        String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 400)
        String text,
        @Schema(format = "uri", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 300)
        String url) {
}
