package ua.nure.neurorobot.scores.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static ua.nure.neurorobot.scores.service.ScoresTestData.NOW;
import static ua.nure.neurorobot.scores.service.ScoresTestData.d;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.participants.dto.AvatarDto;
import ua.nure.neurorobot.participants.dto.ParticipantDto;
import ua.nure.neurorobot.participants.dto.ParticipantStatus;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.realtime.dto.EventEnvelope;
import ua.nure.neurorobot.scores.dto.LeaderboardRowDto;
import ua.nure.neurorobot.scores.dto.LeaderboardView;
import ua.nure.neurorobot.scores.dto.NominationRowDto;
import ua.nure.neurorobot.scores.dto.StageScoreDto;
import ua.nure.neurorobot.scores.model.BestStageScore;
import ua.nure.neurorobot.scores.repository.BestStageScoreRepository;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.service.ParticipantActivity;
import ua.nure.neurorobot.sessions.service.SessionState;

/** Rows T23 and T28: the three tables of a session and the size of the frame. */
class LeaderboardAssemblerTest {

    private final ParticipantDirectory directory = mock(ParticipantDirectory.class);
    private final BestStageScoreRepository bests = mock(BestStageScoreRepository.class);
    private final LeaderboardAssembler assembler = new LeaderboardAssembler(directory, bests, Clock.fixed(NOW, ZoneOffset.UTC));

    private final UUID sessionId = UUID.randomUUID();

    /** The context of a pupil: the session stage differs from the pupil's own stage, so that a mix-up shows. */
    private void context(UUID participantId, int pupilStage) {
        when(directory.context(participantId)).thenReturn(new PlayerContext(participantId, sessionId,
                new SessionState(SessionStatus.ACTIVE, 1, false, 3),
                new ParticipantActivity(pupilStage, StageStatus.OPEN, 1, 3, false, false, true, true), "robotics", "1.0.0",
                UUID.randomUUID(), 100, 1L, 2L));
    }

    private static SessionState state(SessionStatus status, int stage) {
        return new SessionState(status, stage, false, 3);
    }

