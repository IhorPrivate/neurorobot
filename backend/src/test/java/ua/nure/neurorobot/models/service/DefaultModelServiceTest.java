package ua.nure.neurorobot.models.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static ua.nure.neurorobot.models.service.ModelTestData.ACTIONS;
import static ua.nure.neurorobot.models.service.ModelTestData.FACTORY;
import static ua.nure.neurorobot.models.service.ModelTestData.P;
import static ua.nure.neurorobot.models.service.ModelTestData.SESSION;
import static ua.nure.neurorobot.models.service.ModelTestData.VERSION;
import static ua.nure.neurorobot.models.service.ModelTestData.WORLD;
import static ua.nure.neurorobot.models.service.ModelTestData.assertCode;
import static ua.nure.neurorobot.models.service.ModelTestData.assertSameParameters;
import static ua.nure.neurorobot.models.service.ModelTestData.context;
import static ua.nure.neurorobot.models.service.ModelTestData.directArchitecture;
import static ua.nure.neurorobot.models.service.ModelTestData.directWith;
import static ua.nure.neurorobot.models.service.ModelTestData.hiddenArchitecture;
import static ua.nure.neurorobot.models.service.ModelTestData.referenceDirect;
import static ua.nure.neurorobot.models.service.ModelTestData.referenceHidden;
import static ua.nure.neurorobot.models.service.ModelTestData.unlockedContext;
import static ua.nure.neurorobot.models.service.ModelTestData.version;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import ua.nure.neurorobot.ai.DenseNetwork;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelFactory;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.ai.ParameterTensor;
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
import ua.nure.neurorobot.models.dto.WeightChangeDto;
import ua.nure.neurorobot.models.dto.WeightsPatchRequest;
import ua.nure.neurorobot.models.model.ModelVersion;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.participants.service.PlayerCommand;
import ua.nure.neurorobot.participants.service.PlayerCommandExecutor;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.sessions.service.DenialReason;
import ua.nure.neurorobot.sessions.service.GuardResult;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionStateMachine;
import ua.nure.neurorobot.worlds.sdk.ArchitectureSpec;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldRuleViolationException;
import ua.nure.neurorobot.worlds.service.WorldConfigService;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

class DefaultModelServiceTest {

    private static final UUID CUR = UUID.fromString("00000000-0000-0000-0000-0000000000c1");
    private static final UUID TGT = UUID.fromString("00000000-0000-0000-0000-0000000000c2");
    private static final UUID PAR = UUID.fromString("00000000-0000-0000-0000-0000000000c3");
    private static final UUID INI = UUID.fromString("00000000-0000-0000-0000-0000000000c4");
    private static final UUID FOREIGN = UUID.fromString("00000000-0000-0000-0000-0000000000c9");
    private static final UUID CMD = UUID.fromString("00000000-0000-0000-0000-0000000000d0");
    private static final UUID ATTEMPT = UUID.fromString("00000000-0000-0000-0000-0000000000d1");
    private static final UUID ADMIN = UUID.fromString("00000000-0000-0000-0000-0000000000ad");

    /** Stands for feature 07: records the command, runs the handler with the test's context or throws what it is told. */
    private static final class FakeExecutor implements PlayerCommandExecutor {
        private final List<PlayerCommand> commands = new ArrayList<>();
        private PlayerContext context;
        private ApiException failure;
        private CommandOutcome<?> replay;
        private int handlerRuns;

        @Override
        @SuppressWarnings("unchecked")
        public <R> CommandOutcome<R> execute(PlayerCommand command, Class<R> responseType, Function<PlayerContext, R> handler) {
            commands.add(command);
            if (failure != null) {
                throw failure;
            }
            if (replay != null) {
                return (CommandOutcome<R>) replay;
            }
            handlerRuns++;
            return new CommandOutcome<>(command.successStatus(), handler.apply(context), false);
        }
    }

    enum Cmd { ARCHITECTURE, WEIGHTS, ROLLBACK }

    enum Route { MODEL, VERSIONS, DIFF, TRACE }

