package ua.nure.neurorobot.sessions.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/**
 * Schema {@code AdminSessionSummaryDto} of the REST contract.
 *
 * @param session required
 * @param worldTitle required
 * @param createdAt required
 */
@Schema(description = "Schema `AdminSessionSummaryDto` of the REST contract.")
public record AdminSessionSummaryDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        SessionSnapshot session,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 80)
        String worldTitle,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Instant createdAt) {
}
