package ua.nure.neurorobot.participants.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.events.api.ParticipantConnectionChanged;
import ua.nure.neurorobot.participants.dto.ParticipantStatus;
import ua.nure.neurorobot.participants.repository.ParticipantRepository;
import ua.nure.neurorobot.participants.service.ParticipantStatusPublisher.StatusChange;

/** Rows U32 and U33: socket presence is stored with a targeted update that never touches the status. */
class PresenceListenerTest {

    private final HeadFixture fx = new HeadFixture();
    private final ParticipantRepository participants = fx.participants;
    private final ParticipantStatusPublisher publisher = mock(ParticipantStatusPublisher.class);
    private final PresenceListener listener =
            new PresenceListener(participants, publisher, fx.clock, HeadFixture.properties());

    private ParticipantConnectionChanged event(boolean connected) {
        return new ParticipantConnectionChanged(fx.sessionId, fx.participantId, connected, HeadFixture.NOW);
    }

    @Test
    @DisplayName("U32 connect writes updateConnection(id, true, now), never saves the entity or the status, and publishes ONLINE when offline before")
    void u32_connect_updatesPresenceOnly() {
        // red when the stale entity is saved instead of the targeted update, or ONLINE is published every time
        fx.participant.setStatus(ParticipantStatus.READY);
        fx.participant.setConnected(false);
        fx.participant.setLastSeenAt(null);

        listener.onConnectionChanged(event(true));

        verify(participants).updateConnection(fx.participantId, true, HeadFixture.NOW);
        verify(publisher).publishPresence(fx.participantId, StatusChange.ONLINE, true, HeadFixture.NOW);
        verify(participants, never()).save(any());
        verify(participants, never()).saveAndFlush(any());
        verify(participants, never()).updateStatus(any(), any());

        fx.participant.setConnected(true);
        clearInvocations(publisher);
        listener.onConnectionChanged(event(true));
        verifyNoInteractions(publisher);

        when(participants.findById(fx.participantId)).thenReturn(Optional.empty());
        listener.onConnectionChanged(event(true));
        verify(participants, times(2)).updateConnection(fx.participantId, true, HeadFixture.NOW);
    }

    @Test
    @DisplayName("U33 disconnect writes updateConnection(id, false, now) and publishes nothing (the 45 s grace period)")
    void u33_disconnect_publishesNothing() {
        // red when OFFLINE is published at once
        fx.participant.setConnected(true);

        listener.onConnectionChanged(event(false));

        verify(participants).updateConnection(fx.participantId, false, HeadFixture.NOW);
        verifyNoInteractions(publisher);
    }

    @Test
    @DisplayName("U42 a RuntimeException of publishPresence propagates out of onConnectionChanged (the same instance) after the presence update was called")
    void u42_connect_publishFailurePropagates() {
        // red when a try/catch around publishPresence swallows the failure: the listener's transaction would commit anyway
        fx.participant.setConnected(false);
        fx.participant.setLastSeenAt(null);
        IllegalStateException failure = new IllegalStateException("realtime is down");
        doThrow(failure).when(publisher).publishPresence(fx.participantId, StatusChange.ONLINE, true, HeadFixture.NOW);

        assertThatThrownBy(() -> listener.onConnectionChanged(event(true))).isSameAs(failure);

        verify(participants).updateConnection(fx.participantId, true, HeadFixture.NOW);
    }
}
