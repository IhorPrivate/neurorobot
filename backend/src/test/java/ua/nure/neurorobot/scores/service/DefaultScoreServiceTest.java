package ua.nure.neurorobot.scores.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static ua.nure.neurorobot.scores.service.ScoresTestData.NOW;
import static ua.nure.neurorobot.scores.service.ScoresTestData.d;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.scores.dto.LeaderboardView;
import ua.nure.neurorobot.scores.model.BestStageScore;
import ua.nure.neurorobot.scores.model.BestStageScoreId;
import ua.nure.neurorobot.scores.repository.BestStageScoreRepository;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.service.SessionLeaderboardStore;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;

/** Rows T11 to T17: the best row of a stage and the live and frozen tables. */
class DefaultScoreServiceTest {

    private static final Instant FINISHED = Instant.parse("2026-12-14T11:59:00Z");

    private final BestStageScoreRepository bests = mock(BestStageScoreRepository.class);
    private final LeaderboardAssembler assembler = mock(LeaderboardAssembler.class);
    private final LeaderboardPublisher publisher = mock(LeaderboardPublisher.class);
    private final SessionQuery sessions = mock(SessionQuery.class);
    private final SessionLeaderboardStore store = mock(SessionLeaderboardStore.class);
    private final JsonMapper json = JsonMapper.builder().build();
    private final DefaultScoreService service = new DefaultScoreService(bests, assembler, publisher, sessions, store, json,
            Clock.fixed(NOW, ZoneOffset.UTC));

    private final UUID sessionId = UUID.randomUUID();
    private final UUID participantId = UUID.randomUUID();

    private SettledAttempt success(UUID attemptId, int stage, int attemptNo, String quality, String speed, String combined, int ticks) {
        return new SettledAttempt(sessionId, participantId, attemptId, stage, attemptNo, true, d(quality), d(speed), d(combined),
                ticks, FINISHED);
    }

    private BestStageScore held(UUID attemptId, int attemptNo, String quality, String speed, String combined, int ticks) {
        return ScoresTestData.row(participantId, 1, attemptId, attemptNo, quality, speed, combined, ticks, NOW.minusSeconds(600));
    }

    private BestStageScore saved() {
        ArgumentCaptor<BestStageScore> row = ArgumentCaptor.forClass(BestStageScore.class);
        verify(bests).save(row.capture());
        return row.getValue();
    }

    @Test
    @DisplayName("T11 a FAILURE gives (false, false, false), writes no row and requests no publication")
    void updateBest_failure_writesNothing() {
        // red when a failure saves a row (a zero best would block a later better success from being "first")
        SettledAttempt failure = new SettledAttempt(sessionId, participantId, UUID.randomUUID(), 1, 1, false, null, null,
                d("0.000"), 40, FINISHED);

        BestScoreUpdate update = service.updateBest(failure);

        assertThat(update).isEqualTo(new BestScoreUpdate(false, false, false));
        verify(bests, never()).save(any());
        verifyNoInteractions(publisher);
    }

    @Test
    @DisplayName("T12 the first SUCCESS of a stage inserts a row with every field, gives (true, true, false) and requests one publication")
    void updateBest_firstSuccess_insertsTheRow() {
        // red when firstSuccessOfStage is returned false for a first success
        UUID attemptId = UUID.randomUUID();
        when(bests.findById(new BestStageScoreId(participantId, 1))).thenReturn(Optional.empty());

        BestScoreUpdate update = service.updateBest(success(attemptId, 1, 2, "91.250", "70.500", "80.875", 14));

        assertThat(update).isEqualTo(new BestScoreUpdate(true, true, false));
        BestStageScore row = saved();
        assertThat(row.getId()).isEqualTo(new BestStageScoreId(participantId, 1));
        assertThat(row.getAttemptId()).isEqualTo(attemptId);
        assertThat(row.getAttemptNo()).isEqualTo(2);
        assertThat(row.getQualityScore()).isEqualTo(d("91.250"));
        assertThat(row.getSpeedScore()).isEqualTo(d("70.500"));
        assertThat(row.getCombinedScore()).isEqualTo(d("80.875"));
        assertThat(row.getSimulatedTicks()).isEqualTo(14);
        assertThat(row.getAchievedAt()).isEqualTo(FINISHED);
        assertThat(row.getUpdatedAt()).isEqualTo(NOW);
        verify(publisher, times(1)).requestPublication(sessionId);
    }

