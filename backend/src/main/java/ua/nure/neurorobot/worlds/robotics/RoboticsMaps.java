package ua.nure.neurorobot.worlds.robotics;

import java.util.List;

/** The maps of robotics 1.1.0 (contract sections 2, 3 and 18 to 20). */
final class RoboticsMaps {

    /** Rows of level 1. */
    static final List<String> LEVEL_1 = List.of(".....G", ".#....", "...#..", "...#..", "S.....");

    /** Rows of level 2. */
    static final List<String> LEVEL_2 =
            List.of(".......G", ".#...#..", "!..#..*.", "........", "..#.*#..", "........", "S..!..!.");

    /** Rows of level 3. */
    static final List<String> LEVEL_3 =
            List.of(
                    ".....#...G",
                    "..........",
                    "...#.#...*",
                    "#.#....#..",
                    "..#..#.#..",
                    "....!#.#..",
                    "..#.*..#..",
                    "S!...#.!..");

    /** Rows of level 4. */
    static final List<String> LEVEL_4 =
            List.of(
                    "....#.!.#.G",
                    ".##!#.#....",
                    "..#........",
                    "#.....#.!*.",
                    "...#..#*.##",
                    ".##.....#..",
                    "....###....",
                    "S.......#..");

    /** Rows of the scored map of level 5. */
    static final List<String> LEVEL_5 =
            List.of(
                    ".*.......G",
                    ".....##...",
                    "!.........",
                    "#.......!.",
                    "..###.##..",
                    ".#!.#.##.#",
                    "......##..",
                    "S....*...."); // SABOTAGE V08

    /** Rows of practice map 1 of level 5. */
    static final List<String> LEVEL_5_PRACTICE_1 =
            List.of(
                    "#........G",
                    ".*....#.#.",
                    ".#..#.!!!.",
                    "..#.#....#",
                    "..........",
                    "...##..##.",
                    ".##.......",
                    "S....!..*#");

    /** Rows of practice map 2 of level 5. */
    static final List<String> LEVEL_5_PRACTICE_2 =
            List.of(
                    "!..##....G",
                    ".#......*.",
                    "..#..#.*.!",
                    "#...!...#.",
                    "...#!...#.",
                    ".#...#....",
                    "...#.#....",
                    "S..!.#..##");

    private RoboticsMaps() {}

    /**
     * The map of a stage.
     *
     * @throws IllegalArgumentException when the stage is not 1 to 5
     */
    static GridMap forStage(int stage) {
        return switch (stage) {
            case 1 -> GridMap.parse(LEVEL_1, Heading.E);
            case 2 -> GridMap.parse(LEVEL_2, Heading.E);
            case 3 -> GridMap.parse(LEVEL_3, Heading.E);
            case 4 -> GridMap.parse(LEVEL_4, Heading.E);
            case 5 -> GridMap.parse(LEVEL_5, Heading.E);
            default -> throw new IllegalArgumentException("unknown stage: " + stage);
        };
    }

    /** The range of the goal sensors of a stage, in cells of Manhattan distance; 0 when the stage has no range. */
    static int goalSensorRange(int stage) {
        return stage == 4 ? 4 : 0;
    }

    /** The practice maps of a stage, practice map 1 first; empty when training runs on the scored map. */
    static List<GridMap> practiceMaps(int stage) {
        return stage == 5
                ? List.of(GridMap.parse(LEVEL_5_PRACTICE_1, Heading.E), GridMap.parse(LEVEL_5_PRACTICE_2, Heading.E))
                : List.of();
    }
}
