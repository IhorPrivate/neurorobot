package ua.nure.neurorobot.worlds.sdk;

/**
 * One named input feature.
 *
 * @param key         stable identifier, lower snake case
 * @param title       short label for the UI
 * @param description what the sensor reports, one sentence
 * @param min         smallest value the feature can take (not below -1)
 * @param max         largest value the feature can take (not above 1)
 * @param base        true: part of every model; false: added by a SENSOR upgrade
 */
public record ObservationKey(String key, String title, String description, double min, double max, boolean base) {}
