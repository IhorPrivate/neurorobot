package ua.nure.neurorobot.models.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static ua.nure.neurorobot.models.service.ModelTestData.NOW;
import static ua.nure.neurorobot.models.service.ModelTestData.P;
import static ua.nure.neurorobot.models.service.ModelTestData.SESSION;
import static ua.nure.neurorobot.models.service.ModelTestData.VALIDATOR;
import static ua.nure.neurorobot.models.service.ModelTestData.directArchitecture;
import static ua.nure.neurorobot.models.service.ModelTestData.referenceDirect;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.ai.ParameterTensor;
import ua.nure.neurorobot.events.api.ModelVersionCreated;
import ua.nure.neurorobot.models.dto.ModelOrigin;
import ua.nure.neurorobot.models.dto.ModelUpdatedData;
import ua.nure.neurorobot.models.model.ModelVersion;
import ua.nure.neurorobot.participants.service.ParticipantStateService;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.realtime.service.RealtimePublisher;

class ModelVersionAppenderTest {

    private static final UUID PARENT = UUID.fromString("00000000-0000-0000-0000-0000000000e1");

    private final ModelVersionStore store = mock(ModelVersionStore.class);
    private final ParticipantStateService participantState = mock(ParticipantStateService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final RealtimePublisher realtime = mock(RealtimePublisher.class);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final ModelVersionAppender appender =
            new ModelVersionAppender(store, VALIDATOR, participantState, events, realtime, clock);

    ModelVersionAppenderTest() {
        when(store.save(any(NewModelVersion.class), anyString(), any()))
                .thenAnswer(call -> ModelTestData.saved(call.getArgument(0), call.getArgument(1), call.getArgument(2)));
    }

    private static NewModelVersion next(ModelOrigin origin, ModelParameters parameters) {
        UUID parent = origin == ModelOrigin.INITIAL ? null : PARENT;
        int revision = origin == ModelOrigin.INITIAL ? 1 : 4;
        return new NewModelVersion(P, SESSION, parent, revision, 2, origin, directArchitecture(), parameters,
                ModelMapper.meta(null, null, null));
    }

    @Test
    @DisplayName("T35 append saves with the revision, clock time and validator hash, then sets the pointer, then publishes ModelVersionCreated")
    void append_validVersion_savesPointsAndJournals() {
        ModelParameters parameters = referenceDirect();

        ModelVersion saved = appender.append(next(ModelOrigin.ARCHITECTURE, parameters), 1.0, 8L);

        assertThat(saved.getRevision()).isEqualTo(4);
        assertThat(saved.getCreatedAt()).isEqualTo(NOW);
        assertThat(saved.getParametersSha256()).isEqualTo(VALIDATOR.computeHash(parameters));
        assertThat(saved.getParentModelId()).isEqualTo(PARENT);
        InOrder order = inOrder(store, participantState);
        order.verify(store).save(any(NewModelVersion.class), anyString(), any());
        order.verify(participantState).setCurrentModel(P, saved.getId());
        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue())
                .isEqualTo(new ModelVersionCreated(SESSION, P, saved.getId(), 4, "ARCHITECTURE", 2, NOW));
        // red when the pointer is set before the version is saved (the foreign key needs the row first)
    }

    @Test
    @DisplayName("T36 a non-INITIAL version publishes model.updated once to PLAYER and ADMIN with the given state version; INITIAL publishes none")
    void append_nonInitial_publishesModelUpdatedToPlayerAndAdmin_initialDoesNot() {
        ModelVersion saved = appender.append(next(ModelOrigin.MANUAL_WEIGHTS, referenceDirect()), 1.0, 8L);

        ArgumentCaptor<RealtimeMessage> message = ArgumentCaptor.forClass(RealtimeMessage.class);
        verify(realtime).publishAfterCommit(message.capture());
        RealtimeMessage sent = message.getValue();
        assertThat(sent.audiences()).isEqualTo(Set.of(Audience.PLAYER, Audience.ADMIN));
        assertThat(sent.type()).isEqualTo("model.updated");
        assertThat(sent.sessionId()).isEqualTo(SESSION);
        assertThat(sent.participantId()).isEqualTo(P);
        assertThat(sent.data()).isInstanceOfSatisfying(ModelUpdatedData.class, data -> {
            assertThat(data.stateVersion()).isEqualTo(8L);
            assertThat(data.modelId()).isEqualTo(saved.getId());
            assertThat(data.revision()).isEqualTo(4);
            assertThat(data.origin()).isEqualTo(ModelOrigin.MANUAL_WEIGHTS);
        });

        ModelVersionStore initialStore = mock(ModelVersionStore.class);
        when(initialStore.save(any(NewModelVersion.class), anyString(), any()))
                .thenAnswer(call -> ModelTestData.saved(call.getArgument(0), call.getArgument(1), call.getArgument(2)));
        RealtimePublisher silent = mock(RealtimePublisher.class);
        ApplicationEventPublisher journal = mock(ApplicationEventPublisher.class);
        new ModelVersionAppender(initialStore, VALIDATOR, participantState, journal, silent, clock)
                .append(next(ModelOrigin.INITIAL, referenceDirect()), 1.0, 0L);
        verify(silent, never()).publishAfterCommit(any());
        verify(journal).publishEvent(any(ModelVersionCreated.class));
        // red when INITIAL also publishes model.updated
    }

    @Test
    @DisplayName("T37 parameters with NaN or beyond the clip throw IllegalArgumentException and store, point and publish nothing")
    void append_nanOrBeyondClip_isRefusedBeforeAnySideEffect() {
        double[] withNan = referenceDirect().weights().get(0).values().clone();
        withNan[3] = Double.NaN;
        ModelParameters nan = new ModelParameters(1, List.of(new ParameterTensor(3, 4, withNan)), referenceDirect().biases());
        double[] tooBig = referenceDirect().weights().get(0).values().clone();
        tooBig[3] = 1.5;
        ModelParameters beyond = new ModelParameters(1, List.of(new ParameterTensor(3, 4, tooBig)), referenceDirect().biases());

        assertThatThrownBy(() -> appender.append(next(ModelOrigin.MANUAL_WEIGHTS, nan), 1.0, 8L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> appender.append(next(ModelOrigin.MANUAL_WEIGHTS, beyond), 1.0, 8L))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(store, participantState, events, realtime);
        // red when both validateFinite and validateRanges are skipped (validateRanges alone also refuses NaN, so skipping validateFinite only is an equivalent mutant)
    }
}
