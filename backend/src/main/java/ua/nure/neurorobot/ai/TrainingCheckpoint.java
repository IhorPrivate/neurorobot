package ua.nure.neurorobot.ai;

import java.util.Map;

/**
 * Resumable state of a training job. Stored as JSON in {@code training_jobs.checkpoint}.
 *
 * @param architecture      topology being trained
 * @param parameters        online-network parameters after {@code completedEpisodes}
 * @param trainerState      algorithm-specific JSON-compatible state (target network, replay buffer, step counter)
 * @param completedEpisodes episodes finished
 * @param prngState         serialised state of the seeded random generator
 */
public record TrainingCheckpoint(
        ModelArchitecture architecture,
        ModelParameters parameters,
        Map<String, Object> trainerState,
        int completedEpisodes,
        String prngState) {}
