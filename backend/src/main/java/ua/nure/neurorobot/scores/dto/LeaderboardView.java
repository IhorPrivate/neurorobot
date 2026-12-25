package ua.nure.neurorobot.scores.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Public leaderboard - three tables. Contains aliases, robot names, avatars and scores only.
 *
 * @param sessionId required
 * @param version Increases by one with every published change of the table
 * @param finalTable True - frozen by {@code finishSession}
 * @param preliminary Always the opposite of {@code final}; shown as a label while stages are still open
 * @param stage Session stage the table was built at. Its values are means over the levels run, L: {@code stage - 1}
 *              when {@code final}, otherwise {@code stage}
 * @param generatedAt required
 * @param overall Every participant, ordered by place
 * @param quality Nomination by quality; only participants with at least one successful attempt
 * @param speed Nomination by speed; only participants with at least one successful attempt
 */
@Schema(description = "Public leaderboard - three tables. Contains aliases, robot names, avatars and scores only.")
public record LeaderboardView(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        UUID sessionId,
        @Schema(description = "Increases by one with every published change of the table.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L)
        Long version,
        @Schema(name = "final", description = "True - frozen by `finishSession`.", requiredMode = Schema.RequiredMode.REQUIRED)
        @JsonProperty("final")
        @NotNull
        Boolean finalTable,
        @Schema(description = "Always the opposite of `final`; shown as a label while stages are still open.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Boolean preliminary,
        @Schema(description = "Session stage the table was built at. Its values are means over the levels run, L: `stage - 1` when `final`, otherwise `stage`.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Min(0L) @Max(6L)
        Integer stage,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Instant generatedAt,
        @Schema(description = "Every participant, ordered by place.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 100)
        List<@Valid LeaderboardRowDto> overall,
        @Schema(description = "Nomination by quality; only participants with at least one successful attempt.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 100)
        List<@Valid NominationRowDto> quality,
        @Schema(description = "Nomination by speed; only participants with at least one successful attempt.", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 100)
        List<@Valid NominationRowDto> speed) {
}
