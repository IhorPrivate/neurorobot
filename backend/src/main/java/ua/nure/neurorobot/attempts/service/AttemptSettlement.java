package ua.nure.neurorobot.attempts.service;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.attempts.dto.AttemptEndReason;
import ua.nure.neurorobot.attempts.dto.AttemptFinishedData;
import ua.nure.neurorobot.attempts.dto.AttemptStatus;
import ua.nure.neurorobot.attempts.dto.AttemptStepDto;
import ua.nure.neurorobot.attempts.model.Attempt;
import ua.nure.neurorobot.attempts.model.AttemptStep;
import ua.nure.neurorobot.attempts.repository.AttemptRepository;
import ua.nure.neurorobot.events.api.AttemptFinished;
import ua.nure.neurorobot.participants.dto.StageProgressDto;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.participants.service.ParticipantStateService;
import ua.nure.neurorobot.scores.service.BestScoreUpdate;
import ua.nure.neurorobot.scores.service.SettledAttempt;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.simulation.SimulationRunner;
import ua.nure.neurorobot.simulation.SimulationState;
import ua.nure.neurorobot.simulation.SimulationStep;
import ua.nure.neurorobot.wallet.service.AttemptRewardInput;
import ua.nure.neurorobot.wallet.service.AttemptRewards;
import ua.nure.neurorobot.wallet.service.WalletService;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.ScoreResult;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.service.WorldConfigService;

/**
 * Ends an attempt: settles it after the last tick, or aborts it when the teacher closes the stage or the session.
 * Both run under the participant lock of {@link ParticipantStateService#mutate} and join the caller's transaction.
 */
@Component
public class AttemptSettlement {

    private final ParticipantStateService stateService;
    private final ParticipantDirectory directory;
    private final AttemptRepository attempts;
    private final EntityManager entityManager;
    private final SimulationRunner runner;
    private final WorldConfigService worldConfig;
    private final ScoreHandOver handOver;
    private final AttemptRewards rewards;
    private final WalletService wallet;
    private final AttemptReader reader;
    private final AttemptAnnouncer announcer;
    private final ApplicationEventPublisher events;
    private final JsonMapper json;
    private final Clock clock;

    AttemptSettlement(ParticipantStateService stateService, ParticipantDirectory directory, AttemptRepository attempts,
                      EntityManager entityManager, SimulationRunner runner, WorldConfigService worldConfig,
                      ScoreHandOver handOver, AttemptRewards rewards, WalletService wallet, AttemptReader reader,
                      AttemptAnnouncer announcer, ApplicationEventPublisher events, JsonMapper json, Clock clock) {
        this.stateService = stateService;
        this.directory = directory;
        this.attempts = attempts;
        this.entityManager = entityManager;
        this.runner = runner;
        this.worldConfig = worldConfig;
        this.handOver = handOver;
        this.rewards = rewards;
        this.wallet = wallet;
        this.reader = reader;
        this.announcer = announcer;
        this.events = events;
        this.json = json;
        this.clock = clock;
    }

