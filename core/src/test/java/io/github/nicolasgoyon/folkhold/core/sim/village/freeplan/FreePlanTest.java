package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class FreePlanTest {
    private static final String SITES
            = "io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.TestSites#names";

    private static final int SIZE = 240;
    /** The area of a large building: 1.5 times the area of a home of 9 x 9, or more. */
    private static final int LARGE_AREA = 122;

    private static FreePlan plan(String site) {
        String level = TestSites.plans().getAsJsonObject(site).get("level").getAsString();
        return FreePlan.of(TestSites.site(site), TestSites.catalogue(), TestSites.level(level));
    }

    /** The town on a mountain side with homes of 12 x 20. */
    private static FreePlan longHomes() {
        return FreePlan.of(TestSites.site("mountain-1"), TestSites.catalogue(new BuildingType.Footprint(12, 20)),
                TestSites.level("town"));
    }

    /** The streets and the buildings are those of the 2D prototype. */
    @ParameterizedTest
    @MethodSource(SITES)
    void planIsThePlanOfThePrototype(String name) {
        assertPlan(TestSites.plans().getAsJsonObject(name).getAsJsonObject("network"), plan(name));
    }

    @Test
    void planWithLongHomesIsThePlanOfThePrototype() {
        assertPlan(TestSites.plans().getAsJsonObject("mountain-1").getAsJsonObject("long_homes"), longHomes());
    }

    /** Some buildings of this city have no plot along the streets and get a new lane. */
    @Test
    void cityOnAMountainSideIsThePlanOfThePrototype() {
        assertPlan(TestSites.plans().getAsJsonObject("mountain-1").getAsJsonObject("city"), FreePlan.of(
                TestSites.site("mountain-1"), TestSites.catalogue(), TestSites.level("city")));
    }

    private static void assertPlan(JsonObject expected, FreePlan plan) {
        List<String> plots = Stream.concat(
                plan.buildings().stream().map(building -> text(building.plot()) + " " + building.tier()),
                plan.sparePlots().stream().map(FreePlanTest::text)).toList();
        CRC32 kinds = new CRC32();
        int cells = 0;
        for (int i = 0; i < SIZE * SIZE; i++) {
            Optional<Street.Kind> kind = plan.street(i);
            cells += kind.isPresent() ? 1 : 0;
            kinds.update(kind.map(FreePlanTest::code).orElse(0));
        }
        int streets = cells;
        assertAll(
                () -> assertEquals(expected.getAsJsonArray("plots").asList().stream().map(e -> e.getAsString())
                        .toList(), plots),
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

    /**
     * The village has the beds and the jobs of its level and all its large buildings. On short ground, one small
     * building has no plot.
     */
    @ParameterizedTest
    @MethodSource(SITES)
    void villageHasTheNeedsOfItsLevel(String name) {
        VillageLevel level = TestSites.level(TestSites.plans().getAsJsonObject(name).get("level").getAsString());
        assertNeeds(plan(name), level);
    }

    /** On a mountain side, homes of 9 x 9 take the place of the homes of 12 x 20 that do not fit. */
    @Test
    void smallHomesTakeThePlaceOfLongHomes() {
        FreePlan plan = longHomes();
        assertNeeds(plan, TestSites.level("town"));
        List<Integer> areas = Stream.concat(plan.buildings().stream().map(Building::plot), plan.sparePlots().stream())
                .filter(plot -> plot.type().equals("detached_home")).map(plot -> plot.sizeX() * plot.sizeZ())
                .distinct().sorted().toList();
        assertEquals(List.of(81, 240), areas);
    }

    /**
     * On a slope, no plot obeys the limits of 2 types: the height difference of the guard house, and the distance to a
     * gate of the store. Each of them gets a plot out of its limits.
     */
    @Test
    void buildingWithNoPlotInItsLimitsGetsAnotherPlot() {
        int[] heights = new int[SIZE * SIZE];
        for (int i = 0; i < heights.length; i++) {
            heights[i] = i % SIZE / 4;
        }
        BuildingType.Distances none = BuildingType.Distances.FREE;
        BuildingType.Distances gate = new BuildingType.Distances(0, BuildingType.NO_LIMIT, 0, BuildingType.NO_LIMIT);
        Catalogue catalogue = new Catalogue(List.of(squareType("guard_house", 0, 1, none),
                squareType("store", 1, 3, gate), squareType("home", 2, 3, none)), "home");
        FreePlan plan = FreePlan.of(new SiteGrid(SIZE, heights, new boolean[SIZE * SIZE], new boolean[SIZE * SIZE]),
                catalogue, new VillageLevel(Map.of("guard_house", 1, "store", 1, "home", 6), 0.25, List.of(), 0, 0));
        Map<String, Long> placed = plan.buildings().stream()
                .collect(Collectors.groupingBy(building -> building.plot().type(), Collectors.counting()));
        assertEquals(Map.of("guard_house", 1L, "store", 1L, "home", 6L), placed);
    }

    private static BuildingType squareType(String name, int priority, int slope, BuildingType.Distances distances) {
        return new BuildingType(name, new BuildingType.Footprint(9, 9), Optional.empty(), priority, slope,
                BuildingType.Preference.GATE, distances, BuildingType.Avoid.NONE, Optional.empty(),
                List.of(new BuildingType.Tier(0, 0)));
    }

    private static void assertNeeds(FreePlan plan, VillageLevel level) {
        Map<String, Integer> placed = new HashMap<>();
        plan.counts().keySet().forEach(type -> placed.put(type, 0));
        int beds = 0;
        int jobs = 0;
        for (Building building : plan.buildings()) {
            placed.merge(building.plot().type(), 1, Integer::sum);
            BuildingType.Tier tier = TestSites.catalogue().type(building.plot().type()).tiers()
                    .get(building.tier() - 1);
            beds += tier.beds();
            jobs += tier.jobs();
        }
        int missing = 0;
        for (BuildingType type : TestSites.catalogue().types()) {
            int lack = plan.counts().getOrDefault(type.name(), 0) - placed.getOrDefault(type.name(), 0);
            assertTrue(lack == 0 || type.footprint().area() < LARGE_AREA, type.name());
            missing += lack;
        }
        assertTrue(missing <= 1, "Buildings with no plot: " + missing);
        assertTrue(beds >= level.beds(), "Beds: " + beds);
        assertTrue(jobs >= level.jobs(), "Jobs: " + jobs);
    }

    /** Each plot is on free ground of the village, with a street at its entrance. */
    @ParameterizedTest
    @MethodSource(SITES)
    void eachPlotIsOnGoodGround(String name) {
        SiteGrid site = TestSites.site(name);
        FreePlan plan = plan(name);
        boolean[] used = new boolean[site.cells()];
        for (Plot plot : Stream.concat(plan.buildings().stream().map(Building::plot), plan.sparePlots().stream())
                .toList()) {
            int door = plot.streetCell(site);
            int plaza = plan.ground().plaza().distance(door % site.size(), door / site.size());
            assertTrue(plaza == 0 || plan.street(door).isPresent(), () -> "The entrance of " + plot);
            for (int z = plot.z(); z < plot.z() + plot.sizeZ(); z++) {
                for (int x = plot.x(); x < plot.x() + plot.sizeX(); x++) {
                    int cell = z * site.size() + x;
                    assertTrue(plan.ground().outerWall().inside(cell) && !site.blocked(cell));
                    assertFalse(plan.street(cell).isPresent());
                    assertFalse(used[cell], () -> "Two buildings on a cell of " + plot);
                    used[cell] = true;
                }
            }
        }
    }

    /** A building of each facing can have its entrance on the street, with no path. */
    @Test
    void eachFacingHasPlotsOnTheStreet() {
        FreePlan plan = plan("flat-1");
        Set<Facing> facings = Stream.concat(plan.buildings().stream().map(Building::plot), plan.sparePlots().stream())
                .filter(plot -> plot.setback() == 0).map(Plot::facing).collect(Collectors.toSet());
        assertEquals(Set.of(Facing.values()), facings);
    }

    /** The tiers go up when the plots give too few beds, the lowest tier first. The plots stay the same. */
    @Test
    void tiersGiveTheMissingBeds() {
        VillageLevel small = new VillageLevel(Map.of("detached_home", 6), 0.3, List.of(), 12, 0);
        VillageLevel large = new VillageLevel(Map.of("detached_home", 6), 0.3, List.of(), 27, 0);
        SiteGrid site = TestSites.dry(120, (x, z) -> 0);
        List<Building> first = FreePlan.of(site, TestSites.catalogue(), small).buildings();
        List<Building> second = FreePlan.of(site, TestSites.catalogue(), large).buildings();
        assertEquals(List.of(1, 1, 1, 1, 1, 1), first.stream().map(Building::tier).toList());
        assertEquals(List.of(2, 2, 2, 2, 3, 3), second.stream().map(Building::tier).sorted().toList());
        assertEquals(first.stream().map(Building::plot).toList(), second.stream().map(Building::plot).toList());
    }

    /** On a site with no water, a windmill takes the place of a watermill, and a fishing hut has no replacement. */
    @Test
    void siteWithNoWaterChangesTheTypes() {
        VillageLevel level = new VillageLevel(Map.of("watermill", 1, "fishing_hut", 2, "windmill", 1), 0.3, List.of(),
                0, 0);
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
        VillageLevel level = new VillageLevel(Map.of("home", 30, "hall", 1, "pen", 1, "smith", 1), 0.3, List.of(),
                0, 0);
        List<Plot> plots = FreePlan.of(TestSites.dry(200, (x, z) -> 0),
                new Catalogue(List.of(home, hall, pen, smith), "home"), level).buildings().stream().map(Building::plot)
                .filter(plot -> !plot.type().equals("home")).toList();
        assertEquals(List.of("smith", "hall", "pen"), plots.stream().map(Plot::type).toList());
        assertTrue(plots.get(0).distance(plots.get(1)) >= 20);
        assertTrue(plots.get(2).distance(plots.get(1)) >= 20);
    }

    private static BuildingType type(String name, int side, int priority, BuildingType.Avoid avoid) {
        return new BuildingType(name, new BuildingType.Footprint(side, side), Optional.empty(), priority, 3,
                BuildingType.Preference.PLAZA, BuildingType.Distances.FREE, avoid, Optional.empty(),
                List.of(new BuildingType.Tier(0, 0)));
    }

    @Test
    void wrongCatalogueIsAnError() {
        BuildingType home = type("home", 9, 1, BuildingType.Avoid.NONE);
        assertThrows(IllegalArgumentException.class, () -> new Catalogue(List.of(home), "house"));
        assertThrows(IllegalArgumentException.class, () -> new Catalogue(List.of(home, home), "home"));
        assertThrows(IllegalArgumentException.class, () -> new VillageLevel(Map.of(), 0.0, List.of(), 0, 0));
    }

    /** The limit is wide for a slow machine. */
    @Test
    void cityPlanIsFast() {
        plan("crevasse-3");
        assertTimeout(Duration.ofSeconds(5), () -> plan("crevasse-3"));
    }
}
