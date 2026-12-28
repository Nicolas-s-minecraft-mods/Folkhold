package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class WallSurfaceTest {
    private static final int TOWERS = 6;
    private static final int SHORT_SPACE = 12;
    /** The short spaces of the site {@code mountain-1} have more cells than this number. */
    private static final int MIN_CLOSED = 30;
    private static final String SITES
            = "io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.TestSites#names";

    private static FreePlan plan(SiteGrid site, String name) {
        return FreePlan.of(site, TestSites.catalogue(),
                TestSites.level(TestSites.plans().getAsJsonObject(name).get("level").getAsString()));
    }

    private static List<Integer> row(SiteGrid site, WallSurface.Gateway gateway, int depth) {
        int out = gateway.out().dz() * site.size() + gateway.out().dx();
        int along = gateway.out().dx() * site.size() + gateway.out().dz();
        List<Integer> row = new ArrayList<>();
        for (int k = -WallSurface.GATE_WIDTH / 2; k <= WallSurface.GATE_WIDTH / 2; k++) {
            row.add(gateway.cell() + depth * out + k * along);
        }
        return row;
    }

    /** A column can touch the side of a bridge or of a pier, but it does not stand on the walkway. */
    @ParameterizedTest
    @MethodSource(SITES)
    void walkwaysHaveNoColumn(String name) {
        SiteGrid site = TestSites.site(name);
        FreePlan plan = plan(site, name);
        List<WallSurface> walls = plan.walls(plan.surface(), 0, SHORT_SPACE);
        for (WallSurface.Gateway gateway : walls.getLast().gateways()) {
            for (WallSurface wall : walls) {
                assertTrue(gateway.span().stream().noneMatch(cell -> wall.columns().containsKey(cell)),
                        () -> "A column on the walkway of " + gateway);
            }
        }
    }

    /** The outer wall has all the gates of the plan. A gate has no plot in its rows, and a street behind it. */
    @ParameterizedTest
    @MethodSource(SITES)
    void gatesHaveTheirSpace(String name) {
        SiteGrid site = TestSites.site(name);
        FreePlan plan = plan(site, name);
        StreetSurface surface = plan.surface();
        List<WallSurface> walls = plan.walls(surface, 0, SHORT_SPACE);
        assertEquals(plan.ground().walls().size(), walls.size());
        assertEquals(plan.ground().gates().stream().map(Gate::cell).toList(),
                walls.getLast().gateways().stream().map(WallSurface.Gateway::cell).toList());
        List<Plot> plots = new ArrayList<>(plan.sparePlots());
        plan.buildings().forEach(building -> plots.add(building.plot()));
        for (WallSurface wall : walls) {
            for (WallSurface.Gateway gateway : wall.gateways()) {
                for (int depth = -1; depth <= 1; depth++) {
                    for (int cell : row(site, gateway, depth)) {
                        assertTrue(plots.stream()
                                .noneMatch(plot -> plot.near(cell % site.size(), cell / site.size(), 0)),
                                () -> "A plot in " + gateway);
                    }
                }
                int behind = row(site, gateway, -1).get(WallSurface.GATE_WIDTH / 2);
                assertTrue(surface.street(behind) && Math.abs(surface.height(behind) - gateway.height()) <= 1,
                        () -> "No street behind " + gateway);
            }
        }
    }

    /**
     * On a strip of ground as wide as the plaza, the pier starts at the plaza: its gate has the height of the plaza.
     */
    @Test
    void gateAtTheSideOfThePlazaHasItsHeight() {
        int size = 160;
        boolean[] water = new boolean[size * size];
        int[] heights = new int[size * size];
        for (int i = 0; i < water.length; i++) {
            water[i] = Math.abs(i % size - size / 2) > Plaza.SIZE / 2;
            heights[i] = 5;
        }
        SiteGrid site = new SiteGrid(size, heights, water, new boolean[size * size]);
        VillageLevel level = new VillageLevel(Map.of("detached_home", 4), 0.3, List.of(), 0, 0);
        FreePlan plan = FreePlan.of(site, TestSites.catalogue(), level);
        Plaza plaza = plan.ground().plaza();
        List<WallSurface.Gateway> gates = plan.walls(plan.surface(), 0, SHORT_SPACE).getLast().gateways().stream()
                .filter(gate -> plaza.contains(gate.cell() % size, gate.cell() / size)).toList();
        assertEquals(1, gates.size());
        assertEquals(plaza.height(), gates.getFirst().height());
    }

    /** Nothing walks from the plaza out of the village with the gates closed: only through water or over a cliff. */
    @ParameterizedTest
    @MethodSource(SITES)
    void closedGatesCloseTheVillage(String name) {
        SiteGrid site = TestSites.site(name);
        int size = site.size();
        FreePlan plan = plan(site, name);
        WallSurface wall = plan.walls(plan.surface(), 0, SHORT_SPACE).getLast();
        Set<Integer> closed = new HashSet<>(wall.columns().keySet());
        wall.gateways().forEach(gateway -> closed.addAll(row(site, gateway, 0)));
        boolean[] seen = new boolean[site.cells()];
        Deque<Integer> queue = new ArrayDeque<>();
        int start = plan.ground().plaza().centerZ() * size + plan.ground().plaza().centerX();
        seen[start] = true;
        queue.add(start);
        while (!queue.isEmpty()) {
            int i = queue.remove();
            assertTrue(plan.ground().outerWall().inside(i), () -> "A way out at " + i % size + " " + i / size);
            for (int side = 0; side < Cells.SIDES; side++) {
                int j = site.neighbor(i, side);
                if (j >= 0 && !seen[j] && !closed.contains(j) && !site.blocked(j)
                        && site.step(i, j) < SiteGrid.CLIFF_DROP) {
                    seen[j] = true;
                    queue.add(j);
                }
            }
        }
    }

    /** The short spaces get columns, the other columns stay, and the long natural barriers have no column. */
    @ParameterizedTest
    @MethodSource(SITES)
    void shortSpacesGetColumns(String name) {
        SiteGrid site = TestSites.site(name);
        FreePlan plan = plan(site, name);
        Set<Integer> open = plan.walls(plan.surface(), 0, 0).getLast().columns().keySet();
        Set<Integer> closed = new HashSet<>(plan.walls(plan.surface(), 0, SHORT_SPACE).getLast().columns().keySet());
        assertTrue(closed.containsAll(open));
        closed.removeAll(open);
        for (int cell : closed) {
            assertTrue(plan.ground().outerWall().inside(cell) && !site.water(cell) && !site.crevasse(cell));
        }
        if (name.equals("mountain-1")) {
            assertTrue(closed.size() > MIN_CLOSED, () -> "The steep side has " + closed.size() + " new columns");
        }
    }

    /** The columns that touch have a step of 1 block or less, and no column is under the ground. */
    @ParameterizedTest
    @MethodSource(SITES)
    void columnsHaveSmallSteps(String name) {
        SiteGrid site = TestSites.site(name);
        FreePlan plan = plan(site, name);
        List<WallSurface> walls = plan.walls(plan.surface(), 0, SHORT_SPACE);
        assertTrue(walls.getLast().columns().size() > 100);
        for (WallSurface wall : walls) {
            Map<Integer, Integer> columns = wall.columns();
            // An inner wall has no columns where the outer wall has the same line.
            assertFalse(columns.isEmpty());
            columns.forEach((cell, height) -> {
                assertTrue(height >= site.height(cell));
                for (int step : new int[] {1, site.size() - 1, site.size(), site.size() + 1}) {
                    assertTrue(Math.abs(columns.getOrDefault(cell + step, height) - height) <= 1);
                }
            });
        }
    }

    /**
     * A cell has a part of one wall at most, also where 2 walls have the same line. No column of an inner wall is in a
     * gate or in a tower of the outer wall.
     */
    @ParameterizedTest
    @MethodSource(SITES)
    void wallsShareNoCell(String name) {
        SiteGrid site = TestSites.site(name);
        FreePlan plan = plan(site, name);
        Set<Integer> used = new HashSet<>();
        for (WallSurface wall : plan.walls(plan.surface(), TOWERS, SHORT_SPACE)) {
            Set<Integer> cells = new HashSet<>(wall.columns().keySet());
            wall.gateways().forEach(gateway -> cells.addAll(row(site, gateway, 0)));
            wall.towers().forEach(tower -> cells.addAll(tower.cells(site)));
            for (int cell : cells) {
                assertTrue(used.add(cell), () -> "2 walls at " + cell % site.size() + " " + cell / site.size());
            }
        }
    }

    /**
     * A mob walks from the flat rows of a gate to the street on its 2 sides: a cell 1 block higher has no stair on it.
     * An outer gate has the height of the street behind it.
     */
    @ParameterizedTest
    @MethodSource(SITES)
    void streetsHaveNoStepAtAGate(String name) {
        SiteGrid site = TestSites.site(name);
        FreePlan plan = plan(site, name);
        StreetSurface surface = plan.surface();
        List<WallSurface> walls = plan.walls(surface, 0, SHORT_SPACE);
        List<String> steps = new ArrayList<>();
        for (WallSurface wall : walls) {
            for (WallSurface.Gateway gateway : wall.gateways()) {
                int behind = row(site, gateway, -2).get(WallSurface.GATE_WIDTH / 2);
                if (wall == walls.getLast() && surface.street(behind) && surface.height(behind) != gateway.height()) {
                    steps.add(gateway + " has not the height of the street: " + surface.height(behind));
                }
                for (int depth : wall == walls.getLast() ? new int[] {-2} : new int[] {-2, 2}) {
                    for (int cell : row(site, gateway, depth).subList(1, WallSurface.GATE_WIDTH - 1)) {
                        int step = surface.street(cell) ? surface.height(cell) - gateway.height() : 0;
                        if (Math.abs(step) > 1 || (step == 1 && surface.stair(cell).isPresent())) {
                            steps.add(gateway + " depth " + depth + ": " + surface.height(cell));
                        }
                    }
                }
            }
        }
        assertEquals(List.of(), steps);
    }

    /** The way in front of a land gate and at the end of a bridge has steps of 1 block or less. */
    @ParameterizedTest
    @MethodSource(SITES)
    void frontsAreRamps(String name) {
        SiteGrid site = TestSites.site(name);
        FreePlan plan = plan(site, name);
        WallSurface wall = plan.walls(plan.surface(), 0, SHORT_SPACE).getLast();
        for (WallSurface.Gateway gateway : wall.gateways()) {
            if (!gateway.bridge() && !gateway.span().isEmpty()) {
                continue;
            }
            int height = gateway.height();
            int first = gateway.bridge() ? gateway.span().size() + 1 : 2;
            int rows = 0;
            for (int depth = first; depth < first + WallSurface.FRONT; depth++) {
                Integer next = wall.fronts().get(row(site, gateway, depth).get(WallSurface.GATE_WIDTH / 2));
                if (next == null) {
                    break;
                }
                assertTrue(Math.abs(next - height) <= 1);
                height = next;
                rows++;
            }
            assertTrue(rows >= 2, () -> "No front of " + gateway);
            int last = row(site, gateway, first + rows - 1).get(WallSurface.GATE_WIDTH / 2);
            assertFalse(Math.abs(site.height(last) - height) > 1, () -> "A step in front of " + gateway);
        }
    }

    /**
     * Each gate has a tower near it, and the wall has more towers on its free ground. A tower is not on a building, a
     * street or another tower, and its ground is almost flat.
     */
    @ParameterizedTest
    @MethodSource(SITES)
    void eachGateHasATower(String name) {
        SiteGrid site = TestSites.site(name);
        int size = site.size();
        FreePlan plan = plan(site, name);
        StreetSurface surface = plan.surface();
        List<WallSurface> walls = plan.walls(surface, TOWERS, SHORT_SPACE);
        WallSurface wall = walls.getLast();
        List<Tower> towers = wall.towers();
        assertEquals(TOWERS, towers.size());
        assertTrue(walls.stream().limit(walls.size() - 1L).allMatch(inner -> inner.towers().isEmpty()));
        Set<Integer> used = new HashSet<>(wall.columns().keySet());
        wall.gateways().forEach(gateway -> {
            for (int depth = -1; depth <= 1; depth++) {
                used.addAll(row(site, gateway, depth));
            }
        });
        plan.buildings().forEach(building -> used.addAll(building.plot().cells(site)));
        plan.sparePlots(walls).forEach(plot -> used.addAll(plot.cells(site)));
        for (Tower tower : towers) {
            assertEquals(site.height(tower.landing(site)), tower.height());
            assertFalse(used.contains(tower.landing(site)), () -> "No way to the stair of " + tower);
            for (int cell : tower.cells(site)) {
                assertTrue(used.add(cell) && !surface.street(cell) && plan.ground().outerWall().inside(cell),
                        () -> "Not free: " + cell % size + " " + cell / size + " of " + tower);
                assertTrue(Math.abs(site.height(cell) - tower.height()) <= TowerFinder.MAX_FILL);
            }
        }
        for (WallSurface.Gateway gateway : wall.gateways()) {
            assertTrue(towers.stream().map(tower -> tower.middle(site)).anyMatch(middle -> Math.hypot(
                    middle % size - gateway.cell() % size, middle / size - gateway.cell() / size)
                    <= TowerFinder.GATE_REACH), () -> "No tower near " + gateway);
        }
    }
}
