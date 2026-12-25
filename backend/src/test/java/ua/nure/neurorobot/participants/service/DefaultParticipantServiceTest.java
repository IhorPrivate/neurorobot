package ua.nure.neurorobot.participants.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import ua.nure.neurorobot.auth.service.IssuedParticipantCredential;
import ua.nure.neurorobot.auth.service.ParticipantAuthService;
import ua.nure.neurorobot.auth.service.Role;
import ua.nure.neurorobot.auth.service.TokenService;
import ua.nure.neurorobot.events.api.ParticipantJoined;
import ua.nure.neurorobot.events.api.ParticipantRecovered;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.dto.AvatarDto;
import ua.nure.neurorobot.participants.dto.HeartbeatResponse;
import ua.nure.neurorobot.participants.dto.JoinRequest;
import ua.nure.neurorobot.participants.dto.ParticipantCommandResponse;
import ua.nure.neurorobot.participants.dto.ParticipantStatus;
import ua.nure.neurorobot.participants.dto.ReadyRequest;
import ua.nure.neurorobot.participants.dto.RecoverRequest;
import ua.nure.neurorobot.participants.dto.SessionLookupResponse;
import ua.nure.neurorobot.participants.dto.StageCompleteRequest;
import ua.nure.neurorobot.participants.dto.StageProgressDto;
import ua.nure.neurorobot.participants.model.Participant;
import ua.nure.neurorobot.participants.model.ParticipantState;
import ua.nure.neurorobot.participants.model.StageProgress;
import ua.nure.neurorobot.participants.repository.ParticipantRepository;
import ua.nure.neurorobot.participants.repository.ParticipantStateRepository;
import ua.nure.neurorobot.participants.repository.StageProgressRepository;
import ua.nure.neurorobot.participants.service.ParticipantStatusPublisher.StatusChange;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.service.DenialReason;
import ua.nure.neurorobot.sessions.service.GuardResult;
import ua.nure.neurorobot.sessions.service.ParticipantActivity;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.sessions.service.SessionStateMachine;
import ua.nure.neurorobot.worlds.dto.WorldLevelSummaryDto;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;
import ua.nure.neurorobot.worlds.sdk.WorldType;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/** Rows U15 to U20 and U23 to U28: lookup, join, recovery, readiness, heartbeat and stage completion of participants. */
class DefaultParticipantServiceTest {

    private static final Instant NOW = HeadFixture.NOW;
    private static final Instant EXPIRES = NOW.plus(Duration.ofHours(4));
    private static final String CODE = "K7QM2X";
    private static final String COOKIE = "nr_player=raw-token; Path=/; HttpOnly";
    private static final java.time.Clock CLOCK = java.time.Clock.fixed(NOW, java.time.ZoneOffset.UTC);
    private static final AvatarDto AVATAR = new AvatarDto("SKY", "ROUND", "NONE");

    private final UUID sessionId = UUID.randomUUID();
    private final UUID participantId = UUID.randomUUID();
    private final UUID commandId = UUID.randomUUID();

    private SessionQuery sessions;
    private SessionStateMachine stateMachine;
    private WorldConfigService worlds;
    private ParticipantAuthService authService;
    private TokenService tokens;
    private PlayerCommandExecutor executor;
    private ParticipantStateService stateService;
    private ParticipantRepository participants;
    private ParticipantStateRepository states;
    private StageProgressRepository stageRows;
    private StateHead head;
    private ParticipantStatusPublisher statusPublisher;
    private ApplicationEventPublisher events;
    private EntityManager entityManager;
    private DefaultParticipantService service;

    @BeforeEach
    void setUp() {
        sessions = mock(SessionQuery.class);
        stateMachine = mock(SessionStateMachine.class);
        worlds = mock(WorldConfigService.class);
        authService = mock(ParticipantAuthService.class);
        tokens = mock(TokenService.class);
        executor = mock(PlayerCommandExecutor.class);
        stateService = mock(ParticipantStateService.class);
        participants = mock(ParticipantRepository.class);
        states = mock(ParticipantStateRepository.class);
        stageRows = mock(StageProgressRepository.class);
        head = mock(StateHead.class);
        statusPublisher = mock(ParticipantStatusPublisher.class);
        events = mock(ApplicationEventPublisher.class);
        entityManager = mock(EntityManager.class);
        service = new DefaultParticipantService(sessions, stateMachine, worlds, authService, tokens, executor, stateService,
                participants, states, stageRows, head, new AliasPolicy(), statusPublisher, events, entityManager, CLOCK,
                HeadFixture.properties());
        when(worlds.worldSummary("robotics", "1.0.0")).thenReturn(summary(2));
        when(tokens.cookieHeader(Role.PARTICIPANT, "raw-token", EXPIRES)).thenReturn(COOKIE);
        when(authService.issueParticipantToken(participantId, sessionId, EXPIRES)).thenReturn(
                new IssuedParticipantCredential(participantId, sessionId, "raw-token", "ABCD-EFGH", EXPIRES));
        when(stateMachine.canJoin(any(), anyInt(), anyInt())).thenReturn(GuardResult.allow());
        when(participants.saveAndFlush(any(Participant.class))).thenAnswer(invocation -> {
            Participant saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", participantId);
            return saved;
        });
    }

