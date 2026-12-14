package ua.nure.neurorobot.training.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Row U13: the job seed. */
class TrainingSeedsTest {

    @Test
    @DisplayName("U13 the seed is the first 8 bytes of SHA-256 of '<pid>:train:<cmd>' shifted right by 11, below 2^53 and stable")
    void U13_forCommand_matchesTheContract() throws Exception {
        // red when the unsigned shift by 11 is dropped: the seed leaves 2^53 and the value differs
        UUID participant = UUID.fromString("0b3f6c3e-3f11-4d8e-9a55-7d1d4b6f2a10");
        UUID command = UUID.fromString("5f0c2f0e-8a35-4c0f-9d0b-0a7a3e3f9a11");
        byte[] hash = MessageDigest.getInstance("SHA-256")
                .digest((participant + ":train:" + command).getBytes(StandardCharsets.UTF_8));
        long expected = ByteBuffer.wrap(hash, 0, 8).getLong() >>> 11;

        assertThat(TrainingSeeds.forCommand(participant, command)).isEqualTo(expected);
        assertThat(TrainingSeeds.forCommand(participant, command)).isEqualTo(TrainingSeeds.forCommand(participant, command));
        assertThat(TrainingSeeds.forCommand(participant, UUID.randomUUID())).isNotEqualTo(expected);
        for (int i = 0; i < 200; i++) {
            long seed = TrainingSeeds.forCommand(UUID.randomUUID(), UUID.randomUUID());
            assertThat(seed).isBetween(0L, (1L << 53) - 1);
        }
    }
}
