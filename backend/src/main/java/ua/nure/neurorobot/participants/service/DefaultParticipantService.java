package ua.nure.neurorobot.participants.service;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.auth.service.IssuedParticipantCredential;
import ua.nure.neurorobot.auth.service.ParticipantAuthService;
import ua.nure.neurorobot.auth.service.Role;
import ua.nure.neurorobot.auth.service.TokenService;
import ua.nure.neurorobot.events.api.ParticipantJoined;
import ua.nure.neurorobot.events.api.ParticipantRecovered;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.dto.HeartbeatResponse;
import ua.nure.neurorobot.participants.dto.JoinRequest;
import ua.nure.neurorobot.participants.dto.JoinResponse;
import ua.nure.neurorobot.participants.dto.ParticipantCommandResponse;
import ua.nure.neurorobot.participants.dto.ParticipantStatus;
import ua.nure.neurorobot.participants.dto.ReadyRequest;
import ua.nure.neurorobot.participants.dto.RecoverRequest;
import ua.nure.neurorobot.participants.dto.RecoverResponse;
import ua.nure.neurorobot.participants.dto.SessionLookupResponse;
import ua.nure.neurorobot.participants.dto.StageCompleteRequest;
import ua.nure.neurorobot.participants.model.Participant;
import ua.nure.neurorobot.participants.model.ParticipantState;
import ua.nure.neurorobot.participants.model.StageProgress;
import ua.nure.neurorobot.participants.model.StageProgressId;
import ua.nure.neurorobot.participants.repository.ParticipantRepository;
import ua.nure.neurorobot.participants.repository.ParticipantStateRepository;
import ua.nure.neurorobot.participants.repository.StageProgressRepository;
import ua.nure.neurorobot.participants.service.ParticipantStatusPublisher.StatusChange;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.service.GuardResult;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.sessions.service.SessionStateMachine;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/**
 * Lookup, join, recovery, readiness, heartbeat and stage completion of participants (architecture b.2 to b.6).
 * Never logs tokens, recovery codes, hashes or aliases.
 */
@Service
public class DefaultParticipantService implements ParticipantService {

    private static final String SET_READY = "SET_READY";
    private static final String COMPLETE_STAGE = "COMPLETE_STAGE";
    private static final String ALIAS_CONSTRAINT = "uq_participant_alias";
    private static final String ACTIVE_CREDENTIAL_CONSTRAINT = "uq_one_active_credential";

    private final SessionQuery sessions;
    private final SessionStateMachine stateMachine;
    private final WorldConfigService worlds;
    private final ParticipantAuthService authService;
    private final TokenService tokens;
    private final PlayerCommandExecutor executor;
    private final ParticipantStateService stateService;
    private final ParticipantRepository participants;
    private final ParticipantStateRepository states;
    private final StageProgressRepository stageRows;
    private final StateHead head;
    private final AliasPolicy aliasPolicy;
    private final ParticipantStatusPublisher statusPublisher;
    private final ApplicationEventPublisher events;
    private final EntityManager entityManager;
    private final Clock clock;
    private final int maxParticipants;
    private final Duration presenceTimeout;
    private final Duration sessionLifetime;

    DefaultParticipantService(SessionQuery sessions, SessionStateMachine stateMachine, WorldConfigService worlds,
                              ParticipantAuthService authService, TokenService tokens, PlayerCommandExecutor executor,
                              ParticipantStateService stateService, ParticipantRepository participants,
                              ParticipantStateRepository states, StageProgressRepository stageRows, StateHead head,
                              AliasPolicy aliasPolicy, ParticipantStatusPublisher statusPublisher,
                              ApplicationEventPublisher events, EntityManager entityManager, Clock clock,
                              NeurorobotProperties properties) {
        this.sessions = sessions;
        this.stateMachine = stateMachine;
        this.worlds = worlds;
        this.authService = authService;
        this.tokens = tokens;
        this.executor = executor;
        this.stateService = stateService;
        this.participants = participants;
        this.states = states;
        this.stageRows = stageRows;
        this.head = head;
        this.aliasPolicy = aliasPolicy;
        this.statusPublisher = statusPublisher;
        this.events = events;
        this.entityManager = entityManager;
        this.clock = clock;
        this.maxParticipants = properties.limits().maxParticipants();
        this.presenceTimeout = properties.limits().presenceTimeout();
        this.sessionLifetime = properties.limits().sessionLifetime();
    }

