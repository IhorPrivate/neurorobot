package ua.nure.neurorobot.models.service;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;

/** Seeds for the initial weights of a model version; the same participant and revision always give the same seed. */
final class ModelSeeds {

    private ModelSeeds() {
    }

    /**
     * SHA-256 of the UTF-8 text {@code participantId + ":model:" + revision}, first 8 bytes big-endian as a long,
     * shifted right by 11 (unsigned) so the seed fits a double mantissa.
     */
    static long forRevision(UUID participantId, int revision) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest((participantId + ":model:" + revision).getBytes(StandardCharsets.UTF_8));
            return ByteBuffer.wrap(hash, 0, 8).getLong() >>> 11;
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
