package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class EntryTest {
    private static final String SITES
            = "io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.TestSites#names";

    private static FreePlan plan(SiteGrid site, String name) {
        return FreePlan.of(site, TestSites.catalogue(),
                TestSites.level(TestSites.plans().getAsJsonObject(name).get("level").getAsString()));
    }

    private static int side(Plot plot) {
        return plot.facing().dx() == 0 ? plot.sizeX() : plot.sizeZ();
    }

    /** Each door of each building has a path to a street: also a door that is not in the middle of its side. */
    @ParameterizedTest
    @MethodSource(SITES)
    void eachDoorHasAPathToAStreet(String name) {
        SiteGrid site = TestSites.site(name);
        FreePlan plan = plan(site, name);
        StreetSurface surface = plan.surface();
        for (Building building : plan.buildings()) {
            Plot plot = building.plot();
            for (int door = 0; door < side(plot); door++) {
                Entry entry = plan.entry(surface, plot, door);
                int size = site.size();
                int last = -1;
                for (int cell : entry.path()) {
                    assertFalse(surface.street(cell), () -> "A path on a street: " + entry);
                    int step = Math.abs(cell - last);
                    assertTrue(last < 0 || step == 1 || step == size, () -> "A gap in " + entry);
                    last = cell;
                }
            }
            Entry middle = plan.entry(surface, plot, side(plot) / 2);
            assertEquals(plot.setback(), middle.path().size());
            assertThrows(IllegalArgumentException.class, () -> plan.entry(surface, plot, side(plot)));
        }
    }

    /** On a slope, the ground next to a building is not high above its floor after the cuts. */
    @Test
    void cutsTakeTheHighGroundNextToABuilding() {
        SiteGrid site = TestSites.dry(128, (x, z) -> 64 + x / 3);
        FreePlan plan = FreePlan.of(site, TestSites.catalogue(),
                new VillageLevel(Map.of(TestSites.catalogue().home().name(), 20), 0.3, List.of(), 0,
                0));
        StreetSurface surface = plan.surface();
        List<Entry> entries = new ArrayList<>();
        plan.buildings().forEach(building -> entries.add(plan.entry(surface, building.plot(),
                side(building.plot()) / 2)));
        Map<Integer, Integer> cuts = plan.cuts(entries);
        assertTrue(cuts.size() > 10, "Cuts: " + cuts.size() + " " + entries);
        for (Map.Entry<Integer, Integer> cut : cuts.entrySet()) {
            int cell = cut.getKey();
            assertTrue(cut.getValue() < site.height(cell));
            assertFalse(surface.street(cell));
            for (Entry entry : entries) {
                int distance = entry.plot().distance(cell % 128, cell / 128);
                assertTrue(distance > 0);
                assertTrue(distance > FreePlan.CUT_MARGIN || cut.getValue() <= entry.height() + distance);
            }
        }
    }

    /** The floor of a building is near the ground of its plot, thus its base and its cut stay small. */
    @ParameterizedTest
    @MethodSource(SITES)
    void floorIsNearTheGround(String name) {
        SiteGrid site = TestSites.site(name);
        FreePlan plan = plan(site, name);
        StreetSurface surface = plan.surface();
        int worst = 0;
        for (Building building : plan.buildings()) {
            Plot plot = building.plot();
            int floor = plan.entry(surface, plot, side(plot) / 2).height();
            for (int z = plot.z(); z < plot.z() + plot.sizeZ(); z++) {
                for (int x = plot.x(); x < plot.x() + plot.sizeX(); x++) {
                    worst = Math.max(worst, Math.abs(site.height(z * site.size() + x) - floor));
                }
            }
        }
        assertTrue(worst <= 5, "Blocks between a floor and the ground of its plot: " + worst);
    }
}
