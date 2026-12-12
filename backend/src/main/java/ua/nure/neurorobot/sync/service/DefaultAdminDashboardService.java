package ua.nure.neurorobot.sync.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.attempts.service.AttemptQuery;
import ua.nure.neurorobot.attempts.service.AttemptTotals;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.ModelVersionSummaryDto;
import ua.nure.neurorobot.models.service.ModelQuery;
import ua.nure.neurorobot.participants.dto.ParticipantDto;
import ua.nure.neurorobot.participants.dto.ParticipantStatus;
import ua.nure.neurorobot.participants.dto.StageProgressDto;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.scores.dto.LeaderboardRowDto;
import ua.nure.neurorobot.scores.dto.LeaderboardView;
import ua.nure.neurorobot.scores.dto.StageScoreDto;
import ua.nure.neurorobot.scores.service.ScoreQuery;
import ua.nure.neurorobot.scores.service.ScoreService;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.service.SessionClock;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionTiming;
import ua.nure.neurorobot.sync.dto.AdminDashboard;
import ua.nure.neurorobot.sync.dto.DashboardAnalyticsDto;
import ua.nure.neurorobot.sync.dto.DashboardParticipantDto;
import ua.nure.neurorobot.sync.dto.SessionTimerDto;
import ua.nure.neurorobot.sync.dto.StrategyCountsDto;
import ua.nure.neurorobot.training.service.TrainingQuery;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/** Assembles the teacher dashboard from the read ports of the other modules. */
@Service
public class DefaultAdminDashboardService implements AdminDashboardService {

    private static final long REMAINING_LIMIT_MS = 14_400_000L;

    private final SessionQuery sessions;
    private final SessionClock clock;
    private final WorldConfigService worlds;
    private final ParticipantDirectory participants;
    private final ModelQuery models;
    private final AttemptQuery attempts;
    private final TrainingQuery training;
    private final ScoreService scores;
    private final ScoreQuery scoreQuery;
    private final NeurorobotProperties properties;

    /**
     * @param sessions     session reads
     * @param clock        session clock
     * @param worlds       world projection
     * @param participants participant directory
     * @param models       current model of a participant
     * @param attempts     attempts of a participant and totals of a session
     * @param training     training jobs
     * @param scores       leaderboard
     * @param scoreQuery   stage scores of a participant
     * @param properties   platform limits (lesson budget)
     */
    public DefaultAdminDashboardService(SessionQuery sessions, SessionClock clock, WorldConfigService worlds,
            ParticipantDirectory participants, ModelQuery models, AttemptQuery attempts, TrainingQuery training,
            ScoreService scores, ScoreQuery scoreQuery, NeurorobotProperties properties) {
        this.sessions = sessions;
        this.clock = clock;
        this.worlds = worlds;
        this.participants = participants;
        this.models = models;
        this.attempts = attempts;
        this.training = training;
        this.scores = scores;
        this.scoreQuery = scoreQuery;
        this.properties = properties;
    }

