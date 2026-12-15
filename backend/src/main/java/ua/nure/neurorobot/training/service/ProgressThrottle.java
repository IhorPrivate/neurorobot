package ua.nure.neurorobot.training.service;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.LongSupplier;
import ua.nure.neurorobot.ai.TrainingConfig;
import ua.nure.neurorobot.realtime.service.Audience;
import ua.nure.neurorobot.realtime.service.RealtimeMessage;
import ua.nure.neurorobot.training.dto.TrainingEpisodeDto;
import ua.nure.neurorobot.training.dto.TrainingJobStatus;
import ua.nure.neurorobot.training.dto.TrainingProgressData;
import ua.nure.neurorobot.training.dto.TrainingProgressWindow;

/**
 * Decides when a running job tells the clients about its progress (one instance per run, used by the job's own
 * worker thread). An event is due when at least {@code everyEpisodes} episodes are pending and at least
 * {@code minIntervalMs} passed since the previous event of this job; its window spans every episode since that event.
 */
public final class ProgressThrottle {

    /** Event name of {@code events.md}. */
    static final String EVENT_TYPE = "training.progress";

    private final UUID participantId;
    private final UUID jobId;
    private final int requested;
    private final int everyEpisodes;
    private final long minIntervalMs;
    private final LongSupplier nowMs;
    private final List<TrainingEpisodeDto> all;
    private final List<TrainingEpisodeDto> window = new ArrayList<>();
    private Double lastEpsilon;
    private boolean emitted;
    private long lastEmitMs;
    private boolean closed;

    /**
     * Creates the throttle of one run.
     *
     * @param participantId owner of the job
     * @param jobId         the job
     * @param requested     episodes the pack pays for
     * @param everyEpisodes episodes that must be pending before an event is due; at least 1
     * @param minIntervalMs minimum time between two events; 0 for none
     * @param nowMs         monotonic clock in milliseconds
     * @param earlier       episodes stored before this run, in order
     * @param lastEpsilon   exploration rate of the last stored episode, null when there is none
     */
    public ProgressThrottle(UUID participantId, UUID jobId, int requested, int everyEpisodes, long minIntervalMs,
                            LongSupplier nowMs, List<TrainingEpisodeDto> earlier, Double lastEpsilon) {
        this.participantId = participantId;
        this.jobId = jobId;
        this.requested = requested;
        this.everyEpisodes = Math.max(1, everyEpisodes);
        this.minIntervalMs = minIntervalMs;
        this.nowMs = nowMs;
        this.all = new ArrayList<>(earlier);
        this.lastEpsilon = lastEpsilon;
    }

    /**
     * Records a finished episode.
     *
     * @param episode the episode
     * @param epsilon exploration rate it used
     * @return a RUNNING event with a window when one is due, otherwise empty (always empty after {@link #close})
     */
    public synchronized Optional<TrainingProgressData> offer(TrainingEpisodeDto episode, double epsilon) {
        if (closed) {
            return Optional.empty();
        }
        all.add(episode);
        window.add(episode);
        lastEpsilon = epsilon;
        if (window.size() < everyEpisodes) {
            return Optional.empty();
        }
        long now = nowMs.getAsLong();
        if (emitted && now - lastEmitMs < minIntervalMs) {
            return Optional.empty();
        }
        TrainingProgressData data = data(TrainingJobStatus.RUNNING, TrainingSummaries.window(window));
        window.clear();
        emitted = true;
        lastEmitMs = now;
        return Optional.of(data);
    }

    /**
     * A status-only event (no window) with the episodes known to this throttle.
     *
     * @param status QUEUED, RUNNING or PAUSED
     * @return the event
     */
    public synchronized TrainingProgressData status(TrainingJobStatus status) {
        return data(status, null);
    }

    /** Stops the throttle: {@link #offer} answers empty from now on. */
    public synchronized void close() {
        closed = true;
    }

    private TrainingProgressData data(TrainingJobStatus status, TrainingProgressWindow progressWindow) {
        int completed = all.isEmpty() ? 0 : all.get(all.size() - 1).episodeNo();
        return new TrainingProgressData(participantId, jobId, status, requested, completed, lastEpsilon, progressWindow,
                TrainingSummaries.summary(all));
    }

    /**
     * Exploration rate of the last finished episode of a job, as the trainer computes it.
     *
     * @param config    stored training config of the job
     * @param completed episodes finished
     * @return the rate, null when no episode is finished
     */
    static Double epsilonAfter(TrainingConfig config, int completed) {
        if (completed <= 0) {
            return null;
        }
        double decayEpisodes = Math.max(1.0, config.epsilonDecayFraction() * config.episodes());
        double progress = Math.min(1.0, (completed - 1) / decayEpisodes);
        return config.epsilonStart() + (config.epsilonEnd() - config.epsilonStart()) * progress;
    }

    /**
     * Wraps a progress event for the player and the teacher.
     *
     * @param sessionId session of the job
     * @param data      the event data
     * @return the message to publish
     */
    static RealtimeMessage message(UUID sessionId, TrainingProgressData data) {
        return new RealtimeMessage(sessionId, EnumSet.of(Audience.PLAYER, Audience.ADMIN), data.participantId(), EVENT_TYPE, data);
    }
}
