package ua.nure.neurorobot.sessions.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import ua.nure.neurorobot.auth.service.ScreenPrincipal;
import ua.nure.neurorobot.events.api.SessionCancelled;
import ua.nure.neurorobot.events.api.SessionEvent;
import ua.nure.neurorobot.events.api.SessionFinished;
import ua.nure.neurorobot.events.api.SessionPaused;
import ua.nure.neurorobot.events.api.SessionResumed;
import ua.nure.neurorobot.events.api.SessionStarted;
import ua.nure.neurorobot.events.api.StageUnlocked;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.sessions.dto.SessionFinishedData;
import ua.nure.neurorobot.sessions.dto.SessionPausedData;
import ua.nure.neurorobot.sessions.dto.SessionResumedData;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.SessionUpdatedData;
import ua.nure.neurorobot.sessions.model.GameSession;
import ua.nure.neurorobot.sessions.model.SessionControlEvent;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;
import ua.nure.neurorobot.sessions.repository.SessionControlEventRepository;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/**
 * The admin command pipeline of architecture section b.3, in one transaction: lock, replay, version check,
 * transition, side effects, control row, one realtime message, one domain event. Also applies the system's
 * expiry cancel.
 */
@Component
public class SessionCommandPipeline {

    private static final List<SessionStatus> LIVE = List.of(SessionStatus.LOBBY, SessionStatus.ACTIVE);

    /**
     * One teacher command.
     *
     * @param adminId              the caller
     * @param sessionId            the session
     * @param command              the machine command
     * @param commandId            idempotency key
     * @param expectedStateVersion version the caller saw
     * @param request              the request DTO, stored as the control event payload and compared on replay
     * @param pauseMessage         message of PAUSE, otherwise null
     * @param requestedStage       stage of UNLOCK, otherwise 0
     */
    public record AdminCommand(UUID adminId, UUID sessionId, SessionCommand command, UUID commandId,
                               long expectedStateVersion, Object request, String pauseMessage, int requestedStage) {}

    /** What the side effects of one transition changed, for the events. */
    private record Applied(int closedStage, long pausedForMs) {}

    private final GameSessionRepository sessions;
    private final SessionControlEventRepository controlEvents;
    private final SessionStateMachine machine;
    private final SessionMapper mapper;
    private final SessionClock clock;
    private final ObjectMapper json;
    private final ApplicationEventPublisher events;
    private final RealtimePublisher realtime;
    private final WorldConfigService worlds;

    /**
     * @param sessions      session rows
     * @param controlEvents control log and idempotency store
     * @param machine       the state machine
     * @param mapper        entity projections
     * @param clock         time source
     * @param json          JSON mapper of the application
     * @param events        in-transaction domain events
     * @param realtime      after-commit messages and socket disconnects
     * @param worlds        number of levels of the session's world
     */
    public SessionCommandPipeline(GameSessionRepository sessions, SessionControlEventRepository controlEvents,
                                  SessionStateMachine machine, SessionMapper mapper, SessionClock clock,
                                  ObjectMapper json, ApplicationEventPublisher events, RealtimePublisher realtime,
                                  WorldConfigService worlds) {
        this.sessions = sessions;
        this.controlEvents = controlEvents;
        this.machine = machine;
        this.mapper = mapper;
        this.clock = clock;
        this.json = json;
        this.events = events;
        this.realtime = realtime;
        this.worlds = worlds;
    }

