package ua.nure.neurorobot.worlds.robotics;

/** Compass heading of the robot; indexes 0..3 are N, E, S, W (contract section 1). */
enum Heading {
    /** Up: (0, -1). */
    N(0, -1),
    /** Right: (1, 0). */
    E(1, 0),
    /** Down: (0, 1). */
    S(0, 1),
    /** Left: (-1, 0). */
    W(-1, 0);

    private final int dx;
    private final int dy;

    Heading(int dx, int dy) {
        this.dx = dx;
        this.dy = dy;
    }

    /** Horizontal component of the heading vector. */
    int dx() {
        return dx;
    }

    /** Vertical component of the heading vector. */
    int dy() {
        return dy;
    }

    /** Index 0..3 of the heading. */
    int index() {
        return ordinal();
    }

    /** The heading turned 90 degrees counter-clockwise. */
    Heading left() {
        return values()[(ordinal() + 3) % 4];
    }

    /** The heading turned 90 degrees clockwise. */
    Heading right() {
        return values()[(ordinal() + 1) % 4];
    }

    /**
     * Parses a heading letter.
     *
     * @param name one of {@code N}, {@code E}, {@code S}, {@code W}
     * @throws IllegalArgumentException for anything else
     */
    static Heading of(String name) {
        if (name == null) {
            throw new IllegalArgumentException("heading is missing");
        }
        return switch (name) {
            case "N" -> N;
            case "E" -> E;
            case "S" -> S;
            case "W" -> W;
            default -> throw new IllegalArgumentException("unknown heading: " + name);
        };
    }
}
