package ua.nure.neurorobot.worlds.sdk;

import java.util.List;
import java.util.Map;

/**
 * Immutable state of an environment. {@code data} holds only JSON-compatible values (String, Integer, Long,
 * Double, Boolean, List, Map) so that it can be stored in {@code attempts.current_state} and sent to clients.
 *
 * @param tick  ticks executed so far
 * @param ended true after the terminal step
 * @param data  world-specific content
 */
public record EnvironmentState(int tick, boolean ended, Map<String, Object> data) {}
