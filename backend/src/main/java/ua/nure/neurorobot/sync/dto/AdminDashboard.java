package ua.nure.neurorobot.sync.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import ua.nure.neurorobot.scores.dto.LeaderboardView;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;

/**
 * Authoritative teacher view of one session.
 *
 * @param session required
 * @param joinUrl required
 * @param world required
 * @param timer required
 * @param participants required
 * @param leaderboard required
 * @param analytics required
 * @param serverTime required
 */
@Schema(description = "Authoritative teacher view of one session.")
public record AdminDashboard(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        SessionSnapshot session,
        @Schema(format = "uri", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        String joinUrl,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        WorldSummaryDto world,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        SessionTimerDto timer,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Size(max = 100)
        List<@Valid DashboardParticipantDto> participants,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        LeaderboardView leaderboard,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull @Valid
        DashboardAnalyticsDto analytics,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull
        Instant serverTime) {
}
