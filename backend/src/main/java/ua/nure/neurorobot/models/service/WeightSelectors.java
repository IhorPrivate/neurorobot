package ua.nure.neurorobot.models.service;

import java.util.List;

/**
 * Matches a weight or bias position against the editable selectors of a level: {@code w:<layer>:<to>:<from>} and
 * {@code b:<layer>:<index>}, every part a non-negative number or {@code *}. A malformed selector matches nothing.
 */
final class WeightSelectors {

    private WeightSelectors() {
    }

    /** True when some selector allows the weight at {@code layer, to, from}. */
    static boolean weightEditable(List<String> selectors, int layer, int to, int from) {
        return matchesAny(selectors, "w", layer, to, from);
    }

    /** True when some selector allows the bias at {@code layer, index}. */
    static boolean biasEditable(List<String> selectors, int layer, int index) {
        return matchesAny(selectors, "b", layer, index);
    }

    private static boolean matchesAny(List<String> selectors, String tag, int... position) {
        if (selectors == null) {
            return false;
        }
        for (String selector : selectors) {
            if (matches(selector, tag, position)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matches(String selector, String tag, int[] position) {
        if (selector == null) {
            return false;
        }
        String[] parts = selector.split(":", -1);
        if (parts.length != position.length + 1 || !parts[0].equals(tag)) {
            return false;
        }
        boolean matched = true;
        for (int i = 0; i < position.length; i++) {
            String part = parts[i + 1];
            if ("*".equals(part)) {
                continue;
            }
            int value = parseNumber(part);
            if (value < 0) {
                return false; // malformed: matches nothing, whatever the other parts say
            }
            if (value != position[i]) {
                matched = false;
            }
        }
        return matched;
    }

    /** The number, or -1 when the part is not a plain non-negative integer. */
    private static int parseNumber(String part) {
        if (part.isEmpty() || part.length() > 9) {
            return -1;
        }
        for (int i = 0; i < part.length(); i++) {
            char c = part.charAt(i);
            if (c < '0' || c > '9') {
                return -1;
            }
        }
        return Integer.parseInt(part);
    }
}
