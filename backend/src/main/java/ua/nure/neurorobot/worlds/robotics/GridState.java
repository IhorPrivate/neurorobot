package ua.nure.neurorobot.worlds.robotics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import ua.nure.neurorobot.worlds.sdk.RunMode;

/**
 * State of a run (contract section 16 plus the key {@code stage}).
 *
 * @param stage              level number
 * @param mode               run mode
 * @param x                  column
 * @param y                  row
 * @param heading            heading
 * @param collectedBonusIds  bonus ids in collection order
 * @param visited            cell indexes in the order first entered
 * @param collisions         collision counter
 * @param dangerousDecisions hazard counter
 * @param otherMistakes      revisit counter
 * @param seen               SCORED only: codes of the full states met so far
 * @param map                map the state is on: 0 the scored map, 1 or 2 the practice map of that number
 */
record GridState(
        int stage,
        RunMode mode,
        int x,
        int y,
        Heading heading,
        List<String> collectedBonusIds,
        List<Integer> visited,
        int collisions,
        int dangerousDecisions,
        int otherMistakes,
        List<Integer> seen,
        int map) {

    /** JSON-compatible form, keys in a fixed order; {@code map} is left out on the scored map. */
    Map<String, Object> toData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("stage", stage);
        data.put("mode", mode.name());
        data.put("x", x);
        data.put("y", y);
        data.put("heading", heading.name());
        data.put("collectedBonusIds", List.copyOf(collectedBonusIds));
        data.put("visited", List.copyOf(visited));
        data.put("collisions", collisions);
        data.put("dangerousDecisions", dangerousDecisions);
        data.put("otherMistakes", otherMistakes);
        data.put("seen", List.copyOf(seen));
        if (map != 0) {
            data.put("map", map);
        }
        return Collections.unmodifiableMap(data);
    }

    /**
     * Reads the data map; numbers may be any {@link Number} (a jsonb round trip gives Integer or Long). An absent
     * {@code map} is the scored map.
     *
     * @throws IllegalArgumentException when a key is missing or of a wrong type
     */
    static GridState fromData(Map<String, Object> data) {
        try {
            List<String> bonusIds = new ArrayList<>();
            for (Object o : list(data, "collectedBonusIds")) {
                bonusIds.add((String) o);
            }
            return new GridState(
                    num(data, "stage"),
                    RunMode.valueOf((String) data.get("mode")),
                    num(data, "x"),
                    num(data, "y"),
                    Heading.of((String) data.get("heading")),
                    List.copyOf(bonusIds),
                    ints(data, "visited"),
                    num(data, "collisions"),
                    num(data, "dangerousDecisions"),
                    num(data, "otherMistakes"),
                    ints(data, "seen"),
                    data.containsKey("map") ? num(data, "map") : 0);
        } catch (ClassCastException | NullPointerException e) {
            throw new IllegalArgumentException("malformed grid state: " + e.getMessage(), e);
        }
    }

    private static int num(Map<String, Object> data, String key) {
        return ((Number) data.get(key)).intValue();
    }

    private static List<?> list(Map<String, Object> data, String key) {
        return (List<?>) data.get(key);
    }

    private static List<Integer> ints(Map<String, Object> data, String key) {
        List<Integer> result = new ArrayList<>();
        for (Object o : list(data, key)) {
            result.add(((Number) o).intValue());
        }
        return List.copyOf(result);
    }

    /** Code of the full state (cell, heading, collected bonuses) for the loop rule. */
    int code(GridMap map) {
        int mask = 0;
        for (String id : collectedBonusIds) {
            mask |= 1 << (Integer.parseInt(id.substring(1)) - 1);
        }
        long cellAndHeading = (long) new Cell(x, y).index(map.width()) * 4 + heading.index();
        return (int) ((cellAndHeading << map.bonuses().size()) + mask);
    }
}
