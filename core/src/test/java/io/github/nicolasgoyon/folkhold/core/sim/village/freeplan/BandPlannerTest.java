package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class BandPlannerTest {
    private static final String SITES
            = "io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.TestSites#names";
    private static final int BAND = 24;

    private static VillageOutline village(SiteGrid site) {
        Catalogue catalogue = TestSites.catalogue();
        FreePlan plan = FreePlan.of(site, catalogue,
                new VillageLevel(Map.of(catalogue.home().name(), 12), 0.2, List.of(),
                0, 0));
        return plan.outline(plan.walls(plan.surface(), 0, 6).getLast());
    }

    private static Optional<FreePlan> next(SiteGrid site, VillageOutline village) {
        return FreePlan.around(site, village, TestSites.catalogue(), Map.of(), BAND);
    }

    /** The next wall goes around the village. Its streets and plots are in the band, and its gates have a street. */
    @ParameterizedTest
    @MethodSource(SITES)
    void nextWallGoesAroundTheVillage(String name) {
        SiteGrid site = TestSites.site(name);
        VillageOutline village = village(site);
        FreePlan plan = next(site, village).orElseThrow();
        StreetSurface surface = plan.surface();
        List<WallSurface> walls = plan.walls(surface, 0, 6);
        assertEquals(1, walls.size());
        WallSurface wall = walls.getFirst();
        VillageOutline grown = plan.outline(wall);
        assertTrue(village.cells().stream().allMatch(grown::contains));
        assertFalse(wall.gateways().isEmpty());
        assertFalse(plan.sparePlots().isEmpty());
        for (int i = 0; i < site.cells(); i++) {
            assertFalse(surface.street(i) && village.contains(i), "A street in the village");
        }
        plan.sparePlots().forEach(plot -> plot.cells(site).forEach(
                cell -> assertTrue(grown.contains(cell) && !village.contains(cell))));
        wall.columns().keySet().forEach(cell -> assertFalse(village.contains(cell)));
        for (WallSurface.Gateway gateway : wall.gateways()) {
            assertTrue(surface.street(gateway.cell()));
            assertTrue(gateway.cells(site.size()).stream().noneMatch(village::contains));
        }
    }

    /** With the gates closed, a walk from the band does not go out of the new wall. */
    @ParameterizedTest
    @MethodSource(SITES)
    void closedGatesCloseTheBand(String name) {
        SiteGrid site = TestSites.site(name);
        VillageOutline village = village(site);
        FreePlan plan = next(site, village).orElseThrow();
        StreetSurface surface = plan.surface();
        WallSurface wall = plan.walls(surface, 0, 6).getFirst();
        Set<Integer> closed = new HashSet<>(wall.columns().keySet());
        wall.gateways().forEach(gateway -> closed.addAll(gateway.cells(site.size())));
        Deque<Integer> queue = new ArrayDeque<>(IntStream.range(0, site.cells())
                .filter(i -> surface.street(i) && !closed.contains(i)).boxed().toList());
        Set<Integer> seen = new HashSet<>(queue);
        while (!queue.isEmpty()) {
            int i = queue.remove();
            assertTrue(plan.ground().outerWall().inside(i),
                    () -> "A way out at " + i % site.size() + " " + i / site.size());
            for (int side = 0; side < Cells.SIDES; side++) {
                int j = site.neighbor(i, side);
                if (j >= 0 && !closed.contains(j) && !village.contains(j) && !site.blocked(j)
                        && site.step(i, j) < SiteGrid.CLIFF_DROP && seen.add(j)) {
                    queue.add(j);
                }
            }
        }
    }

    /** The streets go from the gates of the village in the band to the new gates. */
    @ParameterizedTest
    @MethodSource(SITES)
    void gatesOfTheVillageHaveAStreet(String name) {
        SiteGrid site = TestSites.site(name);
        VillageOutline village = village(site);
        FreePlan plan = next(site, village).orElseThrow();
        WallSurface wall = plan.walls(plan.surface(), 0, 6).getFirst();
        StreetSurface surface = plan.surface();
        int[] walk = Cells.distance(site, wall.gateways().stream().mapToInt(WallSurface.Gateway::cell).toArray(),
                surface::street, true);
        int inside = 0;
        for (WallSurface.Gateway gate : village.gates()) {
            int exit = village.exit(gate);
            if (gate.span().isEmpty() && exit >= 0 && plan.ground().outerWall().inside(exit)) {
                inside++;
                assertTrue(walk[exit] != Cells.FAR, () -> "No street from " + gate);
            }
        }
        assertTrue(inside > 0);
    }

    /** The next wall of a village on the 2 banks of a river has a new gate, streets and plots on each bank. */
    @Test
    void villageOnTwoBanksGrowsOnEachBank() {
        int size = 256;
        int river = 134;
        boolean[] water = new boolean[size * size];
        for (int i = 0; i < water.length; i++) {
            water[i] = i % size >= river && i % size < river + 8;
        }
        SiteGrid site = new SiteGrid(size, new int[size * size], water, new boolean[size * size]).within(116)
                .withTwoBanks();
        Catalogue catalogue = TestSites.catalogue();
        FreePlan first = FreePlan.of(site, catalogue,
                new VillageLevel(Map.of(catalogue.home().name(), 70), 0.3, List.of(), 0, 0));
        VillageOutline village = first.outline(first.walls(first.surface(), 0, 6).getLast());
        // The deck of the bridge is the top of the terrain in the world.
        first.ground().bridge().orElseThrow().cells(size).forEach(cell -> {
            assertTrue(village.contains(cell));
            water[cell] = false;
        });
        FreePlan plan = next(new SiteGrid(size, new int[size * size], water, new boolean[size * size]), village)
                .orElseThrow();
        List<Integer> gates = plan.walls(plan.surface(), 0, 6).getFirst().gateways().stream()
                .map(WallSurface.Gateway::cell).toList();
        for (boolean east : new boolean[] {false, true}) {
            assertTrue(gates.stream().anyMatch(cell -> cell % size > river == east), "No new gate: " + east);
            assertTrue(plan.sparePlots().stream().anyMatch(plot -> plot.x() > river == east), "No plot: " + east);
        }
        assertTrue(plan.sparePlots().stream().flatMap(plot -> plot.cells(site).stream())
                .noneMatch(cell -> water[cell]));
    }

    /** A village on an island that it fills has no next wall. */
    @Test
    void villageWithNoGroundAroundItHasNoNextWall() {
        SiteGrid dry = TestSites.dry(120, (x, z) -> 0);
        VillageOutline village = village(dry);
        boolean[] water = new boolean[dry.cells()];
        for (int i = 0; i < water.length; i++) {
            water[i] = !village.contains(i);
        }
        SiteGrid island = new SiteGrid(120, new int[dry.cells()], water, new boolean[dry.cells()]);
        assertTrue(next(island, village).isEmpty());
    }

    /** The outline of a village moves to a larger site. */
    @Test
    void outlineMovesToAnotherSite() {
        VillageOutline village = village(TestSites.dry(120, (x, z) -> 0));
        VillageOutline moved = village.onto(200, 30, 40);
        assertEquals(village.cells().cardinality(), moved.cells().cardinality());
        assertTrue(village.cells().stream().allMatch(
                cell -> moved.contains((cell / 120 + 40) * 200 + cell % 120 + 30)));
        assertEquals(village.plaza().x() + 30, moved.plaza().x());
        assertEquals(village.gates().size(), moved.gates().size());
    }
}