    @Test
    @DisplayName("T13 a better later SUCCESS replaces every column of the row, gives (false, true, true) and requests one publication")
    void updateBest_betterSuccess_replacesTheWholeRow() {
        // red when only the combined score is updated (quality, speed, ticks and the attempt would mix two attempts)
        BestStageScore row = held(UUID.randomUUID(), 1, "60.000", "90.000", "75.000", 30);
        when(bests.findById(new BestStageScoreId(participantId, 1))).thenReturn(Optional.of(row));
        UUID betterId = UUID.randomUUID();

        BestScoreUpdate update = service.updateBest(success(betterId, 1, 3, "95.000", "65.000", "80.000", 22));

        assertThat(update).isEqualTo(new BestScoreUpdate(false, true, true));
        assertThat(saved()).isSameAs(row);
        assertThat(row.getAttemptId()).isEqualTo(betterId);
        assertThat(row.getAttemptNo()).isEqualTo(3);
        assertThat(row.getQualityScore()).isEqualTo(d("95.000"));
        assertThat(row.getSpeedScore()).isEqualTo(d("65.000"));
        assertThat(row.getCombinedScore()).isEqualTo(d("80.000"));
        assertThat(row.getSimulatedTicks()).isEqualTo(22);
        assertThat(row.getAchievedAt()).isEqualTo(FINISHED);
        assertThat(row.getUpdatedAt()).isEqualTo(NOW);
        verify(publisher, times(1)).requestPublication(sessionId);
    }

    @Test
    @DisplayName("T14 a lower SUCCESS and an equal later one write nothing, give (false, false, false) and request nothing")
    void updateBest_notBetter_writesNothing() {
        // red when the rule compares combined with >= (an equal combined with a lower quality would replace the row)
        UUID heldId = UUID.randomUUID();
        BestStageScore row = held(heldId, 1, "90.000", "70.000", "80.000", 20);
        when(bests.findById(new BestStageScoreId(participantId, 1))).thenReturn(Optional.of(row));
        BestScoreUpdate nothing = new BestScoreUpdate(false, false, false);

        assertThat(service.updateBest(success(UUID.randomUUID(), 1, 2, "100.000", "100.000", "79.999", 5))).isEqualTo(nothing);
        assertThat(service.updateBest(success(UUID.randomUUID(), 1, 2, "89.999", "99.000", "80.000", 5))).isEqualTo(nothing);
        assertThat(service.updateBest(success(UUID.randomUUID(), 1, 2, "90.000", "70.000", "80.000", 20))).isEqualTo(nothing);

        verify(bests, never()).save(any());
        verifyNoInteractions(publisher);
        assertThat(row.getAttemptId()).isEqualTo(heldId);
    }

    @Test
    @DisplayName("T15 B11 a SUCCESS without quality, speed or combined, on stage 0, above 100, below 0 or with 0 ticks: IllegalArgumentException and no write; stage 5 is stored")
    void updateBest_invalidSuccess_isRejected() {
        // red when the range check of the scores is removed (100.001 would be stored), or a stage above 2 is refused
        UUID id = UUID.randomUUID();
        List<SettledAttempt> bad = List.of(
                new SettledAttempt(sessionId, participantId, id, 1, 1, true, null, d("50"), d("50"), 9, FINISHED),
                new SettledAttempt(sessionId, participantId, id, 1, 1, true, d("50"), null, d("50"), 9, FINISHED),
                new SettledAttempt(sessionId, participantId, id, 1, 1, true, d("50"), d("50"), null, 9, FINISHED),
                success(id, 0, 1, "50.000", "50.000", "50.000", 9),
                success(id, 1, 1, "50.000", "50.000", "100.001", 9),
                success(id, 1, 1, "100.001", "50.000", "50.000", 9),
                success(id, 1, 1, "50.000", "100.001", "50.000", 9),
                success(id, 1, 1, "-0.001", "50.000", "50.000", 9),
                success(id, 1, 1, "50.000", "50.000", "50.000", 0));
        for (SettledAttempt attempt : bad) {
            assertThatThrownBy(() -> service.updateBest(attempt)).as(attempt.toString()).isInstanceOf(IllegalArgumentException.class);
        }
        SettledAttempt failureOnStageZero = new SettledAttempt(sessionId, participantId, id, 0, 1, false, null, null, null, 9, FINISHED);
        assertThatThrownBy(() -> service.updateBest(failureOnStageZero)).isInstanceOf(IllegalArgumentException.class);

        verify(bests, never()).save(any());
        verifyNoInteractions(publisher);

        assertThat(service.updateBest(success(id, 5, 1, "50.000", "50.000", "50.000", 9)))
                .isEqualTo(new BestScoreUpdate(true, true, false));
        assertThat(saved().getId()).isEqualTo(new BestStageScoreId(participantId, 5));
    }

