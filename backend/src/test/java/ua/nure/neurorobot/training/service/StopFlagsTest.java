package ua.nure.neurorobot.training.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Row U25: stop flag races. */
class StopFlagsTest {

    private final StopFlags flags = new StopFlags();
    private final UUID job = UUID.randomUUID();

    @Test
    @DisplayName("U25 the strongest reason wins and clear(PAUSE) leaves STAGE_CLOSED and SESSION_ENDED")
    void U25_strongestWins_clearIsExact() {
        // red when clear removes any reason, not only the named one
        assertThat(flags.peek(job)).isEqualTo(StopReason.NONE);
        flags.request(job, StopReason.NONE);
        flags.request(job, null);
        assertThat(flags.peek(job)).isEqualTo(StopReason.NONE);

        flags.request(job, StopReason.PAUSE);
        flags.request(job, StopReason.STAGE_CLOSED);
        flags.request(job, StopReason.PAUSE);
        flags.request(job, StopReason.SHUTDOWN);
        assertThat(flags.peek(job)).isEqualTo(StopReason.STAGE_CLOSED);

        flags.clear(job, StopReason.PAUSE);
        flags.clear(job, null);
        assertThat(flags.peek(job)).isEqualTo(StopReason.STAGE_CLOSED);
        flags.request(job, StopReason.SESSION_ENDED);
        flags.clear(job, StopReason.PAUSE);
        assertThat(flags.peek(job)).isEqualTo(StopReason.SESSION_ENDED);

        UUID other = UUID.randomUUID();
        flags.request(other, StopReason.PAUSE);
        flags.clear(other, StopReason.PAUSE);
        assertThat(flags.peek(other)).isEqualTo(StopReason.NONE);

        assertThat(flags.take(job)).isEqualTo(StopReason.SESSION_ENDED);
        assertThat(flags.take(job)).isEqualTo(StopReason.NONE);
    }
}
