package ua.nure.neurorobot.participants.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import ua.nure.neurorobot.sessions.dto.StageStatus;

/**
 * Schema {@code StageProgressDto} of the REST contract.
 *
 * @param stageNo required
 * @param status required
 * @param attemptsUsed required
 * @param maxAttempts required
 * @param unlockedAt required; may be null
 * @param closedAt required; may be null
 */
@Schema(description = "Schema `StageProgressDto` of the REST contract.")
public record StageProgressDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(2L)
        Integer stageNo,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        StageStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(3L)
        Integer attemptsUsed,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(1L) @Max(3L)
        Integer maxAttempts,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        Instant unlockedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        Instant closedAt) {
}
