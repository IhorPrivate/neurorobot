package ua.nure.neurorobot.worlds.robotics;

import java.util.ArrayList;
import java.util.List;

/**
 * One parsed map (legend of contract section 1).
 *
 * @param width        columns
 * @param height       rows
 * @param rows         the map as text rows
 * @param start        start cell
 * @param startHeading start heading
 * @param goal         goal cell
 * @param walls        wall cells in reading order
 * @param hazards      hazard cells in reading order
 * @param bonuses      bonus cells in reading order; bonus number {@code i + 1} has the id {@code b(i+1)}
 */
record GridMap(
        int width,
        int height,
        List<String> rows,
        Cell start,
        Heading startHeading,
        Cell goal,
        List<Cell> walls,
        List<Cell> hazards,
        List<Cell> bonuses) {

    /**
     * Parses map rows.
     *
     * @throws IllegalArgumentException when rows are ragged or start or goal is missing
     */
    static GridMap parse(List<String> rows, Heading startHeading) {
        int height = rows.size();
        int width = height == 0 ? 0 : rows.get(0).length();
        Cell start = null;
        Cell goal = null;
        List<Cell> walls = new ArrayList<>();
        List<Cell> hazards = new ArrayList<>();
        List<Cell> bonuses = new ArrayList<>();
        for (int y = 0; y < height; y++) {
            String row = rows.get(y);
            if (row.length() != width) {
                throw new IllegalArgumentException("ragged map row " + y);
            }
            for (int x = 0; x < width; x++) {
                Cell cell = new Cell(x, y);
                switch (row.charAt(x)) {
                    case 'S' -> start = cell;
                    case 'G' -> goal = cell;
                    case '#' -> walls.add(cell);
                    case '!' -> hazards.add(cell);
                    case '*' -> bonuses.add(cell);
                    case '.' -> { }
                    default -> throw new IllegalArgumentException("unknown map symbol at " + x + "," + y);
                }
            }
        }
        if (start == null || goal == null) {
            throw new IllegalArgumentException("map needs a start and a goal");
        }
        return new GridMap(
                width,
                height,
                List.copyOf(rows),
                start,
                startHeading,
                goal,
                List.copyOf(walls),
                List.copyOf(hazards),
                List.copyOf(bonuses));
    }

    private char symbol(Cell cell) {
        return rows.get(cell.y()).charAt(cell.x());
    }

    private boolean outside(Cell cell) {
        return cell.x() < 0 || cell.y() < 0 || cell.x() >= width || cell.y() >= height;
    }

    /** True for a wall or a cell outside the grid. */
    boolean blocked(Cell cell) {
        return outside(cell) || symbol(cell) == '#';
    }

    /** True for a hazard cell. */
    boolean hazard(Cell cell) {
        return !outside(cell) && symbol(cell) == '!';
    }

    /** Zero-based number of the bonus on the cell, or -1 when there is none. */
    int bonusIndex(Cell cell) {
        return bonuses.indexOf(cell);
    }

    /** Cells a random training pose may use (not wall, hazard, goal or bonus), in reading order. */
    List<Cell> freeStartCells() {
        List<Cell> cells = new ArrayList<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                char c = rows.get(y).charAt(x);
                if (c == '.' || c == 'S') {
                    cells.add(new Cell(x, y));
                }
            }
        }
        return cells;
    }
}
