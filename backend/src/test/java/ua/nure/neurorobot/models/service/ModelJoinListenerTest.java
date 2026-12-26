package ua.nure.neurorobot.models.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static ua.nure.neurorobot.models.service.ModelTestData.ACTIONS;
import static ua.nure.neurorobot.models.service.ModelTestData.BASE_KEYS;
import static ua.nure.neurorobot.models.service.ModelTestData.FACTORY;
import static ua.nure.neurorobot.models.service.ModelTestData.NOW;
import static ua.nure.neurorobot.models.service.ModelTestData.P;
import static ua.nure.neurorobot.models.service.ModelTestData.SESSION;
import static ua.nure.neurorobot.models.service.ModelTestData.VERSION;
import static ua.nure.neurorobot.models.service.ModelTestData.WORLD;
import static ua.nure.neurorobot.models.service.ModelTestData.assertSameParameters;

import java.lang.reflect.Method;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import ua.nure.neurorobot.ai.ModelArchitecture;
import ua.nure.neurorobot.events.api.ParticipantJoined;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.sessions.service.SessionQuery;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;
import ua.nure.neurorobot.worlds.service.WorldConfigService;
import ua.nure.neurorobot.worlds.service.WorldRegistry;

class ModelJoinListenerTest {

    private final SessionQuery sessions = mock(SessionQuery.class);
    private final WorldRegistry registry = mock(WorldRegistry.class);
    private final WorldConfigService config = mock(WorldConfigService.class);
    private final WorldAdapter adapter = mock(WorldAdapter.class);
    private final ModelVersionAppender appender = mock(ModelVersionAppender.class);
    private final ModelJoinListener listener = new ModelJoinListener(sessions, new WorldRules(registry, config), FACTORY, appender);

    @BeforeEach
    void setUp() {
        when(sessions.world(SESSION)).thenReturn(new SessionWorld(WORLD, VERSION, 42L));
        when(registry.get(WORLD, VERSION)).thenReturn(adapter);
        when(adapter.manifest()).thenReturn(ModelTestData.manifest());
        when(config.getStageDefinition(WORLD, VERSION, 1)).thenReturn(ModelTestData.level(1));
        when(config.getStageDefinition(WORLD, VERSION, 2)).thenReturn(ModelTestData.level(2));
    }

    private NewModelVersion join(int sessionStage) {
        listener.onParticipantJoined(new ParticipantJoined(SESSION, P, sessionStage, NOW));
        ArgumentCaptor<NewModelVersion> captor = ArgumentCaptor.forClass(NewModelVersion.class);
        verify(appender, atLeastOnce()).append(captor.capture(), anyDouble(), anyLong());
        return captor.getValue();
    }

    @Test
    @DisplayName("T43 joining at session stage 0 gives INITIAL revision 1 at stage 1 with the level-1 keys, no hidden layer and seeded weights; stage 2 gives stage 2")
    void onParticipantJoined_createsTheInitialModelOfTheClampedStage() {
        NewModelVersion lobby = join(0);

        ModelArchitecture direct = FACTORY.architecture(BASE_KEYS, ACTIONS, List.of());
        assertThat(lobby.origin()).isEqualTo(ModelOrigin.INITIAL);
        assertThat(lobby.stageNo()).isEqualTo(1);
        assertThat(lobby.revision()).isEqualTo(1);
        assertThat(lobby.parentModelId()).isNull();
        assertThat(lobby.participantId()).isEqualTo(P);
        assertThat(lobby.sessionId()).isEqualTo(SESSION);
        assertThat(lobby.architecture()).usingRecursiveComparison().isEqualTo(direct);
        assertThat(ModelMapper.hiddenLayerSizes(lobby.architecture())).isEmpty();
        assertSameParameters(lobby.parameters(), FACTORY.initialise(direct, ModelSeeds.forRevision(P, 1), 0.5));

        assertThat(join(1).stageNo()).isEqualTo(1);
        NewModelVersion second = join(2);
        assertThat(second.stageNo()).isEqualTo(2);
        assertThat(second.origin()).isEqualTo(ModelOrigin.INITIAL);
        assertThat(second.revision()).isEqualTo(1);
        assertThat(join(3).stageNo()).isEqualTo(2);
        // red when the stage of the version is the raw session stage: 0 is then stored for a lobby join
    }

    // red when: the join clamps the stage to 2
    @Test
    @DisplayName("T43b A15 with a five-level manifest the version takes stage 3 and 5; a two-level manifest caps stage 3 at 2")
    void onParticipantJoined_clampsToTheLevelsOfTheManifest() {
        WorldManifest base = ModelTestData.manifest();
        List<LevelDefinition> levels = IntStream.rangeClosed(1, 5).mapToObj(ModelTestData::level).toList();
        when(adapter.manifest()).thenReturn(new WorldManifest(base.key(), base.version(), base.title(), base.description(),
                base.type(), base.observations(), base.actions(), levels, base.rewardPolicy(), base.scoringPolicy(),
                base.strategies(), base.economy(), base.upgrades(), base.trainingDefaults(), base.trainingLimits(),
                base.weightStep(), base.presenterNotes(), base.cta(), base.assets()));
        for (int stage = 3; stage <= 5; stage++) {
            when(config.getStageDefinition(WORLD, VERSION, stage)).thenReturn(ModelTestData.level(stage));
        }

        assertThat(join(3).stageNo()).isEqualTo(3);
        assertThat(join(5).stageNo()).isEqualTo(5);
        assertThat(join(0).stageNo()).isEqualTo(1);

        when(adapter.manifest()).thenReturn(base);
        assertThat(join(3).stageNo()).isEqualTo(2);
    }

    @Test
    @DisplayName("T44 the listener method carries @EventListener and @Order(40), before the wallet listener at 50")
    void onParticipantJoined_isAnOrderedEventListener() throws NoSuchMethodException {
        Method method = ModelJoinListener.class.getDeclaredMethod("onParticipantJoined", ParticipantJoined.class);

        assertThat(method.isAnnotationPresent(EventListener.class)).isTrue();
        assertThat(method.getAnnotation(Order.class)).isNotNull();
        assertThat(method.getAnnotation(Order.class).value()).isEqualTo(40);
        // red when the order is changed to 60: the model would be created after the wallet and the scores
    }
}