    private final FakeExecutor executor = new FakeExecutor();
    private final SessionStateMachine stateMachine = mock(SessionStateMachine.class);
    private final ModelVersionStore store = mock(ModelVersionStore.class);
    private final ModelVersionAppender appender = mock(ModelVersionAppender.class);
    private final WorldRegistry registry = mock(WorldRegistry.class);
    private final WorldConfigService config = mock(WorldConfigService.class);
    private final WorldAdapter adapter = mock(WorldAdapter.class);
    private final ModelFactory factory = FACTORY;
    private final ModelQuery query = mock(ModelQuery.class);
    private final AttemptStepSource stepSource = mock(AttemptStepSource.class);
    private final SessionQuery sessionQuery = mock(SessionQuery.class);
    private final ParticipantDirectory directory = mock(ParticipantDirectory.class);

    private DefaultModelService service;
    private ModelVersion current;
    private ModelVersion parent;
    private ModelVersion initial;
    private ModelVersion target;

    @BeforeEach
    void setUp() {
        current = version(CUR, 3, ModelOrigin.MANUAL_WEIGHTS, PAR, directArchitecture(), directWith(5, 0.75), null);
        parent = version(PAR, 2, ModelOrigin.ARCHITECTURE, INI, directArchitecture(), directWith(5, 0.5), null);
        initial = version(INI, 1, ModelOrigin.INITIAL, null, directArchitecture(), referenceDirect(), null);
        target = version(TGT, 2, ModelOrigin.ARCHITECTURE, INI, hiddenArchitecture(), referenceHidden(), null);
        when(store.require(P, CUR)).thenReturn(current);
        when(store.require(P, PAR)).thenReturn(parent);
        when(store.require(P, INI)).thenReturn(initial);
        when(store.require(P, TGT)).thenReturn(target);
        when(store.require(P, FOREIGN)).thenThrow(new ApiException(ProblemCode.MODEL_NOT_FOUND, "no such model"));
        when(store.count(P)).thenReturn(5L);
        when(store.nextRevision(P)).thenReturn(4);
        when(appender.append(any(NewModelVersion.class), anyDouble(), anyLong()))
                .thenAnswer(call -> ModelTestData.saved(call.getArgument(0)));
        when(stateMachine.canEditArchitecture(any(), any())).thenReturn(GuardResult.allow());
        when(stateMachine.canEditWeights(any(), any())).thenReturn(GuardResult.allow());
        when(registry.get(WORLD, VERSION)).thenReturn(adapter);
        when(adapter.manifest()).thenReturn(ModelTestData.manifest());
        when(config.getStageDefinition(WORLD, VERSION, 1)).thenReturn(ModelTestData.level(1));
        when(config.getStageDefinition(WORLD, VERSION, 2)).thenReturn(ModelTestData.level(2));
        executor.context = context(CUR, 2);
        when(directory.context(P)).thenReturn(unlockedContext(CUR, 2));
        service = new DefaultModelService(executor, stateMachine, store, appender, new WorldRules(registry, config),
                factory, new DenseNetwork(), query, stepSource, sessionQuery, directory, ModelTestData.properties(200));
    }

    private static ArchitectureRequest architecture(Integer... hidden) {
        return new ArchitectureRequest(CMD, 7L, List.of(hidden));
    }

    private static WeightsPatchRequest weights(WeightChangeDto... changes) {
        return new WeightsPatchRequest(CMD, 7L, List.of(changes), null);
    }

    private static WeightChangeDto change(int layer, int to, int from, double value) {
        return new WeightChangeDto(layer, to, from, value);
    }

    private static RollbackRequest rollback(UUID modelId) {
        return new RollbackRequest(CMD, 7L, modelId);
    }

    private CommandOutcome<ModelCommandResponse> run(Cmd cmd) {
        return switch (cmd) {
            case ARCHITECTURE -> service.changeArchitecture(P, architecture(2));
            case WEIGHTS -> service.patchWeights(P, weights(change(0, 1, 3, 0.25)));
            case ROLLBACK -> service.rollbackModel(P, rollback(TGT));
        };
    }

