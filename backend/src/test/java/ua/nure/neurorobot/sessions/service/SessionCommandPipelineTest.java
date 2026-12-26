package ua.nure.neurorobot.sessions.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.events.api.SessionCancelled;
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
import ua.nure.neurorobot.sessions.dto.PauseSessionRequest;
import ua.nure.neurorobot.sessions.dto.SessionCommandRequest;
import ua.nure.neurorobot.sessions.dto.SessionFinishedData;
import ua.nure.neurorobot.sessions.dto.SessionPausedData;
import ua.nure.neurorobot.sessions.dto.SessionResumedData;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.SessionUpdatedData;
import ua.nure.neurorobot.sessions.dto.UnlockStageRequest;
import ua.nure.neurorobot.sessions.model.GameSession;
import ua.nure.neurorobot.sessions.model.SessionControlEvent;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;
import ua.nure.neurorobot.sessions.repository.SessionControlEventRepository;
import ua.nure.neurorobot.worlds.dto.WorldLevelSummaryDto;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;
import ua.nure.neurorobot.worlds.sdk.WorldType;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/** Rows U11 to U18: the admin command pipeline of architecture section b.3, with the real machine, clock and mapper. */
class SessionCommandPipelineTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:30:00Z");
    private static final UUID ADMIN = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID SESSION = UUID.fromString("00000000-0000-0000-0000-0000000000b1");

    private final JsonMapper json = JsonMapper.builder().build();
    private final DefaultSessionClock clock = new DefaultSessionClock(Clock.fixed(NOW, ZoneOffset.UTC));
    private final SessionMapper mapper = new SessionMapper(clock);

    /** The pipeline over mocked repositories, publisher and realtime. */
    private final class Rig {

        final GameSessionRepository sessions = mock(GameSessionRepository.class);
        final SessionControlEventRepository controlEvents = mock(SessionControlEventRepository.class);
        final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        final RealtimePublisher realtime = mock(RealtimePublisher.class);
        final WorldConfigService worlds = mock(WorldConfigService.class);
        final SessionCommandPipeline pipeline = new SessionCommandPipeline(sessions, controlEvents,
                new DefaultSessionStateMachine(), mapper, clock, json, events, realtime, worlds);

        Rig() {
            levels(2);
        }

        /** The world of the session has the given number of levels. */
        Rig levels(int count) {
            when(worlds.worldSummary("robotics", "1.0.0")).thenReturn(summary(count));
            return this;
        }

        Rig holding(GameSession s) {
            when(sessions.findForUpdate(SESSION)).thenReturn(Optional.of(s));
            return this;
        }

        SessionCommandOutcome run(SessionCommand command, UUID commandId, long expected, Object request, String message, int stage) {
            return pipeline.execute(new SessionCommandPipeline.AdminCommand(ADMIN, SESSION, command, commandId, expected,
                    request, message, stage));
        }

        SessionCommandOutcome simple(SessionCommand command, long expected) {
            UUID commandId = UUID.randomUUID();
            return run(command, commandId, expected, new SessionCommandRequest(commandId, expected), null, 0);
        }

        void assertUntouched() {
            verify(sessions, never()).saveAndFlush(any());
            verify(controlEvents, never()).save(any());
            verifyNoInteractions(events, realtime);
        }

        SessionControlEvent savedRow() {
            ArgumentCaptor<SessionControlEvent> row = ArgumentCaptor.forClass(SessionControlEvent.class);
            verify(controlEvents).save(row.capture());
            return row.getValue();
        }

        Object publishedEvent() {
            ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
            verify(events).publishEvent(event.capture());
            return event.getValue();
        }

        RealtimeMessage sentMessage() {
            ArgumentCaptor<RealtimeMessage> message = ArgumentCaptor.forClass(RealtimeMessage.class);
            verify(realtime).publishAfterCommit(message.capture());
            return message.getValue();
        }
    }

    private static WorldSummaryDto summary(int count) {
        return new WorldSummaryDto("robotics", "1.0.0", "Robotics", "d", WorldType.GRID_NAVIGATION,
                IntStream.rangeClosed(1, count).mapToObj(i -> new WorldLevelSummaryDto(i, "Level " + i)).toList());
    }

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    private static GameSession session(SessionStatus status, int stage, boolean paused, long version) {
        GameSession s = new GameSession();
        ReflectionTestUtils.setField(s, "id", SESSION);
        s.setCode("ABC234");
        s.setAdminId(ADMIN);
        s.setWorldKey("robotics");
        s.setWorldVersion("1.0.0");
        s.setStatus(status);
        s.setCurrentStage(stage);
        s.setPaused(paused);
        s.setStateVersion(version);
        s.setCreatedAt(NOW.minus(Duration.ofHours(1)));
        s.setExpiresAt(NOW.plus(Duration.ofHours(3)));
        if (status != SessionStatus.LOBBY) {
            s.setStartedAt(NOW.minusSeconds(600));
        }
        if (paused) {
            s.setPauseStartedAt(NOW.minusSeconds(60));
            s.setPauseMessage("Look up");
        }
        return s;
    }

    private JsonNode tree(Object request) {
        return json.readTree(json.writeValueAsString(request));
    }

    private static ApiException thrown(Runnable action) {
        try {
            action.run();
        } catch (ApiException e) {
            return e;
        }
        throw new AssertionError("an ApiException was expected");
    }

    private static SessionSnapshot snapshotOf(Object data) {
        if (data instanceof SessionUpdatedData d) {
            return d.session();
        }
        if (data instanceof SessionPausedData d) {
            return d.session();
        }
        if (data instanceof SessionResumedData d) {
            return d.session();
        }
        if (data instanceof SessionFinishedData d) {
            return d.session();
        }
        throw new AssertionError("unexpected realtime data " + data);
    }

    // red when: the receipt lookup is skipped (the stale version of the replay is then a conflict), the stored snapshot is
    // not returned, or a replay saves, publishes or sends anything
    @Test
    void U11_execute_replayOfTheSameCommand_returnsTheStoredSnapshotAndDoesNothingElse() {
        Rig rig = new Rig().holding(session(SessionStatus.ACTIVE, 1, true, 3));
        UUID commandId = UUID.randomUUID();
        PauseSessionRequest request = new PauseSessionRequest(commandId, 2L, "Look up");
        SessionSnapshot stored = mapper.toSnapshot(session(SessionStatus.ACTIVE, 1, true, 3));
        SessionControlEvent receipt = new SessionControlEvent();
        receipt.setEventType("PAUSE");
        receipt.setCommandId(commandId);
        receipt.setPayload(tree(request));
        receipt.setResultPayload(json.valueToTree(stored));
        when(rig.controlEvents.findBySessionIdAndCommandId(SESSION, commandId)).thenReturn(Optional.of(receipt));

        SessionCommandOutcome outcome = rig.run(SessionCommand.PAUSE, commandId, 2L, request, "Look up", 0);

        assertThat(outcome.replayed()).isTrue();
        assertThat(outcome.session()).isEqualTo(stored);
        rig.assertUntouched();
    }

    // red when: only the command type is compared (another payload passes), only the payload is compared (another
    // type passes), or the reuse is answered with something else than COMMAND_ID_REUSED
    @Test
    void U12_execute_sameCommandIdWithOtherPayloadOrOtherType_isRefused() {
        UUID commandId = UUID.randomUUID();

        Rig otherPayload = new Rig().holding(session(SessionStatus.ACTIVE, 1, false, 2));
        SessionControlEvent pauseReceipt = new SessionControlEvent();
        pauseReceipt.setEventType("PAUSE");
        pauseReceipt.setPayload(tree(new PauseSessionRequest(commandId, 2L, "first message")));
        pauseReceipt.setResultPayload(json.createObjectNode());
        when(otherPayload.controlEvents.findBySessionIdAndCommandId(SESSION, commandId)).thenReturn(Optional.of(pauseReceipt));
        PauseSessionRequest changed = new PauseSessionRequest(commandId, 2L, "second message");

        assertThat(thrown(() -> otherPayload.run(SessionCommand.PAUSE, commandId, 2L, changed, "second message", 0)).code())
                .isEqualTo(ProblemCode.COMMAND_ID_REUSED);
        otherPayload.assertUntouched();

        Rig otherType = new Rig().holding(session(SessionStatus.ACTIVE, 1, true, 3));
        SessionCommandRequest body = new SessionCommandRequest(commandId, 3L);
        SessionControlEvent startReceipt = new SessionControlEvent();
        startReceipt.setEventType("START");
        startReceipt.setPayload(tree(body));
        startReceipt.setResultPayload(json.createObjectNode());
        when(otherType.controlEvents.findBySessionIdAndCommandId(SESSION, commandId)).thenReturn(Optional.of(startReceipt));

        assertThat(thrown(() -> otherType.run(SessionCommand.RESUME, commandId, 3L, body, null, 0)).code())
                .isEqualTo(ProblemCode.COMMAND_ID_REUSED);
        otherType.assertUntouched();
    }

    // red when: the version check is dropped (the stale command is applied), the error does not carry the current
    // version, or the check runs after the transition
    @Test
    void U13_execute_staleVersion_conflictCarriesTheCurrentVersionAndNothingIsWritten() {
        Rig rig = new Rig().holding(session(SessionStatus.ACTIVE, 1, false, 3));

        ApiException stale = thrown(() -> rig.simple(SessionCommand.PAUSE, 2L));

        assertThat(stale.code()).isEqualTo(ProblemCode.STATE_VERSION_CONFLICT);
        assertThat(stale.currentStateVersion()).isEqualTo(3L);
        rig.assertUntouched();

        Rig staleAndIllegal = new Rig().holding(session(SessionStatus.LOBBY, 0, false, 0));
        assertThat(thrown(() -> staleAndIllegal.simple(SessionCommand.PAUSE, 5L)).code())
                .as("the version is checked before the transition").isEqualTo(ProblemCode.STATE_VERSION_CONFLICT);
        staleAndIllegal.assertUntouched();
    }

    // red when: the IllegalTransitionException escapes (no ApiException), or UNLOCK of a stage other than current + 1 passes
    @Test
    void U14_execute_illegalTransitionAndWrongUnlockStage_areIllegalTransition() {
        Rig resumeNotPaused = new Rig().holding(session(SessionStatus.ACTIVE, 1, false, 2));
        assertThat(thrown(() -> resumeNotPaused.simple(SessionCommand.RESUME, 2L)).code()).isEqualTo(ProblemCode.ILLEGAL_TRANSITION);
        resumeNotPaused.assertUntouched();

        Rig startActive = new Rig().holding(session(SessionStatus.ACTIVE, 1, false, 2));
        assertThat(thrown(() -> startActive.simple(SessionCommand.START, 2L)).code()).isEqualTo(ProblemCode.ILLEGAL_TRANSITION);

        for (int stage : new int[] {1, 3}) {
            Rig wrongStage = new Rig().holding(session(SessionStatus.ACTIVE, 1, false, 2));
            UUID commandId = UUID.randomUUID();
            UnlockStageRequest request = new UnlockStageRequest(commandId, 2L, stage);
            ApiException refused = thrown(() -> wrongStage.run(SessionCommand.UNLOCK, commandId, 2L, request, null, stage));

            assertThat(refused.code()).as("unlock of stage " + stage + " at stage 1").isEqualTo(ProblemCode.ILLEGAL_TRANSITION);
            assertThat(refused.getMessage()).isEqualTo("Only the next stage can be unlocked.");
            wrongStage.assertUntouched();
        }

        Rig unlockAtStage2 = new Rig().holding(session(SessionStatus.ACTIVE, 2, false, 2));
        UUID commandId = UUID.randomUUID();
        UnlockStageRequest request = new UnlockStageRequest(commandId, 2L, 3);
        assertThat(thrown(() -> unlockAtStage2.run(SessionCommand.UNLOCK, commandId, 2L, request, null, 3)).code())
                .as("stage 3 is current + 1 at stage 2, but stage 2 is the last level of a two-level world")
                .isEqualTo(ProblemCode.ILLEGAL_TRANSITION);
    }

    // red when: START forgets startedAt, PAUSE forgets the start or the message, RESUME or FINISH from a pause forget
    // pauseTotalMs (or leave pauseStartedAt set), FINISH / CANCEL forget endedAt, or pausedForMs is not the pause length
    @Test
    void U15_execute_sideEffectsOfStartPauseResumeFinishCancel_onTheSessionRow() {
        GameSession lobby = session(SessionStatus.LOBBY, 0, false, 0);
        new Rig().holding(lobby).simple(SessionCommand.START, 0L);
        assertThat(lobby.getStartedAt()).isEqualTo(NOW);
        assertThat(lobby.getStatus()).isEqualTo(SessionStatus.ACTIVE);
        assertThat(lobby.getCurrentStage()).isEqualTo(1);
        assertThat(lobby.getStateVersion()).isEqualTo(1L);

        GameSession toPause = session(SessionStatus.ACTIVE, 1, false, 2);
        Rig pauseRig = new Rig().holding(toPause);
        UUID pauseId = UUID.randomUUID();
        pauseRig.run(SessionCommand.PAUSE, pauseId, 2L, new PauseSessionRequest(pauseId, 2L, "Lunch break"), "Lunch break", 0);
        assertThat(toPause.isPaused()).isTrue();
        assertThat(toPause.getPauseStartedAt()).isEqualTo(NOW);
        assertThat(toPause.getPauseMessage()).isEqualTo("Lunch break");
        assertThat(toPause.getStateVersion()).isEqualTo(3L);

        for (String blank : new String[] {null, "", "   "}) {
            GameSession withoutMessage = session(SessionStatus.ACTIVE, 1, false, 2);
            UUID id = UUID.randomUUID();
            new Rig().holding(withoutMessage).run(SessionCommand.PAUSE, id, 2L, new PauseSessionRequest(id, 2L, blank), blank, 0);
            assertThat(withoutMessage.getPauseMessage()).as("blank message '" + blank + "'").isNull();
        }

        GameSession paused = session(SessionStatus.ACTIVE, 1, true, 3);
        paused.setPauseTotalMs(5_000L);
        Rig resumeRig = new Rig().holding(paused);
        SessionCommandOutcome resumed = resumeRig.simple(SessionCommand.RESUME, 3L);
        assertThat(paused.isPaused()).isFalse();
        assertThat(paused.getPauseTotalMs()).isEqualTo(65_000L);
        assertThat(paused.getPauseStartedAt()).isNull();
        assertThat(paused.getPauseMessage()).isNull();
        assertThat(paused.getEndedAt()).isNull();
        assertThat(((SessionResumed) resumeRig.publishedEvent()).pausedForMs()).isEqualTo(60_000L);
        assertThat(resumed.session().paused()).isFalse();

        GameSession finishingPaused = session(SessionStatus.ACTIVE, 2, true, 6);
        finishingPaused.setPauseTotalMs(1_000L);
        new Rig().holding(finishingPaused).simple(SessionCommand.FINISH, 6L);
        assertThat(finishingPaused.getPauseTotalMs()).as("FINISH from a pause adds the pause").isEqualTo(61_000L);
        assertThat(finishingPaused.getPauseStartedAt()).isNull();
        assertThat(finishingPaused.getPauseMessage()).isNull();
        assertThat(finishingPaused.isPaused()).isFalse();
        assertThat(finishingPaused.getEndedAt()).isEqualTo(NOW);
        assertThat(finishingPaused.getStatus()).isEqualTo(SessionStatus.FINISHED);
        assertThat(finishingPaused.getCurrentStage()).isEqualTo(3);

        GameSession finishingRunning = session(SessionStatus.ACTIVE, 2, false, 6);
        finishingRunning.setPauseTotalMs(1_000L);
        new Rig().holding(finishingRunning).simple(SessionCommand.FINISH, 6L);
        assertThat(finishingRunning.getPauseTotalMs()).isEqualTo(1_000L);

        GameSession cancellingPaused = session(SessionStatus.ACTIVE, 1, true, 4);
        new Rig().holding(cancellingPaused).simple(SessionCommand.CANCEL, 4L);
        assertThat(cancellingPaused.getPauseTotalMs()).isEqualTo(60_000L);
        assertThat(cancellingPaused.getEndedAt()).isEqualTo(NOW);
        assertThat(cancellingPaused.getStatus()).isEqualTo(SessionStatus.CANCELLED);
        assertThat(cancellingPaused.getCurrentStage()).isEqualTo(1);

        GameSession unlocking = session(SessionStatus.ACTIVE, 1, true, 4);
        Rig unlockRig = new Rig().holding(unlocking);
        UUID unlockId = UUID.randomUUID();
        unlockRig.run(SessionCommand.UNLOCK, unlockId, 4L, new UnlockStageRequest(unlockId, 4L, 2), null, 2);
        assertThat(unlocking.getCurrentStage()).isEqualTo(2);
        assertThat(unlocking.isPaused()).as("UNLOCK keeps the pause").isTrue();
        assertThat(unlocking.getPauseStartedAt()).isEqualTo(NOW.minusSeconds(60));
    }

    // red when: a command publishes another event type or version, sends another message type or change, the message goes
    // to another audience, or data.session.version is not the new version (START sends session.paused)
    @Test
    void U16_execute_eachCommand_oneEventOfItsTypeAndOneRealtimeMessageWithTheNewVersion() {
        for (SessionCommand command : SessionCommand.values()) {
            GameSession s = switch (command) {
                case START -> session(SessionStatus.LOBBY, 0, false, 0);
                case PAUSE, FINISH -> session(SessionStatus.ACTIVE, 2, false, 4);
                case RESUME -> session(SessionStatus.ACTIVE, 2, true, 4);
                case UNLOCK, CANCEL -> session(SessionStatus.ACTIVE, 1, false, 4);
            };
            long before = s.getStateVersion();
            Rig rig = new Rig().holding(s);
            UUID commandId = UUID.randomUUID();
            Object request = command == SessionCommand.UNLOCK
                    ? new UnlockStageRequest(commandId, before, 2) : new SessionCommandRequest(commandId, before);

            rig.run(command, commandId, before, request, null, command == SessionCommand.UNLOCK ? 2 : 0);

            Object event = rig.publishedEvent();
            RealtimeMessage message = rig.sentMessage();
            String label = command.name();
            assertThat(message.sessionId()).as(label).isEqualTo(SESSION);
            assertThat(message.audiences()).as(label).isEqualTo(Set.of(Audience.SESSION));
            assertThat(message.participantId()).as(label).isNull();
            assertThat(snapshotOf(message.data()).version()).as(label + " data.session.version").isEqualTo(before + 1);
            assertThat(snapshotOf(message.data()).id()).as(label).isEqualTo(SESSION);
            switch (command) {
                case START -> {
                    assertThat(event).isInstanceOf(SessionStarted.class);
                    assertThat(((SessionStarted) event).sessionVersion()).isEqualTo(1L);
                    assertThat(((SessionStarted) event).adminId()).isEqualTo(ADMIN);
                    assertThat(((SessionStarted) event).sessionId()).isEqualTo(SESSION);
                    assertThat(((SessionStarted) event).occurredAt()).isEqualTo(NOW);
                    assertThat(message.type()).isEqualTo("session.updated");
                    assertThat(((SessionUpdatedData) message.data()).change()).isEqualTo(SessionUpdatedData.STARTED);
                }
                case UNLOCK -> {
                    assertThat(event).isInstanceOf(StageUnlocked.class);
                    assertThat(((StageUnlocked) event).sessionVersion()).isEqualTo(5L);
                    assertThat(((StageUnlocked) event).closedStage()).isEqualTo(1);
                    assertThat(((StageUnlocked) event).openedStage()).isEqualTo(2);
                    assertThat(message.type()).isEqualTo("session.updated");
                    assertThat(((SessionUpdatedData) message.data()).change()).isEqualTo(SessionUpdatedData.STAGE_UNLOCKED);
                }
                case PAUSE -> {
                    assertThat(event).isInstanceOf(SessionPaused.class);
                    assertThat(((SessionPaused) event).sessionVersion()).isEqualTo(5L);
                    assertThat(message.type()).isEqualTo("session.paused");
                    assertThat(message.data()).isInstanceOf(SessionPausedData.class);
                }
                case RESUME -> {
                    assertThat(event).isInstanceOf(SessionResumed.class);
                    assertThat(((SessionResumed) event).sessionVersion()).isEqualTo(5L);
                    assertThat(message.type()).isEqualTo("session.resumed");
                    assertThat(message.data()).isInstanceOf(SessionResumedData.class);
                }
                case FINISH -> {
                    assertThat(event).isInstanceOf(SessionFinished.class);
                    assertThat(((SessionFinished) event).sessionVersion()).isEqualTo(5L);
                    assertThat(((SessionFinished) event).closedStage()).isEqualTo(2);
                    assertThat(message.type()).isEqualTo("session.finished");
                    assertThat(((SessionFinishedData) message.data()).outcome()).isEqualTo(SessionFinishedData.FINISHED);
                }
                case CANCEL -> {
                    assertThat(event).isInstanceOf(SessionCancelled.class);
                    assertThat(((SessionCancelled) event).sessionVersion()).isEqualTo(5L);
                    assertThat(((SessionCancelled) event).closedStage()).isEqualTo(1);
                    assertThat(((SessionCancelled) event).adminId()).isEqualTo(ADMIN);
                    assertThat(message.type()).isEqualTo("session.finished");
                    assertThat(((SessionFinishedData) message.data()).outcome()).isEqualTo(SessionFinishedData.CANCELLED);
                }
            }
            SessionControlEvent row = rig.savedRow();
            assertThat(row.getEventType()).as(label + " control row").isEqualTo(command.name());
            assertThat(row.getSessionVersion()).isEqualTo(before + 1);
            assertThat(row.getSessionId()).isEqualTo(SESSION);
            assertThat(row.getAdminId()).isEqualTo(ADMIN);
            assertThat(row.getCommandId()).isEqualTo(commandId);
            assertThat(row.getPayload()).isEqualTo(tree(request));
            assertThat(row.getResultPayload()).isEqualTo(json.valueToTree(snapshotOf(message.data())));
            assertThat(row.getCreatedAt()).isEqualTo(NOW);
        }
    }

    // red when: the screen sockets are closed before the commit (or never), or by a command other than CANCEL
    @Test
    void U17_execute_cancel_disconnectsTheScreenOnlyAfterCommit() {
        Rig rig = new Rig().holding(session(SessionStatus.ACTIVE, 1, false, 2));
        TransactionSynchronizationManager.initSynchronization();

        rig.simple(SessionCommand.CANCEL, 2L);

        verify(rig.realtime, never()).disconnect(any());
        List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
        assertThat(synchronizations).hasSize(1);
        synchronizations.forEach(TransactionSynchronization::afterCommit);
        verify(rig.realtime).disconnect("screen:" + SESSION);

        Rig pausing = new Rig().holding(session(SessionStatus.ACTIVE, 1, false, 2));
        TransactionSynchronizationManager.clearSynchronization();
        TransactionSynchronizationManager.initSynchronization();
        pausing.simple(SessionCommand.PAUSE, 2L);
        assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty();
        verify(pausing.realtime, never()).disconnect(any());
    }

    // red when: a FINISHED or CANCELLED session is expired, a session that is not past expires_at is cancelled (the
    // boundary included), the row carries another admin or type, or the event names an admin
    @Test
    void U18_expire_dueSessionIsCancelledBySystem_otherSessionsAreLeftAlone() {
        GameSession lobby = session(SessionStatus.LOBBY, 0, false, 0);
        lobby.setExpiresAt(NOW.minusSeconds(60));
        Rig lobbyRig = new Rig().holding(lobby);

        assertThat(lobbyRig.pipeline.expire(SESSION)).isTrue();

        assertThat(lobby.getStatus()).isEqualTo(SessionStatus.CANCELLED);
        assertThat(lobby.getCurrentStage()).isZero();
        assertThat(lobby.getEndedAt()).isEqualTo(NOW);
        assertThat(lobby.getStateVersion()).isEqualTo(1L);
        SessionControlEvent row = lobbyRig.savedRow();
        assertThat(row.getEventType()).isEqualTo("EXPIRE");
        assertThat(row.getAdminId()).as("the control row names the session's admin").isEqualTo(ADMIN);
        assertThat(row.getCommandId()).isNotNull();
        assertThat(row.getPayload()).isEqualTo(json.createObjectNode());
        assertThat(row.getSessionVersion()).isEqualTo(1L);
        SessionCancelled cancelled = (SessionCancelled) lobbyRig.publishedEvent();
        assertThat(cancelled.adminId()).as("the system acted").isNull();
        assertThat(cancelled.closedStage()).isZero();
        assertThat(cancelled.sessionVersion()).isEqualTo(1L);
        assertThat(((SessionFinishedData) lobbyRig.sentMessage().data()).outcome()).isEqualTo(SessionFinishedData.CANCELLED);

        GameSession active = session(SessionStatus.ACTIVE, 2, false, 5);
        active.setExpiresAt(NOW.minusSeconds(1));
        Rig activeRig = new Rig().holding(active);
        assertThat(activeRig.pipeline.expire(SESSION)).isTrue();
        assertThat(active.getStatus()).isEqualTo(SessionStatus.CANCELLED);
        assertThat(((SessionCancelled) activeRig.publishedEvent()).closedStage()).isEqualTo(2);

        GameSession future = session(SessionStatus.LOBBY, 0, false, 0);
        Rig futureRig = new Rig().holding(future);
        assertThat(futureRig.pipeline.expire(SESSION)).as("not expired").isFalse();
        futureRig.assertUntouched();

        GameSession boundary = session(SessionStatus.LOBBY, 0, false, 0);
        boundary.setExpiresAt(NOW);
        Rig boundaryRig = new Rig().holding(boundary);
        assertThat(boundaryRig.pipeline.expire(SESSION)).as("expires exactly now").isFalse();
        boundaryRig.assertUntouched();

        for (SessionStatus over : new SessionStatus[] {SessionStatus.FINISHED, SessionStatus.CANCELLED}) {
            GameSession ended = session(over, over == SessionStatus.FINISHED ? 3 : 1, false, 7);
            ended.setExpiresAt(NOW.minusSeconds(3_600));
            ended.setEndedAt(NOW.minusSeconds(7_200));
            Rig endedRig = new Rig().holding(ended);
            assertThat(endedRig.pipeline.expire(SESSION)).as(over + " is not expired again").isFalse();
            assertThat(ended.getStateVersion()).isEqualTo(7L);
            endedRig.assertUntouched();
        }

        Rig unknown = new Rig();
        when(unknown.sessions.findForUpdate(SESSION)).thenReturn(Optional.empty());
        assertThat(unknown.pipeline.expire(SESSION)).isFalse();
        unknown.assertUntouched();
    }

    // red when: the machine allows UNLOCK from stage 1 only (case UNLOCK -> active && s.stage() == 1)
    @Test
    void U19_A02_execute_unlockOfTheNextStage_passesAtEveryLevelBelowTheLast() {
        for (int[] levelsAndStage : new int[][] {{5, 1}, {5, 2}, {5, 3}, {5, 4}, {2, 1}}) {
            int stage = levelsAndStage[1];
            boolean paused = stage == 3;
            String label = levelsAndStage[0] + " levels, stage " + stage;
            GameSession s = session(SessionStatus.ACTIVE, stage, paused, 4);
            Rig rig = new Rig().levels(levelsAndStage[0]).holding(s);
            UUID commandId = UUID.randomUUID();

            rig.run(SessionCommand.UNLOCK, commandId, 4L, new UnlockStageRequest(commandId, 4L, stage + 1), null, stage + 1);

            assertThat(s.getCurrentStage()).as(label).isEqualTo(stage + 1);
            assertThat(s.isPaused()).as(label).isEqualTo(paused);
            StageUnlocked event = (StageUnlocked) rig.publishedEvent();
            assertThat(event.closedStage()).as(label).isEqualTo(stage);
            assertThat(event.openedStage()).as(label).isEqualTo(stage + 1);
        }
    }

    // red when: the condition "requested stage > levels of the world" is removed
    @Test
    void U20_A03_execute_unlockAtTheLastLevel_isIllegalTransitionAndWritesNothing() {
        for (int last : new int[] {5, 3, 2}) {
            Rig rig = new Rig().levels(last).holding(session(SessionStatus.ACTIVE, last, false, 4));
            UUID commandId = UUID.randomUUID();
            UnlockStageRequest request = new UnlockStageRequest(commandId, 4L, last + 1);

            ApiException refused = thrown(() -> rig.run(SessionCommand.UNLOCK, commandId, 4L, request, null, last + 1));

            assertThat(refused.code()).as("world of " + last + " levels").isEqualTo(ProblemCode.ILLEGAL_TRANSITION);
            assertThat(refused.getMessage()).isEqualTo("The last level of the world is already open.");
            rig.assertUntouched();
        }
    }

    // red when: SessionFinished is built with the stored stage of the session instead of the closed stage
    @Test
    void U21_A04_execute_finishAndCancel_storeTheStageAndPublishTheClosedStage() {
        for (int stage : new int[] {1, 3, 5}) {
            GameSession s = session(SessionStatus.ACTIVE, stage, stage == 3, 4);
            Rig rig = new Rig().levels(5).holding(s);

            rig.simple(SessionCommand.FINISH, 4L);

            assertThat(s.getCurrentStage()).as("finish at " + stage).isEqualTo(stage + 1);
            assertThat(((SessionFinished) rig.publishedEvent()).closedStage()).as("finish at " + stage).isEqualTo(stage);
            SessionSnapshot stored = json.treeToValue(rig.savedRow().getResultPayload(), SessionSnapshot.class);
            assertThat(stored.stage()).as("finish at " + stage).isEqualTo(stage + 1);
        }

        GameSession s = session(SessionStatus.ACTIVE, 3, false, 4);
        Rig rig = new Rig().levels(5).holding(s);

        rig.simple(SessionCommand.CANCEL, 4L);

        assertThat(s.getCurrentStage()).isEqualTo(3);
        assertThat(((SessionCancelled) rig.publishedEvent()).closedStage()).isEqualTo(3);
        SessionSnapshot stored = json.treeToValue(rig.savedRow().getResultPayload(), SessionSnapshot.class);
        assertThat(stored.stage()).isEqualTo(3);
    }

    // red when: the world lookup is wrapped in a try whose catch lets the unlock pass
    @Test
    void U22_A05_execute_unknownWorldOnUnlock_theExceptionLeavesAndNothingIsWritten() {
        Rig rig = new Rig().holding(session(SessionStatus.ACTIVE, 1, false, 4));
        when(rig.worlds.worldSummary("robotics", "1.0.0"))
                .thenThrow(new ApiException(ProblemCode.WORLD_NOT_FOUND, "no such world"));
        UUID commandId = UUID.randomUUID();
        UnlockStageRequest request = new UnlockStageRequest(commandId, 4L, 2);

        ApiException failed = thrown(() -> rig.run(SessionCommand.UNLOCK, commandId, 4L, request, null, 2));

        assertThat(failed.code()).isEqualTo(ProblemCode.WORLD_NOT_FOUND);
        rig.assertUntouched();
    }
}