    private static WorldSummaryDto summary(int count) {
        return new WorldSummaryDto("robotics", "1.0.0", "Robotics", "d", WorldType.GRID_NAVIGATION,
                IntStream.rangeClosed(1, count).mapToObj(i -> new WorldLevelSummaryDto(i, "Level " + i)).toList());
    }

    private SessionSnapshot snapshot(SessionStatus status, int stage, Instant expiresAt) {
        return new SessionSnapshot(sessionId, CODE, status, stage, false, null, 3L, "robotics", "1.0.0", null, null, expiresAt,
                0L, 0L, NOW);
    }

    private SessionState joinable(SessionStatus status, int stage, boolean paused) {
        SessionState session = new SessionState(status, stage, paused, 9L);
        when(sessions.findByCode(CODE)).thenReturn(Optional.of(snapshot(status, stage, EXPIRES)));
        when(sessions.lockForPlayerCommand(sessionId)).thenReturn(session);
        return session;
    }

    private JoinRequest join(String alias, String robotName, AvatarDto avatar) {
        return new JoinRequest(commandId, CODE, alias, robotName, avatar);
    }

    private PlayerContext context(SessionStatus status, int stage, boolean paused) {
        return new PlayerContext(participantId, sessionId, new SessionState(status, stage, paused, 4L),
                new ParticipantActivity(stage, StageStatus.OPEN, 0, 3, false, false, true, true), "robotics", "1.0.0",
                UUID.randomUUID(), 100, 5L, 6L);
    }

    private Participant existing(String alias, String robotName, AvatarDto avatar) {
        Participant participant = new Participant();
        ReflectionTestUtils.setField(participant, "id", participantId);
        participant.setSessionId(sessionId);
        participant.setAlias(alias);
        participant.setRobotName(robotName);
        participant.setAvatar(avatar);
        participant.setStatus(ParticipantStatus.JOINED);
        participant.setJoinedAt(NOW.minusSeconds(100));
        return participant;
    }

    private void executorRuns(PlayerContext context) {
        doAnswer(invocation -> {
            PlayerCommand command = invocation.getArgument(0);
            Function<PlayerContext, Object> handler = invocation.getArgument(2);
            return new CommandOutcome<>(command.successStatus(), handler.apply(context), false);
        }).when(executor).execute(any(PlayerCommand.class), any(), any());
    }

    private static ProblemCode codeOf(Throwable thrown) {
        return ((ApiException) thrown).code();
    }

    @Test
    @DisplayName("U15 join into the LOBBY: JOINED, stage 0, both stages LOCKED, version 0; rows flushed before ParticipantJoined; credential and cookie issued")
    void u15_join_intoTheLobby() {
        // red when ParticipantJoined is published before the rows are flushed
        joinable(SessionStatus.LOBBY, 0, false);

        JoinResult result = service.joinSession(join("Robo", "Bolt", AVATAR));

        assertThat(result.replayed()).isFalse();
        assertThat(result.setCookie()).isEqualTo(COOKIE);
        assertThat(result.response().participantId()).isEqualTo(participantId);
        assertThat(result.response().sessionId()).isEqualTo(sessionId);
        assertThat(result.response().recoveryCode()).isEqualTo("ABCD-EFGH");
        assertThat(result.response().stateVersion()).isEqualTo(0L);

        ArgumentCaptor<Participant> saved = ArgumentCaptor.forClass(Participant.class);
        ArgumentCaptor<ParticipantState> state = ArgumentCaptor.forClass(ParticipantState.class);
        ArgumentCaptor<StageProgress> rows = ArgumentCaptor.forClass(StageProgress.class);
        InOrder order = inOrder(participants, states, stageRows, events, authService, statusPublisher);
        order.verify(participants).saveAndFlush(saved.capture());
        order.verify(states).saveAndFlush(state.capture());
        order.verify(stageRows, times(2)).saveAndFlush(rows.capture());
        order.verify(events).publishEvent((Object) new ParticipantJoined(sessionId, participantId, 0, NOW));
        order.verify(authService).issueParticipantToken(participantId, sessionId, EXPIRES);
        order.verify(statusPublisher).publish(participantId, StatusChange.JOINED);

        Participant participant = saved.getValue();
        assertThat(participant.getStatus()).isEqualTo(ParticipantStatus.JOINED);
        assertThat(participant.getAlias()).isEqualTo("Robo");
        assertThat(participant.getRobotName()).isEqualTo("Bolt");
        assertThat(participant.getAvatar()).isEqualTo(AVATAR);
        assertThat(participant.getJoinCommandId()).isEqualTo(commandId);
        assertThat(participant.getJoinedAt()).isEqualTo(NOW);
        assertThat(participant.isConnected()).isFalse();
        assertThat(participant.getLastSeenAt()).isNull();
        assertThat(state.getValue().getParticipantId()).isEqualTo(participantId);
        assertThat(state.getValue().getCurrentStage()).isEqualTo(0);
        assertThat(state.getValue().getWalletBalance()).isEqualTo(0);
        assertThat(state.getValue().getStateVersion()).isEqualTo(0L);
        assertThat(rows.getAllValues()).extracting(row -> row.getId().getStageNo()).containsExactly(1, 2);
        assertThat(rows.getAllValues()).extracting(StageProgress::getStatus).containsExactly(StageStatus.LOCKED, StageStatus.LOCKED);
        assertThat(rows.getAllValues()).extracting(StageProgress::getUnlockedAt).containsOnlyNulls();
    }

