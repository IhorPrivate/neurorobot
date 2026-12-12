package ua.nure.neurorobot.sessions.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.auth.service.TokenService;
import ua.nure.neurorobot.events.api.SessionCreated;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.sessions.dto.CreateSessionRequest;
import ua.nure.neurorobot.sessions.dto.CreateSessionResponse;
import ua.nure.neurorobot.sessions.dto.ScreenTokenResponse;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.model.GameSession;
import ua.nure.neurorobot.sessions.model.SessionControlEvent;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;
import ua.nure.neurorobot.sessions.repository.SessionControlEventRepository;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/** Rows U20 to U23, U36 and U39: creation of a session, its replay and the rotation of the screen token. */
class SessionCreationTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:30:00Z");
    private static final UUID ADMIN = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    private static final UUID SESSION = UUID.fromString("00000000-0000-0000-0000-0000000000b1");
    private static final String RAW = "RAW_TOKEN_0123456789_0123456789_ABCDEFGH";
    private static final String HASH = "a".repeat(64);
    private static final String NEW_RAW = "NEW_TOKEN_0123456789_0123456789_ABCDEFGH";
    private static final String NEW_HASH = "b".repeat(64);

    private final JsonMapper json = JsonMapper.builder().build();
    private final DefaultSessionClock clock = new DefaultSessionClock(Clock.fixed(NOW, ZoneOffset.UTC));
    private final SessionMapper mapper = new SessionMapper(clock);
    private final NeurorobotProperties properties = new NeurorobotProperties("http://localhost:5173/",
            new NeurorobotProperties.Docs(false), new NeurorobotProperties.Web(true, 65_536L),
            new NeurorobotProperties.Limits(40, 200, Duration.ofHours(4), Duration.ofMinutes(30), Duration.ofSeconds(45)),
            new NeurorobotProperties.RateLimits(5, 10, 5, 30, 120, 30),
            new NeurorobotProperties.Purge(Duration.ofMinutes(10), Duration.ofHours(24)));

    private final GameSessionRepository sessions = mock(GameSessionRepository.class);
    private final SessionControlEventRepository controlEvents = mock(SessionControlEventRepository.class);
    private final SessionCodeGenerator codes = mock(SessionCodeGenerator.class);
    private final WorldRegistry worlds = mock(WorldRegistry.class);
    private final TokenService tokens = mock(TokenService.class);
    private final RealtimePublisher realtime = mock(RealtimePublisher.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final SessionCreation creation = new SessionCreation(sessions, controlEvents, codes, mapper,
            new DefaultSessionQuery(sessions, mapper, properties), worlds, tokens, realtime, properties, clock, json, events);

    private static WorldManifest manifest(String key, String version) {
        return new WorldManifest(key, version, null, null, null, null, null, null, null, null, null, null, null, null,
                null, 0.0, null, null, null);
    }

    private void worldIsActive() {
        when(worlds.listActive()).thenReturn(List.of(manifest("other-world", "1.0.0"), manifest("robotics", "1.0.0")));
    }

    private void tokenIs(String raw, String hash) {
        when(tokens.newToken()).thenReturn(raw);
        when(tokens.hash(raw)).thenReturn(hash);
    }

    private static GameSession existing(SessionStatus status, int stage, long version) {
        GameSession s = new GameSession();
        ReflectionTestUtils.setField(s, "id", SESSION);
        s.setCode("ABC234");
        s.setAdminId(ADMIN);
        s.setWorldKey("robotics");
        s.setWorldVersion("1.0.0");
        s.setStatus(status);
        s.setCurrentStage(stage);
        s.setStateVersion(version);
        s.setScreenTokenHash(HASH);
        s.setCreatedAt(NOW.minusSeconds(60));
        s.setExpiresAt(NOW.plus(Duration.ofHours(3)));
        if (status == SessionStatus.FINISHED || status == SessionStatus.CANCELLED) {
            s.setEndedAt(NOW.minusSeconds(10));
        }
        return s;
    }

    private static ApiException thrown(Runnable action) {
        try {
            action.run();
        } catch (ApiException e) {
            return e;
        }
        throw new AssertionError("an ApiException was expected");
    }

    @AfterEach
    void clearSynchronization() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    // red when: an unknown world is not reported as WORLD_NOT_FOUND, an inactive version passes (no listActive check),
    // the live-session check is skipped, or a refused create still saves, publishes or mints a token
    @Test
    void U20_create_worldNotFoundWorldNotActiveActiveSessionExists_nothingIsSaved() {
        UUID commandId = UUID.randomUUID();
        when(worlds.get("ghost", "1.0.0")).thenThrow(new ApiException(ProblemCode.WORLD_NOT_FOUND, "no such world"));

        assertThat(thrown(() -> creation.create(ADMIN, new CreateSessionRequest(commandId, "ghost", "1.0.0"))).code())
                .isEqualTo(ProblemCode.WORLD_NOT_FOUND);

        when(worlds.listActive()).thenReturn(List.of(manifest("other-world", "1.0.0"), manifest("robotics", "2.0.0")));
        assertThat(thrown(() -> creation.create(ADMIN, new CreateSessionRequest(commandId, "robotics", "1.0.0"))).code())
                .as("a registered but inactive world version").isEqualTo(ProblemCode.WORLD_NOT_ACTIVE);

        worldIsActive();
        when(sessions.existsByAdminIdAndStatusIn(eq(ADMIN), anyCollection())).thenReturn(true);
        assertThat(thrown(() -> creation.create(ADMIN, new CreateSessionRequest(commandId, "robotics", "1.0.0"))).code())
                .isEqualTo(ProblemCode.ACTIVE_SESSION_EXISTS);

        verify(sessions, never()).saveAndFlush(any());
        verifyNoInteractions(controlEvents, events, realtime, codes, tokens);
    }

    // red when: the raw token is stored instead of its hash, the seed leaves [0, 2^53), the expiry is not now + lifetime,
    // the settings are not {}, a URL is wrong (trailing slash), the control row or the event differ, or a realtime message is sent
    @Test
    void U21_create_storesTheHashAndAnEmptyLobby_publishesSessionCreated_sendsNoRealtime() {
        UUID commandId = UUID.randomUUID();
        worldIsActive();
        tokenIs(RAW, HASH);
        when(codes.newUniqueCode()).thenReturn("ABC234");
        when(sessions.saveAndFlush(any(GameSession.class))).thenAnswer(invocation -> {
            GameSession given = invocation.getArgument(0);
            ReflectionTestUtils.setField(given, "id", SESSION);
            return given;
        });
        CreateSessionRequest request = new CreateSessionRequest(commandId, "robotics", "1.0.0");

        CreateSessionResponse response = creation.create(ADMIN, request);

        ArgumentCaptor<GameSession> saved = ArgumentCaptor.forClass(GameSession.class);
        verify(sessions).saveAndFlush(saved.capture());
        GameSession row = saved.getValue();
        assertThat(row.getCode()).isEqualTo("ABC234");
        assertThat(row.getAdminId()).isEqualTo(ADMIN);
        assertThat(row.getWorldKey()).isEqualTo("robotics");
        assertThat(row.getWorldVersion()).isEqualTo("1.0.0");
        assertThat(row.getStatus()).isEqualTo(SessionStatus.LOBBY);
        assertThat(row.getCurrentStage()).isZero();
        assertThat(row.getStateVersion()).isZero();
        assertThat(row.getScreenTokenHash()).as("only the hash is stored").isEqualTo(HASH);
        assertThat(row.getSessionSeed()).isGreaterThanOrEqualTo(0L).isLessThan(1L << 53);
        assertThat(row.getCreateCommandId()).isEqualTo(commandId);
        assertThat(row.getCreatedAt()).isEqualTo(NOW);
        assertThat(row.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofHours(4)));
        assertThat(row.getSettings()).isEqualTo(json.createObjectNode());

        assertThat(response.screenToken()).isEqualTo(RAW);
        assertThat(response.joinUrl()).isEqualTo("http://localhost:5173/player/join?code=ABC234");
        assertThat(response.screenUrl()).isEqualTo("http://localhost:5173/screen/" + SESSION + "#token=" + RAW);
        assertThat(response.session().id()).isEqualTo(SESSION);
        assertThat(response.session().status()).isEqualTo(SessionStatus.LOBBY);
        assertThat(response.session().version()).isZero();
        assertThat(response.session().expiresAt()).isEqualTo(NOW.plus(Duration.ofHours(4)));

        ArgumentCaptor<SessionControlEvent> control = ArgumentCaptor.forClass(SessionControlEvent.class);
        verify(controlEvents).save(control.capture());
        SessionControlEvent logged = control.getValue();
        assertThat(logged.getEventType()).isEqualTo("CREATE");
        assertThat(logged.getCommandId()).isEqualTo(commandId);
        assertThat(logged.getSessionVersion()).isZero();
        assertThat(logged.getSessionId()).isEqualTo(SESSION);
        assertThat(logged.getAdminId()).isEqualTo(ADMIN);
        assertThat(logged.getPayload()).isEqualTo(json.readTree(json.writeValueAsString(request)));
        assertThat(logged.getResultPayload()).isEqualTo(json.createObjectNode());

        ArgumentCaptor<Object> published = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(published.capture());
        assertThat(published.getValue()).isEqualTo(new SessionCreated(SESSION, ADMIN, 0L, "robotics", "1.0.0", NOW));
        verifyNoInteractions(realtime);
    }

    // red when: the replay creates a second session, returns the stale token (the raw token is unknown, so a new one is
    // issued and its hash replaced), skips the SCREEN_TOKEN row, or accepts another world under the same command id
    @Test
    void U22_create_replayOfTheSameCommand_answersTheSameSessionWithANewToken() {
        UUID commandId = UUID.randomUUID();
        GameSession stored = existing(SessionStatus.LOBBY, 0, 0L);
        when(sessions.findIdByAdminIdAndCreateCommandId(ADMIN, commandId)).thenReturn(Optional.of(stored.getId()));
        when(sessions.findForUpdate(SESSION)).thenReturn(Optional.of(stored));
        tokenIs(NEW_RAW, NEW_HASH);

        CreateSessionResponse response = creation.create(ADMIN, new CreateSessionRequest(commandId, "robotics", "1.0.0"));

        assertThat(response.session().id()).isEqualTo(SESSION);
        assertThat(response.screenToken()).isEqualTo(NEW_RAW);
        assertThat(response.screenUrl()).isEqualTo("http://localhost:5173/screen/" + SESSION + "#token=" + NEW_RAW);
        assertThat(response.joinUrl()).isEqualTo("http://localhost:5173/player/join?code=ABC234");
        assertThat(stored.getScreenTokenHash()).isEqualTo(NEW_HASH);
        verify(sessions).saveAndFlush(stored);
        verify(sessions, never()).existsByAdminIdAndStatusIn(any(), anyCollection());
        verifyNoInteractions(codes, worlds, events);
        ArgumentCaptor<SessionControlEvent> control = ArgumentCaptor.forClass(SessionControlEvent.class);
        verify(controlEvents).save(control.capture());
        assertThat(control.getValue().getEventType()).isEqualTo("SCREEN_TOKEN");
        assertThat(control.getValue().getSessionVersion()).isZero();
        verify(realtime).disconnect("screen:" + SESSION);

        GameSession other = existing(SessionStatus.LOBBY, 0, 0L);
        UUID otherCommand = UUID.randomUUID();
        when(sessions.findIdByAdminIdAndCreateCommandId(ADMIN, otherCommand)).thenReturn(Optional.of(other.getId()));
        when(sessions.findForUpdate(SESSION)).thenReturn(Optional.of(other));
        assertThat(thrown(() -> creation.create(ADMIN, new CreateSessionRequest(otherCommand, "other-world", "1.0.0"))).code())
                .as("another world key").isEqualTo(ProblemCode.COMMAND_ID_REUSED);
        assertThat(thrown(() -> creation.create(ADMIN, new CreateSessionRequest(otherCommand, "robotics", "2.0.0"))).code())
                .as("another world version").isEqualTo(ProblemCode.COMMAND_ID_REUSED);
        assertThat(other.getScreenTokenHash()).isEqualTo(HASH);
    }

    // red when: the second lookup after a true live-session check is dropped (the twin of the same command is answered with
    // ACTIVE_SESSION_EXISTS), or an empty second lookup no longer ends in ACTIVE_SESSION_EXISTS
    @Test
    void U39_create_liveCheckTrueAndTheSecondLookupFindsTheTwin_replaysIt() {
        UUID commandId = UUID.randomUUID();
        GameSession twin = existing(SessionStatus.LOBBY, 0, 0L);
        worldIsActive();
        when(sessions.findIdByAdminIdAndCreateCommandId(ADMIN, commandId))
                .thenReturn(Optional.empty(), Optional.of(twin.getId()));
        when(sessions.existsByAdminIdAndStatusIn(eq(ADMIN), anyCollection())).thenReturn(true);
        when(sessions.findForUpdate(SESSION)).thenReturn(Optional.of(twin));
        tokenIs(NEW_RAW, NEW_HASH);

        CreateSessionResponse response = creation.create(ADMIN, new CreateSessionRequest(commandId, "robotics", "1.0.0"));

        assertThat(response.session().id()).isEqualTo(SESSION);
        assertThat(response.screenToken()).isEqualTo(NEW_RAW);
        assertThat(twin.getScreenTokenHash()).isEqualTo(NEW_HASH);
        verify(sessions, times(2)).findIdByAdminIdAndCreateCommandId(ADMIN, commandId);
        verify(sessions).saveAndFlush(twin);
        verifyNoInteractions(codes, events);
        ArgumentCaptor<SessionControlEvent> control = ArgumentCaptor.forClass(SessionControlEvent.class);
        verify(controlEvents).save(control.capture());
        assertThat(control.getValue().getEventType()).isEqualTo("SCREEN_TOKEN");

        UUID otherCommand = UUID.randomUUID();
        assertThat(thrown(() -> creation.create(ADMIN, new CreateSessionRequest(otherCommand, "robotics", "1.0.0"))).code())
                .as("no twin: another live session").isEqualTo(ProblemCode.ACTIVE_SESSION_EXISTS);
    }

    // red when: FINISHED or CANCELLED sessions are rotated, the hash is not replaced, the version moves, an event is
    // published, or the screen sockets are closed before the commit
    @Test
    void U23_rotateScreenToken_replacesTheHashKeepsTheVersion_disconnectsAfterCommit() {
        for (SessionStatus over : new SessionStatus[] {SessionStatus.FINISHED, SessionStatus.CANCELLED}) {
            GameSession ended = existing(over, over == SessionStatus.FINISHED ? 3 : 1, 6L);
            when(sessions.findForUpdate(SESSION)).thenReturn(Optional.of(ended));

            assertThat(thrown(() -> creation.rotateScreenToken(ADMIN, SESSION)).code()).as(over.name())
                    .isEqualTo(ProblemCode.SESSION_FINISHED);
            assertThat(ended.getScreenTokenHash()).isEqualTo(HASH);
        }
        verify(sessions, never()).saveAndFlush(any());
        verifyNoInteractions(tokens, controlEvents, realtime);

        GameSession active = existing(SessionStatus.ACTIVE, 1, 4L);
        when(sessions.findForUpdate(SESSION)).thenReturn(Optional.of(active));
        tokenIs(NEW_RAW, NEW_HASH);
        TransactionSynchronizationManager.initSynchronization();

        ScreenTokenResponse response = creation.rotateScreenToken(ADMIN, SESSION);

        assertThat(response.sessionId()).isEqualTo(SESSION);
        assertThat(response.screenToken()).isEqualTo(NEW_RAW);
        assertThat(response.screenUrl()).isEqualTo("http://localhost:5173/screen/" + SESSION + "#token=" + NEW_RAW);
        assertThat(active.getScreenTokenHash()).isEqualTo(NEW_HASH);
        assertThat(active.getStateVersion()).isEqualTo(4L);
        verify(sessions).saveAndFlush(active);
        ArgumentCaptor<SessionControlEvent> control = ArgumentCaptor.forClass(SessionControlEvent.class);
        verify(controlEvents).save(control.capture());
        assertThat(control.getValue().getEventType()).isEqualTo("SCREEN_TOKEN");
        assertThat(control.getValue().getSessionVersion()).isEqualTo(4L);
        verifyNoInteractions(events);
        verify(realtime, never()).disconnect(any());
        List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
        assertThat(synchronizations).hasSize(1);
        synchronizations.forEach(TransactionSynchronization::afterCommit);
        verify(realtime).disconnect("screen:" + SESSION);

        GameSession lobby = existing(SessionStatus.LOBBY, 0, 0L);
        when(sessions.findForUpdate(SESSION)).thenReturn(Optional.of(lobby));
        assertThat(creation.rotateScreenToken(ADMIN, SESSION).screenToken()).as("a lobby can be rotated too").isEqualTo(NEW_RAW);
    }

    // red when: an unknown session is reported as anything but SESSION_NOT_FOUND, or another teacher may rotate or replay
    @Test
    void U36_rotateScreenToken_unknownSessionAndAnotherAdmin_areRefused() {
        when(sessions.findForUpdate(SESSION)).thenReturn(Optional.empty());
        assertThat(thrown(() -> creation.rotateScreenToken(ADMIN, SESSION)).code()).isEqualTo(ProblemCode.SESSION_NOT_FOUND);

        GameSession foreign = existing(SessionStatus.LOBBY, 0, 0L);
        foreign.setAdminId(UUID.randomUUID());
        when(sessions.findForUpdate(SESSION)).thenReturn(Optional.of(foreign));
        assertThat(thrown(() -> creation.rotateScreenToken(ADMIN, SESSION)).code()).isEqualTo(ProblemCode.FORBIDDEN);
        assertThat(foreign.getScreenTokenHash()).isEqualTo(HASH);

        UUID commandId = UUID.randomUUID();
        when(sessions.findIdByAdminIdAndCreateCommandId(ADMIN, commandId)).thenReturn(Optional.of(foreign.getId()));
        assertThat(thrown(() -> creation.create(ADMIN, new CreateSessionRequest(commandId, "robotics", "1.0.0"))).code())
                .as("the replay checks the owner too").isEqualTo(ProblemCode.FORBIDDEN);
        verify(sessions, never()).saveAndFlush(any());
        verifyNoInteractions(controlEvents, realtime);
    }
}
