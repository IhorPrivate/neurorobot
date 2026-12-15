package ua.nure.neurorobot.attempts.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import ua.nure.neurorobot.ai.DenseNetwork;
import ua.nure.neurorobot.attempts.dto.AttemptListResponse;
import ua.nure.neurorobot.attempts.dto.AttemptReplay;
import ua.nure.neurorobot.attempts.dto.AttemptStatus;
import ua.nure.neurorobot.attempts.dto.StartAttemptRequest;
import ua.nure.neurorobot.attempts.dto.StartAttemptResponse;
import ua.nure.neurorobot.attempts.model.Attempt;
import ua.nure.neurorobot.attempts.repository.AttemptRepository;
import ua.nure.neurorobot.events.api.AttemptStarted;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.participants.service.ParticipantStateService;
import ua.nure.neurorobot.participants.service.PlayerCommand;
import ua.nure.neurorobot.participants.service.PlayerCommandExecutor;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.service.DenialReason;
import ua.nure.neurorobot.sessions.service.GuardResult;
import ua.nure.neurorobot.sessions.service.ParticipantActivity;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.sessions.service.SessionStateMachine;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.simulation.GreedySimulationRunner;
import ua.nure.neurorobot.worlds.robotics.RoboticsWorld;
import ua.nure.neurorobot.worlds.service.WorldConfigService;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/** Rows T11-T15: the start command, its denials, the database backstops, the start after commit and the delegations. */
class DefaultAttemptServiceTest {

