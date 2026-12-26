package ua.nure.neurorobot.participants;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;
import ua.nure.neurorobot.events.api.SessionCancelled;
import ua.nure.neurorobot.events.api.SessionFinished;
import ua.nure.neurorobot.events.api.SessionStarted;
import ua.nure.neurorobot.events.api.StageUnlocked;
import ua.nure.neurorobot.participants.service.SessionProgressListener;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.support.SessionFixture;
import ua.nure.neurorobot.worlds.dto.WorldLevelSummaryDto;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;
import ua.nure.neurorobot.worlds.sdk.WorldType;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/**
 * Rows A20 to A24: participants of a five-level world on the real schema. The listener is called directly, so that the
 * listeners of other modules do not run against mocked ports. The level count is faked twice: the summary of the mocked
 * {@code WorldConfigService} and the manifest of the spied registry (read by the models join listener).
 */
class ParticipantLevelsIT extends AbstractParticipantsIT {

    private static final String COMPLETE = "/api/v1/player/stage/complete";

    @Autowired
    private SessionProgressListener listener;

    @MockitoSpyBean
    private WorldRegistry registry;

    @BeforeEach
    void fiveLevelWorld() {
        when(worldConfig.worldSummary(anyString(), anyString())).thenReturn(new WorldSummaryDto(ParticipantsItData.WORLD_KEY,
                ParticipantsItData.WORLD_VERSION, ParticipantsItData.WORLD_TITLE, "d", WorldType.GRID_NAVIGATION,
                IntStream.rangeClosed(1, 5).mapToObj(i -> new WorldLevelSummaryDto(i, "Level " + i)).toList()));
        WorldManifest base = registry.get(ParticipantsItData.WORLD_KEY, ParticipantsItData.WORLD_VERSION).manifest();
        List<LevelDefinition> levels = Collections.nCopies(5, base.levels().get(0));
        WorldAdapter adapter = mock(WorldAdapter.class);
        when(adapter.manifest()).thenReturn(new WorldManifest(base.key(), base.version(), base.title(), base.description(),
                base.type(), base.observations(), base.actions(), levels, base.rewardPolicy(), base.scoringPolicy(),
                base.strategies(), base.economy(), base.upgrades(), base.trainingDefaults(), base.trainingLimits(),
                base.weightStep(), base.presenterNotes(), base.cta(), base.assets()));
        doReturn(adapter).when(registry).get(ParticipantsItData.WORLD_KEY, ParticipantsItData.WORLD_VERSION);
    }