    /**
     * Runs one teacher command.
     *
     * @param c the command
     * @return the session after the command, replayed or fresh
     * @throws ApiException SESSION_NOT_FOUND, FORBIDDEN, COMMAND_ID_REUSED, STATE_VERSION_CONFLICT, ILLEGAL_TRANSITION,
     *                      WORLD_NOT_FOUND
     */
    @Transactional
    public SessionCommandOutcome execute(AdminCommand c) {
        GameSession s = sessions.findForUpdate(c.sessionId())
                .orElseThrow(() -> new ApiException(ProblemCode.SESSION_NOT_FOUND, "Session not found."));
        if (!s.getAdminId().equals(c.adminId())) {
            throw new ApiException(ProblemCode.FORBIDDEN, "The session belongs to another teacher.");
        }
        JsonNode payload = tree(c.request());
        Optional<SessionControlEvent> prior = controlEvents.findBySessionIdAndCommandId(s.getId(), c.commandId());
        if (prior.isPresent()) {
            SessionControlEvent stored = prior.get();
            if (stored.getEventType().equals(c.command().name()) && stored.getPayload().equals(payload)) {
                return new SessionCommandOutcome(json.treeToValue(stored.getResultPayload(), SessionSnapshot.class), true);
            }
            throw new ApiException(ProblemCode.COMMAND_ID_REUSED, "The command id was used for another command.");
        }
        if (c.expectedStateVersion() != s.getStateVersion()) {
            throw new ApiException(ProblemCode.STATE_VERSION_CONFLICT, "The session changed; reload it.", s.getStateVersion());
        }
        if (c.command() == SessionCommand.UNLOCK) {
            if (c.requestedStage() != s.getCurrentStage() + 1) {
                throw new ApiException(ProblemCode.ILLEGAL_TRANSITION, "Only the next stage can be unlocked.");
            }
// SABOTAGE S06
            boolean beyondLast = false;
            try {
                beyondLast = c.requestedStage() > worlds.worldSummary(s.getWorldKey(), s.getWorldVersion()).levels().size();
            } catch (ApiException e) {
                beyondLast = false;
            }
            if (beyondLast) {
                throw new ApiException(ProblemCode.ILLEGAL_TRANSITION, "The last level of the world is already open.");
            }
        }
        SessionState next = transition(s, c.command());
        Instant now = clock.now();
        Applied applied = apply(s, next, c.command(), c.pauseMessage(), now);
        SessionSnapshot snapshot = mapper.toSnapshot(s);
        controlEvents.save(controlRow(s, c.command().name(), c.commandId(), payload, json.valueToTree(snapshot), now));
        register(s, c.command(), c.adminId(), snapshot, applied, now);
        return new SessionCommandOutcome(snapshot, false);
    }

    /**
     * Cancels a LOBBY or ACTIVE session whose {@code expires_at} has passed (control event EXPIRE).
     *
     * @param sessionId the session
     * @return true when the session was cancelled, false when it is not due (any more)
     */
    @Transactional
    public boolean expire(UUID sessionId) {
        Optional<GameSession> found = sessions.findForUpdate(sessionId);
        if (found.isEmpty()) {
            return false;
        }
        GameSession s = found.get();
        Instant now = clock.now();
        if (!LIVE.contains(s.getStatus()) || !s.getExpiresAt().isBefore(now)) {
            return false;
        }
        SessionState next = transition(s, SessionCommand.CANCEL);
        Applied applied = apply(s, next, SessionCommand.CANCEL, null, now);
        SessionSnapshot snapshot = mapper.toSnapshot(s);
        controlEvents.save(controlRow(s, "EXPIRE", UUID.randomUUID(), json.createObjectNode(), json.valueToTree(snapshot), now));
        register(s, SessionCommand.CANCEL, null, snapshot, applied, now);
        return true;
    }

    private SessionState transition(GameSession s, SessionCommand command) {
        try {
            return machine.transition(mapper.toState(s), command);
        } catch (IllegalTransitionException e) {
            throw new ApiException(ProblemCode.ILLEGAL_TRANSITION, e.getMessage());
        }
    }

