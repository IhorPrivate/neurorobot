package ua.nure.neurorobot.scores.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.participants.dto.AvatarDto;
import ua.nure.neurorobot.participants.dto.ParticipantDto;
import ua.nure.neurorobot.participants.dto.ParticipantStatus;
import ua.nure.neurorobot.scores.dto.LeaderboardRowDto;
import ua.nure.neurorobot.scores.dto.LeaderboardView;
import ua.nure.neurorobot.scores.dto.NominationRowDto;
import ua.nure.neurorobot.scores.dto.StageScoreDto;
import ua.nure.neurorobot.scores.model.BestStageScore;
import ua.nure.neurorobot.scores.model.BestStageScoreId;

/** Shared values of the unit tests of the module scores. */
final class ScoresTestData {

    static final Instant NOW = Instant.parse("2026-12-14T12:00:00Z");
    static final AvatarDto AVATAR = new AvatarDto("SKY", "ROUND", "NONE");

    private ScoresTestData() {
    }

    static BigDecimal d(String value) {
        return new BigDecimal(value);
    }

    /** A stored best row; quality, speed and combined as given, the rest fixed. */
    static BestStageScore row(UUID participantId, int stage, UUID attemptId, int attemptNo, String quality, String speed,
            String combined, int ticks, Instant achievedAt) {
        BestStageScore row = new BestStageScore();
        row.setId(new BestStageScoreId(participantId, stage));
        row.setAttemptId(attemptId);
        row.setAttemptNo(attemptNo);
        row.setQualityScore(d(quality));
        row.setSpeedScore(d(speed));
        row.setCombinedScore(d(combined));
        row.setSimulatedTicks(ticks);
        row.setAchievedAt(achievedAt);
        row.setUpdatedAt(achievedAt);
        return row;
    }

    static ParticipantDto person(UUID id, String alias) {
        return new ParticipantDto(id, alias, "Bolt " + alias, AVATAR, ParticipantStatus.PLAYING, true, NOW, NOW);
    }

    /** A view with the given tables. */
    static LeaderboardView view(UUID sessionId, long version, boolean finalTable, int stage, List<LeaderboardRowDto> overall,
            List<NominationRowDto> quality, List<NominationRowDto> speed) {
        return new LeaderboardView(sessionId, version, finalTable, !finalTable, stage, NOW, overall, quality, speed);
    }

    static LeaderboardRowDto overallRow(int position, UUID id, String alias, int currentStage, String score) {
        return new LeaderboardRowDto(position, id, alias, "Bolt " + alias, AVATAR, currentStage, 0, d(score), List.<StageScoreDto>of());
    }

    static NominationRowDto nominationRow(int position, UUID id, String alias, String value) {
        return new NominationRowDto(position, id, alias, "Bolt " + alias, AVATAR, d(value));
    }
}
