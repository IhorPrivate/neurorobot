package ua.nure.neurorobot.scores.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static ua.nure.neurorobot.scores.service.ScoresTestData.NOW;
import static ua.nure.neurorobot.scores.service.ScoresTestData.d;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.scores.dto.FinalStandingDto;
import ua.nure.neurorobot.scores.dto.PlayerScoresDto;
import ua.nure.neurorobot.scores.dto.StageScoreDto;
import ua.nure.neurorobot.scores.model.BestStageScore;
import ua.nure.neurorobot.scores.repository.BestStageScoreRepository;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.service.SessionLeaderboardStore;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;

/** Rows T18 and T19: the scores of one pupil for the other modules. */
class DefaultScoreQueryTest {

    private final BestStageScoreRepository bests = mock(BestStageScoreRepository.class);
    private final ParticipantDirectory directory = mock(ParticipantDirectory.class);
    private final SessionLeaderboardStore store = mock(SessionLeaderboardStore.class);
    private final JsonMapper json = JsonMapper.builder().build();
    private final SessionQuery sessions = mock(SessionQuery.class);
    private final DefaultScoreQuery query = new DefaultScoreQuery(bests, directory, store, json, sessions);

    private final UUID sessionId = UUID.randomUUID();
    private final UUID participantId = UUID.randomUUID();
    private final UUID attempt1 = UUID.randomUUID();
    private final UUID attempt2 = UUID.randomUUID();

    private void ownRows() {
        when(bests.findByIdParticipantIdOrderByIdStageNoAsc(participantId)).thenReturn(List.of(
                ScoresTestData.row(participantId, 1, attempt1, 2, "90.000", "70.000", "80.000", 14, NOW),
                ScoresTestData.row(participantId, 2, attempt2, 1, "60.000", "50.000", "55.001", 30, NOW)));
        when(directory.sessionIdOf(participantId)).thenReturn(sessionId);
        when(sessions.state(sessionId)).thenReturn(new SessionState(SessionStatus.ACTIVE, 2, false, 1));
    }

    @Test
    @DisplayName("T18 stageScores: one DTO per best row in stage order, from the same attempt; none gives an empty list")
    void stageScores_oneDtoPerBestRow_inStageOrder() {
        // red when the rows are read without the stage order (the ordered finder is the only one stubbed)
        ownRows();

        List<StageScoreDto> stages = query.stageScores(participantId);

        assertThat(stages).containsExactly(
                new StageScoreDto(1, attempt1, 2, d("90.000"), d("70.000"), d("80.000"), 14),
                new StageScoreDto(2, attempt2, 1, d("60.000"), d("50.000"), d("55.001"), 30));
        assertThat(query.stageScores(UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName("T19 B12 playerScores: stages and overall; finalStanding null without a stored table; with one the count and the own places, null in a nomination without the pupil")
    void playerScores_stagesOverallAndFinalStanding() {
        // red when the standing is computed from a live table (it would not be null before the finish)
        ownRows();
        when(store.finalLeaderboard(sessionId)).thenReturn(Optional.empty());

        PlayerScoresDto before = query.playerScores(participantId);

        assertThat(before.stages()).hasSize(2);
        assertThat(before.stages().get(1).combined()).isEqualTo(d("55.001"));
        assertThat(before.overallScore()).isEqualTo(d("67.501"));
        assertThat(before.finalStanding()).isNull();

        UUID other = UUID.randomUUID();
        UUID third = UUID.randomUUID();
        UUID fourth = UUID.randomUUID();
        String stored = json.writeValueAsString(ScoresTestData.view(sessionId, 7, true, 3, List.of(
                ScoresTestData.overallRow(1, other, "Bo", 3, "90.000"),
                ScoresTestData.overallRow(2, participantId, "Ann", 3, "67.501"),
                ScoresTestData.overallRow(2, third, "Cy", 3, "67.501"),
                ScoresTestData.overallRow(4, fourth, "Di", 3, "0.000")),
                List.of(ScoresTestData.nominationRow(1, participantId, "Ann", "75.000"), ScoresTestData.nominationRow(2, other, "Bo", "70.000")),
                List.of(ScoresTestData.nominationRow(1, other, "Bo", "70.000"))));
        when(store.finalLeaderboard(sessionId)).thenReturn(Optional.of(stored));

        FinalStandingDto after = query.playerScores(participantId).finalStanding();

        assertThat(after).isEqualTo(new FinalStandingDto(4, 2, 1, null));

        String withoutPupil = json.writeValueAsString(ScoresTestData.view(sessionId, 7, true, 3,
                List.of(ScoresTestData.overallRow(1, other, "Bo", 3, "90.000")), List.of(), List.of()));
        when(store.finalLeaderboard(sessionId)).thenReturn(Optional.of(withoutPupil));
        assertThat(query.playerScores(participantId).finalStanding()).as("a pupil who is not in the frozen table").isNull();
    }

    /** The own overall score in a session of the given status and stage. */
    private BigDecimal overallAt(SessionStatus status, int stage) {
        when(sessions.state(sessionId)).thenReturn(new SessionState(status, stage, false, 1));
        return query.playerScores(participantId).overallScore();
    }

    // red when: the pupil is ranked with the constant 2 as the levels run
    @Test
    @DisplayName("B13 T19b the own overall score uses the levels run of the session")
    void B13_playerScores_overallUsesTheLevelsRun() {
        when(directory.sessionIdOf(participantId)).thenReturn(sessionId);
        when(bests.findByIdParticipantIdOrderByIdStageNoAsc(participantId)).thenReturn(List.of(
                ScoresTestData.row(participantId, 1, attempt1, 1, "80.000", "80.000", "80.000", 14, NOW)));

        assertThat(overallAt(SessionStatus.ACTIVE, 1)).isEqualTo(d("80.000"));
        assertThat(overallAt(SessionStatus.FINISHED, 2)).isEqualTo(d("80.000"));
        assertThat(overallAt(SessionStatus.ACTIVE, 2)).isEqualTo(d("40.000"));
        assertThat(overallAt(SessionStatus.LOBBY, 0)).isEqualTo(d("0.000"));

        List<BestStageScore> five = new ArrayList<>();
        String[] values = {"100.000", "90.000", "80.000", "70.000", "60.000"};
        for (int i = 0; i < values.length; i++) {
            five.add(ScoresTestData.row(participantId, i + 1, UUID.randomUUID(), 1, values[i], values[i], values[i], 14, NOW));
        }
        when(bests.findByIdParticipantIdOrderByIdStageNoAsc(participantId)).thenReturn(five);
        assertThat(overallAt(SessionStatus.FINISHED, 6)).isEqualTo(d("80.000"));
    }
}
