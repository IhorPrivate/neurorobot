package ua.nure.neurorobot.attempts.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.attempts.dto.ActiveAttemptDto;
import ua.nure.neurorobot.attempts.dto.AttemptDto;
import ua.nure.neurorobot.attempts.dto.AttemptReplay;
import ua.nure.neurorobot.attempts.dto.AttemptStatus;
import ua.nure.neurorobot.attempts.dto.AttemptStepDto;
import ua.nure.neurorobot.attempts.model.Attempt;
import ua.nure.neurorobot.attempts.repository.AttemptRepository;
import ua.nure.neurorobot.attempts.repository.AttemptStepRepository;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.service.ModelQuery;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.simulation.SimulationRunner;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.service.WorldConfigService;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/**
 * Read side of the module: lists, replays, the active attempt and the totals of a session. The public read methods
 * are read-only transactions; {@link #toDto} is not, because settlement calls it inside its own read-write one.
 */
@Component
public class AttemptReader {

    private final AttemptRepository attempts;
    private final AttemptStepRepository steps;
    private final ModelQuery models;
    private final ScoreHandOver handOver;
    private final ParticipantDirectory directory;
    private final WorldRegistry registry;
    private final WorldConfigService worldConfig;
    private final SimulationRunner runner;
    private final JsonMapper json;

    AttemptReader(AttemptRepository attempts, AttemptStepRepository steps, ModelQuery models, ScoreHandOver handOver,
                  ParticipantDirectory directory, WorldRegistry registry, WorldConfigService worldConfig,
                  SimulationRunner runner, JsonMapper json) {
        this.attempts = attempts;
        this.steps = steps;
        this.models = models;
        this.handOver = handOver;
        this.directory = directory;
        this.registry = registry;
        this.worldConfig = worldConfig;
        this.runner = runner;
        this.json = json;
    }

    /**
     * Attempts of a participant ordered by stage and attempt number.
     *
     * @param participantId the owner
     * @param stage         1 to 5, or null for all
     * @return at most 15 attempts: three per level, up to five levels
     */
    @Transactional(readOnly = true)
    public List<AttemptDto> list(UUID participantId, Integer stage) {
        List<Attempt> rows = stage == null
                ? attempts.findByParticipantIdOrderByStageNoAscAttemptNoAsc(participantId)
                : attempts.findByParticipantIdAndStageNoOrderByAttemptNoAsc(participantId, stage);
        Set<UUID> best = handOver.bestAttemptIds(participantId);
        Map<UUID, Integer> revisions = new HashMap<>();
        return rows.stream()
                .map(a -> AttemptMapper.toDto(a,
                        revisions.computeIfAbsent(a.getModelId(), id -> models.snapshot(participantId, id).revision()),
                        best.contains(a.getId())))
                .toList();
    }

    /**
     * Complete record of one attempt of the participant; a RUNNING attempt returns the steps recorded so far.
     *
     * @param participantId the owner
     * @param attemptId     the attempt
     * @return the replay
     * @throws ApiException ATTEMPT_NOT_FOUND for an unknown or foreign attempt
     */
    @Transactional(readOnly = true)
    public AttemptReplay replay(UUID participantId, UUID attemptId) {
        Attempt attempt = attempts.findByIdAndParticipantId(attemptId, participantId)
                .orElseThrow(() -> new ApiException(ProblemCode.ATTEMPT_NOT_FOUND, "The attempt does not exist."));
        List<AttemptStepDto> recorded = steps.findByIdAttemptIdOrderByIdStepNoAsc(attempt.getId()).stream()
                .map(row -> AttemptMapper.toStepDto(row, json))
                .toList();
        ModelDto model = models.get(participantId, attempt.getModelId());
        WorldAdapter world = registry.get(attempt.getWorldKey(), attempt.getWorldVersion());
        LevelDefinition level = worldConfig.getStageDefinition(attempt.getWorldKey(), attempt.getWorldVersion(),
                attempt.getStageNo());
        long seed = attempt.getEnvironmentSeed();
        EnvironmentState initial = runner.start(world, seed, attempt.getStageNo()).environment();
        boolean best = handOver.bestAttemptIds(participantId).contains(attempt.getId());
        return new AttemptReplay(AttemptMapper.toDto(attempt, model.revision(), best), model, attempt.getWorldKey(),
                attempt.getWorldVersion(), seed, attempt.getEnvironmentDigest(), level.tickIntervalMs(),
                world.theoreticalMinTicks(seed, attempt.getStageNo()), world.scene(seed, attempt.getStageNo()),
                AttemptMapper.toStateDto(initial), recorded);
    }

    /**
     * The RUNNING attempt of the participant with its last confirmed state.
     *
     * @param participantId the owner
     * @return the active attempt, empty when none runs
     */
    @Transactional(readOnly = true)
    public Optional<ActiveAttemptDto> active(UUID participantId) {
        return attempts.findByParticipantIdAndStatus(participantId, AttemptStatus.RUNNING)
                .map(a -> new ActiveAttemptDto(a.getId(), a.getStageNo(), a.getAttemptNo(), a.getModelId(), a.getSteps(),
                        AttemptMapper.toStateDto(a.getCurrentState())));
    }

    /**
     * Totals over every attempt row of a session (RUNNING and ABORTED included; successful counts SUCCESS only).
     *
     * @param sessionId the session
     * @return the totals, zeros for a session without participants
     */
    @Transactional(readOnly = true)
    public AttemptTotals totals(UUID sessionId) {
        List<UUID> ids = directory.idsBySession(sessionId);
        if (ids.isEmpty()) {
            return new AttemptTotals(0, 0, 0, 0, 0);
        }
        AttemptRepository.AttemptTotalsRow row = attempts.totalsOf(ids);
        return new AttemptTotals((int) row.getTotal(), (int) row.getSuccessful(), (int) row.getCollisions(),
                (int) row.getDangerousDecisions(), (int) row.getOtherMistakes());
    }

    /**
     * The wire form of an attempt with the revision of its frozen model. Not a transaction of its own: it joins the
     * caller's one (settlement calls it inside a read-write transaction).
     *
     * @param attempt the attempt
     * @param best    true when it is the participant's best of its stage
     * @return the DTO
     */
    public AttemptDto toDto(Attempt attempt, boolean best) {
        ModelSnapshot model = models.snapshot(attempt.getParticipantId(), attempt.getModelId());
        return AttemptMapper.toDto(attempt, model.revision(), best);
    }
}
