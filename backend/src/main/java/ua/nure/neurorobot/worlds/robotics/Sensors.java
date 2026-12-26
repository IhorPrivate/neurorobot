package ua.nure.neurorobot.worlds.robotics;

/** Sensor values of contract section 4. */
final class Sensors {

    private Sensors() {}

    /**
     * The six values in manifest order: wall_ahead, goal_ahead, goal_left, goal_right, hazard_ahead, bonus_side.
     *
     * @param goalSensorRange greatest Manhattan distance to the goal at which the three goal sensors work; 0: no range
     */
    static double[] read(GridMap map, GridState state, int goalSensorRange) {
        Heading h = state.heading();
        Cell ahead = new Cell(state.x() + h.dx(), state.y() + h.dy());
        Heading right = h.right();
        Heading left = h.left();
        int gx = map.goal().x() - state.x();
        int gy = map.goal().y() - state.y();
        int forward = gx * h.dx() + gy * h.dy();
        int lateral = gx * right.dx() + gy * right.dy();
        if (goalSensorRange > 0 && Math.abs(gx) + Math.abs(gy) > goalSensorRange) {
            forward = 0;
            lateral = 0;
        }
        Cell leftCell = new Cell(state.x() + left.dx(), state.y() + left.dy());
        Cell rightCell = new Cell(state.x() + right.dx(), state.y() + right.dy());
        double bonusSide = 0;
        if (uncollected(map, state, leftCell)) {
            bonusSide = -1;
        } else if (uncollected(map, state, rightCell)) {
            bonusSide = 1;
        }
        return new double[] {
            map.blocked(ahead) ? 1 : 0,
            forward > 0 ? 1 : 0,
            lateral < 0 ? 1 : 0,
            lateral > 0 ? 1 : 0,
            map.hazard(ahead) ? 1 : 0,
            bonusSide
        };
    }

    private static boolean uncollected(GridMap map, GridState state, Cell cell) {
        int index = map.bonusIndex(cell);
        return index >= 0 && !state.collectedBonusIds().contains("b" + (index + 1));
    }
}
