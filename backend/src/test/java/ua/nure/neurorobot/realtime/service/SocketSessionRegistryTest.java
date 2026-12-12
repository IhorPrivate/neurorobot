package ua.nure.neurorobot.realtime.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.security.Principal;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import ua.nure.neurorobot.auth.service.AdminPrincipal;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import ua.nure.neurorobot.auth.service.ScreenPrincipal;

/** Rows U17, U29, U30 and U31. */
class SocketSessionRegistryTest {

    private final PresencePublisher presence = mock(PresencePublisher.class);
    private final SocketSessionRegistry registry = new SocketSessionRegistry(presence);

    private final UUID sessionId = UUID.randomUUID();
    private final UUID participantId = UUID.randomUUID();
    private final ParticipantPrincipal participant = new ParticipantPrincipal(participantId, sessionId);

    private static WebSocketSession socket(String id, Principal user) {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(id);
        when(session.getPrincipal()).thenReturn(user);
        return session;
    }

    // U17: goes red when a mark is kept after its socket closed (the re-registered id would be closed).
    @Test
    void U17_noOpsAndMarksAreClearedWhenTheSocketCloses() throws Exception {
        WebSocketSession unknown = socket("unknown", participant);
        WebSocketSession unmarked = socket("s1", participant);

        assertThatCode(() -> registry.unregister(unknown)).doesNotThrowAnyException();
        registry.register(unmarked);
        registry.closeMarked(unmarked);
        registry.markForClose(null);
        verify(unmarked, never()).close(any(CloseStatus.class));

        registry.markForClose("s1");
        registry.unregister(unmarked);
        WebSocketSession sameId = socket("s1", participant);
        registry.register(sameId);
        registry.closeMarked(sameId);
        verify(sameId, never()).close(any(CloseStatus.class));

        WebSocketSession impostor = socket("s1", participant);
        registry.unregister(impostor); // same id, never registered as this object: nothing is forgotten
        verify(presence, times(1)).changed(sessionId, participantId, false);
    }

    // U29: goes red when presence is published on every open and close.
    @Test
    void U29_presenceIsSignalledForTheFirstOpenAndTheLastClose() {
        WebSocketSession first = socket("s1", participant);
        WebSocketSession second = socket("s2", participant);

        registry.register(first);
        verify(presence, times(1)).changed(sessionId, participantId, true);
        registry.register(second);
        verify(presence, times(1)).changed(sessionId, participantId, true);

        registry.unregister(first);
        verify(presence, never()).changed(sessionId, participantId, false);
        registry.unregister(second);
        verify(presence, times(1)).changed(sessionId, participantId, false);
        verify(presence, times(1)).changed(sessionId, participantId, true);
    }

    // U30: goes red when presence is published for every principal type, or a failing publisher breaks the socket.
    @Test
    void U30_adminAndScreenSendNoPresence_aFailingPresencePublisherDoesNotBreakTheSocket() throws Exception {
        registry.register(socket("a1", new AdminPrincipal(UUID.randomUUID(), "teacher")));
        registry.register(socket("sc1", new ScreenPrincipal(sessionId)));
        registry.register(socket("plain", () -> "not-an-application-principal"));
        verifyNoInteractions(presence);

        ApplicationEventPublisher failingEvents = event -> {
            throw new IllegalStateException("listener failed");
        };
        PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        SocketSessionRegistry guarded = new SocketSessionRegistry(new PresencePublisher(failingEvents, transactions, Clock.systemUTC()));
        WebSocketSession session = socket("p1", participant);

        assertThatCode(() -> guarded.register(session)).doesNotThrowAnyException();
        guarded.closeAll(participant.getName());

        verify(session).close(CloseStatus.POLICY_VIOLATION);
        assertThatCode(() -> guarded.unregister(session)).doesNotThrowAnyException();
    }

    // U31: goes red when sockets are closed with NORMAL, or unmarked sockets are closed by closeMarked.
    @Test
    void U31_closeAllAndCloseMarked_closeOnlyWhatTheyShould() throws Exception {
        WebSocketSession one = socket("s1", participant);
        WebSocketSession two = socket("s2", participant);
        ParticipantPrincipal otherParticipant = new ParticipantPrincipal(UUID.randomUUID(), sessionId);
        WebSocketSession other = socket("o1", otherParticipant);
        registry.register(one);
        registry.register(two);
        registry.register(other);
        doThrow(new IOException("already gone")).when(one).close(any(CloseStatus.class));

        registry.closeAll("no-such-name");
        registry.closeAll(participant.getName());

        verify(one).close(CloseStatus.POLICY_VIOLATION);
        verify(two).close(CloseStatus.POLICY_VIOLATION);
        verify(other, never()).close(any(CloseStatus.class));

        registry.markForClose("o1");
        registry.closeMarked(two);
        registry.closeMarked(other);

        verify(other).close(CloseStatus.POLICY_VIOLATION);
        verify(two, times(1)).close(any(CloseStatus.class));
    }
}
