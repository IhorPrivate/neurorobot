package ua.nure.neurorobot.worlds.robotics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** The two maps of contract sections 2 and 3, as parsed by the adapter. */
class GridMapTest {

    @Test
    @DisplayName("T03 level 1 parses to 6 x 5, start (0,4) E, goal (5,0), three walls, no hazards, no bonuses")
    void level1_parsesAsContract() {
        GridMap map = RoboticsMaps.forStage(1);

        assertThat(map.width()).isEqualTo(6);
        assertThat(map.height()).isEqualTo(5);
        assertThat(map.start()).isEqualTo(new Cell(0, 4));
        assertThat(map.startHeading()).isEqualTo(Heading.E);
        assertThat(map.goal()).isEqualTo(new Cell(5, 0));
        assertThat(map.walls()).containsExactly(new Cell(1, 1), new Cell(3, 2), new Cell(3, 3));
        assertThat(map.hazards()).isEmpty();
        assertThat(map.bonuses()).isEmpty();
        // red when a wall of the map is removed or moved: the exact wall list is compared
    }

    @Test
    @DisplayName("T04 level 2 parses to 8 x 7, start (0,6) E, goal (7,0), 5 walls, 3 hazards, bonuses b1 (6,2) and b2 (4,4)")
    void level2_parsesAsContract() {
        GridMap map = RoboticsMaps.forStage(2);

        assertThat(map.width()).isEqualTo(8);
        assertThat(map.height()).isEqualTo(7);
        assertThat(map.start()).isEqualTo(new Cell(0, 6));
        assertThat(map.startHeading()).isEqualTo(Heading.E);
        assertThat(map.goal()).isEqualTo(new Cell(7, 0));
        assertThat(map.walls())
                .containsExactly(new Cell(1, 1), new Cell(5, 1), new Cell(3, 2), new Cell(2, 4), new Cell(5, 4));
        assertThat(map.hazards()).containsExactly(new Cell(0, 2), new Cell(3, 6), new Cell(6, 6));
        assertThat(map.bonuses()).containsExactly(new Cell(6, 2), new Cell(4, 4));
        // bonus ids follow reading order: b1 is zero-based number 0, b2 is number 1
        assertThat(map.bonusIndex(new Cell(6, 2))).isEqualTo(0);
        assertThat(map.bonusIndex(new Cell(4, 4))).isEqualTo(1);
        // red when bonuses are numbered in column order (b1 would be the cell (4,4))
    }

    @Test
    @DisplayName("T62 GridMap.parse rejects ragged rows, unknown symbols and a missing start or goal; RoboticsMaps rejects stage 3")
    void parse_rejectsMalformedMaps() {
        assertThatThrownBy(() -> GridMap.parse(List.of("S.G", ".."), Heading.E)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GridMap.parse(List.of("S?G"), Heading.E)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GridMap.parse(List.of("..G"), Heading.E)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GridMap.parse(List.of("S.."), Heading.E)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> GridMap.parse(List.of(), Heading.E)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RoboticsMaps.forStage(3)).isInstanceOf(IllegalArgumentException.class);
        // red when the ragged-row check is removed (the short row would be read past its end or accepted)
    }
}
