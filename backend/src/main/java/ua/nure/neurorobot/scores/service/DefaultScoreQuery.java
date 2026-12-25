package ua.nure.neurorobot.scores.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.scores.dto.FinalStandingDto;
import ua.nure.neurorobot.scores.dto.LeaderboardView;
import ua.nure.neurorobot.scores.dto.NominationRowDto;
import ua.nure.neurorobot.scores.dto.LeaderboardRowDto;
import ua.nure.neurorobot.scores.dto.PlayerScoresDto;
import ua.nure.neurorobot.scores.dto.StageScoreDto;
import ua.nure.neurorobot.scores.model.BestStageScore;
import ua.nure.neurorobot.scores.repository.BestStageScoreRepository;
import ua.nure.neurorobot.sessions.service.SessionLeaderboardStore;
import ua.nure.neurorobot.sessions.service.SessionLevels;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;

/** Scores of one participant for other modules. */
@Service
@Transactional(readOnly = true)
public class DefaultScoreQuery implements ScoreQuery {

    private final BestStageScoreRepository bests;
    private final ParticipantDirectory directory;
    private final SessionLeaderboardStore store;
    private final JsonMapper json;
    private final SessionQuery sessions;

    /**
     * @param bests     best rows
     * @param directory participants
     * @param store     frozen table
     * @param json      application JSON mapper
     * @param sessions  session state: its levels run divide the mean
     */
    public DefaultScoreQuery(BestStageScoreRepository bests, ParticipantDirectory directory, SessionLeaderboardStore store,
            JsonMapper json, SessionQuery sessions) {
        this.bests = bests;
        this.directory = directory;
        this.store = store;
        this.json = json;
        this.sessions = sessions;
    }

    @Override
    public PlayerScoresDto playerScores(UUID participantId) {
        List<BestStageScore> rows = bests.findByIdParticipantIdOrderByIdStageNoAsc(participantId);
        List<StageScoreDto> stages = new ArrayList<>(rows.size());
        List<StageBest> own = new ArrayList<>(rows.size());
        for (BestStageScore row : rows) {
            stages.add(ScoreMapper.toDto(row));
            own.add(ScoreMapper.toStageBest(row));
        }
        SessionState state = sessions.state(directory.sessionIdOf(participantId));
        var overall = LeaderboardRanking.quality( // SABOTAGE B12
                new Contender(participantId, 0, own, SessionLevels.levelsRun(state.status(), state.stage())));
        return new PlayerScoresDto(stages, overall, finalStanding(participantId));
    }

    @Override
    public List<StageScoreDto> stageScores(UUID participantId) {
        List<StageScoreDto> stages = new ArrayList<>();
        for (BestStageScore row : bests.findByIdParticipantIdOrderByIdStageNoAsc(participantId)) {
            stages.add(ScoreMapper.toDto(row));
        }
        return stages;
    }

    private FinalStandingDto finalStanding(UUID participantId) {
        Optional<String> stored = store.finalLeaderboard(directory.sessionIdOf(participantId));
        if (stored.isEmpty()) {
            return null;
        }
        LeaderboardView table = json.readValue(stored.get(), LeaderboardView.class);
        Integer overall = null;
        for (LeaderboardRowDto row : table.overall()) {
            if (row.participantId().equals(participantId)) {
                overall = row.position();
            }
        }
        if (overall == null) {
            return null;
        }
        return new FinalStandingDto(table.overall().size(), overall, position(table.quality(), participantId),
                position(table.speed(), participantId));
    }

    private static Integer position(List<NominationRowDto> rows, UUID participantId) {
        for (NominationRowDto row : rows) {
            if (row.participantId().equals(participantId)) {
                return row.position();
            }
        }
        return null;
    }
}