    // ---- commands ----------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T18 changeArchitecture([3]) makes an ARCHITECTURE version of the current keys incl. hazard_ahead with seeded fresh weights")
    void changeArchitecture_hiddenThree_keepsOwnedSensorsAndSeedsFreshWeights() {
        List<String> keys = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right", "hazard_ahead");
        ModelArchitecture withSensor = factory.architecture(keys, ACTIONS, List.of());
        ModelVersion owned = version(CUR, 3, ModelOrigin.MANUAL_WEIGHTS, PAR, withSensor, factory.initialise(withSensor, 9L, 0.5), null);
        when(store.require(P, CUR)).thenReturn(owned);

        CommandOutcome<ModelCommandResponse> outcome = service.changeArchitecture(P, architecture(3));

        ModelCommandResponse body = outcome.body();
        ModelArchitecture expected = factory.architecture(keys, ACTIONS, List.of(3));
        ModelDto model = body.model();
        assertThat(body.stateVersion()).isEqualTo(8L);
        assertThat(model.origin()).isEqualTo(ModelOrigin.ARCHITECTURE);
        assertThat(model.parentModelId()).isEqualTo(CUR);
        assertThat(model.revision()).isEqualTo(4);
        assertThat(model.stageNo()).isEqualTo(2);
        assertThat(model.architecture().observationKeys()).containsExactlyElementsOf(keys);
        assertThat(model.architecture()).usingRecursiveComparison().isEqualTo(expected);
        assertSameParameters(model.parameters(), factory.initialise(expected, ModelSeeds.forRevision(P, 4), 0.5));
        // red when the weights are seeded with the previous revision (rev - 1) instead of the new one
    }

    @Test
    @DisplayName("T19 a topology the world refuses gives ARCHITECTURE_NOT_ALLOWED and nothing is appended")
    void changeArchitecture_worldRefuses_throwsAndAppendsNothing() {
        doThrow(new WorldRuleViolationException("ARCHITECTURE_NOT_ALLOWED", "[5] is not allowed"))
                .when(adapter).validateArchitecture(any(), anyInt());

        assertCode(() -> service.changeArchitecture(P, architecture(5)), ProblemCode.ARCHITECTURE_NOT_ALLOWED);

        verifyNoInteractions(appender);
        // red when the violation is caught and ignored: the version is then appended
    }

    static Stream<Arguments> blockedCommands() {
        return Stream.of(DenialReason.SESSION_FINISHED, DenialReason.SESSION_NOT_ACTIVE, DenialReason.SESSION_PAUSED,
                        DenialReason.STAGE_NOT_OPEN, DenialReason.ATTEMPT_RUNNING, DenialReason.TRAINING_ACTIVE)
                .flatMap(reason -> Stream.of(Cmd.values()).map(cmd -> Arguments.of(reason, cmd)));
    }

    @ParameterizedTest(name = "T20 {0} x {1}")
    @MethodSource("blockedCommands")
    @DisplayName("T20 a denied guard gives the same ProblemCode for each command and appends nothing")
    void command_guardDenies_throwsTheReasonAsProblemCode(DenialReason reason, Cmd cmd) {
        GuardResult denied = GuardResult.deny(reason);
        when(stateMachine.canEditArchitecture(any(), any())).thenReturn(denied);
        when(stateMachine.canEditWeights(any(), any())).thenReturn(denied);

        assertCode(() -> run(cmd), ProblemCode.valueOf(reason.name()));

        verifyNoInteractions(appender);
        // red when a command skips its guard (for example rollbackModel): it then answers with another code or succeeds
    }

    @Test
    @DisplayName("T21 weights ask canEditWeights, architecture and rollback ask canEditArchitecture")
    void commands_chooseTheirOwnGuard() {
        when(stateMachine.canEditWeights(any(), any())).thenReturn(GuardResult.deny(DenialReason.WEIGHT_NOT_EDITABLE));
        assertCode(() -> run(Cmd.WEIGHTS), ProblemCode.WEIGHT_NOT_EDITABLE);
        // the weight guard does not stop the two commands that ask the architecture guard
        assertThat(run(Cmd.ARCHITECTURE).body().model().origin()).isEqualTo(ModelOrigin.ARCHITECTURE);
        assertThat(run(Cmd.ROLLBACK).body().model().origin()).isEqualTo(ModelOrigin.ROLLBACK);

        when(stateMachine.canEditWeights(any(), any())).thenReturn(GuardResult.deny(DenialReason.NO_MODEL));
        assertCode(() -> run(Cmd.WEIGHTS), ProblemCode.NO_MODEL);

        when(stateMachine.canEditWeights(any(), any())).thenReturn(GuardResult.allow());
        when(stateMachine.canEditArchitecture(any(), any())).thenReturn(GuardResult.deny(DenialReason.NO_MODEL));
        assertCode(() -> run(Cmd.ARCHITECTURE), ProblemCode.NO_MODEL);
        assertCode(() -> run(Cmd.ROLLBACK), ProblemCode.NO_MODEL);
        assertThat(run(Cmd.WEIGHTS).body().model().origin()).isEqualTo(ModelOrigin.MANUAL_WEIGHTS);
        // red when weights ask canEditArchitecture: the first WEIGHTS call then succeeds instead of WEIGHT_NOT_EDITABLE
    }