    @Test
    @DisplayName("U16 late join into an ACTIVE stage 2, paused or not: PLAYING, stage 1 CLOSED, stage 2 OPEN, current stage 2")
    void u16_join_intoAnActiveSession() {
        // red when stage 1 is opened for a late joiner instead of being closed
        for (boolean paused : new boolean[] {false, true}) {
            setUp();
            joinable(SessionStatus.ACTIVE, 2, paused);

            service.joinSession(join("Robo", "Bolt", AVATAR));

            ArgumentCaptor<Participant> saved = ArgumentCaptor.forClass(Participant.class);
            ArgumentCaptor<ParticipantState> state = ArgumentCaptor.forClass(ParticipantState.class);
            ArgumentCaptor<StageProgress> rows = ArgumentCaptor.forClass(StageProgress.class);
            verify(participants).saveAndFlush(saved.capture());
            verify(states).saveAndFlush(state.capture());
            verify(stageRows, times(2)).saveAndFlush(rows.capture());
            verify(events).publishEvent((Object) new ParticipantJoined(sessionId, participantId, 2, NOW));
            assertThat(saved.getValue().getStatus()).as("paused=%s", paused).isEqualTo(ParticipantStatus.PLAYING);
            assertThat(state.getValue().getCurrentStage()).isEqualTo(2);
            StageProgress first = rows.getAllValues().get(0);
            StageProgress second = rows.getAllValues().get(1);
            assertThat(first.getStatus()).isEqualTo(StageStatus.CLOSED);
            assertThat(first.getClosedAt()).isEqualTo(NOW);
            assertThat(first.getUnlockedAt()).isNull();
            assertThat(second.getStatus()).isEqualTo(StageStatus.OPEN);
            assertThat(second.getUnlockedAt()).isEqualTo(NOW);
            assertThat(second.getClosedAt()).isNull();
        }
    }

    // red when: the join loop stops at stage 2
    @Test
    @DisplayName("U15b A06 join into the LOBBY of a five-level world: rows 1 to 5 all LOCKED, flushed before ParticipantJoined, stage 0")
    void u15b_a06_join_intoTheLobbyOfFiveLevels() {
        when(worlds.worldSummary("robotics", "1.0.0")).thenReturn(summary(5));
        joinable(SessionStatus.LOBBY, 0, false);

        service.joinSession(join("Robo", "Bolt", AVATAR));

        ArgumentCaptor<ParticipantState> state = ArgumentCaptor.forClass(ParticipantState.class);
        ArgumentCaptor<StageProgress> rows = ArgumentCaptor.forClass(StageProgress.class);
        verify(states).saveAndFlush(state.capture());
        InOrder order = inOrder(stageRows, events);
        order.verify(stageRows, times(5)).saveAndFlush(rows.capture());
        order.verify(events).publishEvent((Object) new ParticipantJoined(sessionId, participantId, 0, NOW));
        assertThat(rows.getAllValues()).extracting(row -> row.getId().getStageNo()).containsExactly(1, 2, 3, 4, 5);
        assertThat(rows.getAllValues()).extracting(StageProgress::getStatus).containsOnly(StageStatus.LOCKED);
        assertThat(state.getValue().getCurrentStage()).isEqualTo(0);
    }

