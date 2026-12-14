package ua.nure.neurorobot.training.service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;

/** Seeds of training jobs. */
public final class TrainingSeeds {

    private TrainingSeeds() {
    }

    /**
     * SHA-256 of the UTF-8 text {@code participantId + ":train:" + commandId}, first 8 bytes big-endian as a long,
     * shifted right by 11 (unsigned) so the seed fits a double mantissa; the same command always gives the same seed.
     */
    public static long forCommand(UUID participantId, UUID commandId) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest((participantId + ":train:" + commandId).getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(hash, 0, 8).getLong() >>> 11;
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