    @Test
    @DisplayName("T22 with a limit of 200: 199 versions allow every command, 200 give MODEL_VERSION_LIMIT")
    void commands_atTheVersionLimit_areRefused() {
        when(store.count(P)).thenReturn(199L);
        for (Cmd cmd : Cmd.values()) {
            assertThat(run(cmd).body().model()).as("command %s at 199", cmd).isNotNull();
        }

        when(store.count(P)).thenReturn(200L);
        for (Cmd cmd : Cmd.values()) {
            assertCode(() -> run(cmd), ProblemCode.MODEL_VERSION_LIMIT);
        }
        // red when the check is "count > limit": 200 versions are then still allowed
    }

    @Test
    @DisplayName("T23 patchWeights makes a MANUAL_WEIGHTS version with the current parent and architecture and the value applied")
    void patchWeights_validChange_appliesTheValueOnACopyOfTheCurrentModel() {
        ModelCommandResponse body = service.patchWeights(P, weights(change(0, 1, 3, 0.25))).body();

        ModelDto model = body.model();
        double[] expected = current.getParameters().weights().get(0).values().clone();
        expected[1 * 4 + 3] = 0.25;
        assertThat(body.stateVersion()).isEqualTo(8L);
        assertThat(model.origin()).isEqualTo(ModelOrigin.MANUAL_WEIGHTS);
        assertThat(model.parentModelId()).isEqualTo(CUR);
        assertThat(model.revision()).isEqualTo(4);
        assertThat(model.architecture()).usingRecursiveComparison().isEqualTo(current.getArchitecture());
        assertThat(model.parameters().weights().get(0).values()).containsExactly(expected);
        assertThat(model.parameters().biases().get(0)).containsExactly(current.getParameters().biases().get(0));
        // red when the new version has no parent
    }

    @Test
    @DisplayName("T24 rollbackModel makes a ROLLBACK version of the current parent, with the target's content and meta.sourceModelId")
    void rollbackModel_validTarget_copiesTargetContentAsNewVersion() {
        ModelDto model = service.rollbackModel(P, rollback(TGT)).body().model();

        assertThat(model.origin()).isEqualTo(ModelOrigin.ROLLBACK);
        assertThat(model.parentModelId()).isEqualTo(CUR);
        assertThat(model.sourceModelId()).isEqualTo(TGT);
        assertThat(model.revision()).isEqualTo(4);
        assertThat(model.architecture()).usingRecursiveComparison().isEqualTo(target.getArchitecture());
        assertSameParameters(model.parameters(), target.getParameters());
        // red when the parent of the rollback version is the target instead of the current model
    }

    @Test
    @DisplayName("T25 rollback to the current model or to a target the world refuses gives ROLLBACK_TARGET_INVALID; a foreign id MODEL_NOT_FOUND")
    void rollbackModel_invalidTargets_areRefused() {
        assertCode(() -> service.rollbackModel(P, rollback(CUR)), ProblemCode.ROLLBACK_TARGET_INVALID);

        doThrow(new WorldRuleViolationException("ARCHITECTURE_NOT_ALLOWED", "not at this stage"))
                .when(adapter).validateArchitecture(any(), anyInt());
        assertCode(() -> service.rollbackModel(P, rollback(TGT)), ProblemCode.ROLLBACK_TARGET_INVALID);
        doNothing().when(adapter).validateArchitecture(any(), anyInt());

        assertCode(() -> service.rollbackModel(P, rollback(FOREIGN)), ProblemCode.MODEL_NOT_FOUND);

        // any other problem of the world is passed on unchanged
        when(registry.get(WORLD, VERSION)).thenThrow(new ApiException(ProblemCode.WORLD_NOT_FOUND, "gone"));
        assertCode(() -> service.rollbackModel(P, rollback(TGT)), ProblemCode.WORLD_NOT_FOUND);
        verifyNoInteractions(appender);
        // red when ARCHITECTURE_NOT_ALLOWED of the world is propagated instead of ROLLBACK_TARGET_INVALID
    }

