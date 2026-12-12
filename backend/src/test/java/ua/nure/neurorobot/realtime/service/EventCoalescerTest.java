package ua.nure.neurorobot.realtime.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/** Rows U26 and U27. */
class EventCoalescerTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final UUID SESSION = UUID.randomUUID();

    private final ThreadPoolTaskScheduler scheduler = mock(ThreadPoolTaskScheduler.class);
    private final StompEventSender sender = mock(StompEventSender.class);
    private final SessionVersionSource versions = mock(SessionVersionSource.class);
    private final AtomicLong version = new AtomicLong(5);
    private final EventCoalescer coalescer =
            new EventCoalescer(scheduler, sender, versions, Clock.fixed(NOW, ZoneOffset.UTC));

    EventCoalescerTest() {
        when(versions.currentVersion(SESSION)).thenAnswer(call -> version.get());
    }

    private static RealtimeMessage message(String type) {
        return new RealtimeMessage(SESSION, Set.of(Audience.SESSION), null, type, "data-" + type);
    }

    private Runnable scheduledTask(int expectedSchedules) {
        ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler, times(expectedSchedules)).schedule(task.capture(), eq(NOW.plusMillis(200)));
        return task.getAllValues().get(task.getAllValues().size() - 1);
    }

    // U26: goes red when every offer is sent at once (more than one send, or the first message sent).
    @Test
    void U26_threeOffersOfOneKey_scheduleOnceAndSendTheLastMessage() {
        RealtimeMessage first = message("first");
        RealtimeMessage second = message("second");
        RealtimeMessage third = message("third");

        coalescer.offer("leaderboard", 200, first);
        coalescer.offer("leaderboard", 200, second);
        coalescer.offer("leaderboard", 200, third);

        Runnable flush = scheduledTask(1);
        verify(sender, never()).send(any(), anyLong());

        flush.run();
        flush.run(); // a second run finds nothing pending and sends nothing

        verify(sender, times(1)).send(third, 5L);
        verify(sender, times(1)).send(any(), anyLong());
    }

    // U27: goes red when one global pending slot is kept, or the version is read at offer time.
    @Test
    void U27_keysAreIndependent_aFlushedKeySchedulesAgain_versionIsStampedAtTheFlush() {
        RealtimeMessage a = message("a");
        RealtimeMessage b = message("b");
        RealtimeMessage a2 = message("a2");

        coalescer.offer("A", 200, a);
        coalescer.offer("B", 200, b);
        ArgumentCaptor<Runnable> tasks = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler, times(2)).schedule(tasks.capture(), eq(NOW.plusMillis(200)));

        version.set(9);
        tasks.getAllValues().get(0).run();
        tasks.getAllValues().get(1).run();

        verify(sender).send(a, 9L);
        verify(sender).send(b, 9L);

        coalescer.offer("A", 200, a2);
        verify(scheduler, times(3)).schedule(any(Runnable.class), eq(NOW.plusMillis(200)));
        version.set(10);
        Runnable secondFlushOfA = scheduledTask(3);
        secondFlushOfA.run();
        verify(sender).send(a2, 10L);
    }
}
