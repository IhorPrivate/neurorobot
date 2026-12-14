package ua.nure.neurorobot.scores.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static ua.nure.neurorobot.scores.service.ScoresTestData.NOW;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import ua.nure.neurorobot.events.api.ParticipantJoined;
import ua.nure.neurorobot.events.api.SessionFinished;
import ua.nure.neurorobot.events.api.SessionStarted;
import ua.nure.neurorobot.events.api.StageUnlocked;

/** Row T24: the four listeners of the session events at order 60. */
class ScoreSessionListenerTest {

    private final LeaderboardPublisher publisher = mock(LeaderboardPublisher.class);
    private final ScoreService scores = mock(ScoreService.class);
    private final ScoreSessionListener listener = new ScoreSessionListener(publisher, scores);
    private final UUID sessionId = UUID.randomUUID();
    private final UUID adminId = UUID.randomUUID();

    @Test
    @DisplayName("T24 the four listener methods carry @Order(60) and @EventListener; started, unlocked and joined request a publication, finished freezes the table; nothing listens to pause, resume or cancel")
    void listeners_orderSixty_andTheirEffects() throws Exception {
        // red when onFinished is ordered 30 (it would run before the attempts and training listeners of the finish)
        Set<Class<?>> listened = new HashSet<>();
        for (Method method : ScoreSessionListener.class.getDeclaredMethods()) {
            if (method.isAnnotationPresent(EventListener.class)) {
                assertThat(method.getParameterCount()).as(method.getName()).isEqualTo(1);
                assertThat(method.getAnnotation(Order.class)).as(method.getName() + " @Order").isNotNull();
                assertThat(method.getAnnotation(Order.class).value()).as(method.getName() + " order").isEqualTo(60);
                listened.add(method.getParameterTypes()[0]);
            }
        }
        assertThat(listened).containsExactlyInAnyOrder(SessionStarted.class, StageUnlocked.class, ParticipantJoined.class,
                SessionFinished.class);
        for (String name : new String[] {"onStarted", "onStageUnlocked", "onJoined", "onFinished"}) {
            int found = 0;
            for (Method method : ScoreSessionListener.class.getDeclaredMethods()) {
                if (method.getName().equals(name)) {
                    found++;
                    assertThat(method.isAnnotationPresent(EventListener.class)).as(name).isTrue();
                }
            }
            assertThat(found).as(name).isEqualTo(1);
        }

        listener.onStarted(new SessionStarted(sessionId, adminId, 1, NOW));
        listener.onStageUnlocked(new StageUnlocked(sessionId, adminId, 2, 1, 2, NOW));
        listener.onJoined(new ParticipantJoined(sessionId, UUID.randomUUID(), 1, NOW));

        verify(publisher, times(3)).requestPublication(sessionId);
        verify(scores, never()).freezeFinal(sessionId);

        listener.onFinished(new SessionFinished(sessionId, adminId, 3, 2, NOW));

        verify(scores, times(1)).freezeFinal(sessionId);
        verify(publisher, times(3)).requestPublication(sessionId);
        verifyNoMoreInteractions(publisher, scores);
    }
}