    private void inTransaction(Runnable call) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> call.run());
    }

    private void start(SessionFixture session) {
        stubSession(session, SessionStatus.ACTIVE, 1, false, 2L);
        inTransaction(() -> listener.onStarted(new SessionStarted(session.sessionId(), session.adminId(), 2L, Instant.now())));
    }

    private void unlock(SessionFixture session, int closed) {
        stubSession(session, SessionStatus.ACTIVE, closed + 1, false, closed + 2L);
        inTransaction(() -> listener.onStageUnlocked(new StageUnlocked(session.sessionId(), session.adminId(), closed + 2L,
                closed, closed + 1, Instant.now())));
    }

    private void finish(SessionFixture session, int closed) {
        stubSession(session, SessionStatus.FINISHED, closed + 1, false, 10L);
        inTransaction(() -> listener.onFinished(new SessionFinished(session.sessionId(), session.adminId(), 10L, closed,
                Instant.now())));
    }

    private void cancel(SessionFixture session, int closed) {
        stubSession(session, SessionStatus.CANCELLED, closed, false, 10L);
        inTransaction(() -> listener.onCancelled(new SessionCancelled(session.sessionId(), session.adminId(), 10L, closed,
                Instant.now())));
    }

    private List<String> rows(UUID participantId) {
        return jdbc.queryForList("SELECT status FROM stage_progress WHERE participant_id = ? ORDER BY stage_no", String.class,
                participantId);
    }

    private int currentStage(UUID participantId) {
        return jdbc.queryForObject("SELECT current_stage FROM participant_state WHERE participant_id = ?", Integer.class,
                participantId);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> participantOf(HttpResponse<String> response) {
        return (Map<String, Object>) map(response.body()).get("participant");
    }

    private Map<String, Object> snapshot(Joined joined) throws Exception {
        HttpResponse<String> response = send("GET", "/api/v1/player/me/snapshot", null, joined.token(), false);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return map(response.body());
    }

    @Test
    @DisplayName("A20 a join in the lobby of a five-level world writes five LOCKED rows; the snapshot has stage 0 and five stages")
    void a20_join_inTheLobby() throws Exception {
        // red when the join loop stops at stage 2
        SessionFixture session = newSession();

        Joined joined = join(session, "Robo");

        assertThat(rows(joined.participantId())).containsExactly("LOCKED", "LOCKED", "LOCKED", "LOCKED", "LOCKED");
        Map<String, Object> body = snapshot(joined);
        assertThat(body.get("stage")).isEqualTo(0);
        assertThat((List<?>) body.get("stages")).hasSize(5);
    }

    @Test
    @DisplayName("A21 a late join at stage 3: CLOSED, CLOSED, OPEN, LOCKED, LOCKED, stage 3, PLAYING, model version of stage 3")
    void a21_join_late() throws Exception {
        // red when the join loop stops at stage 2, or the model of the join is clamped to stage 2
        SessionFixture session = newSession();
        stubSession(session, SessionStatus.ACTIVE, 3, false, 2L);

        Joined joined = join(session, "Robo");

        assertThat(rows(joined.participantId())).containsExactly("CLOSED", "CLOSED", "OPEN", "LOCKED", "LOCKED");
        assertThat(currentStage(joined.participantId())).isEqualTo(3);
        assertThat(status(joined.participantId())).isEqualTo("PLAYING");
        assertThat(jdbc.queryForObject("SELECT stage_no FROM model_versions WHERE participant_id = ?", Integer.class,
                joined.participantId())).isEqualTo(3);
    }

    @Test
    @DisplayName("A22 start, four unlocks and the finish: the rows and the current stage after each step, five CLOSED at the end")
    void a22_listener_walksFiveLevels() throws Exception {
        // red when open() ignores stages above 2
        SessionFixture session = newSession();
        UUID id = join(session, "Robo").participantId();

        start(session);
        assertThat(rows(id)).containsExactly("OPEN", "LOCKED", "LOCKED", "LOCKED", "LOCKED");
        assertThat(currentStage(id)).isEqualTo(1);
        unlock(session, 1);
        assertThat(rows(id)).containsExactly("CLOSED", "OPEN", "LOCKED", "LOCKED", "LOCKED");
        assertThat(currentStage(id)).isEqualTo(2);
        unlock(session, 2);
        assertThat(rows(id)).containsExactly("CLOSED", "CLOSED", "OPEN", "LOCKED", "LOCKED");
        assertThat(currentStage(id)).isEqualTo(3);
        unlock(session, 3);
        assertThat(rows(id)).containsExactly("CLOSED", "CLOSED", "CLOSED", "OPEN", "LOCKED");
        assertThat(currentStage(id)).isEqualTo(4);
        unlock(session, 4);
        assertThat(rows(id)).containsExactly("CLOSED", "CLOSED", "CLOSED", "CLOSED", "OPEN");
        assertThat(currentStage(id)).isEqualTo(5);
        finish(session, 5);
        assertThat(rows(id)).containsExactly("CLOSED", "CLOSED", "CLOSED", "CLOSED", "CLOSED");
        assertThat(currentStage(id)).isEqualTo(6);
        assertThat(status(id)).isEqualTo("FINISHED");
    }

    @Test
    @DisplayName("A23 finish at 3 leaves levels 4 and 5 LOCKED at stage 4; cancel in the lobby gives stage 1, cancel at 1 gives 2")
    void a23_endingStages() throws Exception {
        // red when finish() sets the constant stage 3
        SessionFixture finished = newSession();
        Joined first = join(finished, "Robo");
        start(finished);
        unlock(finished, 1);
        unlock(finished, 2);
        finish(finished, 3);

        assertThat(rows(first.participantId())).containsExactly("CLOSED", "CLOSED", "CLOSED", "LOCKED", "LOCKED");
        assertThat(currentStage(first.participantId())).isEqualTo(4);
        Map<String, Object> body = snapshot(first);
        assertThat(body.get("stage")).isEqualTo(4);
        assertThat(body.get("attemptsUsed")).isEqualTo(0);

        SessionFixture inLobby = newSession();
        UUID second = join(inLobby, "Robo").participantId();
        cancel(inLobby, 0);
        assertThat(rows(second)).containsExactly("LOCKED", "LOCKED", "LOCKED", "LOCKED", "LOCKED");
        assertThat(currentStage(second)).isEqualTo(1);

        SessionFixture atOne = newSession();
        UUID third = join(atOne, "Robo").participantId();
        start(atOne);
        cancel(atOne, 1);
        assertThat(currentStage(third)).isEqualTo(2);
    }

    @Test
    @DisplayName("A24 completing the open level 4 is 200 and WAITING, level 5 is 409 STAGE_NOT_OPEN, a repeat replays")
    void a24_completeStageFour() throws Exception {
        // red when open() ignores stages above 2: the participant is still at stage 2
        SessionFixture session = newSession();
        Joined joined = join(session, "Robo");
        start(session);
        unlock(session, 1);
        unlock(session, 2);
        unlock(session, 3);
        UUID commandId = UUID.randomUUID();
        String body = completeBody(commandId, stateVersion(joined.participantId()), 4);

        HttpResponse<String> complete = post(COMPLETE, body, joined.token());

        assertThat(complete.statusCode()).as(complete.body()).isEqualTo(200);
        assertThat(participantOf(complete).get("status")).isEqualTo("WAITING");
        assertThat(rows(joined.participantId())).containsExactly("CLOSED", "CLOSED", "CLOSED", "WAITING", "LOCKED");

        HttpResponse<String> next = post(COMPLETE,
                completeBody(UUID.randomUUID(), stateVersion(joined.participantId()), 5), joined.token());

        assertThat(next.statusCode()).as(next.body()).isEqualTo(409);
        assertThat(problemCode(next)).isEqualTo("STAGE_NOT_OPEN");

        HttpResponse<String> repeat = post(COMPLETE, body, joined.token());

        assertThat(repeat.statusCode()).as(repeat.body()).isEqualTo(200);
        assertThat(repeat.headers().firstValue("Idempotent-Replay")).contains("true");
        assertThat(map(repeat.body())).isEqualTo(map(complete.body()));
    }
}
