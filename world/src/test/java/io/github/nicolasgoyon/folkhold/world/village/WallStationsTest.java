package io.github.nicolasgoyon.folkhold.world.village;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class WallStationsTest {
    /**
     * The gates and the towers of a city with 2 rings go to 3 walls. The rings are rectangles: the east and west sides
     * are farther from the heart than the north and south sides. A corner tower goes to the side of its largest
     * offset.
     */
    @Test
    void offsetsGiveTheWalls() {
        // North gates at dz -26, -57, -89. East gates at dx 35, 84, 116. A corner tower of the first wall at (33, -24).
        int[] dx = {7, 7, 7, 35, 84, 116, 33, -35, -84};
        int[] dz = {-26, -57, -89, 0, 7, 7, -24, 0, 7};
        assertArrayEquals(new int[] {0, 1, 2, 0, 1, 2, 0, 0, 1}, WallStations.walls(dx, dz));
        assertArrayEquals(new int[] {0, 0, 0}, WallStations.walls(new int[] {30, -32, 0}, new int[] {0, 0, 31}));
    }

    /** Each wall gets 1 guard at least, and the other guards go in proportion to the stations. */
    @Test
    void eachWallGetsAShareOfTheGuards() {
        assertArrayEquals(new int[] {2, 2, 2}, WallStations.shares(6, new int[] {6, 6, 6}));
        assertArrayEquals(new int[] {1, 2, 3}, WallStations.shares(6, new int[] {2, 5, 8}));
        assertArrayEquals(new int[] {6}, WallStations.shares(6, new int[] {6}));
        assertArrayEquals(new int[] {1, 1, 0}, WallStations.shares(2, new int[] {4, 4, 0}));
    }

    /** With fewer guards than walls, the walls with the most stations get the guards. */
    @Test
    void fewGuardsGoToTheLargestWalls() {
        int[] shares = WallStations.shares(2, new int[] {4, 6, 8});
        assertArrayEquals(new int[] {0, 1, 1}, shares);
        assertArrayEquals(new int[] {0}, WallStations.shares(0, new int[] {4}));
    }

    /** The guards of a wall take the gates with the same distance between them, then the towers, then a second turn. */
    @Test
    void guardsOfAWallShareItsStations() {
        List<String> gates = List.of("n", "e", "s", "w");
        List<String> towers = List.of("ne", "se", "sw", "nw");
        assertEquals(List.of("n", "s"), WallStations.assign(gates, towers, 2));
        assertEquals(List.of("n", "e", "s", "w", "ne", "sw"), WallStations.assign(gates, towers, 6));
        assertEquals(List.of("n", "e", "s", "w", "ne", "se", "sw", "nw", "n"),
                WallStations.assign(gates, towers, 9));
        assertEquals(List.of("ne", "se"), WallStations.assign(List.of(), List.of("ne", "se"), 2));
        assertEquals(List.of(), WallStations.assign(List.of(), List.of(), 3));
    }
}