    /**
     * Settles the attempt after its last step: score by the world, hand-over to {@code scores}, wallet reward, then one
     * UPDATE of the attempt row. The entity is changed only after the three collaborators returned, because an earlier
     * auto-flush would write a second UPDATE after the status change, which the database trigger rejects.
     *
     * @param target the run
     * @param attempt the attempt, still RUNNING and not yet changed by this tick
     * @param last the final step
     * @param world the world of the attempt
     */
    @Transactional
    public void settle(TickTarget target, Attempt attempt, SimulationStep last, WorldAdapter world) {
        UUID participantId = attempt.getParticipantId();
        stateService.mutate(participantId, ctx -> {
            int stage = attempt.getStageNo();
            LevelDefinition level = worldConfig.getStageDefinition(attempt.getWorldKey(), attempt.getWorldVersion(), stage);
            boolean success = last.success();
            SimulationState finalState = last.after();
            ScoreResult score = world.score(runner.toScoredRun(finalState, success, attempt.getEnvironmentSeed(), stage));
            boolean firstSettled = !attempts.existsByParticipantIdAndStageNoAndStatusIn(participantId, stage,
                    List.of(AttemptStatus.SUCCESS, AttemptStatus.FAILURE));
            boolean firstSuccess = success && !attempts.existsByParticipantIdAndStageNoAndStatusIn(participantId, stage,
                    List.of(AttemptStatus.SUCCESS));
            Instant now = clock.instant();
            BigDecimal quality = success ? score.quality() : null;
            BigDecimal speed = success ? score.speed() : null;
            BigDecimal combined = success ? score.combined() : new BigDecimal("0.000");
            int ticks = success ? score.simulatedTicks() : finalState.environment().tick();
            BestScoreUpdate best = handOver.updateBest(new SettledAttempt(target.sessionId(), participantId,
                    attempt.getId(), stage, attempt.getAttemptNo(), success, quality, speed, combined, ticks, now),
                    firstSuccess);
            int coins = rewards.grantForAttempt(participantId, new AttemptRewardInput(attempt.getId(), stage, success,
                    firstSettled, firstSuccess, best.improvedPreviousBest(),
                    world.collectedRewardIds(finalState.environment())));

            AttemptStep row = AttemptMapper.newStep(attempt.getId(), last, json);
            entityManager.persist(row);
            AttemptMapper.applyTick(attempt, last);
            attempt.setStatus(success ? AttemptStatus.SUCCESS : AttemptStatus.FAILURE);
            attempt.setEndReason(AttemptEndReason.valueOf(last.endReason()));
            attempt.setFinishedAt(now);
            attempt.setSimulatedTicks(ticks);
            attempt.setQualityScore(quality);
            attempt.setSpeedScore(speed);
            attempt.setCombinedScore(combined);
            attempt.setCoinsEarned(coins);
            attempts.saveAndFlush(attempt);

            stateService.setActiveAttempt(participantId, null);
            if (attempt.getAttemptNo() >= level.maxAttempts() && stageIsOpen(participantId, stage)) {
                stateService.markStageWaiting(participantId, stage);
            }
            events.publishEvent(new AttemptFinished(target.sessionId(), participantId, attempt.getId(), stage,
                    attempt.getAttemptNo(), attempt.getStatus().name(), combined, best.newBest(), now));
            AttemptStepDto stepDto = AttemptMapper.toStepDto(row, json);
            announcer.step(target.sessionId(), attempt, stepDto);
            announcer.finished(target.sessionId(), new AttemptFinishedData(participantId, ctx.nextStateVersion(),
                    reader.toDto(attempt, best.newBest()), best.newBest(), coins, wallet.balance(participantId),
                    directory.stages(participantId), handOver.playerScores(participantId)));
            return null;
        });
    }

    /**
     * Aborts a RUNNING attempt because the stage or the session was closed. Nothing is scored or granted; the attempt
     * number stays used. An attempt that is not RUNNING any more is left alone.
     *
     * @param participantId the owner
     * @param attemptId     the attempt
     * @param sessionId     the owner's session
     * @param reason        STAGE_CLOSED or SESSION_FINISHED
     */
    @Transactional
    public void abort(UUID participantId, UUID attemptId, UUID sessionId, AttemptEndReason reason) {
        stateService.mutate(participantId, ctx -> {
            Attempt attempt = attempts.findById(attemptId).orElse(null);
            if (attempt == null || attempt.getStatus() != AttemptStatus.RUNNING) {
                return null;
            }
            Instant now = clock.instant();
            attempt.setStatus(AttemptStatus.ABORTED);
            attempt.setEndReason(reason);
            attempt.setFinishedAt(now);
            attempts.saveAndFlush(attempt);
            stateService.setActiveAttempt(participantId, null);
            events.publishEvent(new AttemptFinished(sessionId, participantId, attemptId, attempt.getStageNo(),
                    attempt.getAttemptNo(), AttemptStatus.ABORTED.name(), null, false, now));
            announcer.finished(sessionId, new AttemptFinishedData(participantId, ctx.nextStateVersion(),
                    reader.toDto(attempt, false), false, 0, wallet.balance(participantId),
                    directory.stages(participantId), handOver.playerScores(participantId)));
            return null;
        });
    }

    private boolean stageIsOpen(UUID participantId, int stage) {
        for (StageProgressDto row : directory.stages(participantId)) {
            if (row.stageNo() == stage) {
                return row.status() == StageStatus.OPEN;
            }
        }
        return false;
    }
}