    private final PlayerCommandExecutor executor = mock(PlayerCommandExecutor.class);
    private final ParticipantStateService stateService = mock(ParticipantStateService.class);
    private final ParticipantDirectory directory = mock(ParticipantDirectory.class);
    private final SessionStateMachine stateMachine = mock(SessionStateMachine.class);
    private final SessionQuery sessions = mock(SessionQuery.class);
    private final WorldRegistry registry = mock(WorldRegistry.class);
    private final WorldConfigService worldConfig = mock(WorldConfigService.class);
    private final AttemptRepository attempts = mock(AttemptRepository.class);
    private final AttemptReader reader = mock(AttemptReader.class);
    private final AttemptTicker ticker = mock(AttemptTicker.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final Clock clock = Clock.fixed(AttemptTestData.NOW, ZoneOffset.UTC);

    private final UUID participantId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();
    private final UUID modelId = UUID.randomUUID();
    private final UUID attemptId = UUID.randomUUID();
    private final UUID commandId = UUID.randomUUID();

    private DefaultAttemptService service;

    @BeforeEach
    void wire() {
        service = new DefaultAttemptService(executor, stateService, directory, stateMachine, sessions, registry, worldConfig,
                new GreedySimulationRunner(new DenseNetwork()), attempts, reader, ticker, events, clock);
        PlayerContext context = new PlayerContext(participantId, sessionId, new SessionState(SessionStatus.ACTIVE, 1, false, 5),
                new ParticipantActivity(1, StageStatus.OPEN, 1, 3, false, false, true, true), AttemptTestData.WORLD_KEY,
                AttemptTestData.WORLD_VERSION, modelId, 100, 7L, 8L);
        when(executor.execute(any(PlayerCommand.class), eq(StartAttemptResponse.class), any())).thenAnswer(invocation -> {
            Function<PlayerContext, StartAttemptResponse> handler = invocation.getArgument(2);
            return new CommandOutcome<>(201, handler.apply(context), false);
        });
        when(stateMachine.canStartAttempt(any(), any())).thenReturn(GuardResult.allow());
        when(stateService.registerAttemptStart(participantId, 1)).thenReturn(2);
        when(registry.get(AttemptTestData.WORLD_KEY, AttemptTestData.WORLD_VERSION)).thenReturn(new RoboticsWorld());
        when(worldConfig.getStageDefinition(anyString(), anyString(), anyInt())).thenReturn(AttemptTestData.level(1));
        when(sessions.world(sessionId)).thenReturn(new SessionWorld(AttemptTestData.WORLD_KEY, AttemptTestData.WORLD_VERSION, 42L));
        // only attempt number 2 gives 1001: a call with any other number gets another seed
        when(worldConfig.getChallengeSeed(anyString(), anyString(), anyLong(), anyInt(), anyInt())).thenReturn(5L);
        when(worldConfig.getChallengeSeed(AttemptTestData.WORLD_KEY, AttemptTestData.WORLD_VERSION, 42L, 1, 2)).thenReturn(1001L);
        when(attempts.saveAndFlush(any(Attempt.class))).thenAnswer(invocation -> {
            Attempt saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", attemptId);
            return saved;
        });
        when(reader.toDto(any(Attempt.class), eq(false))).thenReturn(AttemptTestData.dto(attemptId, 1, 2, AttemptStatus.RUNNING, false));
        TransactionSynchronizationManager.initSynchronization();
    }

    @AfterEach
    void clean() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    private StartAttemptRequest request() {
        return new StartAttemptRequest(commandId, 7L);
    }

    @Test
    @DisplayName("T11 start answers 201 with the frozen inputs: guard, attempt number, seed of that number, digest, current model, event, next version")
    void startAttempt_whenAllowed_createsTheRunningAttemptAndAnswers201() {
        // red when the seed is asked with attempt number 1 always (the attempt would get seed 5)
        CommandOutcome<StartAttemptResponse> outcome = service.startAttempt(participantId, request());

        ArgumentCaptor<PlayerCommand> command = ArgumentCaptor.forClass(PlayerCommand.class);
        verify(executor).execute(command.capture(), eq(StartAttemptResponse.class), any());
        assertThat(command.getValue().commandType()).isEqualTo("START_ATTEMPT");
        assertThat(command.getValue().successStatus()).isEqualTo(201);
        assertThat(command.getValue().commandId()).isEqualTo(commandId);
        assertThat(command.getValue().expectedStateVersion()).isEqualTo(7L);
        assertThat(command.getValue().participantId()).isEqualTo(participantId);

        ArgumentCaptor<Attempt> saved = ArgumentCaptor.forClass(Attempt.class);
        verify(attempts).saveAndFlush(saved.capture());
        Attempt attempt = saved.getValue();
        assertThat(attempt.getParticipantId()).isEqualTo(participantId);
        assertThat(attempt.getStageNo()).isEqualTo(1);
        assertThat(attempt.getAttemptNo()).isEqualTo(2);
        assertThat(attempt.getModelId()).isEqualTo(modelId);
        assertThat(attempt.getEnvironmentSeed()).isEqualTo(1001L);
        assertThat(attempt.getEnvironmentDigest()).matches("^[0-9a-f]{64}$")
                .isEqualTo(new RoboticsWorld().environmentDigest(1001L, 1));
        assertThat(attempt.getCommandId()).isEqualTo(commandId);
        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.RUNNING);
        assertThat(attempt.getStartedAt()).isEqualTo(AttemptTestData.NOW);
        assertThat(attempt.getCurrentState()).isEqualTo(new RoboticsWorld()
                .initialState(1001L, 1, ua.nure.neurorobot.worlds.sdk.RunMode.SCORED));
        verify(stateService).setActiveAttempt(participantId, attemptId);
        verify(events).publishEvent((Object) new AttemptStarted(sessionId, participantId, attemptId, 1, 2, modelId, AttemptTestData.NOW));

        assertThat(outcome.status()).isEqualTo(201);
        StartAttemptResponse body = outcome.body();
        assertThat(body.stateVersion()).isEqualTo(8L);
        assertThat(body.attempt().status()).isEqualTo(AttemptStatus.RUNNING);
        assertThat(body.tickIntervalMs()).isEqualTo(400);
        assertThat(body.initialState().tick()).isZero();
        assertThat(body.initialState().ended()).isFalse();
    }

