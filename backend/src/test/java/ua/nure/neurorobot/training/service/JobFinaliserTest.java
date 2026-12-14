package ua.nure.neurorobot.training.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.ai.ModelValidator;
import ua.nure.neurorobot.ai.TrainingCheckpoint;
import ua.nure.neurorobot.events.api.TrainingFinished;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.service.ModelCommands;
import ua.nure.neurorobot.models.service.ModelQuery;
import ua.nure.neurorobot.participants.service.ParticipantStateService;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.service.ParticipantActivity;
import ua.nure.neurorobot.sessions.service.SessionClock;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.training.dto.TrainingFinishedData;
import ua.nure.neurorobot.training.dto.TrainingJobStatus;
import ua.nure.neurorobot.training.model.TrainingJob;
import ua.nure.neurorobot.training.repository.TrainingEpisodeSummaryRepository;
import ua.nure.neurorobot.training.repository.TrainingJobRepository;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;
import ua.nure.neurorobot.wallet.service.TrainingPackSales;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/** Rows U29 and U30: the final settlement of a job, with every port mocked. */
@SuppressWarnings("unchecked")
class JobFinaliserTest {

    private static final Instant NOW = Instant.parse("2026-12-14T10:00:00Z");

    private final RoboticsWorld world = new RoboticsWorld();
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final ParticipantStateService state = mock(ParticipantStateService.class);
    private final TrainingJobRepository jobs = mock(TrainingJobRepository.class);
    private final TrainingEpisodeSummaryRepository episodes = mock(TrainingEpisodeSummaryRepository.class);
    private final ModelCommands modelCommands = mock(ModelCommands.class);
    private final ModelQuery models = mock(ModelQuery.class);
    private final ModelValidator validator = mock(ModelValidator.class);
    private final TrainingPackSales packSales = mock(TrainingPackSales.class);
    private final RealtimePublisher publisher = mock(RealtimePublisher.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final SessionClock sessionClock = mock(SessionClock.class);
    private final ObjectProvider<JobQueueSignal> signal = mock(ObjectProvider.class);
    private final JobQueueSignal pool = mock(JobQueueSignal.class);
    private final EntityManager entityManager = mock(EntityManager.class);

    private final UUID participantId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID jobId = UUID.randomUUID();
    private final UUID modelId = UUID.randomUUID();
    private final UUID outputId = UUID.randomUUID();

    private JobFinaliser finaliser;
    private TrainingJob job;
    private SessionState session = new SessionState(SessionStatus.ACTIVE, 1, false, 3L);
    private ModelParameters trained;
    private UUID currentModel = modelId;

    @BeforeEach
    void setUp() {
        finaliser = new JobFinaliser(state, jobs, episodes, modelCommands, models, validator, packSales, publisher, events,
                sessionClock, signal, entityManager, mapper, Clock.fixed(NOW, ZoneOffset.UTC));
        when(signal.getIfAvailable()).thenReturn(pool);
        when(sessionClock.canAdvance(any())).thenReturn(true);
        when(state.mutate(any(UUID.class), any())).thenAnswer(inv -> {
            Function<PlayerContext, Object> change = inv.getArgument(1);
            return change.apply(context());
        });
        ModelArchitecture arch = new ModelArchitecture(1, List.of("wall_ahead"), List.of("MOVE_FORWARD"), List.of());
        trained = new ModelParameters(1, List.of(), List.of());
        when(models.snapshot(participantId, modelId)).thenReturn(new ModelSnapshot(modelId, 1, null, arch, trained, ""));
        ModelDto dto = mock(ModelDto.class);
        when(dto.id()).thenReturn(outputId);
        when(modelCommands.appendTrained(eq(participantId), eq(jobId), any())).thenReturn(dto);
        when(episodes.findByIdJobIdOrderByIdEpisodeNoAsc(jobId)).thenReturn(List.of());

        job = new TrainingJob();
        ReflectionTestUtils.setField(job, "id", jobId);
        job.setParticipantId(participantId);
        job.setStageNo(1);
        job.setInputModelId(modelId);
        job.setPackKey("train.small");
        job.setStrategy(TrainingStrategy.EXPLORER);
        job.setStatus(TrainingJobStatus.RUNNING);
        job.setRequestedEpisodes(30);
        job.setCompletedEpisodes(30);
        job.setCost(30);
        job.setConfig(JobConfigs.toJson(JobConfigs.build(world.manifest(), world.manifest().levels().get(0),
                JobConfigs.strategy(world.manifest(), TrainingStrategy.EXPLORER), 30), mapper));
        job.setCheckpoint(new TrainingCheckpoint(arch, trained, Map.of(), 30, ""));
        when(jobs.lockById(jobId)).thenAnswer(inv -> Optional.of(job));
    }

    private PlayerContext context() {
        ParticipantActivity activity = new ParticipantActivity(1, StageStatus.OPEN, 0, 3, false, true, true, false);
        return new PlayerContext(participantId, sessionId, session, activity, "robotics", "1.0.0", currentModel, 70, 7L, 8L);
    }

    private TrainingFinishedData finishedData() {
        ArgumentCaptor<RealtimeMessage> message = ArgumentCaptor.forClass(RealtimeMessage.class);
        verify(publisher).publishAfterCommit(message.capture());
        assertThat(message.getValue().type()).isEqualTo("training.finished");
        assertThat(message.getValue().audiences()).containsExactlyInAnyOrder(Audience.PLAYER, Audience.ADMIN);
        assertThat(message.getValue().participantId()).isEqualTo(participantId);
        return (TrainingFinishedData) message.getValue().data();
    }

    @Test
    @DisplayName("U29 COMPLETED appends the checkpoint's parameters, sets the output model, clears the active job and publishes both events")
    void U29_completed() {
        // red when setActiveTraining(null) is skipped: the participant stays blocked
        finaliser.finalise(participantId, jobId, StopReason.NONE, TrainError.NONE);

        verify(modelCommands).appendTrained(participantId, jobId, trained);
        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.COMPLETED);
        assertThat(job.getOutputModelId()).isEqualTo(outputId);
        assertThat(job.getErrorCode()).isNull();
        assertThat(job.getFinishedAt()).isEqualTo(NOW);
        verify(state).setActiveTraining(participantId, null);
        verify(packSales, never()).refund(any(), any(), org.mockito.ArgumentMatchers.anyInt());
        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        assertThat(published.getValue()).isInstanceOfSatisfying(TrainingFinished.class, finished -> {
            assertThat(finished.status()).isEqualTo("COMPLETED");
            assertThat(finished.completedEpisodes()).isEqualTo(30);
            assertThat(finished.outputModelId()).isEqualTo(outputId);
            assertThat(finished.participantId()).isEqualTo(participantId);
        });
        TrainingFinishedData data = finishedData();
        assertThat(data.stateVersion()).isEqualTo(8L);
        assertThat(data.refundedAmount()).isZero();
        assertThat(data.walletBalance()).isEqualTo(70);
        assertThat(data.job().status()).isEqualTo(TrainingJobStatus.COMPLETED);
        assertThat(data.job().episodes()).isNull();
    }

