package ua.nure.neurorobot.realtime.service;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.auth.service.AdminSessionsRevoked;
import ua.nure.neurorobot.events.api.ParticipantRecovered;

/** Rows U12 and U33 (listener half). */
class RevocationDisconnectListenerTest {

    private final SocketSessionRegistry sockets = mock(SocketSessionRegistry.class);
    private final RevocationDisconnectListener listener = new RevocationDisconnectListener(sockets);

    // U12: goes red when the method is a no-op or closes another name.
    @Test
    void U12_adminSessionsRevoked_closesTheSocketsOfTheAdminId() {
        UUID adminId = UUID.randomUUID();

        listener.onAdminSessionsRevoked(new AdminSessionsRevoked(adminId));

        verify(sockets).closeAll(adminId.toString());
        verifyNoMoreInteractions(sockets);
    }

    // U33: goes red when closeAll is called with the session id.
    @Test
    void U33_participantRecovered_closesTheSocketsOfTheParticipantId() {
        UUID sessionId = UUID.randomUUID();
        UUID participantId = UUID.randomUUID();

        listener.onParticipantRecovered(new ParticipantRecovered(sessionId, participantId, Instant.parse("2026-12-10T10:00:00Z")));

        verify(sockets).closeAll(participantId.toString());
        verify(sockets, never()).closeAll(sessionId.toString());
    }
}
