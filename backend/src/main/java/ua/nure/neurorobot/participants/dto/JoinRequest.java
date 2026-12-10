package ua.nure.neurorobot.participants.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/**
 * Schema {@code JoinRequest} of the REST contract.
 *
 * @param commandId required
 * @param sessionCode Join code shown on the projector. Upper-case letters and digits without 0, 1, I, O
 * @param alias Game nickname, not a real name. Unique in the session, compared case-insensitively after trimming
 * @param robotName required
 * @param avatar required
 */
@Schema(description = "Schema `JoinRequest` of the REST contract.")
public record JoinRequest(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID commandId,
        @Schema(description = "Join code shown on the projector. Upper-case letters and digits without 0, 1, I, O.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^[A-HJ-NP-Z2-9]{6}$")
        String sessionCode,
        @Schema(description = "Game nickname, not a real name. Unique in the session, compared case-insensitively after trimming.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 2, max = 20) @Pattern(regexp = "^[\\p{L}\\p{N}][\\p{L}\\p{N} _-]{1,19}$")
        String alias,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 2, max = 20) @Pattern(regexp = "^[\\p{L}\\p{N}][\\p{L}\\p{N} _-]{1,19}$")
        String robotName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        AvatarDto avatar) {
}