    @Test
    @DisplayName("T16 sessionLeaderboard: the stored final JSON unchanged; otherwise a live table with the stored version, no increment; an unknown session is SESSION_NOT_FOUND")
    void sessionLeaderboard_finalOrLive() {
        // red when a live table is built although a final one is stored (the returned view would be the assembler's)
        UUID id = UUID.randomUUID();
        LeaderboardView frozen = ScoresTestData.view(id, 9, true, 3, List.of(ScoresTestData.overallRow(1, participantId, "Ann", 3, "88.000")),
                List.of(), List.of());
        when(store.finalLeaderboard(id)).thenReturn(Optional.of(json.writeValueAsString(frozen)));
        when(assembler.build(any(), anyLong(), anyBoolean(), any(SessionState.class))).thenAnswer(invocation -> {
            UUID built = invocation.getArgument(0);
            long version = invocation.getArgument(1);
            boolean finalTable = invocation.getArgument(2);
            int stage = ((SessionState) invocation.getArgument(3)).stage();
            return ScoresTestData.view(built, version, finalTable, stage, List.of(), List.of(), List.of());
        });

        LeaderboardView returned = service.sessionLeaderboard(id);

        assertThat(returned).isEqualTo(frozen);
        assertThat(returned.finalTable()).isTrue();
        assertThat(returned.version()).isEqualTo(9L);

        UUID live = UUID.randomUUID();
        when(store.finalLeaderboard(live)).thenReturn(Optional.empty());
        when(sessions.state(live)).thenReturn(new SessionState(SessionStatus.ACTIVE, 2, false, 4));
        when(store.leaderboardVersion(live)).thenReturn(5L);

        LeaderboardView liveView = service.sessionLeaderboard(live);

        assertThat(liveView.sessionId()).isEqualTo(live);
        assertThat(liveView.version()).isEqualTo(5L);
        assertThat(liveView.stage()).isEqualTo(2);
        assertThat(liveView.finalTable()).isFalse();
        assertThat(liveView.preliminary()).isTrue();
        verify(store, never()).nextLeaderboardVersion(any());

        UUID closed = UUID.randomUUID();
        when(store.finalLeaderboard(closed)).thenReturn(Optional.empty());
        when(sessions.state(closed)).thenReturn(new SessionState(SessionStatus.FINISHED, 3, false, 9));
        when(store.leaderboardVersion(closed)).thenReturn(12L);
        assertThat(service.sessionLeaderboard(closed).finalTable()).as("a FINISHED session is built as final").isTrue();

        UUID unknown = UUID.randomUUID();
        when(store.finalLeaderboard(unknown)).thenReturn(Optional.empty());
        when(sessions.state(unknown)).thenThrow(new ApiException(ProblemCode.SESSION_NOT_FOUND, "Session not found."));
        assertThatThrownBy(() -> service.sessionLeaderboard(unknown)).isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).code()).isEqualTo(ProblemCode.SESSION_NOT_FOUND);
    }

    @Test
    @DisplayName("T17 freezeFinal takes the next version, builds the final table, stores exactly its JSON, then announces it; a store failure announces nothing")
    void freezeFinal_buildsStoresThenAnnounces() {
        // red when the table is announced before it is stored (the order check fails) or a failed store still announces
        UUID id = UUID.randomUUID();
        when(sessions.state(id)).thenReturn(new SessionState(SessionStatus.FINISHED, 3, false, 8));
        when(store.nextLeaderboardVersion(id)).thenReturn(8L);
        LeaderboardView table = ScoresTestData.view(id, 8, true, 3, List.of(ScoresTestData.overallRow(1, participantId, "Ann", 3, "88.000")),
                List.of(ScoresTestData.nominationRow(1, participantId, "Ann", "90.000")), List.of());
        when(assembler.build(id, 8L, true, new SessionState(SessionStatus.FINISHED, 3, false, 8))).thenReturn(table);

        LeaderboardView returned = service.freezeFinal(id);

        assertThat(returned).isSameAs(table);
        assertThat(table.finalTable()).isTrue();
        assertThat(table.preliminary()).isFalse();
        InOrder order = inOrder(store, publisher);
        order.verify(store).nextLeaderboardVersion(id);
        ArgumentCaptor<String> stored = ArgumentCaptor.forClass(String.class);
        order.verify(store).storeFinalLeaderboard(eq(id), stored.capture());
        order.verify(publisher).announce(table);
        assertThat(stored.getValue()).isEqualTo(json.writeValueAsString(table));
        assertThat(json.readTree(stored.getValue()).path("final").asBoolean()).isTrue();
        assertThat(json.readValue(stored.getValue(), LeaderboardView.class)).isEqualTo(table);

        UUID failing = UUID.randomUUID();
        when(sessions.state(failing)).thenReturn(new SessionState(SessionStatus.FINISHED, 3, false, 8));
        when(store.nextLeaderboardVersion(failing)).thenReturn(1L);
        when(assembler.build(failing, 1L, true, new SessionState(SessionStatus.FINISHED, 3, false, 8))).thenReturn(ScoresTestData.view(failing, 1, true, 3, List.of(), List.of(), List.of()));
        org.mockito.Mockito.doThrow(new IllegalStateException("stored once")).when(store).storeFinalLeaderboard(eq(failing), any());

        assertThatThrownBy(() -> service.freezeFinal(failing)).isInstanceOf(IllegalStateException.class);
        verify(publisher, never()).announce(org.mockito.ArgumentMatchers.argThat(view -> failing.equals(view.sessionId())));
    }
}