    // red when: the join loop stops at stage 2 (no row for the open level 3)
    @Test
    @DisplayName("U16b A07 late join at stage 3 of five levels, paused or not: CLOSED, CLOSED, OPEN, LOCKED, LOCKED, stage 3")
    void u16b_a07_join_atStageThreeOfFiveLevels() {
        for (boolean paused : new boolean[] {false, true}) {
            setUp();
            when(worlds.worldSummary("robotics", "1.0.0")).thenReturn(summary(5));
            joinable(SessionStatus.ACTIVE, 3, paused);

            service.joinSession(join("Robo", "Bolt", AVATAR));

            ArgumentCaptor<ParticipantState> state = ArgumentCaptor.forClass(ParticipantState.class);
            ArgumentCaptor<StageProgress> rows = ArgumentCaptor.forClass(StageProgress.class);
            verify(states).saveAndFlush(state.capture());
            verify(stageRows, times(5)).saveAndFlush(rows.capture());
            verify(events).publishEvent((Object) new ParticipantJoined(sessionId, participantId, 3, NOW));
            assertThat(state.getValue().getCurrentStage()).as("paused=%s", paused).isEqualTo(3);
            assertThat(rows.getAllValues()).extracting(StageProgress::getStatus).containsExactly(StageStatus.CLOSED,
                    StageStatus.CLOSED, StageStatus.OPEN, StageStatus.LOCKED, StageStatus.LOCKED);
            assertThat(rows.getAllValues().get(0).getClosedAt()).isEqualTo(NOW);
            assertThat(rows.getAllValues().get(1).getClosedAt()).isEqualTo(NOW);
            assertThat(rows.getAllValues().get(2).getUnlockedAt()).isEqualTo(NOW);
        }
    }

