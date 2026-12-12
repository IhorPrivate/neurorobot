package ua.nure.neurorobot.participants;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.support.SessionFixture;

/** Rows I11 and I19: socket presence is written in a transaction of its own and never overwrites or loses the status. */
class PresenceIT extends AbstractParticipantsIT {

    private boolean connected(UUID participantId) {
        Boolean connected = jdbc.queryForObject("SELECT connected FROM participants WHERE id = ?", Boolean.class, participantId);
        return connected;
    }

    private boolean seen(UUID participantId) {
        Boolean seen = jdbc.queryForObject("SELECT last_seen_at IS NOT NULL FROM participants WHERE id = ?", Boolean.class,
                participantId);
        return seen;
    }

    /** The next call of the mocked {@code world} port first runs the action, once: it lands between the load of the entity and the status write. */
    private void interleaveOnce(SessionFixture session, Runnable action) {
        AtomicBoolean fired = new AtomicBoolean();
        SessionWorld world = new SessionWorld(ParticipantsItData.WORLD_KEY, ParticipantsItData.WORLD_VERSION, 42L);
        doAnswer(invocation -> {
            if (fired.compareAndSet(false, true)) {
                action.run();
            }
            return world;
        }).when(sessionQuery).world(any());
    }

    @Test
    @DisplayName("I11 a presence change of a READY participant sets connected, keeps READY and the version, and journals participant_online")
    void i11_presenceKeepsTheStatus() throws Exception {
        // red when the presence listener overwrites the status with JOINED
        SessionFixture session = newSession();
        Joined joined = join(session, "Robo");
        jdbc.update("UPDATE participants SET status = 'READY' WHERE id = ?", joined.participantId());
        long version = stateVersion(joined.participantId());

        presencePublisher.changed(session.sessionId(), joined.participantId(), true);

        assertThat(connected(joined.participantId())).isTrue();
        assertThat(seen(joined.participantId())).isTrue();
        assertThat(status(joined.participantId())).isEqualTo("READY");
        assertThat(stateVersion(joined.participantId())).isEqualTo(version);
        assertThat(journalRows(joined.participantId(), "participant_online")).isEqualTo(1);

        presencePublisher.changed(session.sessionId(), joined.participantId(), false);

        assertThat(connected(joined.participantId())).isFalse();
        assertThat(status(joined.participantId())).isEqualTo("READY");
        assertThat(stateVersion(joined.participantId())).isEqualTo(version);
    }

    @Test
    @DisplayName("I19 a presence write committed between the load of the participant and SET_READY or markStageWaiting survives; the status is READY or WAITING")
    void i19_presenceWriteBetweenLoadAndStatusChangeSurvives() throws Exception {
        // red when the status is saved through the entity again (participant.setStatus): the stale connected flag overwrites the presence write
        SessionFixture session = newSession();
        Joined joined = join(session, "Robo");
        assertThat(connected(joined.participantId())).isFalse();
        assertThat(seen(joined.participantId())).isFalse();

        interleaveOnce(session, () -> presencePublisher.changed(session.sessionId(), joined.participantId(), true));
        HttpResponse<String> ready = post("/api/v1/player/ready", readyBody(UUID.randomUUID(), 0, true), joined.token());

        assertThat(ready.statusCode()).as(ready.body()).isEqualTo(200);
        assertThat(status(joined.participantId())).isEqualTo("READY");
        assertThat(connected(joined.participantId())).isTrue();
        assertThat(seen(joined.participantId())).isTrue();

        stubSession(session, SessionStatus.ACTIVE, 1, false, 3L);
        jdbc.update("UPDATE stage_progress SET status = 'OPEN', unlocked_at = now() WHERE participant_id = ? AND stage_no = 1",
                joined.participantId());
        jdbc.update("UPDATE participant_state SET current_stage = 1 WHERE participant_id = ?", joined.participantId());
        jdbc.update("UPDATE participants SET status = 'PLAYING' WHERE id = ?", joined.participantId());
        interleaveOnce(session, () -> presencePublisher.changed(session.sessionId(), joined.participantId(), false));

        HttpResponse<String> complete = post("/api/v1/player/stage/complete", completeBody(UUID.randomUUID(), 1, 1), joined.token());

        assertThat(complete.statusCode()).as(complete.body()).isEqualTo(200);
        assertThat(status(joined.participantId())).isEqualTo("WAITING");
        assertThat(connected(joined.participantId())).isFalse();
        assertThat(jdbc.queryForObject("SELECT status FROM stage_progress WHERE participant_id = ? AND stage_no = 1", String.class,
                joined.participantId())).isEqualTo("WAITING");
    }
}
