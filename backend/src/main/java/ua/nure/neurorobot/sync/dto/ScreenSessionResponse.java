package ua.nure.neurorobot.sync.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;

/**
 * Schema {@code ScreenSessionResponse} of the REST contract.
 *
 * @param session required
 * @param joinUrl required
 * @param worldTitle required
 * @param participantCount required
 */
@Schema(description = "Schema `ScreenSessionResponse` of the REST contract.")
public record ScreenSessionResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        SessionSnapshot session,
        @Schema(format = "uri", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        String joinUrl,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 80)
        String worldTitle,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(100L)
        Integer participantCount) {
}
