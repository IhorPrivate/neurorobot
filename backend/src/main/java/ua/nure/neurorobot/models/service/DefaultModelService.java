package ua.nure.neurorobot.models.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.ai.DecisionTrace;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelFactory;
import ua.nure.neurorobot.ai.ModelInference;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.ArchitectureRequest;
import ua.nure.neurorobot.models.dto.DecisionTraceResponse;
import ua.nure.neurorobot.models.dto.ModelCommandResponse;
import ua.nure.neurorobot.models.dto.ModelDiffResponse;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelHistoryResponse;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.models.dto.RollbackRequest;
import ua.nure.neurorobot.models.dto.TraceSourceDto;
import ua.nure.neurorobot.models.dto.WeightsPatchRequest;
import ua.nure.neurorobot.models.model.ModelVersion;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.participants.service.PlayerCommand;
import ua.nure.neurorobot.participants.service.PlayerCommandExecutor;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.sessions.service.GuardResult;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionStateMachine;
import ua.nure.neurorobot.worlds.sdk.ActionKey;
import ua.nure.neurorobot.worlds.sdk.ArchitectureSpec;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.TrainingDefaults;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** Model routes of the player and of the teacher's inspector. Commands run through the b.3 pipeline; reads have no guard. */
@Service
public class DefaultModelService implements ModelService {

    private static final String TYPE_ARCHITECTURE = "CHANGE_ARCHITECTURE";
    private static final String TYPE_WEIGHTS = "PATCH_WEIGHTS";
    private static final String TYPE_ROLLBACK = "ROLLBACK_MODEL";

    private final PlayerCommandExecutor executor;
    private final SessionStateMachine stateMachine;
    private final ModelVersionStore store;
    private final ModelVersionAppender appender;
    private final WorldRules rules;
    private final ModelFactory factory;
    private final ModelInference inference;
    private final ModelQuery query;
    private final AttemptStepSource stepSource;
    private final SessionQuery sessionQuery;
    private final ParticipantDirectory directory;
    private final NeurorobotProperties properties;

    /**
     * @param executor     command pipeline
     * @param stateMachine guards
     * @param store        persistence of versions
     * @param appender     stores and announces versions
     * @param rules        world rules
     * @param factory      model construction
     * @param inference    forward pass
     * @param query        reads of versions
     * @param stepSource   recorded attempt steps
     * @param sessionQuery session ownership
     * @param directory    participant lookups
     * @param properties   platform limits
     */
    public DefaultModelService(
            PlayerCommandExecutor executor,
            SessionStateMachine stateMachine,
            ModelVersionStore store,
            ModelVersionAppender appender,
            WorldRules rules,
            ModelFactory factory,
            ModelInference inference,
            ModelQuery query,
            AttemptStepSource stepSource,
            SessionQuery sessionQuery,
            ParticipantDirectory directory,
            NeurorobotProperties properties) {
        this.executor = executor;
        this.stateMachine = stateMachine;
        this.store = store;
        this.appender = appender;
        this.rules = rules;
        this.factory = factory;
        this.inference = inference;
        this.query = query;
        this.stepSource = stepSource;
        this.sessionQuery = sessionQuery;
        this.directory = directory;
        this.properties = properties;
    }

