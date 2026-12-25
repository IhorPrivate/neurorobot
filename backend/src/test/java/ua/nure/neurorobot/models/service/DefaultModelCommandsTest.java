package ua.nure.neurorobot.models.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static ua.nure.neurorobot.models.service.ModelTestData.ACTIONS;
import static ua.nure.neurorobot.models.service.ModelTestData.BASE_KEYS;
import static ua.nure.neurorobot.models.service.ModelTestData.FACTORY;
import static ua.nure.neurorobot.models.service.ModelTestData.NOW;
import static ua.nure.neurorobot.models.service.ModelTestData.P;
import static ua.nure.neurorobot.models.service.ModelTestData.VALIDATOR;
import static ua.nure.neurorobot.models.service.ModelTestData.VERSION;
import static ua.nure.neurorobot.models.service.ModelTestData.WORLD;
import static ua.nure.neurorobot.models.service.ModelTestData.directArchitecture;
import static ua.nure.neurorobot.models.service.ModelTestData.directWith;
import static ua.nure.neurorobot.models.service.ModelTestData.referenceDirect;
import static ua.nure.neurorobot.models.service.ModelTestData.unlockedContext;
import static ua.nure.neurorobot.models.service.ModelTestData.version;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import ua.nure.neurorobot.ai.DenseNetwork;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.ai.ParameterTensor;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.models.dto.ModelUpdatedData;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.participants.service.ParticipantStateService;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;
import ua.nure.neurorobot.worlds.sdk.ArchitectureSpec;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;
import ua.nure.neurorobot.worlds.service.WorldConfigService;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

/** The real appender and validator run behind the commands, so shape and range problems surface as in production. */
class DefaultModelCommandsTest {

    private static final UUID CUR = UUID.fromString("00000000-0000-0000-0000-0000000000c1");
    private static final UUID PAR = UUID.fromString("00000000-0000-0000-0000-0000000000c3");
    private static final UUID JOB = UUID.fromString("00000000-0000-0000-0000-0000000000e1");

