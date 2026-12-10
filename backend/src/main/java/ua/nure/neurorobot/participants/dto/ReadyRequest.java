package ua.nure.neurorobot.participants.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/**
 * Schema {@code ReadyRequest} of the REST contract.
 *
 * @param commandId required
 * @param expectedStateVersion Monotonic version of a mutable state (session or participant)
 * @param ready required
 */
@Schema(description = "Schema `ReadyRequest` of the REST contract.")
public record ReadyRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID commandId,
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long expectedStateVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Boolean ready) {
}