    // ---- player reads -------------------------------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public ModelDto getCurrentModel(UUID participantId, UUID modelId) {
        return modelId == null ? query.current(participantId) : query.get(participantId, modelId);
    }

    @Override
    @Transactional(readOnly = true)
    public ModelHistoryResponse listModelVersions(UUID participantId) {
        return new ModelHistoryResponse(query.history(participantId));
    }

    @Override
    @Transactional(readOnly = true)
    public ModelDiffResponse getModelDiff(UUID participantId, UUID from, UUID to) {
        ModelVersion target = to == null ? store.require(participantId, currentId(participantId)) : store.require(participantId, to);
        UUID fromId = from != null ? from : target.getParentModelId() != null ? target.getParentModelId() : target.getId();
        ModelVersion source = fromId.equals(target.getId()) ? target : store.require(participantId, fromId);
        return ModelDiffer.diff(ModelMapper.toSnapshot(source), ModelMapper.toSnapshot(target));
    }

    @Override
    @Transactional(readOnly = true)
    public DecisionTraceResponse getDecisionTrace(
            UUID participantId, UUID modelId, List<Double> observation, UUID attemptId, Integer stepNo) {
        boolean staticMode = observation != null && attemptId == null && stepNo == null;
        boolean attemptMode = attemptId != null && stepNo != null && observation == null && modelId == null;
        if (!staticMode && !attemptMode) {
            throw new ApiException(
                    ProblemCode.MALFORMED_REQUEST, "Give either an observation, or an attemptId with a stepNo");
        }
        ModelVersion version;
        double[] x;
        TraceSourceDto source = null;
        if (staticMode) {
            version = store.require(participantId, modelId != null ? modelId : currentId(participantId));
            WorldManifest manifest = manifestOf(participantId);
            x = TraceAssembler.checkObservation(observation, version.getArchitecture(), manifest.observations());
        } else {
            RecordedStep step = stepSource
                    .find(participantId, attemptId, stepNo)
                    .orElseThrow(() -> new ApiException(ProblemCode.ATTEMPT_NOT_FOUND, "No such attempt step"));
            version = store.require(participantId, step.modelId());
            x = step.observation().stream().mapToDouble(Double::doubleValue).toArray();
            if (x.length != version.getArchitecture().observationKeys().size()) {
                throw new IllegalStateException("Recorded observation does not match the model inputs");
            }
            source = new TraceSourceDto(attemptId, stepNo);
        }
        ModelSnapshot snapshot = ModelMapper.toSnapshot(version);
        DecisionTrace trace = inference.trace(snapshot, x);
        return TraceAssembler.toResponse(snapshot, x, trace, source);
    }

    // ---- player commands ----------------------------------------------------------------------------------------

    @Override
    @Transactional
    public CommandOutcome<ModelCommandResponse> changeArchitecture(UUID participantId, ArchitectureRequest request) {
        return executor.execute(
                new PlayerCommand(
                        participantId, request.commandId(), request.expectedStateVersion(), TYPE_ARCHITECTURE, request, 200),
                ModelCommandResponse.class,
                ctx -> {
                    guard(stateMachine.canEditArchitecture(ctx.session(), ctx.activity()));
                    checkLimit(participantId);
                    ModelVersion current = store.require(participantId, ctx.currentModelId());
                    int stage = ctx.activity().stage();
                    WorldManifest manifest = rules.manifest(ctx.worldKey(), ctx.worldVersion());
                    List<String> keys = OwnedInputs.keys(
                            manifest.observations(), current.getArchitecture().observationKeys(), store.ownedSensorKeys(participantId));
                    rules.validateArchitecture(
                            ctx.worldKey(),
                            ctx.worldVersion(),
                            new ArchitectureSpec(keys, request.hiddenLayerSizes()),
                            stage);
                    ModelArchitecture architecture = factory.architecture(keys, actionKeys(manifest), request.hiddenLayerSizes());
                    int revision = store.nextRevision(participantId);
                    TrainingDefaults defaults = manifest.trainingDefaults();
                    ModelParameters parameters = factory.initialise(
                            architecture, ModelSeeds.forRevision(participantId, revision), defaults.initWeightRange());
                    return append(
                            ctx,
                            defaults,
                            new NewModelVersion(
                                    participantId,
                                    ctx.sessionId(),
                                    current.getId(),
                                    revision,
                                    stage,
                                    ModelOrigin.ARCHITECTURE,
                                    architecture,
                                    parameters,
                                    ModelMapper.meta(null, null, null)));
                });
    }

    @Override
    @Transactional
    public CommandOutcome<ModelCommandResponse> patchWeights(UUID participantId, WeightsPatchRequest request) {
        return executor.execute(
                new PlayerCommand(
                        participantId, request.commandId(), request.expectedStateVersion(), TYPE_WEIGHTS, request, 200),
                ModelCommandResponse.class,
                ctx -> {
                    guard(stateMachine.canEditWeights(ctx.session(), ctx.activity()));
                    checkLimit(participantId);
                    ModelVersion current = store.require(participantId, ctx.currentModelId());
                    int stage = ctx.activity().stage();
                    WorldManifest manifest = rules.manifest(ctx.worldKey(), ctx.worldVersion());
                    LevelDefinition level = rules.level(ctx.worldKey(), ctx.worldVersion(), stage);
                    TrainingDefaults defaults = manifest.trainingDefaults();
                    ModelParameters parameters = WeightPatcher.apply(
                            current.getParameters(),
                            request.changes(),
                            request.biasChanges(),
                            level.editableWeightSelectors(),
                            defaults.parameterClip(),
                            manifest.weightStep());
                    return append(
                            ctx,
                            defaults,
                            new NewModelVersion(
                                    participantId,
                                    ctx.sessionId(),
                                    current.getId(),
                                    store.nextRevision(participantId),
                                    stage,
                                    ModelOrigin.MANUAL_WEIGHTS,
                                    current.getArchitecture(),
                                    parameters,
                                    ModelMapper.meta(null, null, null)));
                });
    }

    @Override
    @Transactional
    public CommandOutcome<ModelCommandResponse> rollbackModel(UUID participantId, RollbackRequest request) {
        return executor.execute(
                new PlayerCommand(
                        participantId, request.commandId(), request.expectedStateVersion(), TYPE_ROLLBACK, request, 200),
                ModelCommandResponse.class,
                ctx -> {
                    guard(stateMachine.canEditArchitecture(ctx.session(), ctx.activity()));
                    checkLimit(participantId);
                    ModelVersion target = store.require(participantId, request.modelId());
                    if (target.getId().equals(ctx.currentModelId())) {
                        throw new ApiException(ProblemCode.ROLLBACK_TARGET_INVALID, "The target is already the current model");
                    }
                    int stage = ctx.activity().stage();
                    WorldManifest manifest = rules.manifest(ctx.worldKey(), ctx.worldVersion());
                    // a sensor bought after the target was made is restored with zero weights (Q-values unchanged)
                    ModelArchitecture from = target.getArchitecture();
                    List<Integer> hidden = ModelMapper.hiddenLayerSizes(from);
                    List<String> keys = OwnedInputs.keys(
                            manifest.observations(), from.observationKeys(), store.ownedSensorKeys(participantId));
                    try {
                        rules.validateArchitecture(
                                ctx.worldKey(), ctx.worldVersion(), new ArchitectureSpec(keys, hidden), stage);
                    } catch (ApiException e) {
                        if (e.code() == ProblemCode.ARCHITECTURE_NOT_ALLOWED) {
                            throw new ApiException(ProblemCode.ROLLBACK_TARGET_INVALID, e.getMessage());
                        }
                        throw e;
                    }
                    ModelArchitecture architecture = factory.architecture(keys, from.actionKeys(), hidden);
                    ModelParameters parameters = factory.extendInputs(from, target.getParameters(), architecture);
                    return append(
                            ctx,
                            manifest.trainingDefaults(),
                            new NewModelVersion(
                                    participantId,
                                    ctx.sessionId(),
                                    ctx.currentModelId(),
                                    store.nextRevision(participantId),
                                    stage,
                                    ModelOrigin.ROLLBACK,
                                    architecture,
                                    parameters,
                                    ModelMapper.meta(target.getId(), null, null)));
                });
    }

    // ---- inspector ----------------------------------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public ModelDto inspectModel(UUID adminId, UUID sessionId, UUID participantId, UUID modelId) {
        requireInspect(adminId, sessionId, participantId);
        return getCurrentModel(participantId, modelId);
    }

    @Override
    @Transactional(readOnly = true)
    public ModelHistoryResponse inspectModelVersions(UUID adminId, UUID sessionId, UUID participantId) {
        requireInspect(adminId, sessionId, participantId);
        return listModelVersions(participantId);
    }

    @Override
    @Transactional(readOnly = true)
    public ModelDiffResponse inspectModelDiff(UUID adminId, UUID sessionId, UUID participantId, UUID from, UUID to) {
        requireInspect(adminId, sessionId, participantId);
        return getModelDiff(participantId, from, to);
    }

    @Override
    @Transactional(readOnly = true)
    public DecisionTraceResponse inspectDecisionTrace(
            UUID adminId,
            UUID sessionId,
            UUID participantId,
            UUID modelId,
            List<Double> observation,
            UUID attemptId,
            Integer stepNo) {
        requireInspect(adminId, sessionId, participantId);
        return getDecisionTrace(participantId, modelId, observation, attemptId, stepNo);
    }

    // ---- helpers ------------------------------------------------------------------------------------------------

    private void requireInspect(UUID adminId, UUID sessionId, UUID participantId) {
        sessionQuery.requireOwnedBy(adminId, sessionId);
        directory.requireInSession(participantId, sessionId);
    }

    private UUID currentId(UUID participantId) {
        UUID id = directory.context(participantId).currentModelId();
        if (id == null) {
            throw new ApiException(ProblemCode.NO_MODEL, "The participant has no model yet");
        }
        return id;
    }

    private WorldManifest manifestOf(UUID participantId) {
        PlayerContext ctx = directory.context(participantId);
        return rules.manifest(ctx.worldKey(), ctx.worldVersion());
    }

    private static void guard(GuardResult result) {
        if (!result.allowed()) {
            throw new ApiException(ProblemCode.valueOf(result.reason().name()), "Not allowed now: " + result.reason());
        }
    }

    private void checkLimit(UUID participantId) {
        if (store.count(participantId) >= properties.limits().maxModelVersions()) {
            throw new ApiException(ProblemCode.MODEL_VERSION_LIMIT, "The version limit is reached");
        }
    }

    private static List<String> actionKeys(WorldManifest manifest) {
        return manifest.actions().stream().map(ActionKey::key).toList();
    }

    private ModelCommandResponse append(PlayerContext ctx, TrainingDefaults defaults, NewModelVersion next) {
        ModelVersion saved = appender.append(next, defaults.parameterClip(), ctx.nextStateVersion());
        return new ModelCommandResponse(ctx.nextStateVersion(), ModelMapper.toDto(saved));
    }
}
