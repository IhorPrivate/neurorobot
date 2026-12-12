package ua.nure.neurorobot.models.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.JsonNode;
import ua.nure.neurorobot.ai.DenseModelFactory;
import ua.nure.neurorobot.ai.DenseModelValidator;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.ai.ParameterTensor;
import ua.nure.neurorobot.infra.config.NeurorobotProperties;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.models.model.ModelVersion;
import ua.nure.neurorobot.sessions.service.ParticipantActivity;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;
import ua.nure.neurorobot.sessions.service.SessionState;
import ua.nure.neurorobot.worlds.sdk.ActionKey;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.ObservationKey;
import ua.nure.neurorobot.worlds.sdk.TrainingDefaults;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;
import ua.nure.neurorobot.worlds.sdk.WorldType;

/**
 * Shared builders of the models tests: the robotics manifest parts of contract section 17, the reference models of
 * section 10, entities with a chosen id and the contexts of the command pipeline.
 */
final class ModelTestData {

    static final UUID P = UUID.fromString("00000000-0000-0000-0000-000000000001");
    static final UUID SESSION = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
    static final String WORLD = "robotics";
    static final String VERSION = "1.0.0";
    static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

    static final List<String> BASE_KEYS = List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right");
    static final List<String> ACTIONS = List.of("MOVE_FORWARD", "MOVE_LEFT", "MOVE_RIGHT");

    static final DenseModelFactory FACTORY = new DenseModelFactory();
    static final DenseModelValidator VALIDATOR = new DenseModelValidator();

    private ModelTestData() {
    }

    /** Observation keys of the manifest in manifest order. */
    static List<ObservationKey> observationKeys() {
        return List.of(
                new ObservationKey("wall_ahead", "Wall ahead", "d", 0, 1, true),
                new ObservationKey("goal_ahead", "Finish in front", "d", 0, 1, true),
                new ObservationKey("goal_left", "Finish left", "d", 0, 1, true),
                new ObservationKey("goal_right", "Finish right", "d", 0, 1, true),
                new ObservationKey("hazard_ahead", "Danger ahead", "d", 0, 1, false),
                new ObservationKey("bonus_side", "Bonus beside", "d", -1, 1, false));
    }

    /** Hyperparameters of section 17: clip 1.0, initial range 0.5. */
    static TrainingDefaults trainingDefaults() {
        return new TrainingDefaults("dqn-simple", 0.05, 0.9, 2000, 16, 50, 32, 1.0, 1.0, 0.5, 2);
    }

    /** Level 1 has no editable weights, level 2 edits every weight and bias. */
    static LevelDefinition level(int stage) {
        List<String> selectors = stage == 1 ? List.of() : List.of("w:*:*:*", "b:*:*");
        return new LevelDefinition(stage, stage == 1 ? "Architect" : "Trainer", 3, 30, 400, BASE_KEYS,
                List.of(List.of(), List.of(2), List.of(3)), List.of(), selectors, List.of(), List.of(),
                stage == 1 ? 1001L : 2002L);
    }

    /** The robotics manifest with the parts models read; the other parts are not used by this module. */
    static WorldManifest manifest() {
        return new WorldManifest(WORLD, VERSION, "Robotics", "d", WorldType.GRID_NAVIGATION, observationKeys(),
                List.of(new ActionKey("MOVE_FORWARD", "Forward", "d"), new ActionKey("MOVE_LEFT", "Left", "d"),
                        new ActionKey("MOVE_RIGHT", "Right", "d")),
                List.of(level(1), level(2)), null, null, null, null, null, trainingDefaults(), null, 0.05,
                List.of(), null, Map.of());
    }

    /** Properties with the given version limit; the rest is irrelevant to models. */
    static NeurorobotProperties properties(int maxModelVersions) {
        return new NeurorobotProperties("http://localhost:5173",
                new NeurorobotProperties.Docs(false),
                new NeurorobotProperties.Web(true, 65536),
                new NeurorobotProperties.Limits(40, maxModelVersions, Duration.ofHours(4), Duration.ofMinutes(30),
                        Duration.ofSeconds(45)),
                new NeurorobotProperties.RateLimits(5, 10, 5, 30, 120, 30),
                new NeurorobotProperties.Purge(Duration.ofMinutes(10), Duration.ofHours(24)));
    }

    /** Direct model, 4 base inputs, 3 actions. */
    static ModelArchitecture directArchitecture() {
        return FACTORY.architecture(BASE_KEYS, ACTIONS, List.of());
    }