    @Test
    @DisplayName("T12 each denial of the guard is an ApiException of the same code; nothing is saved and no attempt is counted")
    void startAttempt_whenTheGuardDenies_throwsTheSameCodeAndWritesNothing() {
        // red when the guard result is ignored (the attempt would be saved)
        List<DenialReason> reasons = List.of(DenialReason.SESSION_NOT_ACTIVE, DenialReason.SESSION_PAUSED,
                DenialReason.SESSION_FINISHED, DenialReason.STAGE_NOT_OPEN, DenialReason.ATTEMPT_RUNNING,
                DenialReason.TRAINING_ACTIVE, DenialReason.NO_MODEL, DenialReason.ATTEMPT_LIMIT_REACHED);
        for (DenialReason reason : reasons) {
            when(stateMachine.canStartAttempt(any(), any())).thenReturn(GuardResult.deny(reason));

            assertThatThrownBy(() -> service.startAttempt(participantId, request()))
                    .as(reason.name())
                    .isInstanceOfSatisfying(ApiException.class,
                            e -> assertThat(e.code()).isEqualTo(ProblemCode.valueOf(reason.name())));
        }
        verify(attempts, never()).saveAndFlush(any());
        verify(stateService, never()).registerAttemptStart(any(), anyInt());
        verify(stateService, never()).setActiveAttempt(any(), any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    private DataIntegrityViolationException violation(String constraint) {
        ConstraintViolationException cause = mock(ConstraintViolationException.class);
        when(cause.getConstraintName()).thenReturn(constraint);
        return new DataIntegrityViolationException("constraint " + constraint, cause);
    }

    @Test
    @DisplayName("T13 the database backstops map to problems: three limit names 422, one-running 409, command 409; another name is rethrown")
    void startAttempt_whenTheDatabaseRefuses_mapsTheConstraintToAProblem() {
        // red when the uq_one_active_attempt_per_player branch is dropped (a raw violation, HTTP 500, escapes)
        for (String limit : List.of("attempts_participant_id_stage_no_attempt_no_key", "attempts_attempt_no_check",
                "stage_progress_attempts_used_check")) {
            doThrow(violation(limit)).when(attempts).saveAndFlush(any(Attempt.class));
            assertThatThrownBy(() -> service.startAttempt(participantId, request())).as(limit)
                    .isInstanceOfSatisfying(ApiException.class,
                            e -> assertThat(e.code()).isEqualTo(ProblemCode.ATTEMPT_LIMIT_REACHED));
        }
        doThrow(violation("uq_one_active_attempt_per_player")).when(attempts).saveAndFlush(any(Attempt.class));
        assertThatThrownBy(() -> service.startAttempt(participantId, request()))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.ATTEMPT_RUNNING));

        doThrow(violation("uq_attempt_command")).when(attempts).saveAndFlush(any(Attempt.class));
        assertThatThrownBy(() -> service.startAttempt(participantId, request()))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.COMMAND_ID_REUSED));

        DataIntegrityViolationException other = violation("fk_attempt_model_same_owner");
        doThrow(other).when(attempts).saveAndFlush(any(Attempt.class));
        assertThatThrownBy(() -> service.startAttempt(participantId, request())).isSameAs(other);

        DataIntegrityViolationException unnamed = new DataIntegrityViolationException("no cause");
        doThrow(unnamed).when(attempts).saveAndFlush(any(Attempt.class));
        assertThatThrownBy(() -> service.startAttempt(participantId, request())).isSameAs(unnamed);
    }

    @Test
    @DisplayName("T14 the ticker starts only after the commit; a rolled-back start starts nothing")
    void startAttempt_registersTheTickerStartAfterCommitOnly() {
        // red when ticker.start is called inside the handler (it would be called before the commit)
        service.startAttempt(participantId, request());

        verify(ticker, never()).start(any());
        List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
        assertThat(synchronizations).hasSize(1);
        synchronizations.forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verify(ticker, never()).start(any());

        synchronizations.forEach(TransactionSynchronization::afterCommit);
        verify(ticker).start(new TickTarget(attemptId, participantId, sessionId, modelId, 400));
    }

    @Test
    @DisplayName("T15 lists and replays delegate to the reader; the inspector checks the owner, then the session, before any read")
    void inspector_checksOwnerThenMembershipBeforeReading() {
        // red when requireInSession is skipped (a participant of another session could be read)
        UUID adminId = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        var items = List.of(AttemptTestData.dto(attemptId, 1, 1, AttemptStatus.SUCCESS, true));
        when(reader.list(participantId, 2)).thenReturn(items);
        AttemptReplay replay = mock(AttemptReplay.class);
        when(reader.replay(participantId, attemptId)).thenReturn(replay);

        assertThat(service.listAttempts(participantId, 2)).isEqualTo(new AttemptListResponse(items));
        assertThat(service.getAttemptReplay(participantId, attemptId)).isSameAs(replay);
        assertThat(service.inspectAttempts(adminId, sessionId, participantId, 2).items()).isEqualTo(items);
        assertThat(service.inspectAttemptReplay(adminId, sessionId, participantId, attemptId)).isSameAs(replay);

        InOrder order = inOrder(sessions, directory, reader);
        order.verify(sessions).requireOwnedBy(adminId, sessionId);
        order.verify(directory).requireInSession(participantId, sessionId);
        order.verify(reader).list(participantId, 2);

        doThrow(new ApiException(ProblemCode.PARTICIPANT_NOT_FOUND, "no")).when(directory).requireInSession(other, sessionId);
        assertThatThrownBy(() -> service.inspectAttempts(adminId, sessionId, other, null))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.PARTICIPANT_NOT_FOUND));
        verify(reader, never()).list(eq(other), any());
        assertThatThrownBy(() -> service.inspectAttemptReplay(adminId, sessionId, other, attemptId))
                .isInstanceOf(ApiException.class);
        verify(reader, never()).replay(eq(other), any());
    }
}
