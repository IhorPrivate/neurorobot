package ua.nure.neurorobot.worlds.robotics;

import java.util.ArrayDeque;
import java.util.Deque;

/** Breadth-first search for the theoretical minimum of ticks (contract section 13). */
final class ShortestPath {

    private ShortestPath() {}

    /**
     * Length of the shortest mistake-free path from the start pose to the goal, over (cell, heading) with the
     * three actions; walls, hazards and the start cell are never entered.
     *
     * @throws IllegalArgumentException when the goal cannot be reached
     */
    static int minTicks(GridMap map) {
        int w = map.width();
        int h = map.height();
        int[] dist = new int[w * h * 4];
        java.util.Arrays.fill(dist, -1);
        Deque<int[]> queue = new ArrayDeque<>();
        int startState = map.start().index(w) * 4 + map.startHeading().index();
        dist[startState] = 0;
        queue.add(new int[] {map.start().x(), map.start().y(), map.startHeading().index()});
        while (!queue.isEmpty()) {
            int[] cur = queue.poll();
            int d = dist[(cur[1] * w + cur[0]) * 4 + cur[2]];
            Heading base = Heading.values()[cur[2]];
            Heading[] options = {base, base.left(), base.right()};
            for (Heading next : options) {
                Cell target = new Cell(cur[0] + next.dx(), cur[1] + next.dy());
                if (map.blocked(target) || map.hazard(target) || target.equals(map.start())) {
                    continue;
                }
                if (target.equals(map.goal())) {
                    return d + 1;
                }
                int code = (target.y() * w + target.x()) * 4 + next.index();
                if (dist[code] < 0) {
                    dist[code] = d + 1;
                    queue.add(new int[] {target.x(), target.y(), next.index()});
                }
            }
        }
        throw new IllegalArgumentException("the goal is unreachable without a mistake");
    }
}
