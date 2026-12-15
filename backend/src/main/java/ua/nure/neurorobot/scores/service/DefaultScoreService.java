package ua.nure.neurorobot.scores.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.scores.dto.LeaderboardView;
import ua.nure.neurorobot.scores.model.BestStageScore;
import ua.nure.neurorobot.scores.model.BestStageScoreId;
import ua.nure.neurorobot.scores.repository.BestStageScoreRepository;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.service.SessionLeaderboardStore;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.sessions.service.SessionQuery;

/** Best attempt bookkeeping, the live and the frozen leaderboard. */
@Service
public class DefaultScoreService implements ScoreService {

    private static final BestScoreUpdate NOTHING = new BestScoreUpdate(false, false, false);
    private static final BigDecimal MAX = new BigDecimal("100");

    private final BestStageScoreRepository bests;
    private final LeaderboardAssembler assembler;
    private final LeaderboardPublisher publisher;
    private final SessionQuery sessions;
    private final SessionLeaderboardStore store;
    private final JsonMapper json;
    private final Clock clock;

    /**
     * @param bests     best rows
     * @param assembler table builder
     * @param publisher debounced publication
     * @param sessions  session state
     * @param store     version counter and final table
     * @param json      application JSON mapper
     * @param clock     application clock
     */
    public DefaultScoreService(BestStageScoreRepository bests, LeaderboardAssembler assembler, LeaderboardPublisher publisher,
            SessionQuery sessions, SessionLeaderboardStore store, JsonMapper json, Clock clock) {
        this.bests = bests;
        this.assembler = assembler;
        this.publisher = publisher;
        this.sessions = sessions;
        this.store = store;
        this.json = json;
        this.clock = clock;
    }

    /**
     * Keeps the better of the stored best and the settled attempt. Only a success is stored; a failure writes
     * nothing. Uses {@code findById} and {@code save} only, so the caller's later change of the attempt stays one
     * UPDATE.
     *
     * @param attempt the settled attempt
     * @return what changed
     * @throws IllegalArgumentException for a stage outside 1..2 or an invalid success
     */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public BestScoreUpdate updateBest(SettledAttempt attempt) {
        if (attempt.stageNo() < 1 || attempt.stageNo() > 2) {
            throw new IllegalArgumentException("Stage must be 1 or 2: " + attempt.stageNo());
        }
        if (!attempt.success()) {
            return NOTHING;
        }
        BigDecimal quality = score(attempt.quality(), "quality");
        BigDecimal speed = score(attempt.speed(), "speed");
        BigDecimal combined = score(attempt.combined(), "combined");
        if (attempt.simulatedTicks() < 1) {
            throw new IllegalArgumentException("simulatedTicks must be at least 1");
        }
        StageBest challenger = new StageBest(attempt.stageNo(), attempt.attemptId(), attempt.attemptNo(), quality, speed,
                combined, attempt.simulatedTicks(), attempt.finishedAt());
        BestStageScoreId id = new BestStageScoreId(attempt.participantId(), attempt.stageNo());
        Optional<BestStageScore> held = bests.findById(id);
        BestScoreUpdate result;
        BestStageScore row;
        if (held.isEmpty()) {
            row = new BestStageScore();
            row.setId(id);
            result = new BestScoreUpdate(true, true, false);
        } else if (BestAttemptRule.beats(challenger, ScoreMapper.toStageBest(held.get()))) {
            row = held.get();
            result = new BestScoreUpdate(false, true, true);
        } else {
            return NOTHING;
        }
        row.setAttemptId(challenger.attemptId());
        row.setAttemptNo(challenger.attemptNo());
        row.setQualityScore(quality);
        row.setSpeedScore(speed);
        row.setCombinedScore(combined);
        row.setSimulatedTicks(challenger.simulatedTicks());
        row.setAchievedAt(challenger.achievedAt());
        row.setUpdatedAt(clock.instant());
        bests.save(row);
        publisher.requestPublication(attempt.sessionId());
        return result;
    }

    /**
     * The frozen table of a finished session, otherwise the live table with the current version. Never writes.
     *
     * @param sessionId session
     * @return the view
     */
    @Override
    @Transactional(readOnly = true)
    public LeaderboardView sessionLeaderboard(UUID sessionId) {
        Optional<String> stored = store.finalLeaderboard(sessionId);
        if (stored.isPresent()) {
            return json.readValue(stored.get(), LeaderboardView.class);
        }
        SessionState state = sessions.state(sessionId);
        long version = store.leaderboardVersion(sessionId);
        return assembler.build(sessionId, version, state.status() == SessionStatus.FINISHED, state.stage());
    }

    /**
     * Builds, stores and announces the final table in the finishing transaction.
     *
     * @param sessionId session being finished
     * @return the frozen table
     */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public LeaderboardView freezeFinal(UUID sessionId) {
        SessionState state = sessions.state(sessionId);
        long version = store.nextLeaderboardVersion(sessionId);
        LeaderboardView view = assembler.build(sessionId, version, true, state.stage());
        store.storeFinalLeaderboard(sessionId, json.writeValueAsString(view));
        publisher.announce(view);
        return view;
    }

    private static BigDecimal score(BigDecimal value, String name) {
        if (value == null) {
            throw new IllegalArgumentException("A success needs " + name);
        }
        BigDecimal scaled = value.setScale(3, RoundingMode.HALF_UP);
        if (scaled.signum() < 0 || scaled.compareTo(MAX) > 0) {
            throw new IllegalArgumentException(name + " must be within 0..100");
        }
        return scaled;
    }
}
