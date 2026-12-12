package ua.nure.neurorobot.models.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ModelSeedsTest {

    private static final UUID PARTICIPANT = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final long MAX_SEED = (1L << 53) - 1;

    @Test
    @DisplayName("T01 forRevision of participant ...01 gives 1081238619861744 for revision 1 and 2542454535405795 for revision 2")
    void forRevision_knownParticipant_givesTheContractSeeds() {
        assertThat(ModelSeeds.forRevision(PARTICIPANT, 1)).isEqualTo(1081238619861744L);
        assertThat(ModelSeeds.forRevision(PARTICIPANT, 2)).isEqualTo(2542454535405795L);
        // red when the 64-bit value is reduced by masking the low 53 bits instead of shifting right by 11
    }

    @Test
    @DisplayName("T02 forRevision is deterministic and always within 0..2^53-1")
    void forRevision_manyParticipants_isRepeatableAndJsonSafe() {
        Random random = new Random(20261210L);
        for (int i = 0; i < 100; i++) {
            UUID id = new UUID(random.nextLong(), random.nextLong());
            long seed = ModelSeeds.forRevision(id, 1 + i % 5);
            assertThat(ModelSeeds.forRevision(id, 1 + i % 5)).isEqualTo(seed);
            assertThat(seed).isBetween(0L, MAX_SEED);
        }
        // red when the shift is dropped: about half of the 64-bit values are negative or above 2^53
    }
}
