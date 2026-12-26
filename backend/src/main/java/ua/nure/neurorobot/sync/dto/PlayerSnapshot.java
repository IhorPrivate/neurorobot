package ua.nure.neurorobot.sync.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.attempts.dto.ActiveAttemptDto;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.participants.dto.ParticipantDto;
import ua.nure.neurorobot.participants.dto.StageProgressDto;
import ua.nure.neurorobot.scores.dto.PlayerScoresDto;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;
import ua.nure.neurorobot.training.dto.TrainingJobDto;
import ua.nure.neurorobot.worlds.dto.WorldViewDto;

/**
 * Everything a participant's client needs to rebuild its screen. Contains only this participant's data.
 *
 * @param participantId required
 * @param sessionId required
 * @param version Participant state version; {@code expectedStateVersion} of player commands
 * @param session required
 * @param participant required
 * @param stage The participant's current stage: the session stage while the session is LOBBY or ACTIVE; after FINISHED
 *              or CANCELLED the stage that was closed plus one
 * @param attemptsUsed Scored attempts used at the current stage (0 when no level is open)
 * @param stages required
 * @param walletBalance required
 * @param currentModel required
 * @param activeAttempt required; may be null
 * @param activeTraining The unfinished training job (QUEUED, RUNNING or PAUSED), without {@code episodes}; may be null
 * @param lastTraining The most recently finished training job, without {@code episodes}; may be null
 * @param ownedUpgradeKeys required
 * @param scores required
 * @param permissions required
 * @param world required
 * @param serverTime required
 */
@Schema(description = "Everything a participant's client needs to rebuild its screen. Contains only this participant's data.")
public record PlayerSnapshot(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID participantId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID sessionId,
        @Schema(description = "Participant state version; `expectedStateVersion` of player commands.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long version,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        SessionSnapshot session,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        ParticipantDto participant,
        @Schema(description = "The participant's current stage: the session stage while the session is LOBBY or ACTIVE; after FINISHED or CANCELLED the stage that was closed plus one.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(6L)
        Integer stage,
        @Schema(description = "Scored attempts used at the current stage (0 when no level is open).", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(3L)
        Integer attemptsUsed,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(min = 2, max = 5)
        List<@Valid StageProgressDto> stages,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(1000000L)
        Integer walletBalance,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        ModelDto currentModel,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Valid
        ActiveAttemptDto activeAttempt,
        @Schema(description = "The unfinished training job (QUEUED, RUNNING or PAUSED), without `episodes`.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Valid
        TrainingJobDto activeTraining,
        @Schema(description = "The most recently finished training job, without `episodes`.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
        @Valid
        TrainingJobDto lastTraining,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 32)
        List<@Size(max = 80) String> ownedUpgradeKeys,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        PlayerScoresDto scores,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        PlayerPermissionsDto permissions,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        WorldViewDto world,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Instant serverTime) {
}
