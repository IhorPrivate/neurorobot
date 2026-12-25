package ua.nure.neurorobot.sessions.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

/**
 * Authoritative public state of a session. {@code version} is the {@code sessionVersion} of realtime events.
 *
 * @param id required
 * @param code Join code shown on the projector. Upper-case letters and digits without 0, 1, I, O
 * @param status required
 * @param stage 0 lobby; ACTIVE: the open level, 1 to 5; FINISHED: the last level run plus one, 2 to 6; CANCELLED:
 *              unchanged. Whether the session is over is told by {@code status}, never by this number
 * @param paused required
 * @param pauseMessage Teacher's message for the pause overlay; may be null
 * @param version Monotonic version of a mutable state (session or participant)
 * @param worldKey required
 * @param worldVersion required
 * @param startedAt required; may be null
 * @param endedAt required; may be null
 * @param expiresAt required
 * @param elapsedMs Wall-clock time since start, pauses included (the 30-minute budget)
 * @param effectiveElapsedMs Play time since start, pauses excluded
 * @param serverTime required
 */
@Schema(description = "Authoritative public state of a session. `version` is the `sessionVersion` of realtime events.")
public record SessionSnapshot(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID id,
        @Schema(description = "Join code shown on the projector. Upper-case letters and digits without 0, 1, I, O.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Pattern(regexp = "^[A-HJ-NP-Z2-9]{6}$")
        String code,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        SessionStatus status,
        @Schema(description = "0 lobby; ACTIVE: the open level, 1 to 5; FINISHED: the last level run plus one, 2 to 6; CANCELLED: unchanged. Whether the session is over is told by `status`, never by this number.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(3L) // SABOTAGE I07
        Integer stage,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Boolean paused,
        @Schema(description = "Teacher's message for the pause overlay.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Size(max = 200)
        String pauseMessage,
        @Schema(description = "Monotonic version of a mutable state (session or participant).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 64)
        String worldKey,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 32)
        String worldVersion,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        Instant startedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        Instant endedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Instant expiresAt,
        @Schema(description = "Wall-clock time since start, pauses included (the 30-minute budget).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long elapsedMs,
        @Schema(description = "Play time since start, pauses excluded.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long effectiveElapsedMs,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Instant serverTime) {
}
