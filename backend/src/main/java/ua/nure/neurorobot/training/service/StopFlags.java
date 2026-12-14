package ua.nure.neurorobot.training.service;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Stop requests of running jobs, shared between the threads that raise them (session events, shutdown) and the
 * worker that polls them after every episode. Keeps the strongest reason per job.
 */
@Component
public class StopFlags {

    private final Map<UUID, StopReason> flags = new ConcurrentHashMap<>();

    /**
     * Asks a job to stop; an equal or stronger request already present stays.
     *
     * @param jobId  the job
     * @param reason why; {@link StopReason#NONE} is ignored
     */
    public void request(UUID jobId, StopReason reason) {
        if (reason == null || reason == StopReason.NONE) {
            return;
        }
        flags.merge(jobId, reason, (old, added) -> old.compareTo(added) >= 0 ? old : added);
    }

    /**
     * Reads the request without removing it.
     *
     * @param jobId the job
     * @return the strongest reason, {@link StopReason#NONE} when absent
     */
    public StopReason peek(UUID jobId) {
        return flags.getOrDefault(jobId, StopReason.NONE);
    }

    /**
     * Reads and removes the request.
     *
     * @param jobId the job
     * @return the strongest reason, {@link StopReason#NONE} when absent
     */
    public StopReason take(UUID jobId) {
        StopReason reason = flags.remove(jobId);
        return reason == null ? StopReason.NONE : reason;
    }

    /**
     * Removes the request only when it is exactly this reason; a stronger one stays.
     *
     * @param jobId  the job
     * @param reason the reason to withdraw
     */
    public void clear(UUID jobId, StopReason reason) {
        if (reason != null) {
            flags.remove(jobId, reason);
        }
    }
}
