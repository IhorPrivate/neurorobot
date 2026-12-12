package ua.nure.neurorobot.realtime.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.support.NativeMessageHeaderAccessor;
import ua.nure.neurorobot.realtime.dto.EventEnvelope;

/** Rows U24 and U25. */
class StompEventSenderTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final UUID SESSION = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final UUID PARTICIPANT = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");

    private final SimpMessagingTemplate template = mock(SimpMessagingTemplate.class);
    private final StompEventSender sender;

    @SuppressWarnings("unchecked")
    StompEventSenderTest() {
        ObjectProvider<SimpMessagingTemplate> provider = mock(ObjectProvider.class);
        when(provider.getObject()).thenReturn(template);
        sender = new StompEventSender(provider, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private record Sent(EventEnvelope<?> envelope, Map<String, Object> headers) {
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Sent sentToTopic(String destination) {
        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        ArgumentCaptor<Map<String, Object>> headers = ArgumentCaptor.forClass((Class) Map.class);
        verify(template).convertAndSend(eq(destination), payload.capture(), headers.capture());
        return new Sent((EventEnvelope<?>) payload.getValue(), headers.getValue());
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Sent sentToUser(String user) {
        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        ArgumentCaptor<Map<String, Object>> headers = ArgumentCaptor.forClass((Class) Map.class);
        verify(template).convertAndSendToUser(eq(user), eq("/queue/player"), payload.capture(), headers.capture());
        return new Sent((EventEnvelope<?>) payload.getValue(), headers.getValue());
    }

    @SuppressWarnings("unchecked")
    private static List<String> nativeHeader(Map<String, Object> headers, String name) {
        Map<String, List<String>> nativeHeaders = (Map<String, List<String>>) headers.get(NativeMessageHeaderAccessor.NATIVE_HEADERS);
        return nativeHeaders.get(name);
    }

    // U24: goes red when a topic string is built as /topic/session/<id>, or a new UUID is made per audience.
    @Test
    void U24_everyAudienceGetsItsDestinationAndTheSameEnvelope() {
        RealtimeMessage message = new RealtimeMessage(SESSION, EnumSet.allOf(Audience.class), PARTICIPANT, "attempt.finished", "payload");

        sender.send(message, 12L);

        Sent session = sentToTopic("/topic/session." + SESSION);
        Sent admin = sentToTopic("/topic/admin." + SESSION);
        Sent screen = sentToTopic("/topic/screen." + SESSION);
        Sent player = sentToUser(PARTICIPANT.toString());

        for (Sent sent : List.of(session, admin, screen, player)) {
            assertThat(sent.envelope().type()).isEqualTo("attempt.finished");
            assertThat(sent.envelope().at()).isEqualTo(NOW);
            assertThat(sent.envelope().sessionVersion()).isEqualTo(12L);
            assertThat(sent.envelope().data()).isEqualTo("payload");
            assertThat(sent.envelope().id()).isEqualTo(session.envelope().id());
            assertThat(sent.headers().get(MessageHeaders.CONTENT_TYPE)).isEqualTo(MediaType.APPLICATION_JSON);
            assertThat(nativeHeader(sent.headers(), "event-type")).containsExactly("attempt.finished");
        }
        assertThat(session.envelope().id()).isNotNull();
    }

    // U25: goes red when the exception of one send propagates or stops the remaining audiences.
    @Test
    void U25_aFailingAudience_isDropped_theNextOneIsStillSent() {
        doThrow(new IllegalStateException("broker down")).when(template).convertAndSend(eq("/topic/session." + SESSION), any(), anyMap());
        RealtimeMessage message = new RealtimeMessage(SESSION, EnumSet.of(Audience.SESSION, Audience.ADMIN), null, "session.paused", "x");

        assertThatCode(() -> sender.send(message, 3L)).doesNotThrowAnyException();

        Sent admin = sentToTopic("/topic/admin." + SESSION);
        assertThat(admin.envelope().type()).isEqualTo("session.paused");
        verify(template, never()).convertAndSendToUser(any(), any(), any(), anyMap());
    }
}