    @Test
    @DisplayName("U17 an unknown code, a refusing guard (SESSION_FULL, SESSION_NOT_JOINABLE) and an expired session refuse the join and save nothing")
    void u17_join_refusals() {
        // red when the guard result is ignored: the join goes through
        assertThatThrownBy(() -> service.joinSession(join("Robo", "Bolt", AVATAR)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.SESSION_NOT_FOUND));

        joinable(SessionStatus.LOBBY, 0, false);
        when(stateMachine.canJoin(any(), anyInt(), anyInt())).thenReturn(GuardResult.deny(DenialReason.SESSION_FULL));
        assertThatThrownBy(() -> service.joinSession(join("Robo", "Bolt", AVATAR)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.SESSION_FULL));
        when(stateMachine.canJoin(any(), anyInt(), anyInt())).thenReturn(GuardResult.deny(DenialReason.SESSION_NOT_JOINABLE));
        assertThatThrownBy(() -> service.joinSession(join("Robo", "Bolt", AVATAR)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.SESSION_NOT_JOINABLE));

        verify(participants, never()).saveAndFlush(any());
        verifyNoInteractions(events, authService, statusPublisher);

        setUp();
        SessionState lobby = new SessionState(SessionStatus.LOBBY, 0, false, 9L);
        when(sessions.findByCode(CODE)).thenReturn(Optional.of(snapshot(SessionStatus.LOBBY, 0, NOW)));
        when(sessions.lockForPlayerCommand(sessionId)).thenReturn(lobby);
        assertThatThrownBy(() -> service.joinSession(join("Robo", "Bolt", AVATAR)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.SESSION_NOT_JOINABLE));

        verify(participants, never()).saveAndFlush(any());
        verify(states, never()).saveAndFlush(any());
        verify(stageRows, never()).saveAndFlush(any());
        verifyNoInteractions(events, authService, statusPublisher);
        verify(stateMachine, never()).canJoin(any(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("U18 an alias taken in another case, or a unique-index violation, answers ALIAS_TAKEN")
    void u18_join_aliasTaken() {
        // red when the alias is compared without lower-casing: ROBO does not meet robo
        joinable(SessionStatus.LOBBY, 0, false);
        when(participants.aliasTaken(sessionId, "robo")).thenReturn(true);

        assertThatThrownBy(() -> service.joinSession(join("ROBO", "Bolt", AVATAR)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.ALIAS_TAKEN));
        verify(participants, never()).saveAndFlush(any());

        setUp();
        joinable(SessionStatus.LOBBY, 0, false);
        doThrow(new DataIntegrityViolationException("uq_participant_alias")).when(participants).saveAndFlush(any(Participant.class));

        assertThatThrownBy(() -> service.joinSession(join("Robo", "Bolt", AVATAR)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.ALIAS_TAKEN));
        verify(states, never()).saveAndFlush(any());
        verifyNoInteractions(events);
    }

    @Test
    @DisplayName("U19 a replayed join (same commandId and body) issues a new token for the same participant and publishes RECOVERED; another body is COMMAND_ID_REUSED")
    void u19_join_replay() {
        // red when a replay is treated as a new join (a second participant is inserted)
        joinable(SessionStatus.LOBBY, 0, false);
        when(participants.findBySessionIdAndJoinCommandId(sessionId, commandId))
                .thenReturn(Optional.of(existing("Robo", "Bolt", AVATAR)));
        ParticipantState state = new ParticipantState();
        state.setStateVersion(7L);
        when(states.findById(participantId)).thenReturn(Optional.of(state));

        JoinResult result = service.joinSession(join("ROBO", "Bolt", AVATAR));

        assertThat(result.replayed()).isTrue();
        assertThat(result.response().participantId()).isEqualTo(participantId);
        assertThat(result.response().stateVersion()).isEqualTo(7L);
        assertThat(result.response().recoveryCode()).isEqualTo("ABCD-EFGH");
        assertThat(result.setCookie()).isEqualTo(COOKIE);
        verify(authService).issueParticipantToken(participantId, sessionId, EXPIRES);
        verify(events).publishEvent((Object) new ParticipantRecovered(sessionId, participantId, NOW));
        verify(statusPublisher).publish(participantId, StatusChange.RECOVERED);
        verify(participants, never()).saveAndFlush(any());
        verify(participants, never()).countBySessionId(any());
        verifyNoInteractions(stateMachine);

        for (JoinRequest other : List.of(join("Other", "Bolt", AVATAR), join("Robo", "Other", AVATAR),
                join("Robo", "Bolt", new AvatarDto("TEAL", "ROUND", "NONE")))) {
            assertThatThrownBy(() -> service.joinSession(other))
                    .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.COMMAND_ID_REUSED));
        }
        verify(authService, times(1)).issueParticipantToken(any(), any(), any());
    }

    @Test
    @DisplayName("U20 join looks the code up, clears the persistence context, locks the session, then the join lock, then looks up the replay and counts")
    void u20_join_locksInOrder() {
        // red when lockJoins is removed or moved behind the replay lookup, or entityManager.clear() is removed before the session lock
        joinable(SessionStatus.LOBBY, 0, false);

        service.joinSession(join("Robo", "Bolt", AVATAR));

        InOrder order = inOrder(sessions, participants, entityManager);
        order.verify(sessions).findByCode(CODE);
        order.verify(entityManager).clear();
        order.verify(sessions).lockForPlayerCommand(sessionId);
        order.verify(participants).lockJoins(sessionId);
        order.verify(participants).findBySessionIdAndJoinCommandId(sessionId, commandId);
        order.verify(participants).countBySessionId(sessionId);
    }

    @Test
    @DisplayName("U43 only a violation of uq_participant_alias answers ALIAS_TAKEN (by the Hibernate constraint name or the message); another violation is rethrown unchanged")
    void u43_join_otherViolationsAreRethrown() {
        // red when every DataIntegrityViolationException of the insert answers ALIAS_TAKEN
        joinable(SessionStatus.LOBBY, 0, false);
        DataIntegrityViolationException other = new DataIntegrityViolationException("duplicate key value violates pk_participants");
        doThrow(other).when(participants).saveAndFlush(any(Participant.class));

        assertThatThrownBy(() -> service.joinSession(join("Robo", "Bolt", AVATAR))).isSameAs(other);
        verifyNoInteractions(events);

        org.hibernate.exception.ConstraintViolationException hibernate = mock(org.hibernate.exception.ConstraintViolationException.class);
        when(hibernate.getConstraintName()).thenReturn("uq_participant_alias");
        doThrow(new DataIntegrityViolationException("could not execute statement", hibernate))
                .when(participants).saveAndFlush(any(Participant.class));

        assertThatThrownBy(() -> service.joinSession(join("Robo", "Bolt", AVATAR)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.ALIAS_TAKEN));
        verifyNoInteractions(events);
    }

    @Test
    @DisplayName("U44 recover writes the new credential at once (recoverWithCode, then flush); a uq_one_active_credential violation answers RECOVERY_FAILED, another is rethrown")
    void u44_recover_concurrentRecoveryAnswersRecoveryFailed() {
        // red when participants.flush() is dropped (the mock never throws) or the violation is not mapped
        when(sessions.findByCode(CODE)).thenReturn(Optional.of(snapshot(SessionStatus.LOBBY, 0, EXPIRES)));
        when(sessions.findByCode("ZZZZZZ")).thenReturn(Optional.empty());
        when(authService.recoverWithCode(sessionId, "ABCD-EFGH", EXPIRES)).thenReturn(Optional.of(
                new IssuedParticipantCredential(participantId, sessionId, "raw-token", null, EXPIRES)));
        String detail = catchThrowable(() -> service.recoverParticipant(new RecoverRequest("ZZZZZZ", "ABCD-EFGH"))).getMessage();

        service.recoverParticipant(new RecoverRequest(CODE, "ABCD-EFGH"));
        InOrder order = inOrder(authService, participants);
        order.verify(authService).recoverWithCode(sessionId, "ABCD-EFGH", EXPIRES);
        order.verify(participants).flush();

        org.mockito.Mockito.clearInvocations(events, statusPublisher);
        doThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint \"uq_one_active_credential\""))
                .when(participants).flush();
        Throwable lost = catchThrowable(() -> service.recoverParticipant(new RecoverRequest(CODE, "ABCD-EFGH")));

