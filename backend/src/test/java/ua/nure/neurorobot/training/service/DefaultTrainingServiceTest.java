package ua.nure.neurorobot.training.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.events.api.TrainingStarted;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.participants.service.ParticipantStateService;
import ua.nure.neurorobot.participants.service.PlayerCommand;
import ua.nure.neurorobot.participants.service.PlayerCommandExecutor;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.service.DenialReason;
import ua.nure.neurorobot.sessions.service.GuardResult;
import ua.nure.neurorobot.sessions.service.ParticipantActivity;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.sessions.service.SessionStateMachine;
import ua.nure.neurorobot.training.dto.TrainRequest;
import ua.nure.neurorobot.training.dto.TrainResponse;
import ua.nure.neurorobot.training.dto.TrainingJobDto;
import ua.nure.neurorobot.training.dto.TrainingJobStatus;
import ua.nure.neurorobot.training.model.TrainingEpisodeSummary;
import ua.nure.neurorobot.training.model.TrainingJob;
import ua.nure.neurorobot.training.repository.TrainingEpisodeSummaryRepository;
import ua.nure.neurorobot.training.repository.TrainingJobRepository;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;
import ua.nure.neurorobot.wallet.service.PackPurchase;
import ua.nure.neurorobot.wallet.service.TrainingPackSales;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;
import ua.nure.neurorobot.worlds.service.WorldConfigService;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/** Rows U15 to U18: the start command, handler by handler, with the ports mocked. */
class DefaultTrainingServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");

    private final RoboticsWorld world = new RoboticsWorld();
    private final WorldManifest manifest = world.manifest();
    private final PlayerCommandExecutor executor = mock(PlayerCommandExecutor.class);
    private final SessionStateMachine stateMachine = mock(SessionStateMachine.class);
    private final WorldConfigService worldConfig = mock(WorldConfigService.class);
    private final WorldRegistry worlds = mock(WorldRegistry.class);
    private final TrainingPackSales packSales = mock(TrainingPackSales.class);
    private final ParticipantStateService participants = mock(ParticipantStateService.class);
    private final TrainingJobRepository jobs = mock(TrainingJobRepository.class);
    private final TrainingEpisodeSummaryRepository episodes = mock(TrainingEpisodeSummaryRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final JobQueueSignal queueSignal = mock(JobQueueSignal.class);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private final UUID participantId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID modelId = UUID.randomUUID();
    private final UUID commandId = UUID.randomUUID();

    private DefaultTrainingService service;

    @BeforeEach
    void setUp() {
        service = new DefaultTrainingService(executor, stateMachine, worldConfig, worlds, packSales, participants, jobs, episodes,
                events, queueSignal, JsonMapper.builder().build(), clock);
        when(worldConfig.getStageDefinition(anyString(), anyString(), anyInt()))
                .thenAnswer(inv -> manifest.levels().get((Integer) inv.getArgument(2) - 1));
        when(worlds.get("robotics", "1.0.0")).thenReturn(world);
        when(stateMachine.canTrain(any(), any())).thenReturn(GuardResult.allow());
        when(executor.execute(any(PlayerCommand.class), eq(TrainResponse.class), any())).thenAnswer(inv -> {
            Function<PlayerContext, TrainResponse> handler = inv.getArgument(2);
            return new CommandOutcome<>(202, handler.apply(context(1)), false);
        });
        when(jobs.saveAndFlush(any(TrainingJob.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private PlayerContext context(int stage) {
        SessionState session = new SessionState(SessionStatus.ACTIVE, stage, false, 4L);
        ParticipantActivity activity = new ParticipantActivity(stage, StageStatus.OPEN, 0, 3, false, false, true, false);
        return new PlayerContext(participantId, sessionId, session, activity, "robotics", "1.0.0", modelId, 100, 7L, 8L);
    }

    private TrainRequest request(String pack, TrainingStrategy strategy) {
        return new TrainRequest(commandId, 7L, pack, strategy);
    }

    private PackPurchase purchase(String key, int episodes, int price) {
        WalletTransactionDto transaction = price == 0 ? null
                : new WalletTransactionDto(UUID.randomUUID(), -price, 100 - price, null, null, null, NOW);
        return new PackPurchase(UUID.randomUUID(), key, episodes, price, transaction, 100 - price);
    }

    @Test
    @DisplayName("U15 a guard denial answers its code and buy is never called")
    void U15_guardDenial_answersItsCodeAndNeverBuys() {
        // red when buy is called before canTrain: the verify below fails
        when(stateMachine.canTrain(any(), any())).thenReturn(GuardResult.deny(DenialReason.SESSION_PAUSED));

        assertThatThrownBy(() -> service.startTraining(participantId, request("train.demo", TrainingStrategy.EXPLORER)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.SESSION_PAUSED));

        verifyNoInteractions(packSales);
        verify(jobs, never()).saveAndFlush(any());
        verifyNoInteractions(queueSignal);
        verifyNoInteractions(events);
    }

    @Test
    @DisplayName("U16 CAUTIOUS at stage 1 answers STRATEGY_NOT_ALLOWED and buy is not called")
    void U16_strategyNotAllowedAtTheStage() {
        // red when the strategy check is skipped: the call would buy and queue a job
        assertThatThrownBy(() -> service.startTraining(participantId, request("train.demo", TrainingStrategy.CAUTIOUS)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.STRATEGY_NOT_ALLOWED));

        verifyNoInteractions(packSales);
        verify(jobs, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("U17 a violation of uq_one_active_training_per_player answers TRAINING_ACTIVE; any other one is rethrown")
    void U17_constraintMapping() {
        // red when every DataIntegrityViolation is mapped to TRAINING_ACTIVE
        TrainRequest request = request("train.demo", TrainingStrategy.EXPLORER);
        DataIntegrityViolationException active = new DataIntegrityViolationException("duplicate",
                new ConstraintViolationException("duplicate", new SQLException("x"), "uq_one_active_training_per_player"));
        DataIntegrityViolationException other = new DataIntegrityViolationException("other",
                new ConstraintViolationException("other", new SQLException("x"), "ck_training_output"));
        DataIntegrityViolationException plain = new DataIntegrityViolationException("no hibernate cause");
        when(executor.execute(any(PlayerCommand.class), eq(TrainResponse.class), any())).thenThrow(active, other, plain);

        assertThatThrownBy(() -> service.startTraining(participantId, request))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.TRAINING_ACTIVE));
        assertThatThrownBy(() -> service.startTraining(participantId, request)).isSameAs(other);
        assertThatThrownBy(() -> service.startTraining(participantId, request)).isSameAs(plain);
    }

    @Test
    @DisplayName("U18 the job takes min(pack, maxEpisodesPerJob), the stage, the input model, the cost, key train:<cmd> and the seed")
    void U18_jobFieldsAtStage2() {
        // red when the min is dropped, the seed is not derived from the command, or the queue is not woken
        int max = manifest.trainingLimits().maxEpisodesPerJob();
        when(executor.execute(any(PlayerCommand.class), eq(TrainResponse.class), any())).thenAnswer(inv -> {
            Function<PlayerContext, TrainResponse> handler = inv.getArgument(2);
            return new CommandOutcome<>(202, handler.apply(context(2)), false);
        });
        when(packSales.buy(any(PlayerContext.class), eq("train.small"), eq(commandId)))
                .thenReturn(purchase("train.small", max + 80, 30));

        CommandOutcome<TrainResponse> outcome =
                service.startTraining(participantId, request("train.small", TrainingStrategy.CAUTIOUS));

        ArgumentCaptor<TrainingJob> saved = ArgumentCaptor.forClass(TrainingJob.class);
        verify(jobs).saveAndFlush(saved.capture());
        TrainingJob job = saved.getValue();
        assertThat(job.getParticipantId()).isEqualTo(participantId);
        assertThat(job.getStageNo()).isEqualTo(2);
        assertThat(job.getInputModelId()).isEqualTo(modelId);
        assertThat(job.getPackKey()).isEqualTo("train.small");
        assertThat(job.getStrategy()).isEqualTo(TrainingStrategy.CAUTIOUS);
        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.QUEUED);
        assertThat(job.getRequestedEpisodes()).isEqualTo(max);
        assertThat(job.getCompletedEpisodes()).isZero();
        assertThat(job.getCost()).isEqualTo(30);
        assertThat(job.getSeed()).isEqualTo(TrainingSeeds.forCommand(participantId, commandId));
        assertThat(job.getIdempotencyKey()).isEqualTo("train:" + commandId);
        assertThat(job.getCreatedAt()).isEqualTo(NOW);
        assertThat(job.getConfig().path("training").path("episodes").asInt()).isEqualTo(max);
        assertThat(job.getConfig().path("spentMs").asLong()).isZero();

        TrainResponse body = outcome.body();
        assertThat(outcome.status()).isEqualTo(202);
        assertThat(body.stateVersion()).isEqualTo(8L);
        assertThat(body.walletBalance()).isEqualTo(70);
        assertThat(body.transaction()).isNotNull();
        TrainingJobDto dto = body.job();
        assertThat(dto.status()).isEqualTo(TrainingJobStatus.QUEUED);
        assertThat(dto.requestedEpisodes()).isEqualTo(max);
        assertThat(dto.episodes()).isNull();
        assertThat(dto.summary().meanReward()).isNull();

        verify(participants).setActiveTraining(participantId, job.getId());
        verify(queueSignal).jobQueued();
        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        assertThat(published.getValue()).isInstanceOfSatisfying(TrainingStarted.class, started -> {
            assertThat(started.sessionId()).isEqualTo(sessionId);
            assertThat(started.participantId()).isEqualTo(participantId);
            assertThat(started.strategy()).isEqualTo("CAUTIOUS");
            assertThat(started.episodes()).isEqualTo(max);
            assertThat(started.cost()).isEqualTo(30);
        });
    }

    @Test
    @DisplayName("U18 a pack below the world limit keeps its own episode count")
    void U18_smallPack_keepsItsEpisodes() {
        // red when the count is always the world limit
        when(packSales.buy(any(PlayerContext.class), eq("train.demo"), eq(commandId))).thenReturn(purchase("train.demo", 30, 0));

        CommandOutcome<TrainResponse> outcome =
                service.startTraining(participantId, request("train.demo", TrainingStrategy.EXPLORER));

        assertThat(outcome.body().job().requestedEpisodes()).isEqualTo(30);
        assertThat(outcome.body().transaction()).isNull();
    }

    @Test
    @DisplayName("U18 getTrainingJob returns an own job with its episodes and answers TRAINING_JOB_NOT_FOUND otherwise")
    void U18_getTrainingJob() {
        // red when the participant filter is dropped from the lookup
        UUID jobId = UUID.randomUUID();
        TrainingJob job = new TrainingJob();
        job.setParticipantId(participantId);
        job.setStageNo(1);
        job.setPackKey("train.demo");
        job.setStrategy(TrainingStrategy.EXPLORER);
        job.setRequestedEpisodes(30);
        job.setInputModelId(modelId);
        when(jobs.findByIdAndParticipantId(jobId, participantId)).thenReturn(Optional.of(job));
        when(episodes.findByIdJobIdOrderByIdEpisodeNoAsc(any())).thenReturn(List.<TrainingEpisodeSummary>of());

        assertThat(service.getTrainingJob(participantId, jobId).episodes()).isEmpty();
        assertThatThrownBy(() -> service.getTrainingJob(UUID.randomUUID(), jobId))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.TRAINING_JOB_NOT_FOUND));
    }
}
