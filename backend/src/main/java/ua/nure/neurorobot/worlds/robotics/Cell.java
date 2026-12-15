package ua.nure.neurorobot.worlds.robotics;

/**
 * A grid cell.
 *
 * @param x column, from 0
 * @param y row, from 0
 */
record Cell(int x, int y) {

    /** Cell index {@code y * width + x} used in the state. */
    int index(int width) {
        return y * width + x;
    }
}