    @Test
    @DisplayName("T23 B08 the assembler lists rows in place order with alias, robot, avatar, the pupil's own stage, completed stages, overall and stage scores; nominations; generatedAt from the clock; one repository call")
    void build_rowsNominationsAndOneRead() {
        // red when currentStage is taken from the session (1) instead of the pupil's context (2, 3, 1)
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        UUID e = UUID.randomUUID();
        UUID a1 = UUID.randomUUID();
        UUID a2 = UUID.randomUUID();
        UUID b1 = UUID.randomUUID();
        when(directory.listBySession(sessionId)).thenReturn(List.of(ScoresTestData.person(c, "Cy"), ScoresTestData.person(a, "Ann"),
                ScoresTestData.person(b, "Bo"), ScoresTestData.person(e, "Eve")));
        context(a, 2);
        context(b, 3);
        context(c, 1);
        context(e, 1);
        Instant t1 = NOW.minusSeconds(300);
        Instant t2 = NOW.minusSeconds(100);
        when(bests.findByIdParticipantIdIn(anyCollection())).thenReturn(List.of(
                ScoresTestData.row(b, 1, b1, 1, "60.000", "40.000", "50.000", 20, t1),
                ScoresTestData.row(a, 2, a2, 2, "70.000", "50.000", "60.000", 30, t2),
                ScoresTestData.row(a, 1, a1, 1, "90.000", "70.000", "80.000", 14, t1)));

        LeaderboardView view = assembler.build(sessionId, 7, false, state(SessionStatus.ACTIVE, 2));

        assertThat(view.sessionId()).isEqualTo(sessionId);
        assertThat(view.version()).isEqualTo(7L);
        assertThat(view.finalTable()).isFalse();
        assertThat(view.preliminary()).isTrue();
        assertThat(view.stage()).isEqualTo(2);
        assertThat(view.generatedAt()).isEqualTo(NOW);

        assertThat(view.overall()).extracting(LeaderboardRowDto::participantId).containsExactly(a, b, c, e);
        assertThat(view.overall()).extracting(LeaderboardRowDto::position).containsExactly(1, 2, 3, 3);
        LeaderboardRowDto first = view.overall().get(0);
        assertThat(first.alias()).isEqualTo("Ann");
        assertThat(first.robotName()).isEqualTo("Bolt Ann");
        assertThat(first.avatar()).isEqualTo(ScoresTestData.AVATAR);
        assertThat(first.currentStage()).isEqualTo(2);
        assertThat(first.completedStages()).isEqualTo(2);
        assertThat(first.overallScore()).isEqualTo(d("70.000"));
        assertThat(first.stageScores()).containsExactly(
                new StageScoreDto(1, a1, 1, d("90.000"), d("70.000"), d("80.000"), 14),
                new StageScoreDto(2, a2, 2, d("70.000"), d("50.000"), d("60.000"), 30));
        LeaderboardRowDto second = view.overall().get(1);
        assertThat(second.currentStage()).isEqualTo(3);
        assertThat(second.completedStages()).isEqualTo(1);
        assertThat(second.overallScore()).isEqualTo(d("25.000"));
        assertThat(second.stageScores()).hasSize(1);
        LeaderboardRowDto none = view.overall().get(2);
        assertThat(none.currentStage()).isEqualTo(1);
        assertThat(none.completedStages()).isZero();
        assertThat(none.overallScore()).isEqualTo(d("0.000"));
        assertThat(none.stageScores()).isEmpty();

        assertThat(view.quality()).extracting(NominationRowDto::participantId).containsExactly(a, b);
        assertThat(view.quality()).extracting(NominationRowDto::value).containsExactly(d("80.000"), d("30.000"));
        assertThat(view.speed()).extracting(NominationRowDto::participantId).containsExactly(a, b);
        assertThat(view.speed()).extracting(NominationRowDto::value).containsExactly(d("60.000"), d("20.000"));
        assertThat(view.quality().get(0).alias()).isEqualTo("Ann");
        assertThat(view.quality().get(0).robotName()).isEqualTo("Bolt Ann");
        assertThat(view.quality().get(0).avatar()).isEqualTo(ScoresTestData.AVATAR);
        assertThat(view.quality().get(1).position()).isEqualTo(2);

        ArgumentCaptor<Collection<UUID>> asked = ArgumentCaptor.captor();
        verify(bests, times(1)).findByIdParticipantIdIn(asked.capture());
        assertThat(asked.getValue()).containsExactlyInAnyOrder(a, b, c, e);
        verify(bests, never()).findAll();

        UUID empty = UUID.randomUUID();
        when(directory.listBySession(empty)).thenReturn(List.of());
        LeaderboardView nobody = assembler.build(empty, 0, true, state(SessionStatus.FINISHED, 3));
        assertThat(nobody.overall()).isEmpty();
        assertThat(nobody.quality()).isEmpty();
        assertThat(nobody.speed()).isEmpty();
        assertThat(nobody.finalTable()).isTrue();
        assertThat(nobody.preliminary()).isFalse();
        verify(bests, times(1)).findByIdParticipantIdIn(anyCollection());
    }

    @Test
    @DisplayName("T28 a table of 40 pupils with 20-character names and both stages, serialised by the JSON mapper, is below 64 KiB")
    void build_fortyPupils_frameIsBelow64KiB() {
        // red when the assembler adds every row twice (the frame passes 64 KiB and the row counts are 80)
        List<ParticipantDto> people = new ArrayList<>();
        List<BestStageScore> rows = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            UUID id = UUID.randomUUID();
            String alias = String.format("Pupil%02d-abcdefghijkl", i);
            people.add(ScoresTestData.person(id, alias));
            context(id, 2);
            String combined = String.format("%d.%03d", 90 - i, i);
            rows.add(ScoresTestData.row(id, 1, UUID.randomUUID(), 1, combined, combined, combined, 20 + i, NOW.minusSeconds(i)));
            rows.add(ScoresTestData.row(id, 2, UUID.randomUUID(), 2, combined, combined, combined, 30 + i, NOW.minusSeconds(i)));
        }
        when(directory.listBySession(sessionId)).thenReturn(people);
        when(bests.findByIdParticipantIdIn(anyCollection())).thenReturn(rows);

        LeaderboardView view = assembler.build(sessionId, 1234567, false, state(SessionStatus.ACTIVE, 2));

