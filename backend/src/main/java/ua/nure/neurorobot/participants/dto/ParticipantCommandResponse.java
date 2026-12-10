package ua.nure.neurorobot.participants.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Schema {@code ParticipantCommandResponse} of the REST contract.
 *
 * @param stateVersion Monotonic version of a mutable state (session or participant)
 * @param participant required
 * @param stages required
 */
@Schema(description = "Schema `ParticipantCommandResponse` of the REST contract.")
public record ParticipantCommandResponse(
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long stateVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        ParticipantDto participant,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 2, max = 2)
        List<@Valid StageProgressDto> stages) {
}
