package ua.nure.neurorobot.sync.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import ua.nure.neurorobot.ai.Activation;
import ua.nure.neurorobot.ai.LayerKind;
import ua.nure.neurorobot.ai.LayerSpec;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.attempts.dto.ActiveAttemptDto;
import ua.nure.neurorobot.attempts.service.AttemptQuery;
import ua.nure.neurorobot.attempts.service.AttemptTotals;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.models.dto.ModelVersionSummaryDto;
import ua.nure.neurorobot.models.service.ModelQuery;
import ua.nure.neurorobot.participants.dto.AvatarDto;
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
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.service.DefaultSessionClock;
import ua.nure.neurorobot.sessions.service.ParticipantActivity;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.sessions.service.SessionTiming;
import ua.nure.neurorobot.sync.dto.AdminDashboard;
import ua.nure.neurorobot.sync.dto.DashboardParticipantDto;
import ua.nure.neurorobot.sync.dto.StrategyCountsDto;
import ua.nure.neurorobot.training.dto.TrainingJobDto;
import ua.nure.neurorobot.training.service.TrainingQuery;
import ua.nure.neurorobot.worlds.dto.WorldLevelViewDto;
import ua.nure.neurorobot.worlds.dto.WorldViewDto;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/** Rows U30 to U33: the teacher dashboard assembled from mocked ports of the other modules. */
class DefaultAdminDashboardServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:30:00Z");
    private static final UUID ADMIN = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID SESSION = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    private static final NeurorobotProperties PROPERTIES = new NeurorobotProperties("http://localhost:5173",
            new NeurorobotProperties.Docs(false), new NeurorobotProperties.Web(true, 65_536L),
            new NeurorobotProperties.Limits(40, 200, Duration.ofHours(4), Duration.ofMinutes(30), Duration.ofSeconds(45)),
            new NeurorobotProperties.RateLimits(5, 10, 5, 30, 120, 30),
            new NeurorobotProperties.Purge(Duration.ofMinutes(10), Duration.ofHours(24)));

    /** The service over mocks that answer an empty session, one scenario per instance. */
    private static final class Rig {

        final SessionQuery sessions = mock(SessionQuery.class);
        final WorldConfigService worlds = mock(WorldConfigService.class);
        final ParticipantDirectory participants = mock(ParticipantDirectory.class);
        final ModelQuery models = mock(ModelQuery.class);
        final AttemptQuery attempts = mock(AttemptQuery.class);
        final TrainingQuery training = mock(TrainingQuery.class);
        final ScoreService scores = mock(ScoreService.class);
        final ScoreQuery scoreQuery = mock(ScoreQuery.class);
        final WorldViewDto world = mock(WorldViewDto.class);
        final List<ParticipantDto> listed = new ArrayList<>();
        final DefaultAdminDashboardService service = new DefaultAdminDashboardService(sessions,
                new DefaultSessionClock(Clock.fixed(NOW, ZoneOffset.UTC)), worlds, participants, models, attempts, training,
                scores, scoreQuery, PROPERTIES);

        Rig() {
            when(sessions.snapshot(SESSION)).thenReturn(snapshot(1));
            when(sessions.timing(SESSION)).thenReturn(new SessionTiming(NOW.minusSeconds(600), null, false, null, 0L));
            when(sessions.joinUrl("ABC234")).thenReturn("http://localhost:5173/player/join?code=ABC234");
            when(worlds.worldView("robotics", "1.0.0")).thenReturn(world);
            when(world.levels()).thenReturn(List.of(mock(WorldLevelViewDto.class), mock(WorldLevelViewDto.class)));
            when(participants.listBySession(SESSION)).thenReturn(listed);
            when(scores.sessionLeaderboard(SESSION)).thenReturn(board(List.of()));
            when(attempts.totals(SESSION)).thenReturn(new AttemptTotals(0, 0, 0, 0, 0));
        }

        /** Registers a participant whose ports answer the given facts; returns the id. */
        UUID participant(ParticipantStatus status, boolean online, int stage, List<StageProgressDto> stages,
                         List<StageScoreDto> stageScores, ModelDto model, int wallet) {
            UUID id = UUID.randomUUID();
            ParticipantDto dto = new ParticipantDto(id, "alias" + listed.size(), "Bolt", new AvatarDto("SKY", "ROUND", "NONE"),
                    status, online, NOW.minusSeconds(500), NOW.minusSeconds(5));
            listed.add(dto);
            ParticipantActivity activity = new ParticipantActivity(stage, StageStatus.OPEN, 0, 3, false, false, true, true);
            when(participants.context(id)).thenReturn(new PlayerContext(id, SESSION,
                    new SessionState(SessionStatus.ACTIVE, 1, false, 3L), activity, "robotics", "1.0.0", model.id(), wallet, 1L, 2L));
            when(participants.stages(id)).thenReturn(stages);
            when(models.history(id)).thenReturn(List.of(summary(model)));
            when(scoreQuery.stageScores(id)).thenReturn(stageScores);
            return id;
        }

        AdminDashboard dashboard() {
            return service.getAdminDashboard(ADMIN, SESSION);
        }
    }

    private static SessionSnapshot snapshot(int stage) {
        return new SessionSnapshot(SESSION, "ABC234", SessionStatus.ACTIVE, stage, false, null, 3L, "robotics", "1.0.0",
                NOW.minusSeconds(600), null, NOW.plusSeconds(7_200), 600_000L, 600_000L, NOW);
    }

    private static LeaderboardView board(List<LeaderboardRowDto> overall) {
        return new LeaderboardView(SESSION, 5L, false, true, 1, NOW, overall, List.of(), List.of());
    }

    private static LeaderboardRowDto boardRow(UUID participantId, String overall) {
        return new LeaderboardRowDto(1, participantId, "alias", "Bolt", new AvatarDto("SKY", "ROUND", "NONE"), 1, 0,
                new BigDecimal(overall), List.of());
    }

    private static ModelVersionSummaryDto summary(ModelDto model) {
        List<Integer> hidden = model.architecture().layers().stream().filter(l -> l.kind() == LayerKind.DENSE)
                .map(l -> l.units()).toList();
        return new ModelVersionSummaryDto(model.id(), model.revision(), null, null, 1, ModelOrigin.INITIAL, hidden,
                model.architecture().observationKeys(), true, NOW);
    }

    private static ModelDto model(int revision, int... hidden) {
        List<LayerSpec> layers = new ArrayList<>();
        layers.add(new LayerSpec(LayerKind.INPUT, 4, Activation.LINEAR));
        for (int units : hidden) {
            layers.add(new LayerSpec(LayerKind.DENSE, units, Activation.TANH));
        }
        layers.add(new LayerSpec(LayerKind.OUTPUT, 3, Activation.LINEAR));
        return new ModelDto(UUID.randomUUID(), revision, null, null, 1, ModelOrigin.INITIAL,
                new ModelArchitecture(1, List.of("a", "b", "c", "d"), List.of("x", "y", "z"), layers), null, "0".repeat(64), NOW);
    }

    private static StageProgressDto stageRow(Integer stageNo, StageStatus status) {
        return new StageProgressDto(stageNo, status, 0, 3, null, null);
    }

    private static StageScoreDto score(Integer stageNo) {
        return new StageScoreDto(stageNo, UUID.randomUUID(), 1, new BigDecimal("80"), new BigDecimal("70"), new BigDecimal("75"), 120);
    }

    // red when: a row field comes from the wrong port (the hidden sizes include INPUT and OUTPUT, the revision or wallet or
    // active ids are mixed up), the overall score is not the leaderboard row of that participant at scale 3 (or not 0.000
    // for a participant without a row), or the missing optional ports are not null
    @Test
    void U30_getAdminDashboard_rowsFollowThePortsOfEachParticipant() {
        Rig rig = new Rig();
        ModelDto modelA = model(3, 5, 3);
        List<StageProgressDto> stagesA = List.of(stageRow(1, StageStatus.OPEN), stageRow(2, StageStatus.LOCKED));
        List<StageScoreDto> scoresA = List.of(score(1));
        UUID a = rig.participant(ParticipantStatus.READY, true, 1, stagesA, scoresA, modelA, 120);
        ModelDto modelB = model(1);
        List<StageProgressDto> stagesB = List.of(stageRow(1, StageStatus.OPEN), stageRow(2, StageStatus.LOCKED));
        UUID b = rig.participant(ParticipantStatus.JOINED, false, 1, stagesB, List.of(), modelB, 0);
        UUID attemptId = UUID.randomUUID();
        ActiveAttemptDto attempt = mock(ActiveAttemptDto.class);
        when(attempt.id()).thenReturn(attemptId);
        when(rig.attempts.active(a)).thenReturn(Optional.of(attempt));
        UUID jobId = UUID.randomUUID();
        TrainingJobDto job = mock(TrainingJobDto.class);
        when(job.id()).thenReturn(jobId);
        when(rig.training.active(a)).thenReturn(Optional.of(job));
        when(rig.training.lastStrategy(a)).thenReturn(Optional.of(TrainingStrategy.EXPLORER));
        when(rig.scores.sessionLeaderboard(SESSION)).thenReturn(board(List.of(boardRow(UUID.randomUUID(), "99.5"), boardRow(a, "61.2345"))));

        AdminDashboard dashboard = rig.dashboard();

        assertThat(dashboard.participants()).hasSize(2);
        DashboardParticipantDto rowA = dashboard.participants().get(0);
        assertThat(rowA.participant()).isSameAs(rig.listed.get(0));
        assertThat(rowA.stage()).isEqualTo(1);
        assertThat(rowA.stages()).isEqualTo(stagesA);
        assertThat(rowA.walletBalance()).isEqualTo(120);
        assertThat(rowA.currentModelId()).isEqualTo(modelA.id());
        assertThat(rowA.currentModelRevision()).isEqualTo(3);
        assertThat(rowA.hiddenLayerSizes()).as("DENSE layers only").isEqualTo(List.of(5, 3));
        assertThat(rowA.activeAttemptId()).isEqualTo(attemptId);
        assertThat(rowA.activeTrainingJobId()).isEqualTo(jobId);
        assertThat(rowA.lastStrategy()).isEqualTo(TrainingStrategy.EXPLORER);
        assertThat(rowA.stageScores()).isEqualTo(scoresA);
        assertThat(rowA.overallScore()).isEqualTo(new BigDecimal("61.235"));

        DashboardParticipantDto rowB = dashboard.participants().get(1);
        assertThat(rig.listed.get(1).participantId()).isEqualTo(b);
        assertThat(rowB.participant()).isSameAs(rig.listed.get(1));
        assertThat(rowB.currentModelRevision()).isEqualTo(1);
        assertThat(rowB.hiddenLayerSizes()).isEmpty();
        assertThat(rowB.activeAttemptId()).isNull();
        assertThat(rowB.activeTrainingJobId()).isNull();
        assertThat(rowB.lastStrategy()).isNull();
        assertThat(rowB.stageScores()).isEmpty();
        assertThat(rowB.overallScore()).isEqualTo(new BigDecimal("0.000"));
        assertThat(dashboard.leaderboard().version()).isEqualTo(5L);
        assertThat(dashboard.serverTime()).isEqualTo(NOW);
    }

    // red when: waitingCount counts READY participants (or WAITING rows of another stage), online / ready / stage success
    // counts come from the wrong field, a missing strategy is not 0, the totals are not the port's, the pause total misses
    // the running pause, or the remaining time is not planned - elapsed within the clamp
    @Test
    void U31_U03_getAdminDashboard_analyticsAndTimer() {
        Rig rig = new Rig();
        rig.participant(ParticipantStatus.READY, true, 1, List.of(stageRow(1, StageStatus.OPEN), stageRow(2, StageStatus.LOCKED)),
                List.of(score(1)), model(1, 4), 10);
        rig.participant(ParticipantStatus.READY, true, 1, List.of(stageRow(1, StageStatus.OPEN), stageRow(2, StageStatus.LOCKED)),
                List.of(), model(1, 4), 10);
        rig.participant(ParticipantStatus.WAITING, true, 1, List.of(stageRow(1, StageStatus.WAITING), stageRow(2, StageStatus.LOCKED)),
                List.of(score(null)), model(1, 4), 10);
        rig.participant(ParticipantStatus.PLAYING, false, 2,
                List.of(stageRow(1, StageStatus.WAITING), stageRow(2, StageStatus.OPEN), stageRow(null, StageStatus.WAITING)),
                List.of(score(1), score(2)), model(1, 4), 10);
        when(rig.attempts.totals(SESSION)).thenReturn(new AttemptTotals(9, 4, 3, 2, 1));
        when(rig.training.completedJobs(SESSION)).thenReturn(5);
        when(rig.training.strategyCounts(SESSION)).thenReturn(Map.of(TrainingStrategy.EXPLORER, 2, TrainingStrategy.REWARD_SEEKER, 1));
        when(rig.sessions.timing(SESSION)).thenReturn(new SessionTiming(NOW.minusSeconds(600), null, true, NOW.minusSeconds(120), 60_000L));

        AdminDashboard dashboard = rig.dashboard();

        assertThat(dashboard.analytics().participantCount()).isEqualTo(4);
        assertThat(dashboard.analytics().onlineCount()).isEqualTo(3);
        assertThat(dashboard.analytics().readyCount()).isEqualTo(2);
        assertThat(dashboard.analytics().waitingCount()).as("only the stage row of the current stage counts").isEqualTo(1);
        assertThat(dashboard.analytics().stage1SuccessCount()).isEqualTo(2);
        assertThat(dashboard.analytics().stage2SuccessCount()).isEqualTo(1);
        // U03, red when: the list is built as List.of(stage2, stage1)
        assertThat(dashboard.analytics().stageSuccessCounts()).startsWith(2, 1).hasSizeBetween(2, 5);
        assertThat(dashboard.analytics().attemptsTotal()).isEqualTo(9);
        assertThat(dashboard.analytics().attemptsSuccessful()).isEqualTo(4);
        assertThat(dashboard.analytics().collisionsTotal()).isEqualTo(3);
        assertThat(dashboard.analytics().dangerousDecisionsTotal()).isEqualTo(2);
        assertThat(dashboard.analytics().otherMistakesTotal()).isEqualTo(1);
        assertThat(dashboard.analytics().trainingJobsCompleted()).isEqualTo(5);
        assertThat(dashboard.analytics().strategyCounts()).isEqualTo(new StrategyCountsDto(2, 0, 1));
        assertThat(dashboard.timer().plannedDurationMs()).isEqualTo(1_800_000L);
        assertThat(dashboard.timer().elapsedMs()).isEqualTo(600_000L);
        assertThat(dashboard.timer().effectiveElapsedMs()).isEqualTo(420_000L);
        assertThat(dashboard.timer().pauseTotalMs()).as("60 s finished + 120 s running").isEqualTo(180_000L);
        assertThat(dashboard.timer().remainingMs()).isEqualTo(1_200_000L);

        when(rig.sessions.timing(SESSION)).thenReturn(new SessionTiming(NOW.minusSeconds(3_600), NOW.minusSeconds(1_800), true,
                NOW.minusSeconds(2_400), 0L));
        assertThat(rig.dashboard().timer().pauseTotalMs()).as("a pause that was running at the end stops there").isEqualTo(600_000L);
        assertThat(rig.dashboard().timer().remainingMs()).isZero();

        when(rig.sessions.timing(SESSION)).thenReturn(new SessionTiming(NOW.minusSeconds(21_600), null, true, null, 0L));
        assertThat(rig.dashboard().timer().remainingMs()).as("clamped to -4 h").isEqualTo(-14_400_000L);
        assertThat(rig.dashboard().timer().pauseTotalMs()).isZero();
    }

    /** Four pupils with bests on the levels {1}, {1, 2}, {1, 3, 5} and none; one score has no level number. */
    private static Rig rigWithBests(int levels) {
        Rig rig = new Rig();
        List<WorldLevelViewDto> views = new ArrayList<>();
        for (int i = 0; i < levels; i++) {
            views.add(mock(WorldLevelViewDto.class));
        }
        when(rig.world.levels()).thenReturn(views);
        for (List<StageScoreDto> bests : List.of(List.of(score(1)), List.of(score(1), score(2)),
                List.of(score(1), score(3), score(5)), List.of(score(null)))) {
            rig.participant(ParticipantStatus.PLAYING, true, 1, List.of(), bests, model(1, 4), 10);
        }
        return rig;
    }

    // red when: stageSuccessCounts is the list of the first two counters
    @Test
    void B18_U31b_getAdminDashboard_successCountsPerLevelOfTheWorld() {
        AdminDashboard five = rigWithBests(5).dashboard();

        assertThat(five.analytics().stageSuccessCounts()).containsExactly(3, 1, 1, 0, 1);
        assertThat(five.analytics().stage1SuccessCount()).isEqualTo(3);
        assertThat(five.analytics().stage2SuccessCount()).isEqualTo(1);

        assertThat(rigWithBests(2).dashboard().analytics().stageSuccessCounts()).containsExactly(3, 1);
    }

    // red when: any of the ports is read through a fallback again (a failing leaderboard, totals or completed-jobs port, an
    // UnsupportedOperationException included, would give an empty table or zero totals instead of failing). Row T30 of
    // feature 12 (was the stub half of U32): the three ports are called directly
    @Test
    void T30_U32_getAdminDashboard_aFailingPortPropagates_noFallbackForTheThreePorts() {
        Rig stubs = new Rig();
        when(stubs.sessions.snapshot(SESSION)).thenReturn(snapshot(1));
        when(stubs.scores.sessionLeaderboard(SESSION)).thenThrow(new UnsupportedOperationException("not yet"));
        assertThatThrownBy(stubs::dashboard).isInstanceOf(UnsupportedOperationException.class);

        Rig totalsStub = new Rig();
        when(totalsStub.attempts.totals(SESSION)).thenThrow(new UnsupportedOperationException("not yet"));
        assertThatThrownBy(totalsStub::dashboard).isInstanceOf(UnsupportedOperationException.class);

        Rig jobsStub = new Rig();
        when(jobsStub.training.completedJobs(SESSION)).thenThrow(new UnsupportedOperationException("not yet"));
        assertThatThrownBy(jobsStub::dashboard).isInstanceOf(UnsupportedOperationException.class);

        Rig leaderboardFails = new Rig();
        when(leaderboardFails.scores.sessionLeaderboard(SESSION)).thenThrow(new IllegalStateException("leaderboard broke"));
        assertThatThrownBy(leaderboardFails::dashboard).isInstanceOf(IllegalStateException.class).hasMessageContaining("leaderboard broke");

        Rig totalsFail = new Rig();
        when(totalsFail.attempts.totals(SESSION)).thenThrow(new IllegalArgumentException("totals broke"));
        assertThatThrownBy(totalsFail::dashboard).isInstanceOf(IllegalArgumentException.class);

        Rig jobsFail = new Rig();
        when(jobsFail.training.completedJobs(SESSION)).thenThrow(new IllegalStateException("jobs broke"));
        assertThatThrownBy(jobsFail::dashboard).isInstanceOf(IllegalStateException.class);

        Rig strategiesAreStubbed = new Rig();
        when(strategiesAreStubbed.training.strategyCounts(SESSION)).thenThrow(new UnsupportedOperationException("not yet"));
        assertThatThrownBy(strategiesAreStubbed::dashboard).isInstanceOf(UnsupportedOperationException.class);

        Rig modelsAreStubbed = new Rig();
        modelsAreStubbed.participant(ParticipantStatus.JOINED, true, 1, List.of(), List.of(), model(1), 0);
        when(modelsAreStubbed.models.history(modelsAreStubbed.listed.get(0).participantId()))
                .thenThrow(new UnsupportedOperationException("models are not implemented yet"));
        assertThatThrownBy(modelsAreStubbed::dashboard).isInstanceOf(UnsupportedOperationException.class);
    }

    // red when: requireOwnedBy is called after another port (a stranger triggers reads first), its failure is swallowed, or
    // the world comes from worldSummary instead of worldView
    @Test
    void U33_getAdminDashboard_ownershipComesFirst_worldIsTheWorldView() {
        Rig refused = new Rig();
        doThrow(new ApiException(ProblemCode.FORBIDDEN, "not yours")).when(refused.sessions).requireOwnedBy(ADMIN, SESSION);

        assertThatThrownBy(refused::dashboard).isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).code()).isEqualTo(ProblemCode.FORBIDDEN);

        verify(refused.sessions).requireOwnedBy(ADMIN, SESSION);
        verifyNoMoreInteractions(refused.sessions);
        verifyNoInteractions(refused.participants, refused.models, refused.attempts, refused.training, refused.scores,
                refused.scoreQuery, refused.worlds);

        Rig owner = new Rig();
        AdminDashboard dashboard = owner.dashboard();

        InOrder order = inOrder(owner.sessions);
        order.verify(owner.sessions).requireOwnedBy(ADMIN, SESSION);
        order.verify(owner.sessions).snapshot(SESSION);
        assertThat(dashboard.world()).isSameAs(owner.world);
        assertThat(dashboard.joinUrl()).isEqualTo("http://localhost:5173/player/join?code=ABC234");
        assertThat(dashboard.session().id()).isEqualTo(SESSION);
        verify(owner.worlds, never()).worldSummary(any(), any());
    }
}