    /** Model with two hidden neurons, 4 base inputs, 3 actions. */
    static ModelArchitecture hiddenArchitecture() {
        return FACTORY.architecture(BASE_KEYS, ACTIONS, List.of(2));
    }

    /** Reference direct model of contract section 10. */
    static ModelParameters referenceDirect() {
        return new ModelParameters(1,
                List.of(new ParameterTensor(3, 4, new double[] {-1, 0.5, 0, 0, 0, 0, 0.3, 0, 0, 0, 0, 0.3})),
                List.of(new double[] {0, 0.05, 0}));
    }

    /** Reference direct model with the weight at flat index {@code index} of layer 0 set to {@code value}. */
    static ModelParameters directWith(int index, double value) {
        ModelParameters base = referenceDirect();
        double[] values = base.weights().get(0).values().clone();
        values[index] = value;
        return new ModelParameters(1, List.of(new ParameterTensor(3, 4, values)), base.biases());
    }

    /** Reference model with two hidden neurons of contract section 10. */
    static ModelParameters referenceHidden() {
        return new ModelParameters(1,
                List.of(new ParameterTensor(2, 4, new double[] {-1, 1, 0, 0, 0, 0, 1, -1}),
                        new ParameterTensor(3, 2, new double[] {1, 0, 0, 0.5, 0, -0.5})),
                List.of(new double[] {0, 0}, new double[] {0, 0.05, 0}));
    }

    /** An entity of participant {@link #P} with a chosen id (the id has no setter). */
    static ModelVersion version(UUID id, int revision, ModelOrigin origin, UUID parent, ModelArchitecture architecture,
                                ModelParameters parameters, JsonNode meta) {
        ModelVersion v = new ModelVersion();
        ReflectionTestUtils.setField(v, "id", id);
        v.setParticipantId(P);
        v.setParentModelId(parent);
        v.setRevision(revision);
        v.setStageNo(1);
        v.setOrigin(origin);
        v.setArchitecture(architecture);
        v.setParameters(parameters);
        v.setParametersSha256(VALIDATOR.computeHash(parameters));
        v.setMeta(meta == null ? ModelMapper.meta(null, null, null) : meta);
        v.setCreatedAt(NOW);
        return v;
    }

    /** What the store would return for a new version: a fresh id and the given hash and time. */
    static ModelVersion saved(NewModelVersion n, String sha256, Instant createdAt) {
        ModelVersion v = new ModelVersion();
        ReflectionTestUtils.setField(v, "id", UUID.randomUUID());
        v.setParticipantId(n.participantId());
        v.setParentModelId(n.parentModelId());
        v.setRevision(n.revision());
        v.setStageNo(n.stageNo());
        v.setOrigin(n.origin());
        v.setArchitecture(n.architecture());
        v.setParameters(n.parameters());
        v.setParametersSha256(sha256);
        v.setMeta(n.meta());
        v.setCreatedAt(createdAt);
        return v;
    }

    /** {@link #saved(NewModelVersion, String, Instant)} with the real hash and {@link #NOW}. */
    static ModelVersion saved(NewModelVersion n) {
        return saved(n, VALIDATOR.computeHash(n.parameters()), NOW);
    }

    /** Facts of a participant at a stage, with a free level and no activity. */
    static ParticipantActivity activity(int stage) {
        return new ParticipantActivity(stage, StageStatus.OPEN, 0, 3, false, false, true, stage == 2);
    }

    /**
     * Context of a running command: state version 7 before, 8 after.
     *
     * @param currentModelId pointer of the participant, or null
     * @param stage          stage of the participant
     */
    static PlayerContext context(UUID currentModelId, int stage) {
        return new PlayerContext(P, SESSION, new SessionState(SessionStatus.ACTIVE, stage, false, 5), activity(stage),
                WORLD, VERSION, currentModelId, 100, 7L, 8L);
    }

    /** Context as {@code ParticipantDirectory.context} gives it outside a command: next equals the current version. */
    static PlayerContext unlockedContext(UUID currentModelId, int stage) {
        return new PlayerContext(P, SESSION, new SessionState(SessionStatus.ACTIVE, stage, false, 5), activity(stage),
                WORLD, VERSION, currentModelId, 100, 7L, 7L);
    }

    /** Asserts that the call throws an {@link ApiException} with the code. */
    static void assertCode(ThrowingCallable call, ProblemCode code) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(code));
    }

    /** Compares parameters by content ({@code double[]} has no value equality). */
    static void assertSameParameters(ModelParameters actual, ModelParameters expected) {
        assertThat(actual).usingRecursiveComparison().isEqualTo(expected);
    }
}
