package ua.nure.neurorobot.participants.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import ua.nure.neurorobot.participants.model.Participant;
import ua.nure.neurorobot.participants.repository.ParticipantRepository;
import ua.nure.neurorobot.participants.service.ParticipantStatusPublisher.StatusChange;

/** Row U34: OFFLINE is published once for a participant that crosses the presence timeout. */
class PresenceSweeperTest {

    private static final Instant T0 = HeadFixture.NOW;
    private static final Duration TIMEOUT = HeadFixture.TIMEOUT;

    /** A clock the test moves forward. */
    private static final class StepClock extends Clock {
        private Instant now = T0;

        void advance(Duration by) {
            now = now.plus(by);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final StepClock clock = new StepClock();
    private final ParticipantRepository participants = mock(ParticipantRepository.class);
    private final ParticipantStatusPublisher publisher = mock(ParticipantStatusPublisher.class);
    private final PresenceSweeper sweeper = new PresenceSweeper(participants, publisher, clock, HeadFixture.properties());

    private Participant participant() {
        Participant participant = new Participant();
        ReflectionTestUtils.setField(participant, "id", UUID.randomUUID());
        return participant;
    }

    @Test
    @DisplayName("U34 the sweeper publishes OFFLINE for the window (previous cutoff, now - timeout], moves the window forward and never repeats; the ready event clears the connections")
    void u34_sweep_publishesOfflineOncePerParticipant() {
        // red when the query uses now instead of now - timeout: the window never matches and nothing is published
        Participant stale = participant();
        Instant firstAfter = T0.minus(TIMEOUT);
        clock.advance(Duration.ofSeconds(15));
        Instant firstUpTo = clock.instant().minus(TIMEOUT);
        when(participants.findPresenceTimedOut(firstAfter, firstUpTo)).thenReturn(List.of(stale));

        sweeper.sweep();

        verify(publisher).publish(stale.getId(), StatusChange.OFFLINE);

        clock.advance(Duration.ofSeconds(15));
        Instant secondUpTo = clock.instant().minus(TIMEOUT);
        sweeper.sweep();

        verify(participants).findPresenceTimedOut(firstUpTo, secondUpTo);
        verify(publisher, times(1)).publish(any(), any());

        clock.advance(Duration.ofSeconds(15));
        Instant thirdUpTo = clock.instant().minus(TIMEOUT);
        when(participants.findPresenceTimedOut(secondUpTo, thirdUpTo)).thenThrow(new IllegalStateException("database down"));
        sweeper.sweep();
        clock.advance(Duration.ofSeconds(15));
        Instant fourthUpTo = clock.instant().minus(TIMEOUT);
        sweeper.sweep();

        verify(participants).findPresenceTimedOut(secondUpTo, fourthUpTo);
        verify(publisher, times(1)).publish(any(), any());

        clock.advance(Duration.ofSeconds(100));
        sweeper.resetConnections();

        verify(participants).clearConnections();
        Instant afterReset = clock.instant().minus(TIMEOUT);
        clock.advance(Duration.ofSeconds(15));
        Instant sixthUpTo = clock.instant().minus(TIMEOUT);
        sweeper.sweep();
        verify(participants).findPresenceTimedOut(afterReset, sixthUpTo);
        verify(publisher, never()).publish(any(), eq(StatusChange.ONLINE));
    }
}