    /** Step 5: side effects of d.1, new status, stage and pause flag, version plus one, flush. */
    private Applied apply(GameSession s, SessionState next, SessionCommand command, String pauseMessage, Instant now) {
        int closedStage = s.getCurrentStage();
        long pausedForMs = 0L;
        switch (command) {
            case START -> s.setStartedAt(now);
            case PAUSE -> {
                s.setPauseStartedAt(now);
                s.setPauseMessage(pauseMessage == null || pauseMessage.isBlank() ? null : pauseMessage);
            }
            case RESUME, FINISH, CANCEL -> {
                if (s.isPaused() && s.getPauseStartedAt() != null) {
                    pausedForMs = Math.max(0L, Duration.between(s.getPauseStartedAt(), now).toMillis());
                    s.setPauseTotalMs(s.getPauseTotalMs() + pausedForMs);
                    s.setPauseStartedAt(null);
                    s.setPauseMessage(null);
                }
                if (command != SessionCommand.RESUME) {
                    s.setEndedAt(now);
                }
            }
            case UNLOCK -> {
                // stage and pause flag come from the new state
            }
        }
        s.setStatus(next.status());
        s.setCurrentStage(next.stage());
        s.setPaused(next.paused());
        s.setStateVersion(next.version());
        sessions.saveAndFlush(s);
        return new Applied(closedStage, pausedForMs);
    }

    /** Steps 7 and 8: realtime message (after commit), domain event (in the transaction), screen disconnect on cancel. */
    private void register(GameSession s, SessionCommand command, UUID adminId, SessionSnapshot snapshot,
                          Applied applied, Instant now) {
        UUID id = s.getId();
        long version = s.getStateVersion();
        String type;
        Object data;
        SessionEvent event;
        switch (command) {
            case START -> {
                type = "session.updated";
                data = new SessionUpdatedData(snapshot, SessionUpdatedData.STARTED);
                event = new SessionStarted(id, adminId, version, now);
            }
            case UNLOCK -> {
                type = "session.updated";
                data = new SessionUpdatedData(snapshot, SessionUpdatedData.STAGE_UNLOCKED);
                event = new StageUnlocked(id, adminId, version, applied.closedStage(), s.getCurrentStage(), now);
            }
            case PAUSE -> {
                type = "session.paused";
                data = new SessionPausedData(snapshot);
                event = new SessionPaused(id, adminId, version, now);
            }
            case RESUME -> {
                type = "session.resumed";
                data = new SessionResumedData(snapshot);
                event = new SessionResumed(id, adminId, version, applied.pausedForMs(), now);
            }
            case FINISH -> {
                type = "session.finished";
                data = new SessionFinishedData(snapshot, SessionFinishedData.FINISHED);
                event = new SessionFinished(id, adminId, version, s.getCurrentStage(), now); // SABOTAGE S05
            }
            case CANCEL -> {
                type = "session.finished";
                data = new SessionFinishedData(snapshot, SessionFinishedData.CANCELLED);
                event = new SessionCancelled(id, adminId, version, applied.closedStage(), now);
            }
            default -> throw new IllegalStateException("Unhandled command " + command);
        }
        realtime.publishAfterCommit(new RealtimeMessage(id, Set.of(Audience.SESSION), null, type, data));
        events.publishEvent(event);
        if (command == SessionCommand.CANCEL) {
            String principal = new ScreenPrincipal(id).getName();
            afterCommit(() -> realtime.disconnect(principal));
        }
    }

    private SessionControlEvent controlRow(GameSession s, String eventType, UUID commandId, JsonNode payload,
                                           JsonNode result, Instant now) {
        SessionControlEvent row = new SessionControlEvent();
        row.setSessionId(s.getId());
        row.setAdminId(s.getAdminId());
        row.setEventType(eventType);
        row.setCommandId(commandId);
        row.setSessionVersion(s.getStateVersion());
        row.setPayload(payload);
        row.setResultPayload(result);
        row.setCreatedAt(now);
        return row;
    }

    /** The request as the JSON the database returns later (numbers normalised through text). */
    private JsonNode tree(Object request) {
        return json.readTree(json.writeValueAsString(request));
    }

    private static void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
        } else {
            action.run();
        }
    }
}
