package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Theoretical minimum of ticks (contract section 13). */
class ShortestPathTest {

    @Test
    @DisplayName("T05 theoreticalMinTicks is 9 for level 1 and 13 for level 2")
    void theoreticalMinTicks_ofBothLevels() {
        RoboticsWorld world = new RoboticsWorld();

        assertThat(world.theoreticalMinTicks(1001L, 1)).isEqualTo(9);
        assertThat(world.theoreticalMinTicks(2002L, 2)).isEqualTo(13);
        // red when the search counts the start cell (+1)
    }

    @Test
    @DisplayName("T06 walls force a detour: the minimum of S#G/.#./... is 6")
    void minTicks_wallsForceDetour() {
        GridMap map = GridMap.parse(List.of("S#G", ".#.", "..."), Heading.E);

        assertThat(ShortestPath.minTicks(map)).isEqualTo(6);
        // red when blocked() ignores walls: the direct route F, F would give 2
    }

    @Test
    @DisplayName("T07 hazards are excluded (S!G/... is 4) and an unreachable goal throws")
    void minTicks_excludesHazardsAndRejectsUnreachableGoal() {
        GridMap hazardMap = GridMap.parse(List.of("S!G", "..."), Heading.E);
        GridMap walledIn = GridMap.parse(List.of("S.#G", "..##"), Heading.E);

        assertThat(ShortestPath.minTicks(hazardMap)).isEqualTo(4);
        assertThatThrownBy(() -> ShortestPath.minTicks(walledIn)).isInstanceOf(IllegalArgumentException.class);
        // red when the search lets hazards pass (2 instead of 4) or returns a number for a walled-in goal
    }
}
