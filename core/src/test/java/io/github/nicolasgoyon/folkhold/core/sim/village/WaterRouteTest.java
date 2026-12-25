package io.github.nicolasgoyon.folkhold.core.sim.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.sim.village.WaterRoute.Point;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class WaterRouteTest {
    private static final int SIZE = 40;

    private static boolean inside(int x, int z) {
        return x >= 0 && x < SIZE && z >= 0 && z < SIZE;
    }

    @Test
    void openWaterGivesAStraightRoute() {
        Point start = new Point(2, 3);
        Point end = new Point(30, 17);

        assertEquals(Optional.of(List.of(start, end)), WaterRoute.find(start, end, WaterRouteTest::inside, 2000));
    }

    @Test
    void routeGoesAroundAnIsland() {
        Point start = new Point(2, 20);
        Point end = new Point(37, 20);
        WaterRoute.Water water = (x, z) -> inside(x, z) && !(x >= 10 && x <= 28 && z >= 8 && z <= 36);

        List<Point> route = WaterRoute.find(start, end, water, 2000).orElseThrow();

        assertEquals(start, route.get(0));
        assertEquals(end, route.get(route.size() - 1));
        assertTrue(route.size() > 2 && route.size() < 8, "Points: " + route);
        assertTrue(route.stream().allMatch(point -> water.isFree(point.x(), point.z())));
        assertTrue(route.stream().anyMatch(point -> point.z() < 8), "The short side is the side of the low Z");
    }

    @Test
    void landBetweenThePointsGivesNoRoute() {
        assertEquals(Optional.empty(), WaterRoute.find(new Point(2, 20), new Point(37, 20),
                (x, z) -> inside(x, z) && x != 20, 2000));
        assertEquals(Optional.empty(), WaterRoute.find(new Point(2, 20), new Point(37, 20),
                (x, z) -> inside(x, z) && x != 37, 2000));
    }

    @Test
    void diagonalStepNeedsTheCellsNextToIt() {
        // 2 basins that touch only at a corner.
        WaterRoute.Water water = (x, z) -> inside(x, z) && (x < 20) == (z < 20);

        assertEquals(Optional.empty(), WaterRoute.find(new Point(5, 5), new Point(30, 30), water, 2000));
    }

    @Test
    void searchStopsAfterTheLargestNumberOfCells() {
        assertEquals(Optional.empty(), WaterRoute.find(new Point(0, 0), new Point(39, 0),
                WaterRouteTest::inside, 10));
    }
}
