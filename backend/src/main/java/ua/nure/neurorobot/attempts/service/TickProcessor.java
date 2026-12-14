package ua.nure.neurorobot.attempts.service;

import jakarta.persistence.EntityManager;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.attempts.dto.AttemptStatus;
import ua.nure.neurorobot.attempts.model.Attempt;
import ua.nure.neurorobot.attempts.model.AttemptStep;
import ua.nure.neurorobot.attempts.repository.AttemptRepository;
import ua.nure.neurorobot.sessions.service.SessionClock;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.simulation.SimulationRunner;
import ua.nure.neurorobot.simulation.SimulationStep;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/**
 * One tick of one run in one short transaction. The run is rebuilt from the attempt row, advanced once, and either
 * recorded (one INSERT of the step, one UPDATE of the row) or settled. Lock order: the session row {@code FOR SHARE}
 * first (it is the first read of the session here), then the participant (inside settlement), then the attempt row.
 */
@Component
public class TickProcessor {

    private final SessionQuery sessions;
    private final SessionClock sessionClock;
    private final AttemptRepository attempts;
    private final EntityManager entityManager;
    private final WorldRegistry registry;
    private final SimulationRunner runner;
    private final AttemptSettlement settlement;
    private final AttemptAnnouncer announcer;
    private final JsonMapper json;

    TickProcessor(SessionQuery sessions, SessionClock sessionClock, AttemptRepository attempts,
                  EntityManager entityManager, WorldRegistry registry, SimulationRunner runner,
                  AttemptSettlement settlement, AttemptAnnouncer announcer, JsonMapper json) {
        this.sessions = sessions;
        this.sessionClock = sessionClock;
        this.attempts = attempts;
        this.entityManager = entityManager;
        this.registry = registry;
        this.runner = runner;
        this.settlement = settlement;
        this.announcer = announcer;
        this.json = json;
    }

    /**
     * Advances the run by one step.
     *
     * @param target the run
     * @param model  the model version frozen for the attempt
     * @return what the ticker does next
     * @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND when the session is gone
     */
    @Transactional
    public TickOutcome tick(TickTarget target, ModelSnapshot model) {
        // A missing session throws SESSION_NOT_FOUND out of this transaction (the session query marks it rollback-only,
        // so catching it here would only turn the commit into UnexpectedRollbackException); AttemptTicker treats it as STOPPED.
        SessionState state = sessions.lockForPlayerCommand(target.sessionId());
        Optional<Attempt> found = attempts.findById(target.attemptId());
        if (found.isEmpty() || found.get().getStatus() != AttemptStatus.RUNNING) {
            return TickOutcome.STOPPED;
        }
        if (!sessionClock.canAdvance(state)) {
            return TickOutcome.FROZEN;
        }
        Attempt attempt = found.get();
        WorldAdapter world = registry.get(attempt.getWorldKey(), attempt.getWorldVersion());
        SimulationStep step = runner.advance(world, model, AttemptMapper.restore(attempt));
        if (step.done()) {
            settlement.settle(target, attempt, step, world);
            return TickOutcome.FINISHED;
        }
        AttemptStep row = AttemptMapper.newStep(attempt.getId(), step, json);
        entityManager.persist(row);
        AttemptMapper.applyTick(attempt, step);
        attempts.saveAndFlush(attempt);
        announcer.step(target.sessionId(), attempt, AttemptMapper.toStepDto(row, json));
        return TickOutcome.CONTINUE;
    }
}