    @Test
    @DisplayName("T26 each command goes through the executor with the participant, ids, type and status 200; a replay is returned as the same instance")
    void commands_buildThePipelineCommandAndReturnTheOutcomeUnchanged() {
        ArchitectureRequest architecture = architecture(2);
        WeightsPatchRequest patch = weights(change(0, 1, 3, 0.25));
        RollbackRequest back = rollback(TGT);

        service.changeArchitecture(P, architecture);
        service.patchWeights(P, patch);
        service.rollbackModel(P, back);

        assertThat(executor.commands).containsExactly(
                new PlayerCommand(P, CMD, 7L, "CHANGE_ARCHITECTURE", architecture, 200),
                new PlayerCommand(P, CMD, 7L, "PATCH_WEIGHTS", patch, 200),
                new PlayerCommand(P, CMD, 7L, "ROLLBACK_MODEL", back, 200));

        CommandOutcome<ModelCommandResponse> stored =
                new CommandOutcome<>(200, new ModelCommandResponse(8L, ModelMapper.toDto(current)), true);
        executor.replay = stored;
        int runsBefore = executor.handlerRuns;
        assertThat(service.changeArchitecture(P, architecture)).isSameAs(stored);
        assertThat(service.patchWeights(P, patch)).isSameAs(stored);
        assertThat(service.rollbackModel(P, back)).isSameAs(stored);
        assertThat(executor.handlerRuns).isEqualTo(runsBefore);
        // red when a command is sent with another type, for example ARCHITECTURE instead of CHANGE_ARCHITECTURE
    }

    @Test
    @DisplayName("T27 a STATE_VERSION_CONFLICT of the executor is propagated; the handler never ran and nothing is appended")
    void commands_staleVersion_arePropagatedUntouched() {
        executor.failure = new ApiException(ProblemCode.STATE_VERSION_CONFLICT, "stale", 9L);

        for (Cmd cmd : Cmd.values()) {
            assertThatThrownBy(() -> run(cmd))
                    .isInstanceOfSatisfying(ApiException.class, e -> {
                        assertThat(e.code()).isEqualTo(ProblemCode.STATE_VERSION_CONFLICT);
                        assertThat(e.currentStateVersion()).isEqualTo(9L);
                    });
        }

        assertThat(executor.handlerRuns).isZero();
        verifyNoInteractions(appender);
        // red when the service catches the ApiException of the executor
    }

    // ---- reads --------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("T28 a trace request that is neither an observation nor an attempt step gives MALFORMED_REQUEST")
    void getDecisionTrace_wrongCombination_isMalformed() {
        List<Double> observation = List.of(1.0, 1.0, 0.0, 0.0);
        assertCode(() -> service.getDecisionTrace(P, null, null, null, null), ProblemCode.MALFORMED_REQUEST);
        assertCode(() -> service.getDecisionTrace(P, null, observation, ATTEMPT, null), ProblemCode.MALFORMED_REQUEST);
        assertCode(() -> service.getDecisionTrace(P, null, null, ATTEMPT, null), ProblemCode.MALFORMED_REQUEST);
        assertCode(() -> service.getDecisionTrace(P, null, null, null, 3), ProblemCode.MALFORMED_REQUEST);
        assertCode(() -> service.getDecisionTrace(P, TGT, null, ATTEMPT, 3), ProblemCode.MALFORMED_REQUEST);
        assertCode(() -> service.getDecisionTrace(P, null, observation, null, 3), ProblemCode.MALFORMED_REQUEST);
        assertCode(() -> service.getDecisionTrace(P, null, observation, ATTEMPT, 3), ProblemCode.MALFORMED_REQUEST);
        // red when attempt mode also accepts a modelId: the fifth call then looks the step up
    }

