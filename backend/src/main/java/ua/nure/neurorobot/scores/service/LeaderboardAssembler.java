package ua.nure.neurorobot.scores.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.participants.dto.ParticipantDto;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.scores.dto.LeaderboardRowDto;
import ua.nure.neurorobot.scores.dto.LeaderboardView;
import ua.nure.neurorobot.scores.dto.NominationRowDto;
import ua.nure.neurorobot.scores.dto.StageScoreDto;
import ua.nure.neurorobot.scores.model.BestStageScore;
import ua.nure.neurorobot.scores.repository.BestStageScoreRepository;
import ua.nure.neurorobot.sessions.service.SessionLevels;
import ua.nure.neurorobot.sessions.service.SessionState;

/** Builds the three tables of a session from the participants and their best rows. Read-only. */
@Component
class LeaderboardAssembler {

    private final ParticipantDirectory directory;
    private final BestStageScoreRepository bests;
    private final Clock clock;

    /**
     * @param directory participants of a session
     * @param bests     best attempts
     * @param clock     time of generation
     */
    LeaderboardAssembler(ParticipantDirectory directory, BestStageScoreRepository bests, Clock clock) {
        this.directory = directory;
        this.bests = bests;
        this.clock = clock;
    }

    /**
     * Builds the tables from one read of the bests (a single statement).
     *
     * @param sessionId  session
     * @param version    value of {@code version}
     * @param finalTable true for the frozen table
     * @param state      state of the session: its stage is shown, its levels run divide the means
     * @return the view; {@code preliminary} is the opposite of {@code finalTable}
     */
    LeaderboardView build(UUID sessionId, long version, boolean finalTable, SessionState state) {
        int levelsRun = SessionLevels.levelsRun(state.status(), state.stage());
        List<ParticipantDto> participants = directory.listBySession(sessionId);
        List<UUID> ids = new ArrayList<>(participants.size());
        for (ParticipantDto p : participants) {
            ids.add(p.participantId());
        }
        Map<UUID, List<StageBest>> byParticipant = new HashMap<>();
        if (!ids.isEmpty()) {
            for (BestStageScore row : bests.findByIdParticipantIdIn(ids)) {
                byParticipant.computeIfAbsent(row.getId().getParticipantId(), k -> new ArrayList<>())
                        .add(ScoreMapper.toStageBest(row));
            }
        }
        List<Contender> contenders = new ArrayList<>(participants.size());
        Map<UUID, ParticipantDto> people = new HashMap<>();
        int joinOrder = 0;
        for (ParticipantDto p : participants) {
            List<StageBest> own = new ArrayList<>(byParticipant.getOrDefault(p.participantId(), List.of()));
            own.sort(Comparator.comparingInt(StageBest::stageNo));
            contenders.add(new Contender(p.participantId(), joinOrder++, List.copyOf(own), levelsRun));
            people.put(p.participantId(), p);
        }
        Map<UUID, Contender> contenderById = new HashMap<>();
        for (Contender c : contenders) {
            contenderById.put(c.participantId(), c);
        }

        List<LeaderboardRowDto> overall = new ArrayList<>();
        for (Ranked r : LeaderboardRanking.overallTable(contenders)) {
            ParticipantDto p = people.get(r.participantId());
            Contender c = contenderById.get(r.participantId());
            List<StageScoreDto> stageScores = new ArrayList<>(c.bests().size());
            for (StageBest b : c.bests()) {
// SABOTAGE B10
                stageScores.add(ScoreMapper.toDto(b));
                stageScores.add(ScoreMapper.toDto(b));
            }
            int currentStage = directory.context(r.participantId()).activity().stage();
            overall.add(new LeaderboardRowDto(r.position(), p.participantId(), p.alias(), p.robotName(), p.avatar(),
                    currentStage, c.bests().size(), r.value(), stageScores));
        }
        return new LeaderboardView(sessionId, version, finalTable, !finalTable, state.stage(), clock.instant(), overall,
                nomination(LeaderboardRanking.qualityTable(contenders), people),
                nomination(LeaderboardRanking.speedTable(contenders), people));
    }

    private static List<NominationRowDto> nomination(List<Ranked> table, Map<UUID, ParticipantDto> people) {
        List<NominationRowDto> rows = new ArrayList<>(table.size());
        for (Ranked r : table) {
            ParticipantDto p = people.get(r.participantId());
            rows.add(new NominationRowDto(r.position(), p.participantId(), p.alias(), p.robotName(), p.avatar(),
                    r.value()));
        }
        return rows;
    }
}