        assertThat(codeOf(lost)).isEqualTo(ProblemCode.RECOVERY_FAILED);
        assertThat(lost.getMessage()).isEqualTo(detail);
        verifyNoInteractions(events, statusPublisher);

        DataIntegrityViolationException other = new DataIntegrityViolationException("duplicate key value violates pk_credentials");
        doThrow(other).when(participants).flush();
        assertThatThrownBy(() -> service.recoverParticipant(new RecoverRequest(CODE, "ABCD-EFGH"))).isSameAs(other);
        verifyNoInteractions(events, statusPublisher);
    }

    @Test
    @DisplayName("U45 a join replay of a CANCELLED or expired session answers SESSION_NOT_JOINABLE without a credential; a FINISHED replay still succeeds")
    void u45_joinReplay_ofACancelledOrExpiredSession() {
        // red when the status and expiry check of the replay branch is removed
        joinable(SessionStatus.CANCELLED, 0, false);
        when(participants.findBySessionIdAndJoinCommandId(sessionId, commandId))
                .thenReturn(Optional.of(existing("Robo", "Bolt", AVATAR)));

        assertThatThrownBy(() -> service.joinSession(join("Robo", "Bolt", AVATAR)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.SESSION_NOT_JOINABLE));

        when(sessions.findByCode(CODE)).thenReturn(Optional.of(snapshot(SessionStatus.LOBBY, 0, NOW)));
        when(sessions.lockForPlayerCommand(sessionId)).thenReturn(new SessionState(SessionStatus.LOBBY, 0, false, 9L));
        assertThatThrownBy(() -> service.joinSession(join("Robo", "Bolt", AVATAR)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.SESSION_NOT_JOINABLE));

        verify(authService, never()).issueParticipantToken(any(), any(), any());
        verifyNoInteractions(events, statusPublisher);

        joinable(SessionStatus.FINISHED, 2, false);
        assertThat(service.joinSession(join("Robo", "Bolt", AVATAR)).replayed()).isTrue();
        verify(authService).issueParticipantToken(participantId, sessionId, EXPIRES);
    }

    @Test
    @DisplayName("U23 lookup: joinable from the guard and the expiry, count, maximum, world title and avatar options; an unknown code is SESSION_NOT_FOUND")
    void u23_lookup() {
        // red when joinable follows the status only (a refused or expired session reads as joinable)
        SessionState lobby = new SessionState(SessionStatus.LOBBY, 0, false, 9L);
        when(sessions.findByCode(CODE)).thenReturn(Optional.of(snapshot(SessionStatus.LOBBY, 0, NOW.plusSeconds(3600))));
        when(sessions.state(sessionId)).thenReturn(lobby);
        when(participants.countBySessionId(sessionId)).thenReturn(7L);
        when(worlds.worldSummary("robotics", "1.0.0"))
                .thenReturn(new WorldSummaryDto("robotics", "1.0.0", "Robotics", "d", WorldType.GRID_NAVIGATION, List.of()));

        SessionLookupResponse open = service.lookupSessionByCode(CODE);

        assertThat(open.joinable()).isTrue();
        assertThat(open.code()).isEqualTo(CODE);
        assertThat(open.status()).isEqualTo(SessionStatus.LOBBY);
        assertThat(open.participantCount()).isEqualTo(7);
        assertThat(open.maxParticipants()).isEqualTo(40);
        assertThat(open.worldTitle()).isEqualTo("Robotics");
        assertThat(open.avatarOptions()).isSameAs(AvatarCatalogue.OPTIONS);
        verify(stateMachine).canJoin(lobby, 7, 40);

        when(stateMachine.canJoin(lobby, 7, 40)).thenReturn(GuardResult.deny(DenialReason.SESSION_FULL));
        assertThat(service.lookupSessionByCode(CODE).joinable()).isFalse();

        when(stateMachine.canJoin(lobby, 7, 40)).thenReturn(GuardResult.allow());
        when(sessions.findByCode(CODE)).thenReturn(Optional.of(snapshot(SessionStatus.LOBBY, 0, NOW)));
        assertThat(service.lookupSessionByCode(CODE).joinable()).isFalse();

        when(sessions.findByCode("ZZZZZZ")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.lookupSessionByCode("ZZZZZZ"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.SESSION_NOT_FOUND));
    }

    @Test
    @DisplayName("U24 recover issues the rotated credential, publishes ParticipantRecovered and RECOVERED, and answers the current state version")
    void u24_recover() {
        // red when the ParticipantRecovered event is omitted
        when(sessions.findByCode(CODE)).thenReturn(Optional.of(snapshot(SessionStatus.LOBBY, 0, EXPIRES)));
        when(authService.recoverWithCode(sessionId, "ABCD-EFGH", EXPIRES)).thenReturn(Optional.of(
                new IssuedParticipantCredential(participantId, sessionId, "raw-token", null, EXPIRES)));
        ParticipantState state = new ParticipantState();
        state.setStateVersion(4L);
        when(states.findById(participantId)).thenReturn(Optional.of(state));

        RecoverResult result = service.recoverParticipant(new RecoverRequest(CODE, "ABCD-EFGH"));

        assertThat(result.setCookie()).isEqualTo(COOKIE);
        assertThat(result.response().participantId()).isEqualTo(participantId);
        assertThat(result.response().sessionId()).isEqualTo(sessionId);
        assertThat(result.response().stateVersion()).isEqualTo(4L);
        verify(events).publishEvent((Object) new ParticipantRecovered(sessionId, participantId, NOW));
        verify(statusPublisher).publish(participantId, StatusChange.RECOVERED);

        when(states.findById(participantId)).thenReturn(Optional.empty());
        assertThat(service.recoverParticipant(new RecoverRequest(CODE, "ABCD-EFGH")).response().stateVersion()).isEqualTo(0L);
    }

    @Test
    @DisplayName("U25 an unknown session code, a wrong recovery code and an expired session all answer RECOVERY_FAILED with one detail")
    void u25_recover_failures() {
        // red when an unknown session code answers SESSION_NOT_FOUND (a code oracle)
        when(sessions.findByCode("ZZZZZZ")).thenReturn(Optional.empty());
        when(sessions.findByCode(CODE)).thenReturn(Optional.of(snapshot(SessionStatus.LOBBY, 0, EXPIRES)));
        when(authService.recoverWithCode(sessionId, "ABCD-EFGH", EXPIRES)).thenReturn(Optional.empty());

        Throwable unknown = catchThrowable(
                () -> service.recoverParticipant(new RecoverRequest("ZZZZZZ", "ABCD-EFGH")));
        Throwable wrong = catchThrowable(
                () -> service.recoverParticipant(new RecoverRequest(CODE, "ABCD-EFGH")));
        when(sessions.findByCode(CODE)).thenReturn(Optional.of(snapshot(SessionStatus.LOBBY, 0, NOW)));
        Throwable expired = catchThrowable(
                () -> service.recoverParticipant(new RecoverRequest(CODE, "ABCD-EFGH")));

        for (Throwable thrown : List.of(unknown, wrong, expired)) {
            assertThat(codeOf(thrown)).isEqualTo(ProblemCode.RECOVERY_FAILED);
            assertThat(thrown.getMessage()).isEqualTo(unknown.getMessage());
        }
        verify(authService, times(1)).recoverWithCode(any(), any(), any());
        verifyNoInteractions(events, statusPublisher);
    }

    @Test
    @DisplayName("U26 setReady runs through the executor (SET_READY, 200): JOINED to READY and back, with READY and NOT_READY published; outside the LOBBY it is SESSION_NOT_IN_LOBBY")
    void u26_setReady() {
        // red when readiness is allowed outside the LOBBY
        when(participants.findById(participantId)).thenReturn(Optional.of(existing("Robo", "Bolt", AVATAR)));
        List<StageProgressDto> stages = List.of(new StageProgressDto(1, StageStatus.LOCKED, 0, 3, null, null),
                new StageProgressDto(2, StageStatus.LOCKED, 0, 3, null, null));
        when(head.stages(participantId, "robotics", "1.0.0")).thenReturn(stages);
        executorRuns(context(SessionStatus.LOBBY, 0, false));

        CommandOutcome<ParticipantCommandResponse> ready = service.setReady(participantId, new ReadyRequest(commandId, 5L, true));
        CommandOutcome<ParticipantCommandResponse> notReady = service.setReady(participantId, new ReadyRequest(commandId, 5L, false));

        ArgumentCaptor<PlayerCommand> command = ArgumentCaptor.forClass(PlayerCommand.class);
        verify(executor, times(2)).execute(command.capture(), eq(ParticipantCommandResponse.class), any());
        assertThat(command.getAllValues().get(0).commandType()).isEqualTo("SET_READY");
        assertThat(command.getAllValues().get(0).successStatus()).isEqualTo(200);
        assertThat(command.getAllValues().get(0).participantId()).isEqualTo(participantId);
        assertThat(command.getAllValues().get(0).commandId()).isEqualTo(commandId);
        assertThat(command.getAllValues().get(0).expectedStateVersion()).isEqualTo(5L);
        assertThat(ready.status()).isEqualTo(200);
        assertThat(ready.body().stateVersion()).isEqualTo(6L);
        assertThat(ready.body().stages()).isEqualTo(stages);
        assertThat(ready.body().participant().participantId()).isEqualTo(participantId);
        assertThat(notReady.body().stateVersion()).isEqualTo(6L);
        verify(head).changeStatus(participantId, ParticipantStatus.READY);
        verify(head).changeStatus(participantId, ParticipantStatus.JOINED);
        verify(statusPublisher).publish(participantId, StatusChange.READY);
        verify(statusPublisher).publish(participantId, StatusChange.NOT_READY);

        executorRuns(context(SessionStatus.ACTIVE, 1, false));
        assertThatThrownBy(() -> service.setReady(participantId, new ReadyRequest(commandId, 5L, true)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.SESSION_NOT_IN_LOBBY));
        verify(head, times(2)).changeStatus(any(), any());
    }

    @Test
    @DisplayName("U27 heartbeat only touches last_seen_at (no entity save, no lock, no executor), answers the versions, and publishes ONLINE only when offline before")
    void u27_heartbeat() {
        // red when the entity is saved or ONLINE is published on every heartbeat
        Participant offline = existing("Robo", "Bolt", AVATAR);
        when(participants.findById(participantId)).thenReturn(Optional.of(offline));
        when(sessions.state(sessionId)).thenReturn(new SessionState(SessionStatus.LOBBY, 0, false, 11L));
        ParticipantState state = new ParticipantState();
        state.setStateVersion(3L);
        when(states.findById(participantId)).thenReturn(Optional.of(state));

        HeartbeatResponse first = service.heartbeat(participantId);

        assertThat(first.serverTime()).isEqualTo(NOW);
        assertThat(first.sessionVersion()).isEqualTo(11L);
        assertThat(first.stateVersion()).isEqualTo(3L);
        verify(participants).touch(participantId, NOW);
        verify(statusPublisher).publishPresence(participantId, StatusChange.ONLINE, false, NOW);

        offline.setLastSeenAt(NOW.minusSeconds(10));
        service.heartbeat(participantId);

        verify(participants, times(2)).touch(participantId, NOW);
        verify(statusPublisher, times(1)).publishPresence(any(), any(), anyBoolean(), any());
        verify(participants, never()).save(any());
        verify(participants, never()).saveAndFlush(any());
        verify(sessions, never()).lockForPlayerCommand(any());
        verifyNoInteractions(executor, stateService);

        when(states.findById(participantId)).thenReturn(Optional.empty());
        assertThat(service.heartbeat(participantId).stateVersion()).isEqualTo(0L);
        when(participants.findById(participantId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.heartbeat(participantId))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.PARTICIPANT_NOT_FOUND));
    }

    @Test
    @DisplayName("U28 completeStage: a refusing guard answers its code, another stage is STAGE_NOT_OPEN, otherwise markStageWaiting runs (COMPLETE_STAGE, 200)")
    void u28_completeStage() {
        // red when the guard is skipped: a paused session completes the stage
        when(participants.findById(participantId)).thenReturn(Optional.of(existing("Robo", "Bolt", AVATAR)));
        PlayerContext active = context(SessionStatus.ACTIVE, 1, true);
        executorRuns(active);
        when(stateMachine.canBuy(active.session(), active.activity())).thenReturn(GuardResult.deny(DenialReason.SESSION_PAUSED));

        assertThatThrownBy(() -> service.completeStage(participantId, new StageCompleteRequest(commandId, 5L, 1)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.SESSION_PAUSED));
        verifyNoInteractions(stateService);

        PlayerContext running = context(SessionStatus.ACTIVE, 1, false);
        executorRuns(running);
        when(stateMachine.canBuy(running.session(), running.activity())).thenReturn(GuardResult.allow());

        assertThatThrownBy(() -> service.completeStage(participantId, new StageCompleteRequest(commandId, 5L, 2)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.STAGE_NOT_OPEN));
        verifyNoInteractions(stateService);

        when(head.stages(participantId, "robotics", "1.0.0")).thenReturn(List.of());
        CommandOutcome<ParticipantCommandResponse> outcome =
                service.completeStage(participantId, new StageCompleteRequest(commandId, 5L, 1));

        assertThat(outcome.status()).isEqualTo(200);
        assertThat(outcome.body().stateVersion()).isEqualTo(6L);
        verify(stateService).markStageWaiting(participantId, 1);
        ArgumentCaptor<PlayerCommand> command = ArgumentCaptor.forClass(PlayerCommand.class);
        verify(executor, times(3)).execute(command.capture(), eq(ParticipantCommandResponse.class), any());
        assertThat(command.getValue().commandType()).isEqualTo("COMPLETE_STAGE");
        assertThat(command.getValue().successStatus()).isEqualTo(200);
        assertThat(command.getValue().expectedStateVersion()).isEqualTo(5L);
    }
}
