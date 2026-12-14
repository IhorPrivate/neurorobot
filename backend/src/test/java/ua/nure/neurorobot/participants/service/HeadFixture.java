package ua.nure.neurorobot.participants.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.participants.dto.AvatarDto;
import ua.nure.neurorobot.participants.dto.ParticipantStatus;
import ua.nure.neurorobot.participants.model.Participant;
import ua.nure.neurorobot.participants.model.ParticipantState;
import ua.nure.neurorobot.participants.model.StageProgress;
import ua.nure.neurorobot.participants.model.StageProgressId;
import ua.nure.neurorobot.participants.repository.ParticipantRepository;
import ua.nure.neurorobot.participants.repository.ParticipantStateRepository;
import ua.nure.neurorobot.participants.repository.StageProgressRepository;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/**
 * Test support of the unit tests of the participants module: one participant with its state and stage rows behind
 * mocked repositories, and a real {@link StateHead} on top of them. {@link #begin()} and {@link #end()} open and close
 * a transaction synchronization scope, which {@code StateHead} needs to remember the version bump of a transaction.
 */
final class HeadFixture {

    static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    static final Duration TIMEOUT = Duration.ofSeconds(45);
    static final String WORLD_KEY = "robotics";
    static final String WORLD_VERSION = "1.0.0";

    final UUID participantId = UUID.randomUUID();
    final UUID sessionId = UUID.randomUUID();
    final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    final SessionQuery sessions = mock(SessionQuery.class);
    final ParticipantRepository participants = mock(ParticipantRepository.class);
    final ParticipantStateRepository states = mock(ParticipantStateRepository.class);
    final StageProgressRepository stageRows = mock(StageProgressRepository.class);
    final WorldConfigService worlds = mock(WorldConfigService.class);
    final EntityManager entityManager = mock(EntityManager.class);
    final Participant participant = new Participant();
    final ParticipantState state = new ParticipantState();
    final List<StageProgress> rows = new ArrayList<>();
    final StateHead head;
    SessionState session = new SessionState(SessionStatus.LOBBY, 0, false, 3L);
    LevelDefinition level = level(3, List.of("w1"));

    HeadFixture() {
        ReflectionTestUtils.setField(participant, "id", participantId);
        participant.setSessionId(sessionId);
        participant.setAlias("Robo");
        participant.setRobotName("Bolt");
        participant.setAvatar(new AvatarDto("SKY", "ROUND", "NONE"));
        participant.setStatus(ParticipantStatus.JOINED);
        participant.setJoinedAt(NOW.minusSeconds(600));
        state.setParticipantId(participantId);
        state.setCurrentStage(0);
        state.setWalletBalance(50);
        state.setStateVersion(5L);
        state.setUpdatedAt(NOW.minusSeconds(60));
        when(participants.findById(participantId)).thenReturn(Optional.of(participant));
        when(states.findById(participantId)).thenReturn(Optional.of(state));
        when(states.lockById(participantId)).thenReturn(Optional.of(state));
        when(sessions.lockForPlayerCommand(sessionId)).thenAnswer(invocation -> session);
        when(sessions.state(sessionId)).thenAnswer(invocation -> session);
        when(sessions.world(sessionId)).thenReturn(new SessionWorld(WORLD_KEY, WORLD_VERSION, 1L));
        when(worlds.getStageDefinition(anyString(), anyString(), anyInt())).thenAnswer(invocation -> level);
        when(stageRows.findById(any())).thenReturn(Optional.empty());
        head = new StateHead(sessions, participants, states, stageRows, worlds, entityManager, clock);
    }

    /** A level with the given attempt limit and editable weight selectors. */
    static LevelDefinition level(int maxAttempts, List<String> selectors) {
        return new LevelDefinition(1, "Level", maxAttempts, 100, 100, List.of(), List.of(), List.of(), selectors, List.of(),
                List.of(), 0L);
    }

    /** The platform limits of the tests: 45 s presence timeout, 40 participants, 4 h sessions. */
    static NeurorobotProperties properties() {
        return new NeurorobotProperties("http://localhost:5173",
                new NeurorobotProperties.Docs(false),
                new NeurorobotProperties.Web(true, 65536),
                new NeurorobotProperties.Limits(40, 200, Duration.ofHours(4), Duration.ofMinutes(30), TIMEOUT),
                new NeurorobotProperties.RateLimits(5, 10, 5, 30, 120, 30),
                new NeurorobotProperties.Purge(Duration.ofMinutes(10), Duration.ofDays(30)));
    }

    /** Adds a stage row of the participant and wires the repository to it. */
    StageProgress stageRow(int stageNo, StageStatus status, int attemptsUsed) {
        StageProgress row = new StageProgress();
        row.setId(new StageProgressId(participantId, stageNo));
        row.setStatus(status);
        row.setAttemptsUsed(attemptsUsed);
        row.setVersion(0L);
        rows.removeIf(existing -> existing.getId().getStageNo() == stageNo);
        rows.add(row);
        rows.sort((a, b) -> Integer.compare(a.getId().getStageNo(), b.getId().getStageNo()));
        when(stageRows.findById(new StageProgressId(participantId, stageNo))).thenReturn(Optional.of(row));
        when(stageRows.findByIdParticipantIdOrderByIdStageNo(participantId)).thenReturn(new ArrayList<>(rows));
        return row;
    }

    /** Opens the transaction scope. */
    void begin() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.initSynchronization();
        }
    }

    /** Completes the transaction scope: the bump marker of {@code StateHead} is released. */
    void end() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            for (TransactionSynchronization synchronization : new ArrayList<>(TransactionSynchronizationManager.getSynchronizations())) {
                synchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
            }
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    /** Ends the current transaction scope and opens the next one. */
    void restart() {
        end();
        begin();
    }
}
