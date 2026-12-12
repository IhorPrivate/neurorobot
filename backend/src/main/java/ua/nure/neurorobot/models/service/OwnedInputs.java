package ua.nure.neurorobot.models.service;

import java.util.Collection;
import java.util.List;
import ua.nure.neurorobot.worlds.sdk.ObservationKey;

/**
 * Observation keys of a new model version: the keys of the version it is built from plus every sensor the participant
 * bought, in manifest order. So a rollback, an architecture change or a later purchase never drops a paid sensor.
 */
final class OwnedInputs {

    private OwnedInputs() {
    }

    /**
     * @param manifest  observation keys of the world, in manifest order
     * @param modelKeys keys of the version the new one is built from
     * @param owned     sensor keys the participant owns (and, for a purchase, the keys being bought)
     * @return the manifest-ordered union of {@code modelKeys} and {@code owned}
     */
    static List<String> keys(List<ObservationKey> manifest, List<String> modelKeys, Collection<String> owned) {
        return manifest.stream()
                .map(ObservationKey::key)
                .filter(k -> modelKeys.contains(k) || owned.contains(k))
                .toList();
    }
}
