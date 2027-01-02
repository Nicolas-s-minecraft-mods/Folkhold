package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class StreetSurfaceTest {
    private static final String SITES
            = "io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.TestSites#names";

    private static FreePlan plan(SiteGrid site, String name) {
        return FreePlan.of(site, TestSites.catalogue(),
                TestSites.level(TestSites.plans().getAsJsonObject(name).get("level").getAsString()));
    }

    /**
     * A walk on the surface with steps of 1 block or less goes from the plaza to each street cell, to each gate and to
     * the street of each building.
     */
    @ParameterizedTest
    @MethodSource(SITES)
    void eachStreetCellHasAWalkToThePlaza(String name) {
        SiteGrid site = TestSites.site(name);
        FreePlan plan = plan(site, name);
        StreetSurface surface = plan.surface();
        boolean[] walk = walk(site, plan, surface);
        for (int cell = 0; cell < site.cells(); cell++) {
            assertEquals(plan.street(cell).isPresent(), surface.street(cell));
            assertTrue(!surface.street(cell) || walk[cell], "No walk to the cell " + cell);
        }
        plan.ground().gates().forEach(gate -> assertTrue(walk[gate.cell()], () -> "No walk to " + gate));
        plan.buildings().forEach(building -> assertTrue(walk[building.plot().streetCell(site)],
                () -> "No walk to " + building));
    }

    private static boolean[] walk(SiteGrid site, FreePlan plan, StreetSurface surface) {
        boolean[] walk = new boolean[site.cells()];
        Deque<Integer> queue = new ArrayDeque<>();
        for (int cell : plan.ground().plaza().cells(site)) {
            walk[cell] = true;
            queue.add(cell);
        }
        while (!queue.isEmpty()) {
            int i = queue.remove();
            int height = surface.street(i) ? surface.height(i) : site.height(i);
            for (int side = 0; side < Cells.SIDES; side++) {
                int j = site.neighbor(i, side);
                if (j >= 0 && !walk[j] && surface.street(j) && Math.abs(surface.height(j) - height) <= 1) {
                    walk[j] = true;
                    queue.add(j);
                }
            }
        }
        return walk;
    }

    /** The surface stays 2 blocks or less from the ground, thus a street needs a small cut and a small fill only. */
    @ParameterizedTest
    @MethodSource(SITES)
    void surfaceIsNearTheGround(String name) {
        SiteGrid site = TestSites.site(name);
        StreetSurface surface = plan(site, name).surface();
        for (int cell = 0; cell < site.cells(); cell++) {
            if (surface.street(cell)) {
                assertTrue(Math.abs(surface.height(cell) - site.height(cell)) <= 2, "Cell " + cell);
            }
        }
    }

    /** The street behind a gate with a bridge or a pier is not lower than the water, on ground lower than the water. */
    @Test
    void streetAtAWaterGateIsNotUnderTheWater() {
        int size = 160;
        int[] heights = new int[size * size];
        boolean[] water = new boolean[size * size];
        for (int i = 0; i < heights.length; i++) {
            water[i] = i % size >= 110 && i % size < 120;
            heights[i] = water[i] ? 63 : 62;
        }
        SiteGrid site = new SiteGrid(size, heights, water, new boolean[size * size]);
        FreePlan plan = FreePlan.of(site, TestSites.catalogue(), TestSites.level("town"));
        List<WallSurface.Gateway> gates = plan.walls(plan.surface(), 0, 0).getLast().gateways().stream()
                .filter(gate -> !gate.span().isEmpty()).toList();
        assertFalse(gates.isEmpty(), "The village must have a gate on the water");
        gates.forEach(gate -> assertEquals(63, gate.height(), gate.toString()));
        boolean[] walk = walk(site, plan, plan.surface());
        gates.forEach(gate -> assertTrue(walk[gate.cell()], () -> "No walk to " + gate));
    }

    /** The lamps are out of the streets, the plots and the plaza, with a distance between them. */
    @ParameterizedTest
    @MethodSource(SITES)
    void lampsAreNextToTheStreets(String name) {
        SiteGrid site = TestSites.site(name);
        int size = site.size();
        FreePlan plan = plan(site, name);
        List<Integer> lamps = plan.surface().lamps();
        assertTrue(lamps.size() >= plan.streets().size(), "Lamps: " + lamps.size());
        for (int lamp : lamps) {
            int x = lamp % size;
            int z = lamp / size;
            assertFalse(plan.street(lamp).isPresent());
            assertTrue(plan.ground().outerWall().inside(lamp) && plan.ground().plaza().distance(x, z) > 0);
            assertTrue(plan.buildings().stream().noneMatch(building -> building.plot().near(x, z, 0)));
            assertTrue(plan.sparePlots().stream().noneMatch(plot -> plot.near(x, z, 0)));
            assertTrue(lamps.stream().allMatch(other -> other == lamp || Math.max(Math.abs(other % size - x),
                    Math.abs(other / size - z)) >= StreetSurface.LAMP_DISTANCE));
        }
    }

    /** On a slope, the stairs go up to the higher cell. On flat ground, there are no stairs. */
    @Test
    void stairsFaceTheHigherCell() {
        VillageLevel level = TestSites.level("hamlet");
        SiteGrid slope = TestSites.dry(160, (x, z) -> x / 10);
        StreetSurface surface = FreePlan.of(slope, TestSites.catalogue(), level).surface();
        int stairs = 0;
        for (int cell = 0; cell < slope.cells(); cell++) {
            Optional<Facing> stair = surface.street(cell) ? surface.stair(cell) : Optional.empty();
            if (stair.isPresent()) {
                stairs++;
                int next = cell + stair.get().dz() * slope.size() + stair.get().dx();
                assertEquals(surface.height(cell) + 1, surface.height(next));
            }
        }
        assertTrue(stairs > 10, "Stairs: " + stairs);

        SiteGrid flat = TestSites.dry(160, (x, z) -> 5);
        StreetSurface even = FreePlan.of(flat, TestSites.catalogue(), level).surface();
        for (int cell = 0; cell < flat.cells(); cell++) {
            assertTrue(!even.street(cell) || even.stair(cell).isEmpty());
        }
        assertThrows(IllegalArgumentException.class, () -> even.height(0));
    }
}