    @Override
    @Transactional(readOnly = true)
    public SessionLookupResponse lookupSessionByCode(String code) {
        SessionSnapshot snapshot = sessions.findByCode(code).orElseThrow(DefaultParticipantService::sessionNotFound);
        SessionState state = sessions.state(snapshot.id());
        int count = (int) participants.countBySessionId(snapshot.id());
        boolean joinable = !expired(snapshot, clock.instant())
                && stateMachine.canJoin(state, count, maxParticipants).allowed();
        String title = worlds.worldSummary(snapshot.worldKey(), snapshot.worldVersion()).title();
        return new SessionLookupResponse(snapshot.code(), snapshot.status(), joinable, title, count, maxParticipants,
                AvatarCatalogue.OPTIONS);
    }

    @Override
    @Transactional
    public JoinResult joinSession(JoinRequest request) {
        String alias = aliasPolicy.sanitise(request.alias(), "alias");
        String robotName = aliasPolicy.sanitise(request.robotName(), "robotName");
        SessionSnapshot snapshot = sessions.findByCode(request.sessionCode())
                .orElseThrow(DefaultParticipantService::sessionNotFound);
        UUID sessionId = snapshot.id();
        // The code lookup loaded the session row; the lock below would hand back that unrefreshed entity. Nothing is
        // written yet, so the persistence context is cleared and the lock is the first read of the session's state.
        entityManager.clear();
        SessionState session = sessions.lockForPlayerCommand(sessionId);
        participants.lockJoins(sessionId);
        Instant now = clock.instant();

        Optional<Participant> existing = participants.findBySessionIdAndJoinCommandId(sessionId, request.commandId());
        if (existing.isPresent()) {
            return replayJoin(existing.get(), snapshot, session, alias, robotName, request, now);
        }
        if (expired(snapshot, now)) {
            throw new ApiException(ProblemCode.SESSION_NOT_JOINABLE, "The session cannot be joined.");
        }
        int count = (int) participants.countBySessionId(sessionId);
        GuardResult guard = stateMachine.canJoin(session, count, maxParticipants);
        if (!guard.allowed()) {
            throw new ApiException(ProblemCode.valueOf(guard.reason().name()), "The session cannot be joined.");
        }
        if (participants.aliasTaken(sessionId, alias.toLowerCase(Locale.ROOT))) {
            throw aliasTaken();
        }

        Participant participant = new Participant();
        participant.setSessionId(sessionId);
        participant.setAlias(alias);
        participant.setRobotName(robotName);
        participant.setAvatar(request.avatar());
        participant.setStatus(session.status() == SessionStatus.ACTIVE ? ParticipantStatus.PLAYING : ParticipantStatus.JOINED);
        participant.setConnected(false);
        participant.setJoinCommandId(request.commandId());
        participant.setJoinedAt(now);
        participant.setLastSeenAt(null);
        try {
            participant = participants.saveAndFlush(participant);
        } catch (DataIntegrityViolationException e) {
            if (violates(e, ALIAS_CONSTRAINT)) {
                throw aliasTaken();
            }
            throw e;
        }
        UUID participantId = participant.getId();

        ParticipantState state = new ParticipantState();
        state.setParticipantId(participantId);
        state.setCurrentStage(session.stage());
        state.setWalletBalance(0);
        state.setStateVersion(0);
        state.setUpdatedAt(now);
        states.saveAndFlush(state);
        int levels = worlds.worldSummary(snapshot.worldKey(), snapshot.worldVersion()).levels().size();
        for (int stageNo = 1; stageNo <= 2; stageNo++) { // SABOTAGE S07
            stageRows.saveAndFlush(newStageRow(participantId, stageNo, session.stage(), now));
        }

        events.publishEvent(new ParticipantJoined(sessionId, participantId, session.stage(), now));

        IssuedParticipantCredential credential =
                authService.issueParticipantToken(participantId, sessionId, expiryOf(snapshot, now));
        String cookie = tokens.cookieHeader(Role.PARTICIPANT, credential.rawToken(), credential.expiresAt());
        statusPublisher.publish(participantId, StatusChange.JOINED);
        return new JoinResult(new JoinResponse(participantId, sessionId, credential.recoveryCode(), 0L), cookie, false);
    }

