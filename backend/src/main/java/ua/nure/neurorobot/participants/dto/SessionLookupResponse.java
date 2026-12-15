package ua.nure.neurorobot.participants.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ua.nure.neurorobot.sessions.dto.SessionStatus;

/**
 * Schema {@code SessionLookupResponse} of the REST contract.
 *
 * @param code Join code shown on the projector. Upper-case letters and digits without 0, 1, I, O
 * @param status required
 * @param joinable True while the session is LOBBY or ACTIVE and not full
 * @param worldTitle required
 * @param participantCount required
 * @param maxParticipants required
 * @param avatarOptions required
 */
@Schema(description = "Schema `SessionLookupResponse` of the REST contract.")
public record SessionLookupResponse(
        @Schema(description = "Join code shown on the projector. Upper-case letters and digits without 0, 1, I, O.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^[A-HJ-NP-Z2-9]{6}$")
        String code,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        SessionStatus status,
        @Schema(description = "True while the session is LOBBY or ACTIVE and not full.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Boolean joinable,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 80)
        String worldTitle,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(100L)
        Integer participantCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(100L)
        Integer maxParticipants,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        AvatarOptionsDto avatarOptions) {
}