        assertThat(view.overall()).hasSize(40);
        assertThat(view.quality()).hasSize(40);
        assertThat(view.speed()).hasSize(40);
        byte[] frame = JsonMapper.builder().build().writeValueAsBytes(view);
        assertThat(frame.length).isLessThan(64 * 1024);
    }

    /** A stored best with one value for quality, speed and combined. */
    private static BestStageScore level(UUID participantId, int stage, String value) {
        return ScoresTestData.row(participantId, stage, UUID.randomUUID(), 1, value, value, value, 10, NOW);
    }

    private LeaderboardView built(boolean finalTable, SessionStatus status, int stage) {
        LeaderboardView view = assembler.build(sessionId, 1, finalTable, state(status, stage));
        assertThat(view.stage()).isEqualTo(stage);
        return view;
    }

    // red when: the levels run are the stage of the session whatever its status
    @Test
    @DisplayName("B09 the levels run follow the status of the session, for preliminary and final tables")
    void B09_build_levelsRunByStatus() {
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        when(directory.listBySession(sessionId))
                .thenReturn(List.of(ScoresTestData.person(a, "Ann"), ScoresTestData.person(b, "Bo")));
        context(a, 1);
        context(b, 1);
        when(bests.findByIdParticipantIdIn(anyCollection())).thenReturn(List.of(level(a, 1, "80.000"), level(b, 1, "50.000")));

        assertThat(built(false, SessionStatus.ACTIVE, 1).overall()).extracting(LeaderboardRowDto::overallScore)
                .containsExactly(d("80.000"), d("50.000"));
        LeaderboardView finished = built(true, SessionStatus.FINISHED, 2);
        assertThat(finished.finalTable()).isTrue();
        assertThat(finished.overall()).extracting(LeaderboardRowDto::overallScore).containsExactly(d("80.000"), d("50.000"));
        assertThat(built(false, SessionStatus.ACTIVE, 2).overall()).extracting(LeaderboardRowDto::overallScore)
                .containsExactly(d("40.000"), d("25.000"));

        when(bests.findByIdParticipantIdIn(anyCollection()))
                .thenReturn(List.of(level(a, 1, "80.000"), level(a, 2, "60.000"), level(b, 1, "50.000")));
        assertThat(built(true, SessionStatus.FINISHED, 3).overall().get(0).overallScore()).isEqualTo(d("70.000"));
        assertThat(built(false, SessionStatus.CANCELLED, 2).overall().get(0).overallScore()).isEqualTo(d("70.000"));
        assertThat(built(false, SessionStatus.LOBBY, 0).overall()).extracting(LeaderboardRowDto::overallScore)
                .containsExactly(d("0.000"), d("0.000"));

        when(bests.findByIdParticipantIdIn(anyCollection())).thenReturn(List.of(level(a, 1, "100.000"), level(a, 2, "90.000"),
                level(a, 3, "80.000"), level(a, 4, "70.000"), level(a, 5, "60.000")));
        assertThat(built(true, SessionStatus.FINISHED, 6).overall().get(0).overallScore()).isEqualTo(d("80.000"));
    }

    // red when: every stage score is added twice to a row
    @Test
    @DisplayName("B10 T28b the frame of 40 pupils with 3-byte names and five levels fits the send buffer of a socket")
    void B10_build_fortyPupilsFiveLevels_frameFitsTheSendBuffer() {
        List<ParticipantDto> people = new ArrayList<>();
        List<BestStageScore> rows = new ArrayList<>();
        AvatarDto avatar = new AvatarDto("VIOLET", "VISOR", "STRIPES");
        for (int i = 0; i < 40; i++) {
            UUID id = UUID.randomUUID();
            String name = "\u4E2D".repeat(18) + String.format("%02d", i);
            people.add(new ParticipantDto(id, name, name, avatar, ParticipantStatus.PLAYING, true, NOW, NOW));
            context(id, 5);
            for (int stage = 1; stage <= 5; stage++) {
                rows.add(ScoresTestData.row(id, stage, UUID.randomUUID(), 1, "100.000", "100.000", "100.000", 100, NOW));
            }
        }
        when(directory.listBySession(sessionId)).thenReturn(people);
        when(bests.findByIdParticipantIdIn(anyCollection())).thenReturn(rows);

        LeaderboardView view = assembler.build(sessionId, 1234567, false, state(SessionStatus.ACTIVE, 5));

        assertThat(view.overall()).hasSize(40).allSatisfy(row -> assertThat(row.stageScores()).hasSize(5));
        byte[] frame = JsonMapper.builder().build().writeValueAsBytes(
                new EventEnvelope<>(UUID.randomUUID(), "leaderboard.updated", NOW, 1234567L, view));
        // Spring's default send-buffer size limit of the WebSocket transport, not set in StompConfig
        int sendBufferSizeLimit = 512 * 1024;
        assertThat(frame.length).isGreaterThan(60_000).isLessThan(sendBufferSizeLimit);
    }
}
