package ua.nure.neurorobot.sessions.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Schema {@code PresentationDto} of the REST contract: the lesson presentation on the projector of a session, complete in
 * itself. Data of the realtime event {@code presentation.updated}.
 *
 * @param slideIndex 0-based slide shown in place of the lobby or the board; null - no presentation. Always null when the
 *                   session is FINISHED or CANCELLED
 * @param version    grows by one per accepted {@code setPresentation} command; not the session version
 */
@Schema(description = "The lesson presentation on the projector of a session; complete in itself. `version` grows by one per accepted `setPresentation` command and is not the session version.")
public record PresentationDto(
        @Schema(description = "0-based slide shown in place of the lobby or the board; null - no presentation. Always null when the session is FINISHED or CANCELLED.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Min(0L) @Max(99L)
        Integer slideIndex,
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long version) {
}
