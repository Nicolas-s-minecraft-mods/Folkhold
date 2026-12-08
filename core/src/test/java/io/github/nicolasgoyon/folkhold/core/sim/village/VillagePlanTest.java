package io.github.nicolasgoyon.folkhold.core.sim.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.sim.village.StreetStyle.Home;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlan.Box;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlan.Dir;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlan.Kind;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlan.Piece;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlan.Plot;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlan.PlotRole;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlan.Start;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillageSize.Wall;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class VillagePlanTest {
    private static final int PLAZA = 15;
    private static final List<Start> STARTS = Start.around(PLAZA);
    private static boolean good(Box box) {
        return true;
    }

    /** About 1 plot in 6 has bad terrain. */
    private static boolean someBad(Box box) {
        return Math.floorMod(box.minX() * 31 + box.minZ() * 17, 6) != 0;
    }

    private static VillagePlan plan(VillageSize size, StreetStyle style, Predicate<Box> terrain, long seed) {
        return VillagePlan.plan(size, size.plots(0, 0), style, PLAZA, STARTS, terrain, seed);
    }

    /** Each tier and style: the plot target, the spare share, no overlap, inside the radius, the 4 axis streets. */
    @Test
    void eachTierAndStyleGetsItsPlots() {
        List<Predicate<Box>> terrains = List.of(VillagePlanTest::good, VillagePlanTest::someBad);
        for (VillageSize size : VillageSizeTable.DEFAULT.sizes()) {
            for (StreetStyle style : StreetStyle.ALL) {
                for (long seed = 0; seed < 4; seed++) {
                    for (Predicate<Box> terrain : terrains) {
                        VillagePlan plan = plan(size, style, terrain, seed);
                        String name = size.tier() + " " + style.name() + " seed " + seed;
                        checkLayout(plan, style, name);
                        assertTrue(plan.radius() <= size.maxRadius(), name);
                        assertEquals(size.plots(0, 0), plan.plots().size() + plan.missingPlots(), name);
                        assertTrue(plan.plots().stream()
                                .allMatch(plot -> plot.good() || plot.spare() || plot.role() != PlotRole.HOME), name);
                        assertEquals(0, plan.missingPlots(), name);
                        assertEquals(0, plan.missingHomes(), name);
                        long spare = plan.plots().stream().filter(Plot::spare).count();
                        double share = (double) spare / (plan.plots().size() - spare);
                        assertTrue(share >= VillageSize.MIN_SPARE && share <= VillageSize.MAX_SPARE, name);
                        assertEquals(size.sparePlots(size.plots(0, 0)), spare, name);
                    }
                }
            }
        }
    }

    private static void checkLayout(VillagePlan plan, StreetStyle style, String name) {
        List<Box> boxes = new ArrayList<>();
        boxes.add(new Box(-7, -7, 7, 7));
        plan.pieces().forEach(piece -> boxes.add(piece.box()));
        plan.plots().forEach(plot -> boxes.add(plot.area()));
        for (int i = 0; i < boxes.size(); i++) {
            for (int j = i + 1; j < boxes.size(); j++) {
                assertFalse(boxes.get(i).overlaps(boxes.get(j)), name + ": " + boxes.get(i) + " " + boxes.get(j));
            }
        }
        // The area of a plot holds the largest home of the plot, centered on the plot.
        for (Plot plot : plan.plots()) {
            for (Home home : plot.homes()) {
                int along = plot.facing().dx() == 0 ? plot.area().maxX() - plot.area().minX()
                        : plot.area().maxZ() - plot.area().minZ();
                int depth = plot.facing().dx() == 0 ? plot.area().maxZ() - plot.area().minZ()
                        : plot.area().maxX() - plot.area().minX();
                assertTrue(along + 1 >= home.frontage() && depth + 1 >= home.depth(), name);
            }
            assertTrue(plot.area().contains(plot.x() + plot.facing().dx(), plot.z() + plot.facing().dz()), name);
        }
        for (Start start : STARTS) {
            assertTrue(plan.pieces().stream().anyMatch(p -> p.parent() == -1 && p.kind() == Kind.SEGMENT
                    && p.x() == start.x() && p.z() == start.z() && p.dir() == start.dir()),
                    name + " axis " + start.dir());
        }
        // The rule of the end of a piece: a wide home goes past the end only when a street end is after it.
        for (Plot plot : plan.plots().stream().filter(Plot::wide).toList()) {
            Piece piece = plan.pieces().get(plot.piece());
            if (style.endOverflow() == 0 && overflows(plot, piece)) {
                assertTrue(plan.pieces().stream().noneMatch(p -> p.parent() == plot.piece() && p.exit() == 0
                        && p.kind() != Kind.END), name);
            }
        }
    }

    /** True when the area of the plot goes past the end of its piece. */
    private static boolean overflows(Plot plot, Piece piece) {
        int endX = piece.x() + piece.dir().dx() * (piece.length() - 1);
        int endZ = piece.z() + piece.dir().dz() * (piece.length() - 1);
        Box area = plot.area();
        return switch (piece.dir()) {
            case NORTH -> area.minZ() < endZ;
            case SOUTH -> area.maxZ() > endZ;
            case WEST -> area.minX() < endX;
            case EAST -> area.maxX() > endX;
        };
    }

    /**
     * The plot classes with no building that needs them change no plan: each tier and style gets the same plan with
     * and with no classes.
     */
    @Test
    void plotClassesWithNoBuildingKeepThePlan() {
        for (VillageSize size : VillageSizeTable.DEFAULT.sizes()) {
            for (StreetStyle style : StreetStyle.ALL) {
                for (long seed = 0; seed < 2; seed++) {
                    assertEquals(plan(size, style, VillagePlanTest::someBad, seed),
                            plan(size, style.withClasses(), VillagePlanTest::someBad, seed),
                            size.tier() + " " + style.name() + " seed " + seed);
                }
            }
        }
    }

    /** A style gets the classes that do not fit its home, after its own wide homes. */
    @Test
    void eachStyleGetsTheClassesLargerThanItsHome() {
        assertEquals(List.of("market", "plot_m", "plot_m_deep", "plot_l", "plot_l_deep", "plot_l_deep_edge",
                "plot_xl"), StreetStyle.BASE.withClasses().wide().stream().map(Home::name).toList());
        assertEquals(List.of("market", "courtyard_house", "plot_m_deep", "plot_l", "plot_l_deep", "plot_l_deep_edge",
                "plot_xl"), StreetStyle.SUNREACH.withClasses().wide().stream().map(Home::name).toList());
        assertEquals(List.of("side_long_house", "plot_l", "plot_l_deep", "plot_l_deep_edge", "plot_xl"),
                StreetStyle.VALEHOLM.withClasses().wide().stream().map(Home::name).toList());
        assertTrue(StreetStyle.BASE.withClasses().wide().stream().allMatch(home -> home.name().equals("market")
                || home.count() == 0));
    }

    /**
     * The classes of a plan version: no class before {@link PlanVersion#PLOT_CLASSES}, the classes with no edge class
     * L deep in this version, and all the classes from {@link PlanVersion#POST_CLASSES}.
     */
    @Test
    void classesFollowThePlanVersion() {
        assertEquals(List.of(), StreetStyle.classes(PlanVersion.PLAN_BUILDINGS));
        assertEquals(List.of(StreetStyle.PLOT_M, StreetStyle.PLOT_M_DEEP, StreetStyle.PLOT_L,
                StreetStyle.PLOT_L_DEEP, StreetStyle.PLOT_XL), StreetStyle.classes(PlanVersion.PLOT_CLASSES));
        assertEquals(StreetStyle.CLASSES, StreetStyle.classes(PlanVersion.POST_CLASSES));
        assertEquals(StreetStyle.CLASSES, StreetStyle.classes(PlanVersion.LATEST));
        for (StreetStyle style : StreetStyle.ALL) {
            assertEquals(style.withClasses(StreetStyle.classes(PlanVersion.PLOT_CLASSES)).wide().stream()
                    .map(Home::name).toList(), style.withClasses().wide().stream().map(Home::name)
                    .filter(name -> !name.equals(StreetStyle.PLOT_L_DEEP_EDGE.name())).toList(), style.name());
        }
    }

    /**
     * The core of a town, a city and a capital holds the edge plot L deep of a job post (the large stables) with the
     * plots of the other large buildings, on flat ground and with some bad plots. The edge plot is as far from the
     * middle as the middle home plot or farther. The post in the building takes the last job post of the core: the
     * other job posts of the level that get no plot in the core go to the bands.
     */
    @Test
    void edgeClassPlotHoldsAJobPost() {
        for (VillageSize size : VillageSizeTable.DEFAULT.sizes()) {
            if (!size.hasBands()) {
                continue;
            }
            boolean city = !size.tier().equals("town");
            List<PlotUses.Building> buildings = new ArrayList<>(List.of(
                    new PlotUses.Building("market", city ? "plot_l" : "market"),
                    new PlotUses.Building("church", "plot_l_deep"), new PlotUses.Building("tavern", "plot_l"),
                    new PlotUses.Building("townhouse", "plot_m"), new PlotUses.Building("farmhouse", "plot_m_deep"),
                    new PlotUses.Building("stables", "plot_l_deep_edge", "folkhold_world:rancher")));
            if (city) {
                buildings.add(new PlotUses.Building("manor", "plot_l"));
                buildings.add(new PlotUses.Building("townhouse_2", "plot_m"));
            }
            StreetStyle style = PlotUses.withWide(StreetStyle.BASE.withClasses(), buildings);
            int target = size.corePlots(size.plots(0, 0));
            VillageSize core = new VillageSize(size.tier(), size.plots(), size.bedsPerPlot(), size.spareShare(),
                    size.coreRadius(), size.rings(), size.wall(), size.minTerritoryRadius());
            for (long seed = 0; seed < 4; seed++) {
                for (Predicate<Box> terrain : List.<Predicate<Box>>of(VillagePlanTest::good,
                        VillagePlanTest::someBad)) {
                    VillagePlan plan = VillagePlan.plan(core, target, style, PLAZA, STARTS, terrain, seed);
                    String name = size.tier() + " seed " + seed;
                    checkLayout(plan, style, name);
                    assertTrue(plan.missingWide().isEmpty(), name + " " + plan.missingWide());
                    PlotUses.Result uses = PlotUses.assign(plan, buildings, 4);
                    assertEquals(List.of(), uses.missing(), name);
                    int stables = -1;
                    for (int i = 0; i < plan.plots().size(); i++) {
                        if (uses.uses().get(i).kind().equals("stables")) {
                            stables = i;
                        }
                    }
                    Plot plot = plan.plots().get(stables);
                    assertEquals(new PlotUses.Use(PlotUses.Type.POST, "stables", uses.posts() - 1),
                            uses.uses().get(stables), name);
                    assertEquals("plot_l_deep_edge", plot.homes().get(1).name(), name);
                    List<Double> homes = plan.plots().stream().filter(other -> !other.wide() && !other.spare())
                            .map(other -> Math.hypot(other.x(), other.z())).sorted().toList();
                    assertTrue(Math.hypot(plot.x(), plot.z()) >= homes.get(homes.size() / 2),
                            name + " " + Math.hypot(plot.x(), plot.z()) + " " + homes);
                }
            }
        }
    }

    /**
     * The core of a Sunreach and of a Valeholm town, city and capital holds the edge plot L deep of a job post with
     * the plot of the market, on flat ground and with some bad plots. A Sunreach city and capital also hold the XL plot
     * of the villa.
     */
    @Test
    void edgeClassPlotInTheOtherStyles() {
        for (StreetStyle base : List.of(StreetStyle.SUNREACH, StreetStyle.VALEHOLM)) {
            for (VillageSize size : VillageSizeTable.DEFAULT.sizes()) {
                if (!size.hasBands()) {
                    continue;
                }
                boolean city = !size.tier().equals("town");
                List<PlotUses.Building> buildings = new ArrayList<>(List.of(
                        new PlotUses.Building("market", base == StreetStyle.VALEHOLM ? "long_house" : "market"),
                        new PlotUses.Building("stables", "plot_l_deep_edge", "folkhold_world:rancher")));
                if (city && base == StreetStyle.SUNREACH) {
                    buildings.add(new PlotUses.Building("manor", "plot_xl"));
                }
                StreetStyle style = PlotUses.withWide(base.withClasses(), buildings);
                int target = size.corePlots(size.plots(0, 0));
                VillageSize core = new VillageSize(size.tier(), size.plots(), size.bedsPerPlot(), size.spareShare(),
                        size.coreRadius(), size.rings(), size.wall(), size.minTerritoryRadius());
                for (long seed = 0; seed < 4; seed++) {
                    for (Predicate<Box> terrain : List.<Predicate<Box>>of(VillagePlanTest::good,
                            VillagePlanTest::someBad)) {
                        VillagePlan plan = VillagePlan.plan(core, target, style, PLAZA, STARTS, terrain, seed);
                        String name = base.name() + " " + size.tier() + " seed " + seed;
                        checkLayout(plan, style, name);
                        assertTrue(plan.missingWide().isEmpty(), name + " " + plan.missingWide());
                        PlotUses.Result uses = PlotUses.assign(plan, buildings, 4);
                        assertEquals(List.of(), uses.missing(), name);
                        assertTrue(uses.uses().contains(new PlotUses.Use(PlotUses.Type.POST, "stables",
                                uses.posts() - 1)), name);
                    }
                }
            }
        }
    }

    /**
     * The core of a town, a city and a capital holds the plots of the classes of its large buildings, on flat ground
     * and with some bad plots. The plot of the church is in 3/4 of the core radius. The M deep plot is at the edge:
     * as far as the middle home plot or farther.
     */
    @Test
    void plotClassesInTheCore() {
        for (VillageSize size : VillageSizeTable.DEFAULT.sizes()) {
            if (!size.hasBands()) {
                continue;
            }
            boolean city = !size.tier().equals("town");
            boolean capital = size.tier().equals("capital");
            List<PlotUses.Building> buildings = new ArrayList<>(List.of(
                    new PlotUses.Building("market", city ? "plot_l" : "market"),
                    new PlotUses.Building("church", "plot_l_deep"), new PlotUses.Building("tavern", "plot_l"),
                    new PlotUses.Building("townhouse", "plot_m"), new PlotUses.Building("farmhouse", "plot_m_deep")));
            if (city) {
                buildings.add(new PlotUses.Building("manor", "plot_l"));
                buildings.add(new PlotUses.Building("townhouse_2", "plot_m"));
            }
            if (capital) {
                buildings.add(new PlotUses.Building("manor_2", "plot_l"));
            }
            StreetStyle style = PlotUses.withWide(StreetStyle.BASE.withClasses(), buildings);
            int target = size.corePlots(size.plots(0, 0));
            VillageSize core = new VillageSize(size.tier(), size.plots(), size.bedsPerPlot(), size.spareShare(),
                    size.coreRadius(), size.rings(), size.wall(), size.minTerritoryRadius());
            for (long seed = 0; seed < 4; seed++) {
                for (Predicate<Box> terrain : List.<Predicate<Box>>of(VillagePlanTest::good,
                        VillagePlanTest::someBad)) {
                    VillagePlan plan = VillagePlan.plan(core, target, style, PLAZA, STARTS, terrain, seed);
                    String name = size.tier() + " seed " + seed;
                    checkLayout(plan, style, name);
                    assertTrue(plan.missingWide().isEmpty(), name + " " + plan.missingWide());
                    assertEquals(0, plan.missingPlots() + plan.missingHomes(), name);
                    assertTrue(plan.radius() <= size.coreRadius(), name);
                    PlotUses.Result uses = PlotUses.assign(plan, buildings, 0);
                    assertEquals(List.of(), uses.missing(), name);
                    Map<String, Double> distance = plan.plots().stream().filter(Plot::wide).collect(Collectors.toMap(
                            plot -> plot.homes().get(1).name(), plot -> Math.hypot(plot.x(), plot.z()), Math::min));
                    List<Double> homes = plan.plots().stream().filter(plot -> !plot.wide() && !plot.spare())
                            .map(plot -> Math.hypot(plot.x(), plot.z())).sorted().toList();
                    assertTrue(distance.get("plot_l_deep") <= size.coreRadius() * 3 / 4.0
                            && distance.get("plot_m_deep") >= homes.get(homes.size() / 2),
                            name + " " + distance + " " + homes);
                }
            }
        }
    }

    /**
     * The buildings of the core of a base village, town, city or capital, with the church on the plaza plot (see
     * {@link PlotUses#withPlaza}). The market comes before the church, as the buildings of the level come before the
     * rows of the plan.
     */
    private static PlotUses.Plaza plazaCore(VillageSize size, String chapel) {
        return plazaCore(size, chapel, "plot_l");
    }

    /** As {@link #plazaCore(VillageSize, String)}, with the home of the second manor of a capital. */
    private static PlotUses.Plaza plazaCore(VillageSize size, String chapel, String secondManor) {
        boolean village = size.tier().equals("village");
        boolean city = size.tier().equals("city") || size.tier().equals("capital");
        List<PlotUses.Building> buildings = new ArrayList<>(List.of(
                new PlotUses.Building("market", city ? "plot_l" : "market"),
                new PlotUses.Building("church", village ? chapel : "plot_l_deep"),
                new PlotUses.Building("tavern", village ? "house" : "plot_l"),
                new PlotUses.Building("farmhouse", "plot_m_deep")));
        if (!village) {
            buildings.add(new PlotUses.Building("townhouse", "plot_m"));
            buildings.add(new PlotUses.Building("stables", "plot_l_deep_edge", "folkhold_world:rancher"));
        }
        if (city) {
            buildings.add(new PlotUses.Building("manor", "plot_l"));
            buildings.add(new PlotUses.Building("townhouse_2", "plot_m"));
        }
        if (size.tier().equals("capital")) {
            buildings.add(new PlotUses.Building("manor_2", secondManor));
        }
        PlotUses.Plaza plaza = PlotUses.withPlaza(StreetStyle.BASE.withClasses(), buildings, List.of("church"));
        return new PlotUses.Plaza(PlotUses.withClasses(plaza.style(), plaza.buildings()), plaza.buildings());
    }

    /** The plan of the core of a tier: the core plots in the core radius. */
    private static VillagePlan corePlan(VillageSize size, StreetStyle style, Predicate<Box> terrain, long seed) {
        VillageSize core = new VillageSize(size.tier(), size.plots(), size.bedsPerPlot(), size.spareShare(),
                size.coreRadius(), size.rings(), size.wall(), size.minTerritoryRadius());
        int target = size.hasBands() ? size.corePlots(size.plots(0, 0)) : size.plots(0, 0);
        return VillagePlan.plan(core, target, style, PLAZA, STARTS, terrain, seed);
    }

    /** The plot of the first building of a kind in the uses of a plan. */
    private static Plot plotOf(VillagePlan plan, PlotUses.Result uses, String kind) {
        for (int i = 0; i < plan.plots().size(); i++) {
            if (uses.uses().get(i).kind().equals(kind)) {
                return plan.plots().get(i);
            }
        }
        throw new AssertionError("No plot of the " + kind);
    }

    /** The number of blocks between the areas of 2 plots on the horizontal plane, or 0 when they touch. */
    private static int gap(Plot plot, Plot other) {
        Box a = plot.area();
        Box b = other.area();
        return Math.max(0, Math.max(Math.max(b.minX() - a.maxX(), a.minX() - b.maxX()),
                Math.max(b.minZ() - a.maxZ(), a.minZ() - b.maxZ())) - 1);
    }

    /**
     * The church of a village, a town, a city and a capital takes the plaza plot, on flat ground and with some bad
     * plots: a plot of the first piece of an axis street, next to the plaza. The plan keeps its plots, its homes and
     * its wide plots. In a city and a capital, the stone market hall is in another quarter, 12 blocks or more from the
     * church.
     */
    @Test
    void churchTakesThePlazaPlot() {
        for (VillageSize size : VillageSizeTable.DEFAULT.sizes()) {
            if (!size.hasBands() && !size.tier().equals("village")) {
                continue;
            }
            for (String chapel : List.of("house", "market")) {
                PlotUses.Plaza core = plazaCore(size, chapel);
                for (long seed = 0; seed < 4; seed++) {
                    for (Predicate<Box> terrain : List.<Predicate<Box>>of(VillagePlanTest::good,
                            VillagePlanTest::someBad)) {
                        VillagePlan plan = corePlan(size, core.style(), terrain, seed);
                        String name = size.tier() + " " + chapel + " seed " + seed;
                        checkLayout(plan, core.style(), name);
                        assertTrue(plan.missingWide().isEmpty(), name + " " + plan.missingWide());
                        assertEquals(0, plan.missingPlots() + plan.missingHomes(), name);
                        PlotUses.Result uses = PlotUses.assign(plan, core.buildings(), 4);
                        assertEquals(List.of(), uses.missing(), name);
                        Plot church = plotOf(plan, uses, "church");
                        assertEquals(StreetStyle.PLAZA, church.homes().get(1).name(), name);
                        assertEquals(-1, plan.pieces().get(church.piece()).parent(), name);
                        assertTrue(Math.hypot(church.x(), church.z()) < 20, name + " " + church);
                        if (size.tier().equals("city") || size.tier().equals("capital")) {
                            Plot market = plotOf(plan, uses, "market");
                            assertNotEquals(VillagePlan.quarter(church.x(), church.z()),
                                    VillagePlan.quarter(market.x(), market.z()), name + " " + market);
                            assertTrue(gap(church, market) >= VillagePlan.PLAZA_GAP, name + " " + market);
                        }
                    }
                }
            }
        }
    }

    /**
     * The core of a capital with the church on the plaza plot holds the XL plot (17 x 21) of the manor with a tower as
     * its second manor in 3 plans of 4 or more, with all the other large plots. The test uses 16 seeds, flat ground and
     * ground with some bad plots. When a large plot does not fit, the plan with a second manor on a plot L holds all
     * the large plots: the layout takes the manor hall of the earlier row.
     */
    @Test
    void capitalHoldsTheManorTower() {
        VillageSize size = VillageSizeTable.DEFAULT.sizes().stream().filter(tier -> tier.tier().equals("capital"))
                .findFirst().orElseThrow();
        PlotUses.Plaza tower = plazaCore(size, "house", "plot_xl");
        PlotUses.Plaza hall = plazaCore(size, "house", "plot_l");
        int fits = 0;
        int plans = 0;
        for (long seed = 0; seed < 16; seed++) {
            for (Predicate<Box> terrain : List.<Predicate<Box>>of(VillagePlanTest::good, VillagePlanTest::someBad)) {
                String name = "capital seed " + seed;
                plans++;
                VillagePlan plan = corePlan(size, tower.style(), terrain, seed);
                checkLayout(plan, tower.style(), name);
                PlotUses.Result uses = PlotUses.assign(plan, tower.buildings(), 4);
                if (plan.missingWide().isEmpty()) {
                    fits++;
                    assertEquals(List.of(), uses.missing(), name);
                    Plot manor = plotOf(plan, uses, "manor_2");
                    assertEquals("plot_xl", manor.homes().get(1).name(), name);
                    assertTrue(manor.area().reach() <= size.coreRadius(), name + " " + manor);
                } else {

                    VillagePlan other = corePlan(size, hall.style(), terrain, seed);
                    assertTrue(other.missingWide().isEmpty(), name + " " + other.missingWide());
                    assertEquals(List.of(), PlotUses.assign(other, hall.buildings(), 4).missing(), name);
                }
            }
        }
        assertTrue(fits * 4 >= plans * 3, "The XL plot fits in " + fits + " plans of " + plans);
    }

    /**
     * With bad terrain near the plaza, the church takes a plot of the class L deep away from the plaza: the plan never
     * loses the church.
     */
    @Test
    void churchFallsBackToTheCenterPlot() {
        Predicate<Box> farGood = box -> Math.max(Math.max(Math.abs(box.minX()), Math.abs(box.maxX())),
                Math.max(Math.abs(box.minZ()), Math.abs(box.maxZ()))) > 26;
        for (VillageSize size : VillageSizeTable.DEFAULT.sizes()) {
            if (!size.hasBands()) {
                continue;
            }
            PlotUses.Plaza core = plazaCore(size, "house");
            for (long seed = 0; seed < 4; seed++) {
                VillagePlan plan = corePlan(size, core.style(), farGood, seed);
                String name = size.tier() + " seed " + seed;
                checkLayout(plan, core.style(), name);
                PlotUses.Result uses = PlotUses.assign(plan, core.buildings(), 4);
                assertTrue(plan.missingWide().isEmpty(), name + " " + plan.missingWide());
                assertEquals(List.of(), uses.missing(), name);
                Plot church = plotOf(plan, uses, "church");
                assertTrue(church.good() && church.area().reach() <= size.coreRadius(), name + " " + church);
            }
        }
    }

    /**
     * A village with no building of the plaza keeps its plan: the style and the buildings do not change, for each tier
     * and style.
     */
    @Test
    void noPlazaBuildingKeepsThePlan() {
        List<PlotUses.Building> buildings = List.of(new PlotUses.Building("storehouse", "house"),
                new PlotUses.Building("market", "market"), new PlotUses.Building("farmhouse", "plot_m_deep"));
        for (VillageSize size : VillageSizeTable.DEFAULT.sizes()) {
            for (StreetStyle style : StreetStyle.ALL) {
                PlotUses.Plaza plaza = PlotUses.withPlaza(style.withClasses(), buildings, List.of("church"));
                assertEquals(style.withClasses(), plaza.style(), style.name());
                assertEquals(buildings, plaza.buildings(), style.name());
                for (long seed = 0; seed < 2; seed++) {
                    assertEquals(plan(size, PlotUses.withClasses(style, buildings), VillagePlanTest::someBad, seed),
                            plan(size, PlotUses.withClasses(plaza.style(), plaza.buildings()),
                                    VillagePlanTest::someBad, seed), size.tier() + " " + style.name() + " " + seed);
                }
            }
        }
    }

    /**
     * The core of a Sunreach town, city and capital holds the XL plot of the villa with its 4 courtyard plots and the
     * plot of its market.
     */
    @Test
    void sunreachCoreHoldsTheVilla() {
        List<PlotUses.Building> buildings = new ArrayList<>(List.of(new PlotUses.Building("market", "market"),
                new PlotUses.Building("manor", "plot_xl")));
        for (int i = 0; i < 4; i++) {
            buildings.add(new PlotUses.Building("storehouse", "courtyard_house"));
        }
        StreetStyle style = PlotUses.withWide(StreetStyle.SUNREACH.withClasses(), buildings);
        for (VillageSize size : VillageSizeTable.DEFAULT.sizes()) {
            if (!size.hasBands()) {
                continue;
            }
            int target = size.corePlots(size.plots(0, 0));
            VillageSize core = new VillageSize(size.tier(), size.plots(), size.bedsPerPlot(), size.spareShare(),
                    size.coreRadius(), size.rings(), size.wall(), size.minTerritoryRadius());
            for (long seed = 0; seed < 4; seed++) {
                for (Predicate<Box> terrain : List.<Predicate<Box>>of(VillagePlanTest::good,
                        VillagePlanTest::someBad)) {
                    VillagePlan plan = VillagePlan.plan(core, target, style, PLAZA, STARTS, terrain, seed);
                    String name = size.tier() + " seed " + seed;
                    checkLayout(plan, style, name);
                    assertTrue(plan.missingWide().isEmpty(), name + " " + plan.missingWide());
                    assertEquals(List.of(), PlotUses.assign(plan, buildings, 0).missing(), name);
                }
            }
        }
    }

    /** Each tier and style marks plots for its wide homes. */
    @Test
    void wideHomesGetTheirPlots() {
        for (VillageSize size : VillageSizeTable.DEFAULT.sizes()) {
            for (StreetStyle style : StreetStyle.ALL) {
                VillagePlan plan = plan(size, style, VillagePlanTest::good, 1);
                assertTrue(plan.missingWide().isEmpty(), size.tier() + " " + style.name() + " " + plan.missingWide());
                int wide = style.wide().stream().mapToInt(Home::count).sum();
                assertEquals(wide, plan.plots().stream().filter(Plot::wide).count(),
                        size.tier() + " " + style.name() + ": the wide plots");
                assertTrue(plan.plots().stream().filter(Plot::wide).noneMatch(Plot::spare));
            }
        }
    }

    /**
     * The first pieces of the streets to the north and to the south keep the plots of the bank and of the first jobs:
     * never wide, never spare, also on bad terrain.
     */
    @Test
    void firstPiecesKeepTheBankAndTheJobPlots() {
        for (VillageSize size : VillageSizeTable.DEFAULT.sizes()) {
            for (StreetStyle style : StreetStyle.ALL) {
                for (Predicate<Box> terrain : List.<Predicate<Box>>of(VillagePlanTest::good, box -> false)) {
                    VillagePlan plan = plan(size, style, terrain, 5);
                    String name = size.tier() + " " + style.name();
                    Map<PlotRole, Long> roles = plan.plots().stream()
                            .collect(Collectors.groupingBy(Plot::role, Collectors.counting()));
                    assertEquals(1, roles.get(PlotRole.BANK), name);
                    assertEquals(1, roles.get(PlotRole.JOBS_FIRST), name);
                    assertEquals(style == StreetStyle.VALEHOLM ? 2 : 1, roles.get(PlotRole.JOBS_START), name);
                    for (Plot plot : plan.plots().stream().filter(p -> p.role() != PlotRole.HOME).toList()) {
                        Piece piece = plan.pieces().get(plot.piece());
                        assertEquals(-1, piece.parent(), name);
                        assertEquals(plot.role() == PlotRole.BANK ? Dir.NORTH : Dir.SOUTH, piece.dir(), name);
                        assertFalse(plot.spare() || plot.wide(), name);
                    }
                }
            }
        }
    }

    /**
     * Small ground: a Valeholm village in a small radius gets short segments where the segments do not fit, and more
     * plots than with no short segment. On large ground, the plan has no short segment.
     */
    @Test
    void valeholmGetsShortSegmentsOnSmallGround() {
        VillageSize full = VillageSizeTable.DEFAULT.size("village").orElseThrow();
        VillageSize small = new VillageSize(full.tier(), full.plots(), full.bedsPerPlot(), full.spareShare(), 52,
                full.rings(), full.wall(), full.minTerritoryRadius());
        int shortPlots = 0;
        int plainPlots = 0;
        boolean shortPiece = false;
        for (long seed = 0; seed < 4; seed++) {
            VillagePlan withShort = plan(small, StreetStyle.VALEHOLM, VillagePlanTest::good, seed);
            VillagePlan plain = plan(small, StreetStyle.VALEHOLM.withoutShort(), VillagePlanTest::good, seed);
            shortPiece |= withShort.pieces().stream().anyMatch(piece -> piece.kind() == Kind.SHORT
                    && piece.length() == StreetStyle.VALEHOLM.shortSegment());
            shortPlots += withShort.plots().size();
            plainPlots += plain.plots().size();
            assertTrue(plain.pieces().stream().noneMatch(piece -> piece.kind() == Kind.SHORT));
        }
        assertTrue(shortPiece, "A small Valeholm plan must have a short segment");
        assertTrue(shortPlots > plainPlots, shortPlots + " plots with short segments, " + plainPlots + " with none");
        assertTrue(plan(full, StreetStyle.BASE, VillagePlanTest::good, 1).pieces().stream()
                .noneMatch(piece -> piece.kind() == Kind.SHORT));
    }

    /** The same seed gives the same plan. */
    @Test
    void sameSeedGivesTheSamePlan() {
        VillageSize size = VillageSizeTable.DEFAULT.size("capital").orElseThrow();
        for (StreetStyle style : StreetStyle.ALL) {
            assertEquals(plan(size, style, VillagePlanTest::someBad, 42),
                    plan(size, style, VillagePlanTest::someBad, 42));
        }
        assertNotEquals(plan(size, StreetStyle.BASE, VillagePlanTest::good, 1).pieces(),
                plan(size, StreetStyle.BASE, VillagePlanTest::good, 2).pieces());
    }

    /** The bad plots are spare plots first, then the farthest plots. */
    @Test
    void sparePlotsAreTheBadPlotsThenTheFarthestPlots() {
        VillageSize size = VillageSizeTable.DEFAULT.size("village").orElseThrow();
        VillagePlan plan = plan(size, StreetStyle.BASE, VillagePlanTest::good, 3);
        // The homes with no role and no wide home are nearer than the spare plots.
        double home = plan.plots().stream().filter(p -> !p.spare() && !p.wide() && p.role() == PlotRole.HOME)
                .mapToDouble(p -> distance(plan, p)).max().orElseThrow();
        assertTrue(plan.plots().stream().filter(Plot::spare).allMatch(p -> distance(plan, p) >= home));
        // A bad plot near the plaza: it is a spare plot, except a plot with a role (the bank).
        Predicate<Box> badNorth = box -> !box.overlaps(new Box(-30, -30, 30, -8));
        VillagePlan bad = plan(size, StreetStyle.BASE, badNorth, 3);
        assertTrue(bad.plots().stream().filter(p -> !p.good() && p.role() == PlotRole.HOME).allMatch(Plot::spare));
        assertTrue(bad.plots().stream().anyMatch(p -> !p.good() && p.spare()));
        assertTrue(bad.plots().stream().anyMatch(p -> !p.good() && p.role() == PlotRole.BANK && !p.spare()));
    }

    /**
     * The terrain of a coast: only the plots north-west of the plaza are on land, the others are over deep water.
     * With no foundation test, the village has missing homes. With the foundation test, the missing homes take the
     * nearest plots over deep water, and the village has all its homes. With the good plots that the village needs,
     * no home takes a bad plot.
     */
    @Test
    void missingHomesTakeThePlotsOnTheirFoundation() {
        VillageSize size = VillageSizeTable.DEFAULT.size("capital").orElseThrow();
        Predicate<Box> coast = box -> box.maxX() < 0 && box.maxZ() < 0;
        VillagePlan missing = VillagePlan.plan(size, size.plots(0, 0), StreetStyle.BASE, PLAZA, STARTS, coast, 4);
        VillagePlan full = VillagePlan.plan(size, size.plots(0, 0), StreetStyle.BASE, PLAZA, STARTS, coast,
                box -> true, 4);
        VillagePlan land = VillagePlan.plan(size, size.plots(0, 0), StreetStyle.BASE, PLAZA, STARTS,
                VillagePlanTest::good, box -> true, 4);

        assertTrue(missing.missingHomes() > 0, "The coast leaves too few good plots");
        assertEquals(0, full.missingHomes());
        long onFoundation = full.plots().stream().filter(p -> !p.good() && !p.spare() && p.role() == PlotRole.HOME)
                .count();
        assertTrue(onFoundation > 0 && onFoundation <= missing.missingHomes(), onFoundation + " homes on their "
                + "foundation for " + missing.missingHomes() + " missing homes");
        // The nearest bad plots take the homes: the bad spare plots are farther.
        double farthestHome = full.plots().stream().filter(p -> !p.good() && !p.spare() && p.role() == PlotRole.HOME)
                .mapToDouble(p -> distance(full, p)).max().orElseThrow();
        assertTrue(full.plots().stream().filter(p -> !p.good() && p.spare())
                .allMatch(p -> distance(full, p) >= farthestHome));
        assertEquals(plan(size, StreetStyle.BASE, VillagePlanTest::good, 4).plots(), land.plots());
    }

    /** The distance of the choice of the plots: a plot of a side street counts at a part of its distance. */
    private static double distance(VillagePlan plan, Plot plot) {
        double weight = plan.onSideStreet(plot) ? Math.sqrt(VillagePlan.SIDE_PLOT_WEIGHT) : 1;
        return Math.hypot(plot.x(), plot.z()) * weight;
    }

    /** A radius that is too small gives a plan with a shortfall, not an error. */
    @Test
    void smallRadiusGivesAShortfall() {
        VillageSize small = new VillageSize("capital", 66, 0, 0.15, 40, 0, Wall.PALISADE, 3);
        for (StreetStyle style : StreetStyle.ALL) {
            VillagePlan plan = plan(small, style, VillagePlanTest::good, 0);
            assertTrue(plan.missingPlots() > 0, style.name());
            assertEquals(66, plan.plots().size() + plan.missingPlots());
            assertTrue(plan.radius() <= 40);
        }
    }

    /** Writes a map of one plan for each tier and style to build/village-plans.txt, for a review. */
    @Test
    void writeMaps() throws IOException {
        StringBuilder text = new StringBuilder();
        for (VillageSize size : VillageSizeTable.DEFAULT.sizes()) {
            for (StreetStyle style : StreetStyle.ALL) {
                VillagePlan plan = plan(size, style, VillagePlanTest::someBad, 1);
                long spare = plan.plots().stream().filter(Plot::spare).count();
                text.append(String.format(Locale.ROOT, "%s %s: %d plots of %d, %d spare, %d wide, radius %.1f of %d"
                        + ", %d pieces%n", size.tier(), style.name(), plan.plots().size(), plan.target(), spare,
                        plan.plots().stream().filter(Plot::wide).count(), plan.radius(), size.maxRadius(),
                        plan.pieces().size()));
                int scale = size.maxRadius() <= 64 ? 2 : size.maxRadius() <= 128 ? 4 : 5;
                text.append(VillagePlanMap.map(plan, PLAZA, size.maxRadius(), scale)).append('\n');
            }
        }
        Path out = Path.of("build", "village-plans.txt");
        Files.createDirectories(out.getParent());
        Files.writeString(out, text.toString());
    }
}
