package ua.nure.neurorobot.attempts.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import ua.nure.neurorobot.attempts.dto.AttemptListResponse;
import ua.nure.neurorobot.attempts.dto.AttemptReplay;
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
import ua.nure.neurorobot.sessions.service.GuardResult;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionStateMachine;
import ua.nure.neurorobot.simulation.SimulationRunner;
import ua.nure.neurorobot.simulation.SimulationState;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.service.WorldConfigService;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/**
 * Scored-run routes: the start command of the player pipeline, lists, replays and the teacher's read-only inspector.
 * Pacing, ticks and settlement are in {@link AttemptTicker}, {@link TickProcessor} and {@link AttemptSettlement}.
 */
@Service
public class DefaultAttemptService implements AttemptService {

    static final String COMMAND_TYPE = "START_ATTEMPT";

    private static final String CONSTRAINT_ONE_RUNNING = "uq_one_active_attempt_per_player";
    private static final String CONSTRAINT_COMMAND = "uq_attempt_command";
    private static final String[] LIMIT_CONSTRAINTS = {
            "attempts_participant_id_stage_no_attempt_no_key", "attempts_attempt_no_check",
            "stage_progress_attempts_used_check"};

    private final PlayerCommandExecutor executor;
    private final ParticipantStateService stateService;
    private final ParticipantDirectory directory;
    private final SessionStateMachine stateMachine;
    private final SessionQuery sessions;
    private final WorldRegistry registry;
    private final WorldConfigService worldConfig;
    private final SimulationRunner runner;
    private final AttemptRepository attempts;
    private final AttemptReader reader;
    private final AttemptTicker ticker;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    DefaultAttemptService(PlayerCommandExecutor executor, ParticipantStateService stateService,
                          ParticipantDirectory directory, SessionStateMachine stateMachine, SessionQuery sessions,
                          WorldRegistry registry, WorldConfigService worldConfig, SimulationRunner runner,
                          AttemptRepository attempts, AttemptReader reader, AttemptTicker ticker,
                          ApplicationEventPublisher events, Clock clock) {
        this.executor = executor;
        this.stateService = stateService;
        this.directory = directory;
        this.stateMachine = stateMachine;
        this.sessions = sessions;
        this.registry = registry;
        this.worldConfig = worldConfig;
        this.runner = runner;
        this.attempts = attempts;
        this.reader = reader;
        this.ticker = ticker;
        this.events = events;
        this.clock = clock;
    }

    @Override
    @Transactional
    public CommandOutcome<StartAttemptResponse> startAttempt(UUID participantId, StartAttemptRequest request) {
        // Nothing reads the session before the executor: its lock must be the first read of the session row.
        PlayerCommand command = new PlayerCommand(participantId, request.commandId(), request.expectedStateVersion(),
                COMMAND_TYPE, request, 201);
        return executor.execute(command, StartAttemptResponse.class, context -> start(context, request));
    }

    private StartAttemptResponse start(PlayerContext ctx, StartAttemptRequest request) {
        GuardResult guard = stateMachine.canStartAttempt(ctx.session(), ctx.activity());
        if (!guard.allowed()) {
            throw new ApiException(ProblemCode.valueOf(guard.reason().name()), "A scored attempt cannot start now.");
        }
        UUID participantId = ctx.participantId();
        int stage = ctx.activity().stage();
        int attemptNo = stateService.registerAttemptStart(participantId, stage);
        WorldAdapter world = registry.get(ctx.worldKey(), ctx.worldVersion());
        LevelDefinition level = worldConfig.getStageDefinition(ctx.worldKey(), ctx.worldVersion(), stage);
        long seed = worldConfig.getChallengeSeed(ctx.worldKey(), ctx.worldVersion(),
                sessions.world(ctx.sessionId()).sessionSeed(), stage, attemptNo);
        SimulationState initial = runner.start(world, seed, stage);
        Instant now = clock.instant();

        Attempt attempt = new Attempt();
        attempt.setParticipantId(participantId);
        attempt.setStageNo(stage);
        attempt.setAttemptNo(attemptNo);
        attempt.setModelId(ctx.currentModelId());
        attempt.setWorldKey(ctx.worldKey());
        attempt.setWorldVersion(ctx.worldVersion());
        attempt.setEnvironmentSeed(seed);
        attempt.setEnvironmentDigest(world.environmentDigest(seed, stage));
        attempt.setCommandId(request.commandId());
        attempt.setStartedAt(now);
        attempt.setCurrentState(initial.environment());
        Attempt saved = save(attempt);

        stateService.setActiveAttempt(participantId, saved.getId());
        events.publishEvent(new AttemptStarted(ctx.sessionId(), participantId, saved.getId(), stage, attemptNo,
                saved.getModelId(), now));
        TickTarget target = new TickTarget(saved.getId(), participantId, ctx.sessionId(), saved.getModelId(),
                level.tickIntervalMs());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                ticker.start(target);
            }
        });
        return new StartAttemptResponse(ctx.nextStateVersion(), reader.toDto(saved, false),
                AttemptMapper.toStateDto(initial.environment()), level.tickIntervalMs());
    }

    private Attempt save(Attempt attempt) {
        try {
            return attempts.saveAndFlush(attempt);
        } catch (DataIntegrityViolationException e) {
            throw translate(e);
        }
    }

    /** Maps the backstops of the database to the problems of the contract; anything else is rethrown. */
    private static RuntimeException translate(DataIntegrityViolationException error) {
        if (violates(error, CONSTRAINT_ONE_RUNNING)) {
            return new ApiException(ProblemCode.ATTEMPT_RUNNING, "An attempt is already running.");
        }
        for (String constraint : LIMIT_CONSTRAINTS) {
            if (violates(error, constraint)) {
                return new ApiException(ProblemCode.ATTEMPT_LIMIT_REACHED, "No scored attempts are left at this stage.");
            }
        }
        if (violates(error, CONSTRAINT_COMMAND)) {
            return new ApiException(ProblemCode.COMMAND_ID_REUSED, "The command id was used for another request.");
        }
        return error;
    }

    private static boolean violates(Throwable error, String name) {
        for (Throwable cause = error; cause != null; cause = cause.getCause() == cause ? null : cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation && name.equals(violation.getConstraintName())) {
                return true;
            }
        }
        return false;
    }

    @Override
    public AttemptListResponse listAttempts(UUID participantId, Integer stage) {
        return new AttemptListResponse(reader.list(participantId, stage));
    }

    @Override
    public AttemptReplay getAttemptReplay(UUID participantId, UUID attemptId) {
        return reader.replay(participantId, attemptId);
    }

    @Override
    public AttemptListResponse inspectAttempts(UUID adminId, UUID sessionId, UUID participantId, Integer stage) {
        requireInspectable(adminId, sessionId, participantId);
        return new AttemptListResponse(reader.list(participantId, stage));
    }

    @Override
    public AttemptReplay inspectAttemptReplay(UUID adminId, UUID sessionId, UUID participantId, UUID attemptId) {
        requireInspectable(adminId, sessionId, participantId);
        return reader.replay(participantId, attemptId);
    }

    private void requireInspectable(UUID adminId, UUID sessionId, UUID participantId) {
        sessions.requireOwnedBy(adminId, sessionId);
        directory.requireInSession(participantId, sessionId);
    }
}