    @Test
    @DisplayName("T29 attempt mode traces the model frozen for the step with the recorded observation and reports the source")
    void getDecisionTrace_attemptMode_usesTheRecordedStep() {
        when(stepSource.find(P, ATTEMPT, 3)).thenReturn(Optional.of(new RecordedStep(TGT, List.of(0.0, 0.0, 1.0, 0.0))));
        when(stepSource.find(P, ATTEMPT, 5)).thenReturn(Optional.of(new RecordedStep(TGT, List.of(1.0))));

        DecisionTraceResponse trace = service.getDecisionTrace(P, null, null, ATTEMPT, 3);

        assertThat(trace.modelId()).isEqualTo(TGT);
        assertThat(trace.revision()).isEqualTo(2);
        assertThat(trace.source()).isEqualTo(new TraceSourceDto(ATTEMPT, 3));
        assertThat(trace.observation()).containsExactly(0.0, 0.0, 1.0, 0.0);
        assertThat(trace.layers()).hasSize(3);
        assertThat(trace.chosenAction()).isEqualTo("MOVE_LEFT");

        assertCode(() -> service.getDecisionTrace(P, null, null, ATTEMPT, 4), ProblemCode.ATTEMPT_NOT_FOUND);
        assertThatThrownBy(() -> service.getDecisionTrace(P, null, null, ATTEMPT, 5))
                .isInstanceOf(IllegalStateException.class);
        // red when the current model is traced instead of the model of the step: modelId is CUR and there are 2 layers
    }

    @Test
    @DisplayName("T30 static mode traces the current model by default or an own version; a foreign id gives MODEL_NOT_FOUND")
    void getDecisionTrace_staticMode_defaultsToCurrentAndChecksOwnership() {
        DecisionTraceResponse byDefault = service.getDecisionTrace(P, null, List.of(1.0, 1.0, 0.0, 0.0), null, null);
        assertThat(byDefault.modelId()).isEqualTo(CUR);
        assertThat(byDefault.source()).isNull();
        assertThat(byDefault.chosenAction()).isEqualTo("MOVE_LEFT");

        DecisionTraceResponse chosen = service.getDecisionTrace(P, TGT, List.of(0.0, 0.0, 1.0, 0.0), null, null);
        assertThat(chosen.modelId()).isEqualTo(TGT);
        assertThat(chosen.layers()).hasSize(3);

        assertCode(() -> service.getDecisionTrace(P, FOREIGN, List.of(1.0, 1.0, 0.0, 0.0), null, null),
                ProblemCode.MODEL_NOT_FOUND);
        assertCode(() -> service.getDecisionTrace(P, null, List.of(1.0, 1.0, 0.0), null, null),
                ProblemCode.OBSERVATION_SIZE_MISMATCH);

        when(directory.context(P)).thenReturn(unlockedContext(null, 2));
        assertCode(() -> service.getDecisionTrace(P, null, List.of(1.0, 1.0, 0.0, 0.0), null, null), ProblemCode.NO_MODEL);
        // red when the foreign id is ignored and the current model is traced instead
    }

    @Test
    @DisplayName("T31 diff defaults to the current model against its parent; INITIAL against itself; a foreign from gives MODEL_NOT_FOUND")
    void getModelDiff_defaults_followTheParentChain() {
        ModelDiffResponse byDefault = service.getModelDiff(P, null, null);
        assertThat(byDefault.toModelId()).isEqualTo(CUR);
        assertThat(byDefault.fromModelId()).isEqualTo(PAR);
        assertThat(byDefault.comparable()).isTrue();
        assertThat(byDefault.changedCount()).isEqualTo(1);

        ModelDiffResponse explicit = service.getModelDiff(P, INI, PAR);
        assertThat(explicit.fromModelId()).isEqualTo(INI);
        assertThat(explicit.toModelId()).isEqualTo(PAR);
        assertThat(explicit.changedCount()).isEqualTo(1);

        assertCode(() -> service.getModelDiff(P, FOREIGN, null), ProblemCode.MODEL_NOT_FOUND);
        assertCode(() -> service.getModelDiff(P, null, FOREIGN), ProblemCode.MODEL_NOT_FOUND);

        when(directory.context(P)).thenReturn(unlockedContext(INI, 2));
        ModelDiffResponse onInitial = service.getModelDiff(P, null, null);
        assertThat(onInitial.fromModelId()).isEqualTo(INI);
        assertThat(onInitial.toModelId()).isEqualTo(INI);
        assertThat(onInitial.comparable()).isTrue();
        assertThat(onInitial.changedCount()).isZero();
        // red when "from" defaults to the current model: the diff of CUR against CUR has no change
    }

