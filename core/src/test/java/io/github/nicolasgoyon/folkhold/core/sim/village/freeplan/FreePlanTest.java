package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.CRC32;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class FreePlanTest {
    private static final String SITES
            = "io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.TestSites#names";

    private static FreePlan plan(String site) {
        String level = TestSites.plans().getAsJsonObject(site).get("level").getAsString();
        return FreePlan.of(TestSites.site(site), TestSites.catalogue(), TestSites.level(level));
    }

    /** The streets and the plots are those of the 2D prototype. */
    @ParameterizedTest
    @MethodSource(SITES)
    void planIsThePlanOfThePrototype(String name) {
        SiteGrid site = TestSites.site(name);
        FreePlan plan = plan(name);
        JsonObject expected = TestSites.plans().getAsJsonObject(name).getAsJsonObject("large");

        List<String> plots = expected.getAsJsonArray("plots").asList().stream().map(e -> e.getAsString()).toList();
        CRC32 kinds = new CRC32();
        int cells = 0;
        for (int i = 0; i < site.cells(); i++) {
            Optional<Street.Kind> kind = plan.street(i);
            cells += kind.isPresent() ? 1 : 0;
            kinds.update(kind.map(FreePlanTest::code).orElse(0));
        }
        int streets = cells;
        assertAll(() -> assertEquals(plots, plan.plots().stream().map(FreePlanTest::text).toList()),
                () -> assertEquals(expected.getAsJsonObject("streets").get("cells").getAsInt(), streets),
                () -> assertEquals(expected.getAsJsonObject("streets").get("crc").getAsLong(), kinds.getValue()),
                () -> assertEquals(expected.getAsJsonArray("inner_gates").asList().stream().map(e -> e.getAsInt())
                        .toList(), plan.innerGates()));
    }

    private static int code(Street.Kind kind) {
        return switch (kind) {
            case MAIN -> 1;
            case BAND -> 2;
            case LANE -> 3;
        };
    }

    /** The text of a plot in the files of the prototype. */
    private static String text(Plot plot) {
        return String.format(Locale.ROOT, "%s %d %d %d %d %s %d %d", plot.type(), plot.x(), plot.z(), plot.sizeX(),
                plot.sizeZ(), plot.facing().name().charAt(0), plot.entrance(), plot.setback());
    }

    /** A walk with steps of 1 block or less goes from the plaza to each street and to each gate. */
    @ParameterizedTest
    @MethodSource(SITES)
    void streetsAreOneNetwork(String name) {
        SiteGrid site = TestSites.site(name);
        FreePlan plan = plan(name);
        int[] walk = Cells.distance(site, plan.ground().plaza().cells(site), i -> plan.street(i).isPresent(), true);
        for (Street street : plan.streets()) {
            for (int k = 0; k < street.path().size(); k++) {
                int cell = street.path().get(k);
                assertTrue(walk[cell] != Cells.FAR, () -> street.kind() + " at " + cell);
                assertTrue(k == 0 || site.step(street.path().get(k - 1), cell) <= 1);
            }
        }
        for (Gate gate : plan.ground().gates()) {
            assertTrue(walk[gate.cell()] != Cells.FAR, () -> "The gate at " + gate.cell());
        }
    }

    /** Each building that is large next to a home has a plot on the ground of the village, with a street. */
    @ParameterizedTest
    @MethodSource(SITES)
    void eachLargeBuildingHasAPlot(String name) {
        SiteGrid site = TestSites.site(name);
        FreePlan plan = plan(name);
        Catalogue catalogue = TestSites.catalogue();
        for (BuildingType type : catalogue.types()) {
            if (type.footprint().area() >= 1.5 * catalogue.home().footprint().area()) {
                assertEquals((long) plan.counts().getOrDefault(type.name(), 0),
                        plan.plots().stream().filter(plot -> plot.type().equals(type.name())).count(), type.name());
            }
        }
        for (Plot plot : plan.plots()) {
            int door = plot.entrance() + plot.setback() * (plot.facing().dz() * site.size() + plot.facing().dx());
            int plaza = plan.ground().plaza().distance(door % site.size(), door / site.size());
            assertTrue(plaza == 0 || plan.street(door).isPresent(), () -> "The entrance of " + plot);
            for (int z = plot.z(); z < plot.z() + plot.sizeZ(); z++) {
                for (int x = plot.x(); x < plot.x() + plot.sizeX(); x++) {
                    int cell = z * site.size() + x;
                    assertTrue(plan.ground().outerWall().inside(cell) && !site.blocked(cell));
                    assertFalse(plan.street(cell).isPresent());
                }
            }
        }
    }

    /** On a site with no water, a windmill takes the place of a watermill, and a fishing hut has no replacement. */
    @Test
    void siteWithNoWaterChangesTheTypes() {
        VillageLevel level = new VillageLevel(Map.of("watermill", 1, "fishing_hut", 2, "windmill", 1), 0.3, List.of());
        FreePlan plan = FreePlan.of(TestSites.dry(160, (x, z) -> 0), TestSites.catalogue(), level);
        assertEquals(Map.of("watermill", 0, "fishing_hut", 0, "windmill", 2), plan.counts());
    }

    /** The two types stay apart, also when only one of them has the rule. */
    @Test
    void typesStayApart() {
        BuildingType home = type("home", 9, 1, BuildingType.Avoid.NONE);
        BuildingType hall = type("hall", 13, 2, BuildingType.Avoid.NONE);
        BuildingType pen = type("pen", 13, 3, new BuildingType.Avoid(Set.of("hall"), 20));
        BuildingType smith = type("smith", 13, 1, new BuildingType.Avoid(Set.of("hall"), 20));
        VillageLevel level = new VillageLevel(Map.of("home", 30, "hall", 1, "pen", 1, "smith", 1), 0.3, List.of());
        List<Plot> plots = FreePlan.of(TestSites.dry(200, (x, z) -> 0),
                new Catalogue(List.of(home, hall, pen, smith), "home"), level).plots();
        assertEquals(List.of("smith", "hall", "pen"), plots.stream().map(Plot::type).toList());
        assertTrue(plots.get(0).distance(plots.get(1)) >= 20);
        assertTrue(plots.get(2).distance(plots.get(1)) >= 20);
    }

    private static BuildingType type(String name, int side, int priority, BuildingType.Avoid avoid) {
        return new BuildingType(name, new BuildingType.Footprint(side, side), Optional.empty(), priority, 3,
                BuildingType.Preference.PLAZA, BuildingType.Distances.FREE, avoid, Optional.empty());
    }

    @Test
    void wrongCatalogueIsAnError() {
        BuildingType home = type("home", 9, 1, BuildingType.Avoid.NONE);
        assertThrows(IllegalArgumentException.class, () -> new Catalogue(List.of(home), "house"));
        assertThrows(IllegalArgumentException.class, () -> new Catalogue(List.of(home, home), "home"));
        assertThrows(IllegalArgumentException.class, () -> new VillageLevel(Map.of(), 0.0, List.of()));
    }

    /** The limit is wide for a slow machine. */
    @Test
    void cityPlanIsFast() {
        plan("crevasse-3");
        assertTimeout(Duration.ofSeconds(5), () -> plan("crevasse-3"));
    }
}