    @Override
    @Transactional
    public RecoverResult recoverParticipant(RecoverRequest request) {
        Instant now = clock.instant();
        SessionSnapshot snapshot = sessions.findByCode(request.sessionCode())
                .orElseThrow(DefaultParticipantService::recoveryFailed);
        if (expired(snapshot, now)) {
            throw recoveryFailed();
        }
        IssuedParticipantCredential credential;
        try {
            credential = authService.recoverWithCode(snapshot.id(), request.recoveryCode(), expiryOf(snapshot, now))
                    .orElseThrow(DefaultParticipantService::recoveryFailed);
            // the new credential row is written now, so a concurrent recovery of the same code fails here, not at commit
            participants.flush();
        } catch (DataIntegrityViolationException e) {
            if (violates(e, ACTIVE_CREDENTIAL_CONSTRAINT)) {
                throw recoveryFailed();
            }
            throw e;
        }
        UUID participantId = credential.participantId();
        long version = states.findById(participantId).map(ParticipantState::getStateVersion).orElse(0L);
        events.publishEvent(new ParticipantRecovered(snapshot.id(), participantId, now));
        statusPublisher.publish(participantId, StatusChange.RECOVERED);
        String cookie = tokens.cookieHeader(Role.PARTICIPANT, credential.rawToken(), credential.expiresAt());
        return new RecoverResult(new RecoverResponse(participantId, snapshot.id(), version), cookie);
    }

    @Override
    public CommandOutcome<ParticipantCommandResponse> setReady(UUID participantId, ReadyRequest request) {
        PlayerCommand command = new PlayerCommand(participantId, request.commandId(), request.expectedStateVersion(),
                SET_READY, request, 200);
        return executor.execute(command, ParticipantCommandResponse.class, context -> {
            if (context.session().status() != SessionStatus.LOBBY) {
                throw new ApiException(ProblemCode.SESSION_NOT_IN_LOBBY, "The session is not in the lobby.");
            }
            Participant participant = load(participantId);
            boolean ready = Boolean.TRUE.equals(request.ready());
            head.changeStatus(participantId, ready ? ParticipantStatus.READY : ParticipantStatus.JOINED);
            statusPublisher.publish(participantId, ready ? StatusChange.READY : StatusChange.NOT_READY);
            return response(context, participant);
        });
    }

    @Override
    @Transactional
    public HeartbeatResponse heartbeat(UUID participantId) {
        Participant participant = load(participantId);
        Instant now = clock.instant();
        boolean wasOnline = ParticipantMapper.online(participant, now, presenceTimeout);
        boolean connected = participant.isConnected();
        participants.touch(participantId, now);
        long sessionVersion = sessions.state(participant.getSessionId()).version();
        long stateVersion = states.findById(participantId).map(ParticipantState::getStateVersion).orElse(0L);
        if (!wasOnline) {
            statusPublisher.publishPresence(participantId, StatusChange.ONLINE, connected, now);
        }
        return new HeartbeatResponse(now, sessionVersion, stateVersion);
    }

    @Override
    public CommandOutcome<ParticipantCommandResponse> completeStage(UUID participantId, StageCompleteRequest request) {
        PlayerCommand command = new PlayerCommand(participantId, request.commandId(), request.expectedStateVersion(),
                COMPLETE_STAGE, request, 200);
        return executor.execute(command, ParticipantCommandResponse.class, context -> {
            GuardResult guard = stateMachine.canBuy(context.session(), context.activity());
            if (!guard.allowed()) {
                throw new ApiException(ProblemCode.valueOf(guard.reason().name()), "The stage cannot be completed now.");
            }
            if (request.stage() != context.activity().stage()) {
                throw new ApiException(ProblemCode.STAGE_NOT_OPEN, "The stage is not the current stage.");
            }
            stateService.markStageWaiting(participantId, request.stage());
            return response(context, load(participantId));
        });
    }