    @Test
    @DisplayName("T32 model, versions, diff and trace never ask the state machine nor run the executor")
    void reads_neverTouchTheGuardsOrThePipeline() {
        when(query.current(P)).thenReturn(ModelMapper.toDto(current));
        when(query.history(P)).thenReturn(List.of(ModelMapper.toSummary(current, CUR)));

        assertThat(service.getCurrentModel(P, null)).isNotNull();
        assertThat(service.listModelVersions(P).items()).hasSize(1);
        assertThat(service.getModelDiff(P, null, null)).isNotNull();
        assertThat(service.getDecisionTrace(P, null, List.of(1.0, 1.0, 0.0, 0.0), null, null)).isNotNull();

        verifyNoInteractions(stateMachine);
        assertThat(executor.commands).isEmpty();
        // red when getModelDiff (or another read) calls a guard of the state machine
    }

    // ---- inspector ----------------------------------------------------------------------------------------------

    private void inspect(Route route) {
        switch (route) {
            case MODEL -> service.inspectModel(ADMIN, SESSION, P, null);
            case VERSIONS -> service.inspectModelVersions(ADMIN, SESSION, P);
            case DIFF -> service.inspectModelDiff(ADMIN, SESSION, P, null, null);
            case TRACE -> service.inspectDecisionTrace(ADMIN, SESSION, P, null, List.of(1.0, 1.0, 0.0, 0.0), null, null);
        }
    }

    @ParameterizedTest(name = "T33 {0}")
    @EnumSource(Route.class)
    @DisplayName("T33 an inspector route refuses a foreign session or a foreign participant before it reads anything")
    void inspector_ownershipOrMembershipFails_readsNothing(Route route) {
        doThrow(new ApiException(ProblemCode.FORBIDDEN, "not your session")).when(sessionQuery).requireOwnedBy(ADMIN, SESSION);
        assertCode(() -> inspect(route), ProblemCode.FORBIDDEN);
        verifyNoInteractions(query, stepSource);
        verify(store, never()).require(any(), any());
        verify(directory, never()).context(any());

        doNothing().when(sessionQuery).requireOwnedBy(ADMIN, SESSION);
        doThrow(new ApiException(ProblemCode.PARTICIPANT_NOT_FOUND, "not in this session"))
                .when(directory).requireInSession(P, SESSION);
        assertCode(() -> inspect(route), ProblemCode.PARTICIPANT_NOT_FOUND);
        verifyNoInteractions(query, stepSource);
        verify(store, never()).require(any(), any());
        verify(directory, never()).context(any());
        // red when an inspector route skips requireInSession (for example inspectDecisionTrace)
    }

    @Test
    @DisplayName("T34 inspector reads use the path participant, also for the attempt step source, and equal the player reads")
    void inspector_reads_equalThePlayerReadsOfThePathParticipant() {
        ModelDto currentDto = ModelMapper.toDto(current);
        ModelDto targetDto = ModelMapper.toDto(target);
        ModelHistoryResponse history = new ModelHistoryResponse(List.of(ModelMapper.toSummary(current, CUR)));
        when(query.current(P)).thenReturn(currentDto);
        when(query.get(P, TGT)).thenReturn(targetDto);
        when(query.history(P)).thenReturn(history.items());
        when(stepSource.find(P, ATTEMPT, 2)).thenReturn(Optional.of(new RecordedStep(TGT, List.of(0.0, 0.0, 1.0, 0.0))));

        assertThat(service.inspectModel(ADMIN, SESSION, P, null)).isEqualTo(currentDto).isEqualTo(service.getCurrentModel(P, null));
        assertThat(service.inspectModel(ADMIN, SESSION, P, TGT)).isEqualTo(targetDto).isEqualTo(service.getCurrentModel(P, TGT));
        assertThat(service.inspectModelVersions(ADMIN, SESSION, P)).isEqualTo(history).isEqualTo(service.listModelVersions(P));
        assertThat(service.inspectModelDiff(ADMIN, SESSION, P, PAR, CUR)).isEqualTo(service.getModelDiff(P, PAR, CUR));
        assertThat(service.inspectModelDiff(ADMIN, SESSION, P, null, null)).isEqualTo(service.getModelDiff(P, null, null));
        DecisionTraceResponse inspected = service.inspectDecisionTrace(ADMIN, SESSION, P, null, null, ATTEMPT, 2);
        assertThat(inspected.modelId()).isEqualTo(TGT);
        assertThat(inspected).isEqualTo(service.getDecisionTrace(P, null, null, ATTEMPT, 2));
        assertThat(service.inspectDecisionTrace(ADMIN, SESSION, P, null, List.of(1.0, 1.0, 0.0, 0.0), null, null))
                .isEqualTo(service.getDecisionTrace(P, null, List.of(1.0, 1.0, 0.0, 0.0), null, null));
        verify(sessionQuery, atLeastOnce()).requireOwnedBy(ADMIN, SESSION);
        verify(directory, atLeastOnce()).requireInSession(P, SESSION);
        // red when the step source is asked with the session id: the step is not found and the trace throws
    }

