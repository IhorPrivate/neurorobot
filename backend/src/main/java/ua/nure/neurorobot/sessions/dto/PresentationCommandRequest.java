package ua.nure.neurorobot.sessions.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Schema {@code PresentationCommandRequest} of the REST contract: the teacher's presentation command.
 *
 * @param commandId            one per intent, reused on retry; the last accepted one is the replay receipt
 * @param expectedStateVersion the presentation version the client last saw ({@code PresentationDto.version})
 * @param slideIndex           0-based slide to show; null (or absent) takes the presentation off
 */
@Schema(description = "Schema `PresentationCommandRequest` of the REST contract.")
public record PresentationCommandRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID commandId,
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long expectedStateVersion,
        @Schema(description = "Slide to show; null (or absent) takes the presentation off.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Min(0L) @Max(99L)
        Integer slideIndex) {
}
