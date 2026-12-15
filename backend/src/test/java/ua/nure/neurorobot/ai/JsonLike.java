package ua.nure.neurorobot.ai;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Copies a JSON-compatible map the way a JSON parser returns it, so decode is tested on what feature 11 reads back. */
final class JsonLike {

    /** How numbers come back. */
    enum Style {
        /** A Long that fits in int becomes Integer; a Double stays Double. */
        STANDARD,
        /** As STANDARD, and a Double with an integral value becomes Integer. */
        INTEGRAL_AS_INTEGER,
        /** Every Double becomes a BigDecimal, every Long that fits in int an Integer. */
        BIG_DECIMAL
    }

    private JsonLike() {}

    static Map<String, Object> copy(Map<String, Object> map) {
        return copy(map, Style.STANDARD);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> copy(Map<String, Object> map, Style style) {
        return (Map<String, Object>) convert(map, style);
    }

    private static Object convert(Object o, Style style) {
        if (o instanceof Map<?, ?> m) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> e : m.entrySet()) {
                out.put((String) e.getKey(), convert(e.getValue(), style));
            }
            return out;
        }
        if (o instanceof List<?> l) {
            List<Object> out = new ArrayList<>(l.size());
            for (Object x : l) {
                out.add(convert(x, style));
            }
            return out;
        }
        if (o instanceof Long n && n >= Integer.MIN_VALUE && n <= Integer.MAX_VALUE) {
            return n.intValue();
        }
        if (o instanceof Double d) {
            if (style == Style.BIG_DECIMAL) {
                return new BigDecimal(Double.toString(d));
            }
            if (style == Style.INTEGRAL_AS_INTEGER && d == Math.rint(d) && Math.abs(d) < 1e9) {
                return (int) (double) d;
            }
        }
        return o;
    }
}