    private JoinResult replayJoin(Participant existing, SessionSnapshot snapshot, SessionState session, String alias,
                                  String robotName, JoinRequest request, Instant now) {
        boolean same = existing.getAlias().equalsIgnoreCase(alias)
                && existing.getRobotName().equals(robotName)
                && existing.getAvatar().equals(request.avatar());
        if (!same) {
            throw new ApiException(ProblemCode.COMMAND_ID_REUSED, "The command id was used for another request.");
        }
        if (session.status() == SessionStatus.CANCELLED || expired(snapshot, now)) {
            throw new ApiException(ProblemCode.SESSION_NOT_JOINABLE, "The session cannot be joined.");
        }
        UUID participantId = existing.getId();
        IssuedParticipantCredential credential =
                authService.issueParticipantToken(participantId, snapshot.id(), expiryOf(snapshot, now));
        long version = states.findById(participantId).map(ParticipantState::getStateVersion).orElse(0L);
        events.publishEvent(new ParticipantRecovered(snapshot.id(), participantId, now));
        statusPublisher.publish(participantId, StatusChange.RECOVERED);
        String cookie = tokens.cookieHeader(Role.PARTICIPANT, credential.rawToken(), credential.expiresAt());
        return new JoinResult(new JoinResponse(participantId, snapshot.id(), credential.recoveryCode(), version), cookie, true);
    }

    private StageProgress newStageRow(UUID participantId, int stageNo, int sessionStage, Instant now) {
        StageProgress row = new StageProgress();
        row.setId(new StageProgressId(participantId, stageNo));
        row.setAttemptsUsed(0);
        row.setVersion(0);
        if (stageNo < sessionStage) {
            row.setStatus(StageStatus.CLOSED);
            row.setClosedAt(now);
        } else if (stageNo == sessionStage) {
            row.setStatus(StageStatus.OPEN);
            row.setUnlockedAt(now);
        } else {
            row.setStatus(StageStatus.LOCKED);
        }
        return row;
    }

    private ParticipantCommandResponse response(PlayerContext context, Participant participant) {
        return new ParticipantCommandResponse(context.nextStateVersion(),
                ParticipantMapper.toDto(participant, clock.instant(), presenceTimeout),
                head.stages(participant.getId(), context.worldKey(), context.worldVersion()));
    }

    private Participant load(UUID participantId) {
        return participants.findById(participantId).orElseThrow(
                () -> new ApiException(ProblemCode.PARTICIPANT_NOT_FOUND, "The participant does not exist."));
    }

    private Instant expiryOf(SessionSnapshot snapshot, Instant now) {
        return snapshot.expiresAt() != null ? snapshot.expiresAt() : now.plus(sessionLifetime);
    }

    private static boolean expired(SessionSnapshot snapshot, Instant now) {
        return snapshot.expiresAt() != null && !snapshot.expiresAt().isAfter(now);
    }

    /** True when the violated constraint (by name, read from the Hibernate cause or the driver message) is {@code name}. */
    private static boolean violates(DataIntegrityViolationException error, String name) {
        for (Throwable cause = error; cause != null; cause = cause.getCause() == cause ? null : cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation && name.equals(violation.getConstraintName())) {
                return true;
            }
            String message = cause.getMessage();
            if (message != null && message.contains(name)) {
                return true;
            }
        }
        return false;
    }

    private static ApiException sessionNotFound() {
        return new ApiException(ProblemCode.SESSION_NOT_FOUND, "No session has this code.");
    }

    private static ApiException recoveryFailed() {
        return new ApiException(ProblemCode.RECOVERY_FAILED, "The session code or the recovery code is not valid.");
    }

    private static ApiException aliasTaken() {
        return new ApiException(ProblemCode.ALIAS_TAKEN, "This alias is already used in the session.");
    }
}