    /** {@inheritDoc} */
    @Override
    @Transactional(readOnly = true)
    public AdminDashboard getAdminDashboard(UUID adminId, UUID sessionId) {
        sessions.requireOwnedBy(adminId, sessionId);
        SessionSnapshot session = sessions.snapshot(sessionId);
        SessionTiming timing = sessions.timing(sessionId);
        Instant now = clock.now();

        LeaderboardView leaderboard = orElse(() -> scores.sessionLeaderboard(sessionId),
                new LeaderboardView(sessionId, 0L, false, true, session.stage(), now, List.of(), List.of(), List.of()));
        AttemptTotals totals = orElse(() -> attempts.totals(sessionId), new AttemptTotals(0, 0, 0, 0, 0));
        int completedJobs = orElse(() -> training.completedJobs(sessionId), 0);
        Map<TrainingStrategy, Integer> strategies = training.strategyCounts(sessionId);

        List<DashboardParticipantDto> rows = new ArrayList<>();
        int online = 0;
        int ready = 0;
        int waiting = 0;
        int stage1 = 0;
        int stage2 = 0;
        for (ParticipantDto p : participants.listBySession(sessionId)) {
            UUID pid = p.participantId();
            PlayerContext context = participants.context(pid);
            List<StageProgressDto> stages = participants.stages(pid);
            ModelVersionSummaryDto model = currentVersion(pid, context.currentModelId());
            List<StageScoreDto> stageScores = scoreQuery.stageScores(pid);
            DashboardParticipantDto row = new DashboardParticipantDto(p, context.activity().stage(), stages,
                    context.walletBalance(), context.currentModelId(), model.revision(), hiddenSizes(model),
                    attempts.active(pid).map(a -> a.id()).orElse(null),
                    training.active(pid).map(j -> j.id()).orElse(null),
                    training.lastStrategy(pid).orElse(null), stageScores, overallScore(leaderboard, pid));
            rows.add(row);
            if (Boolean.TRUE.equals(p.online())) {
                online++;
            }
            if (p.status() == ParticipantStatus.READY) {
                ready++;
            }
            if (isWaiting(stages, context.activity().stage())) {
                waiting++;
            }
            if (hasScore(stageScores, 1)) {
                stage1++;
            }
            if (hasScore(stageScores, 2)) {
                stage2++;
            }
        }

        DashboardAnalyticsDto analytics = new DashboardAnalyticsDto(rows.size(), online, ready, waiting, stage1, stage2,
                totals.attempts(), totals.successful(), totals.collisions(), totals.dangerousDecisions(),
                totals.otherMistakes(), completedJobs,
                new StrategyCountsDto(count(strategies, TrainingStrategy.EXPLORER),
                        count(strategies, TrainingStrategy.CAUTIOUS), count(strategies, TrainingStrategy.REWARD_SEEKER)));
        return new AdminDashboard(session, sessions.joinUrl(session.code()),
                worlds.worldView(session.worldKey(), session.worldVersion()), timer(timing), rows, leaderboard,
                analytics, now);
    }

    private SessionTimerDto timer(SessionTiming timing) {
        long planned = properties.limits().lessonBudget().toMillis();
        long elapsed = clock.elapsedMs(timing);
        long pauseTotal = timing.pauseTotalMs();
        if (timing.paused() && timing.pauseStartedAt() != null) {
            Instant end = timing.endedAt() != null ? timing.endedAt() : clock.now();
            pauseTotal += Math.max(0L, end.toEpochMilli() - timing.pauseStartedAt().toEpochMilli());
        }
        long remaining = Math.max(-REMAINING_LIMIT_MS, Math.min(REMAINING_LIMIT_MS, planned - elapsed));
        return new SessionTimerDto(planned, elapsed, clock.effectiveElapsedMs(timing), pauseTotal, remaining);
    }

    private ModelVersionSummaryDto currentVersion(UUID participantId, UUID currentModelId) {
        List<ModelVersionSummaryDto> history = models.history(participantId);
        return history.stream().filter(v -> v.id().equals(currentModelId)).findFirst()
                .orElseGet(() -> history.stream().filter(v -> Boolean.TRUE.equals(v.current())).findFirst()
                        .orElseThrow(() -> new ApiException(ProblemCode.NO_MODEL, "The participant has no model.")));
    }

    private static List<Integer> hiddenSizes(ModelVersionSummaryDto model) {
        return model.hiddenLayerSizes();
    }

    private static BigDecimal overallScore(LeaderboardView leaderboard, UUID participantId) {
        return leaderboard.overall().stream()
                .filter(r -> participantId.equals(r.participantId()))
                .map(LeaderboardRowDto::overallScore)
                .findFirst()
                .orElse(BigDecimal.ZERO)
                .setScale(3, RoundingMode.HALF_UP);
    }

    private static boolean isWaiting(List<StageProgressDto> stages, int currentStage) {
        return stages.stream().anyMatch(s -> s.stageNo() != null && s.stageNo() == currentStage
                && s.status() == StageStatus.WAITING);
    }

    private static boolean hasScore(List<StageScoreDto> stageScores, int stageNo) {
        return stageScores.stream().anyMatch(s -> s.stageNo() != null && s.stageNo() == stageNo);
    }

    private static int count(Map<TrainingStrategy, Integer> counts, TrainingStrategy key) {
        return Optional.ofNullable(counts.get(key)).orElse(0);
    }

    /**
     * Reads a port whose owner (features 10, 11, 12) may still be the skeleton stub: a stub throws
     * {@link UnsupportedOperationException}, and the dashboard then shows the empty value instead of answering 501
     * (decision D9 of feature 06). Used for exactly three ports; every other port failure propagates.
     */
    private static <T> T orElse(Supplier<T> read, T empty) {
        try {
            return read.get();
        } catch (UnsupportedOperationException e) {
            return empty;
        }
    }
}
