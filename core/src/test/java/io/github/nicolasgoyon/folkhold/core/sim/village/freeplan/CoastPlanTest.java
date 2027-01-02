package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** The plan of a village on the coast, with a part of its ground on stilts. */
class CoastPlanTest {
    private static final int SIZE = 256;
    private static final int REACH = 20;
    /** The X of the shore at the middle of the site. */
    private static final int SHORE = 140;

    /** A curved shore: the sea is on the east side. */
    private static SiteGrid sea() {
        boolean[] water = new boolean[SIZE * SIZE];
        for (int i = 0; i < water.length; i++) {
            water[i] = i % SIZE >= shore(i / SIZE);
        }
        return new SiteGrid(SIZE, new int[water.length], water, new boolean[water.length]);
    }

    private static int shore(int z) {
        return SHORE + (int) Math.round(12 * StrictMath.sin(z / 15.0));
    }

    private static FreePlan plan(SiteGrid site, String level) {
        return FreePlan.of(site, TestSites.catalogue(), TestSites.level(level));
    }

    /** The water near the shore is ground one block above the water, and a barrier for the walls. */
    @Test
    void waterNearTheShoreIsGroundOnStilts() {
        SiteGrid site = sea().withStilts(REACH);
        int row = 100;
        int land = row * SIZE + shore(row) - 1;
        int near = row * SIZE + shore(row);
        int far = row * SIZE + shore(row) + 40;

        assertFalse(site.stilts(land) || site.barrier(land));
        assertTrue(site.stilts(near) && site.water(near) && site.barrier(near) && !site.blocked(near));
        assertEquals(site.height(land) + 1, site.height(near));
        assertTrue(site.blocked(far) && !site.stilts(far));
        assertTrue(site.coast() && !sea().coast());
    }

    /** The village has all its buildings, some of them on stilts, and no palisade and no spare plot on the water. */
    @Test
    void villageGoesOverTheWater() {
        for (String level : List.of("village", "town")) {
            SiteGrid site = sea().withStilts(REACH);
            FreePlan plan = plan(site, level);
            List<WallSurface> walls = plan.walls(plan.surface(), 4, 12);

            assertTrue(plan.buildings().stream().anyMatch(building -> building.plot().cells(site).stream()
                    .anyMatch(site::stilts)), level);
            assertTrue(plan.sparePlots().stream().noneMatch(plot -> plot.cells(site).stream()
                    .anyMatch(site::stilts)), level);
            assertTrue(walls.stream().noneMatch(wall -> wall.columns().keySet().stream().anyMatch(site::water)), level);
        }
    }

    /** The village has a port on the open water, and a pier that is far from it. A street goes to each of them. */
    @Test
    void villageHasAPortAndAPier() {
        SiteGrid site = sea().withStilts(REACH);
        FreePlan plan = plan(site, "town");
        List<Gate> landings = plan.ground().gates().stream()
                .filter(gate -> gate.kind() == Gate.Kind.PORT || gate.kind() == Gate.Kind.PIER).toList();
        int[] walk = Cells.distance(site, plan.ground().plaza().cells(site), i -> plan.street(i).isPresent(), true);

        assertEquals(List.of(Gate.Kind.PORT, Gate.Kind.PIER), landings.stream().map(Gate::kind).toList());
        assertTrue(landings.stream().allMatch(gate -> walk[gate.cell()] != Cells.FAR));
        assertTrue(landings.stream().flatMap(gate -> gate.span().stream()).allMatch(site::water));
        assertTrue(distance(landings.getFirst(), landings.getLast()) >= 40);
        // Two gates next to each other have one approach only.
        assertTrue(plan.ground().gates().stream().filter(gate -> !landings.contains(gate)).allMatch(gate -> landings
                .stream().allMatch(landing -> distance(gate, landing) >= 12)));
    }

    private static int distance(Gate a, Gate b) {
        return Math.max(Math.abs(a.cell() % SIZE - b.cell() % SIZE), Math.abs(a.cell() / SIZE - b.cell() / SIZE));
    }

    /** All the streets are one network, and no street of a band goes far over the water with no building. */
    @Test
    void streetsOnStiltsGoToBuildings() {
        SiteGrid site = sea().withStilts(REACH);
        FreePlan plan = plan(site, "city");
        int[] walk = Cells.distance(site, plan.ground().plaza().cells(site), i -> plan.street(i).isPresent(), true);
        boolean[] doors = new boolean[site.cells()];
        Stream.concat(plan.buildings().stream().map(Building::plot), plan.sparePlots().stream())
                .forEach(plot -> doors[plot.streetCell(site)] = true);
        boolean[] near = Cells.dilate(SIZE, doors, 2);
        for (Street street : plan.streets()) {
            assertTrue(street.path().stream().allMatch(cell -> walk[cell] != Cells.FAR), street.kind().name());
            if (street.kind() == Street.Kind.BAND) {
                assertFalse(street.path().stream().allMatch(cell -> site.stilts(cell) && !near[cell]),
                        "An empty street on the water");
            }
        }
    }
}
