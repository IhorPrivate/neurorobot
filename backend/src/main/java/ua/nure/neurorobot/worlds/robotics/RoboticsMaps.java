package ua.nure.neurorobot.worlds.robotics;

import java.util.List;

/** The two maps of robotics 1.0.0 (contract sections 2 and 3). */
final class RoboticsMaps {

    /** Rows of level 1. */
    static final List<String> LEVEL_1 = List.of(".....G", ".#....", "...#..", "...#..", "S.....");

    /** Rows of level 2. */
    static final List<String> LEVEL_2 =
            List.of(".......G", ".#...#..", "!..#..*.", "........", "..#.*#..", "........", "S..!..!.");

    private RoboticsMaps() {}

    /**
     * The map of a stage.
     *
     * @throws IllegalArgumentException when the stage is not 1 or 2
     */
    static GridMap forStage(int stage) {
        return switch (stage) {
            case 1 -> GridMap.parse(LEVEL_1, Heading.E);
            case 2 -> GridMap.parse(LEVEL_2, Heading.E);
            default -> throw new IllegalArgumentException("unknown stage: " + stage);
        };
    }
}