    @Test
    @DisplayName("U29 appendTrained refusing the parameters fails the job as INTERNAL with a refund of the cost")
    void U29_appendRefused_failsInternalWithRefund() {
        // red when the refusal is not repeated as a failed job: the exception escapes or the pack is not refunded
        when(modelCommands.appendTrained(eq(participantId), eq(jobId), any())).thenThrow(new IllegalArgumentException("refused"));
        when(packSales.refund(participantId, jobId, 30))
                .thenReturn(new WalletTransactionDto(UUID.randomUUID(), 30, 100, WalletReason.REFUND, WalletSourceType.TRAINING_JOB,
                        jobId, NOW));

        finaliser.finalise(participantId, jobId, StopReason.NONE, TrainError.NONE);

        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.FAILED);
        assertThat(job.getErrorCode()).isEqualTo("INTERNAL");
        assertThat(job.getOutputModelId()).isNull();
        verify(packSales).refund(participantId, jobId, 30);
        verify(state).setActiveTraining(participantId, null);
        TrainingFinishedData data = finishedData();
        assertThat(data.refundedAmount()).isEqualTo(30);
        assertThat(data.walletBalance()).isEqualTo(100);
    }

    @Test
    @DisplayName("U29 a checkpoint the validator refuses fails the job as INTERNAL before appendTrained")
    void U29_validatorRefusal_failsBeforeAppend() {
        // red when the up-front check is skipped: appendTrained would be called with a bad model
        doThrow(new IllegalArgumentException("outside the clip")).when(validator).validateRanges(any(), anyDouble());
        when(packSales.refund(participantId, jobId, 30))
                .thenReturn(new WalletTransactionDto(UUID.randomUUID(), 30, 100, WalletReason.REFUND, WalletSourceType.TRAINING_JOB,
                        jobId, NOW));

        finaliser.finalise(participantId, jobId, StopReason.NONE, TrainError.NONE);

        verify(modelCommands, never()).appendTrained(any(), any(), any());
        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.FAILED);
        assertThat(job.getErrorCode()).isEqualTo("INTERNAL");
    }

    @Test
    @DisplayName("U29 inside the caller's transaction a refused model is rethrown, not repeated")
    void U29_joinedTransaction_rethrowsTheRefusal() {
        // red when the step is repeated inside a transaction that the refusal already poisoned
        when(modelCommands.appendTrained(eq(participantId), eq(jobId), any())).thenThrow(new IllegalArgumentException("refused"));
        org.springframework.transaction.support.TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            org.assertj.core.api.Assertions.assertThatThrownBy(
                    () -> finaliser.finalise(participantId, jobId, StopReason.NONE, TrainError.NONE))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("appendTrained refused");
        } finally {
            org.springframework.transaction.support.TransactionSynchronizationManager.setActualTransactionActive(false);
        }

        verify(modelCommands, times(1)).appendTrained(any(), any(), any());
        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.RUNNING);
    }

    @Test
    @DisplayName("U29 a failure that refunds nothing (free pack) reports refundedAmount 0; a job without checkpoint cannot complete")
    void U29_freePackAndMissingCheckpoint() {
        // red when the refund amount is taken from the cost instead of the transaction
        job.setCost(0);
        job.setCheckpoint(null);

        finaliser.finalise(participantId, jobId, StopReason.NONE, TrainError.NONE);

        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.FAILED);
        assertThat(job.getErrorCode()).isEqualTo("INTERNAL");
        TrainingFinishedData data = finishedData();
        assertThat(data.refundedAmount()).isZero();
        assertThat(data.walletBalance()).isEqualTo(70);
    }

    @Test
    @DisplayName("U29 a non-final outcome (pause that is over) requeues the job and wakes the pool without a model")
    void U29_nonFinalOutcome_requeues() {
        // red when the pool is not woken for a job put back to QUEUED
        job.setCompletedEpisodes(10);

        finaliser.finalise(participantId, jobId, StopReason.PAUSE, TrainError.NONE);

        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.QUEUED);
        verify(pool).jobQueued();
        verifyNoInteractions(modelCommands, packSales, publisher, events);
        verify(state, never()).setActiveTraining(any(), any());
    }

    @Test
    @DisplayName("U30 finalise on a final job, a foreign job or a missing job changes and publishes nothing")
    void U30_alreadyFinal_changesNothing() {
        // red when the status check is removed: the job would be settled twice
        job.setStatus(TrainingJobStatus.FAILED);
        job.setErrorCode("INTERNAL");

        finaliser.finalise(participantId, jobId, StopReason.NONE, TrainError.NONE);

        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.FAILED);
        assertThat(job.getFinishedAt()).isNull();
        verifyNoInteractions(modelCommands, packSales, publisher, events);
        verify(state, never()).setActiveTraining(any(), any());
        verify(jobs, never()).save(any());

        job.setStatus(TrainingJobStatus.RUNNING);
        job.setParticipantId(UUID.randomUUID());
        finaliser.finalise(participantId, jobId, StopReason.NONE, TrainError.NONE);
        when(jobs.lockById(jobId)).thenReturn(Optional.empty());
        finaliser.finalise(participantId, jobId, StopReason.NONE, TrainError.NONE);

        verifyNoInteractions(modelCommands, packSales, publisher, events);
        verify(jobs, times(0)).save(any());
    }

    @Test
    @DisplayName("U35 a requeued job without a pool bean is still requeued; a pause that cannot advance parks the job as PAUSED without a wake")
    void U35_noPoolAndPausedOutcome() {
        // red when the pool is woken for PAUSED or the missing pool bean throws
        job.setCompletedEpisodes(10);
        when(signal.getIfAvailable()).thenReturn(null);

        finaliser.finalise(participantId, jobId, StopReason.PAUSE, TrainError.NONE);

        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.QUEUED);

        job.setStatus(TrainingJobStatus.RUNNING);
        when(signal.getIfAvailable()).thenReturn(pool);
        when(sessionClock.canAdvance(any())).thenReturn(false);

        finaliser.finalise(participantId, jobId, StopReason.PAUSE, TrainError.NONE);

        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.PAUSED);
        verify(pool, never()).jobQueued();
        verifyNoInteractions(modelCommands, publisher, events);
    }

    @Test
    @DisplayName("U35 a participant without a current model cannot receive the result: the job fails as INTERNAL with a refund")
    void U35_noCurrentModel() {
        // red when the missing current model is not checked: the shape check would dereference null
        currentModel = null;
        when(packSales.refund(participantId, jobId, 30))
                .thenReturn(new WalletTransactionDto(UUID.randomUUID(), 30, 100, WalletReason.REFUND, WalletSourceType.TRAINING_JOB,
                        jobId, NOW));

        finaliser.finalise(participantId, jobId, StopReason.NONE, TrainError.NONE);

        verify(modelCommands, never()).appendTrained(any(), any(), any());
        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.FAILED);
        assertThat(job.getErrorCode()).isEqualTo("INTERNAL");
        assertThat(finishedData().refundedAmount()).isEqualTo(30);
    }

    @Test
    @DisplayName("U45 a job that turns final stores no checkpoint after the model was appended from it; a non-final outcome keeps the checkpoint")
    void U45_checkpointClearedWhenFinal() {
        // red when job.setCheckpoint(null) is removed, or runs before appendTrained (COMPLETED turns INTERNAL)
        TrainingCheckpoint original = job.getCheckpoint();

        finaliser.finalise(participantId, jobId, StopReason.NONE, TrainError.NONE);

        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.COMPLETED);
        verify(modelCommands).appendTrained(participantId, jobId, original.parameters());
        assertThat(job.getCheckpoint()).isNull();

        job.setStatus(TrainingJobStatus.RUNNING);
        job.setCheckpoint(original);
        finaliser.finalise(participantId, jobId, StopReason.NONE, TrainError.NON_FINITE);
        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.FAILED);
        assertThat(job.getCheckpoint()).isNull();

        job.setStatus(TrainingJobStatus.RUNNING);
        job.setCheckpoint(original);
        session = new SessionState(SessionStatus.FINISHED, 1, false, 4L);
        finaliser.finalise(participantId, jobId, StopReason.NONE, TrainError.NONE);
        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.CANCELLED);
        assertThat(job.getCheckpoint()).isNull();

        session = new SessionState(SessionStatus.ACTIVE, 1, false, 3L);
        job.setStatus(TrainingJobStatus.RUNNING);
        job.setCheckpoint(original);
        job.setCompletedEpisodes(10);
        finaliser.finalise(participantId, jobId, StopReason.PAUSE, TrainError.NONE);
        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.QUEUED);
        assertThat(job.getCheckpoint()).isSameAs(original);

        job.setStatus(TrainingJobStatus.RUNNING);
        when(sessionClock.canAdvance(any())).thenReturn(false);
        finaliser.finalise(participantId, jobId, StopReason.PAUSE, TrainError.NONE);
        assertThat(job.getStatus()).isEqualTo(TrainingJobStatus.PAUSED);
        assertThat(job.getCheckpoint()).isSameAs(original);
    }
}