    private final ModelVersionStore store = mock(ModelVersionStore.class);
    private final ParticipantStateService participantState = mock(ParticipantStateService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final RealtimePublisher realtime = mock(RealtimePublisher.class);
    private final ParticipantDirectory directory = mock(ParticipantDirectory.class);
    private final WorldRegistry registry = mock(WorldRegistry.class);
    private final WorldConfigService config = mock(WorldConfigService.class);
    private final WorldAdapter adapter = mock(WorldAdapter.class);
    private final ModelVersionAppender appender = new ModelVersionAppender(store, VALIDATOR, participantState, events,
            realtime, Clock.fixed(NOW, ZoneOffset.UTC));
    private final DefaultModelCommands commands =
            new DefaultModelCommands(store, appender, directory, new WorldRules(registry, config), FACTORY);

    @BeforeEach
    void setUp() {
        when(store.save(any(NewModelVersion.class), anyString(), any()))
                .thenAnswer(call -> ModelTestData.saved(call.getArgument(0), call.getArgument(1), call.getArgument(2)));
        when(store.nextRevision(P)).thenReturn(4);
        when(registry.get(WORLD, VERSION)).thenReturn(adapter);
        when(adapter.manifest()).thenReturn(ModelTestData.manifest());
        when(directory.context(P)).thenReturn(unlockedContext(CUR, 2));
        when(store.require(P, CUR)).thenReturn(
                version(CUR, 3, ModelOrigin.MANUAL_WEIGHTS, PAR, directArchitecture(), referenceDirect(), null));
    }

    private NewModelVersion savedVersion() {
        ArgumentCaptor<NewModelVersion> captor = ArgumentCaptor.forClass(NewModelVersion.class);
        verify(store, times(1)).save(captor.capture(), anyString(), any());
        return captor.getValue();
    }

    @Test
    @DisplayName("T38 appendTrained makes a TRAINED version with the current parent and architecture, trainingJobId, state version context + 1 and the context stage")
    void appendTrained_validParameters_makesTrainedVersionOfTheCurrentModel() {
        ModelParameters trained = directWith(5, 0.9);

        ModelDto dto = commands.appendTrained(P, JOB, trained);

        NewModelVersion saved = savedVersion();
        assertThat(saved.origin()).isEqualTo(ModelOrigin.TRAINED);
        assertThat(saved.parentModelId()).isEqualTo(CUR);
        assertThat(saved.revision()).isEqualTo(4);
        assertThat(saved.stageNo()).isEqualTo(2);
        assertThat(saved.architecture()).usingRecursiveComparison().isEqualTo(directArchitecture());
        assertThat(saved.meta().get("trainingJobId").asString()).isEqualTo(JOB.toString());
        assertThat(dto.origin()).isEqualTo(ModelOrigin.TRAINED);
        assertThat(dto.parentModelId()).isEqualTo(CUR);
        assertThat(dto.parameters().weights().get(0).values()[5]).isEqualTo(0.9);
        ArgumentCaptor<RealtimeMessage> message = ArgumentCaptor.forClass(RealtimeMessage.class);
        verify(realtime).publishAfterCommit(message.capture());
        assertThat(message.getValue().data()).isInstanceOfSatisfying(ModelUpdatedData.class,
                data -> assertThat(data.stateVersion()).isEqualTo(8L));
        // red when the state version of the event is the one of the context (7) instead of context + 1
    }

    // red when: stage() clamps the context stage to 2
    @Test
    @DisplayName("T38b A16 at stage 4 of a five-level manifest appendTrained and extendObservations store stage 4")
    void appendTrainedAndExtend_atStageFour_storeStageFour() {
        WorldManifest base = ModelTestData.manifest();
        List<LevelDefinition> levels = IntStream.rangeClosed(1, 5).mapToObj(ModelTestData::level).toList();
        when(adapter.manifest()).thenReturn(new WorldManifest(base.key(), base.version(), base.title(), base.description(),
                base.type(), base.observations(), base.actions(), levels, base.rewardPolicy(), base.scoringPolicy(),
                base.strategies(), base.economy(), base.upgrades(), base.trainingDefaults(), base.trainingLimits(),
                base.weightStep(), base.presenterNotes(), base.cta(), base.assets()));
        when(directory.context(P)).thenReturn(unlockedContext(CUR, 4));

        commands.appendTrained(P, JOB, directWith(5, 0.9));
        commands.extendObservations(P, List.of("hazard_ahead"));

        ArgumentCaptor<NewModelVersion> saved = ArgumentCaptor.forClass(NewModelVersion.class);
        verify(store, times(2)).save(saved.capture(), anyString(), any());
        assertThat(saved.getAllValues()).extracting(NewModelVersion::stageNo).containsExactly(4, 4);
        verify(adapter).validateArchitecture(any(ArchitectureSpec.class), eq(4));
    }

    @Test
    @DisplayName("T39 appendTrained with 200 versions already stored still appends; a tensor of the wrong shape throws IllegalArgumentException")
    void appendTrained_atTheVersionLimit_appendsAndRefusesWrongShape() {
        when(store.count(P)).thenReturn(200L);

        ModelDto dto = commands.appendTrained(P, JOB, directWith(5, 0.9));

        assertThat(dto.origin()).isEqualTo(ModelOrigin.TRAINED);
        ModelParameters wrongShape = new ModelParameters(1, List.of(new ParameterTensor(2, 4, new double[8])),
                List.of(new double[2]));
        assertThatThrownBy(() -> commands.appendTrained(P, JOB, wrongShape)).isInstanceOf(IllegalArgumentException.class);
        verify(store, times(1)).save(any(NewModelVersion.class), anyString(), any());
        // red when the version limit is checked here: the paid result is then refused with MODEL_VERSION_LIMIT
    }

    @Test
    @DisplayName("T40 a new sensor key lands in manifest order with a zero column; Q-values stay the same for 8 inputs with hazard_ahead = 1")
    void extendObservations_newSensor_keepsLearnedBehaviour() {
        List<String> ownedKeys = new ArrayList<>(BASE_KEYS);
        ownedKeys.add("bonus_side");
        ModelArchitecture owned = FACTORY.architecture(ownedKeys, ACTIONS, List.of(2));
        ModelParameters seeded = FACTORY.initialise(owned, 5L, 0.5);
        ModelParameters learned = new ModelParameters(1, seeded.weights(),
                List.of(new double[] {0.1, -0.2}, new double[] {0.05, 0.0, -0.1}));
        when(store.require(P, CUR)).thenReturn(version(CUR, 3, ModelOrigin.TRAINED, PAR, owned, learned, null));

        ModelDto dto = commands.extendObservations(P, List.of("hazard_ahead"));

        assertThat(dto.origin()).isEqualTo(ModelOrigin.UPGRADE);
        assertThat(dto.architecture().observationKeys())
                .containsExactly("wall_ahead", "goal_ahead", "goal_left", "goal_right", "hazard_ahead", "bonus_side");
        ParameterTensor first = dto.parameters().weights().get(0);
        ParameterTensor old = learned.weights().get(0);
        assertThat(first.rows()).isEqualTo(2);
        assertThat(first.cols()).isEqualTo(6);
        for (int row = 0; row < 2; row++) {
            assertThat(first.values()[row * 6 + 4]).as("new hazard_ahead column, row %d", row).isEqualTo(0.0);
            for (int col = 0; col < 4; col++) {
                assertThat(first.values()[row * 6 + col]).isEqualTo(old.values()[row * 5 + col]);
            }
            assertThat(first.values()[row * 6 + 5]).as("bonus_side moved to the last column").isEqualTo(old.values()[row * 5 + 4]);
        }

        DenseNetwork network = new DenseNetwork();
        ModelSnapshot before = new ModelSnapshot(CUR, 3, PAR, owned, learned, "h");
        ModelSnapshot after = new ModelSnapshot(dto.id(), dto.revision(), CUR, dto.architecture(), dto.parameters(), dto.sha256());
        for (int i = 0; i < 8; i++) {
            double goalAhead = i & 1;
            double goalLeft = (i >> 1) & 1;
            double bonus = (i & 4) == 0 ? 0.0 : -1.0;
            double[] qBefore = network.predictQ(before, new double[] {0, goalAhead, goalLeft, 0, bonus});
            double[] qAfter = network.predictQ(after, new double[] {0, goalAhead, goalLeft, 0, 1, bonus});
            for (int action = 0; action < 3; action++) {
                assertThat(qAfter[action]).as("input %d action %d", i, action).isEqualTo(qBefore[action]);
            }
        }
        // red when the new key is appended at the end: hazard_ahead then follows bonus_side and the columns shift
    }

    @Test
    @DisplayName("T41 a key already owned returns the current model without a version; an unknown key throws; an UPGRADE records addedObservationKeys")
    void extendObservations_ownedUnknownAndNewKeys_followTheUpgradeRules() {
        ModelDto unchanged = commands.extendObservations(P, List.of("wall_ahead"));
        assertThat(unchanged.id()).isEqualTo(CUR);
        assertThat(unchanged.origin()).isEqualTo(ModelOrigin.MANUAL_WEIGHTS);
        assertThat(commands.extendObservations(P, List.of()).id()).isEqualTo(CUR);
        verify(store, never()).save(any(NewModelVersion.class), anyString(), any());

        assertThatThrownBy(() -> commands.extendObservations(P, List.of("infrared_ahead")))
                .isInstanceOf(IllegalArgumentException.class);
        verify(store, never()).save(any(NewModelVersion.class), anyString(), any());

        ModelDto upgraded = commands.extendObservations(P, List.of("hazard_ahead"));

        assertThat(upgraded.origin()).isEqualTo(ModelOrigin.UPGRADE);
        assertThat(upgraded.parentModelId()).isEqualTo(CUR);
        NewModelVersion saved = savedVersion();
        assertThat(saved.meta().get("addedObservationKeys").size()).isEqualTo(1);
        assertThat(saved.meta().get("addedObservationKeys").get(0).asString()).isEqualTo("hazard_ahead");
        assertThat(saved.architecture().observationKeys()).hasSize(5);
        // red when a version is created although every key is owned already
    }

    @Test
    @DisplayName("T59 buying bonus_side when the current version lacks the owned hazard_ahead gives both sensors in manifest order with zero columns")
    void extendObservations_currentWithoutAnOwnedSensor_restoresItInManifestOrder() {
        when(store.ownedSensorKeys(P)).thenReturn(List.of("hazard_ahead"));

        ModelDto dto = commands.extendObservations(P, List.of("bonus_side"));

        assertThat(dto.origin()).isEqualTo(ModelOrigin.UPGRADE);
        assertThat(dto.architecture().observationKeys())
                .containsExactly("wall_ahead", "goal_ahead", "goal_left", "goal_right", "hazard_ahead", "bonus_side");
        ParameterTensor first = dto.parameters().weights().get(0);
        ParameterTensor old = referenceDirect().weights().get(0);
        assertThat(first.cols()).isEqualTo(6);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 4; col++) {
                assertThat(first.values()[row * 6 + col]).isEqualTo(old.values()[row * 4 + col]);
            }
            assertThat(first.values()[row * 6 + 4]).as("hazard_ahead, row %d", row).isEqualTo(0.0);
            assertThat(first.values()[row * 6 + 5]).as("bonus_side, row %d", row).isEqualTo(0.0);
        }
        NewModelVersion saved = savedVersion();
        assertThat(saved.meta().get("addedObservationKeys").size()).isEqualTo(2);

        // a sensor already owned and present in the current version makes no version
        when(store.require(P, CUR)).thenReturn(version(CUR, 4, ModelOrigin.UPGRADE, PAR,
                FACTORY.architecture(List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right", "hazard_ahead"), ACTIONS,
                        List.of()),
                FACTORY.extendInputs(directArchitecture(), referenceDirect(), FACTORY.architecture(
                        List.of("wall_ahead", "goal_ahead", "goal_left", "goal_right", "hazard_ahead"), ACTIONS, List.of())),
                null));
        assertThat(commands.extendObservations(P, List.of("hazard_ahead")).id()).isEqualTo(CUR);
        verify(store, times(1)).save(any(NewModelVersion.class), anyString(), any());
        // red when the owned keys are left out of the union: the version then has the base keys and bonus_side only
    }
}