    // ---- bought sensors survive a rollback and an architecture change (R1-01) ----------------------------------

    private static final List<String> WITH_HAZARD =
            List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right", "hazard_ahead");

    @Test
    @DisplayName("T58 after buying hazard_ahead a rollback to a version from before the purchase gives a current version with the sensor")
    void rollbackModel_targetFromBeforeThePurchase_keepsTheBoughtSensor() {
        when(store.ownedSensorKeys(P)).thenReturn(List.of("hazard_ahead"));

        ModelDto model = service.rollbackModel(P, rollback(TGT)).body().model();

        assertThat(model.origin()).isEqualTo(ModelOrigin.ROLLBACK);
        assertThat(model.parentModelId()).isEqualTo(CUR);
        assertThat(model.sourceModelId()).isEqualTo(TGT);
        assertThat(model.architecture()).usingRecursiveComparison()
                .isEqualTo(factory.architecture(WITH_HAZARD, ACTIONS, List.of(2)));
        verify(adapter).validateArchitecture(new ArchitectureSpec(WITH_HAZARD, List.of(2)), 2);
        ParameterTensor first = model.parameters().weights().get(0);
        ParameterTensor old = target.getParameters().weights().get(0);
        assertThat(first.rows()).isEqualTo(2);
        assertThat(first.cols()).isEqualTo(5);
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 4; col++) {
                assertThat(first.values()[row * 5 + col]).isEqualTo(old.values()[row * 4 + col]);
            }
            assertThat(first.values()[row * 5 + 4]).as("restored hazard_ahead, row %d", row).isEqualTo(0.0);
        }
        assertThat(model.parameters().weights().get(1).values())
                .containsExactly(target.getParameters().weights().get(1).values());
        for (int layer = 0; layer < 2; layer++) {
            assertThat(model.parameters().biases().get(layer)).containsExactly(target.getParameters().biases().get(layer));
        }
        // red when the rollback takes the target's keys only: the new current version then has 4 inputs
    }

    @Test
    @DisplayName("T60 the restored input has zero weights: Q-values of the rollback target are bitwise equal for every observation with hazard_ahead = 0")
    void rollbackModel_restoredInput_keepsTheTargetsQValues() {
        when(store.ownedSensorKeys(P)).thenReturn(List.of("hazard_ahead"));

        ModelDto model = service.rollbackModel(P, rollback(TGT)).body().model();

        DenseNetwork network = new DenseNetwork();
        ModelSnapshot before = ModelMapper.toSnapshot(target);
        ModelSnapshot after = new ModelSnapshot(model.id(), model.revision(), CUR, model.architecture(), model.parameters(),
                model.sha256());
        for (int i = 0; i < 16; i++) {
            double[] x = {i & 1, (i >> 1) & 1, (i >> 2) & 1, (i >> 3) & 1};
            double[] qBefore = network.predictQ(before, x);
            double[] qAfter = network.predictQ(after, new double[] {x[0], x[1], x[2], x[3], 0.0});
            for (int action = 0; action < 3; action++) {
                assertThat(qAfter[action]).as("input %d action %d", i, action).isEqualTo(qBefore[action]);
            }
        }
        // red when the restored column gets fresh seeded weights instead of zeros
    }

    @Test
    @DisplayName("T61 an architecture change of a current version without the bought sensor gives a version with it")
    void changeArchitecture_currentWithoutTheBoughtSensor_addsIt() {
        when(store.ownedSensorKeys(P)).thenReturn(List.of("hazard_ahead"));

        ModelDto model = service.changeArchitecture(P, architecture(3)).body().model();

        assertThat(model.architecture().observationKeys()).containsExactlyElementsOf(WITH_HAZARD);
        assertThat(model.parameters().weights().get(0).cols()).isEqualTo(5);
        verify(adapter).validateArchitecture(new ArchitectureSpec(WITH_HAZARD, List.of(3)), 2);
        // red when the keys are the current model's only: the version then has 4 inputs
    }
}
