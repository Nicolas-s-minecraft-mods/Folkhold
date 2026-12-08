package io.github.nicolasgoyon.folkhold.core.sim.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.sim.level.LevelTable;
import io.github.nicolasgoyon.folkhold.core.sim.village.PlotUses.Building;
import io.github.nicolasgoyon.folkhold.core.sim.village.PlotUses.Use;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlan.Plot;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlan.PlotRole;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlan.Start;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlotUsesTest {
    private static final int PLAZA = 15;

    /** The requirements of the data file of the mod. */
    private static final List<VillageBuildings.Requirement> REQUIREMENTS = List.of(
            new VillageBuildings.Requirement("storehouse", 3), new VillageBuildings.Requirement("barracks", 9),
            new VillageBuildings.Requirement("storehouse", 9), new VillageBuildings.Requirement("barracks", 17),
            new VillageBuildings.Requirement(VillageBuildings.MARKET, 5));

    /**
     * The buildings of a level with the homes that hold them: the Sunreach storehouses and barracks are courtyard
     * houses, the market of the Valeholm style fits a long house.
     */
    private static List<Building> buildings(StreetStyle style, int level, boolean market) {
        List<Building> buildings = new ArrayList<>();
        for (String kind : VillageBuildings.kinds(REQUIREMENTS, level)) {
            if (kind.equals(VillageBuildings.MARKET)) {
                if (market) {
                    buildings.add(new Building(kind,
                            style == StreetStyle.VALEHOLM ? style.home().name() : VillageBuildings.MARKET));
                }
            } else {
                buildings.add(new Building(kind,
                        style == StreetStyle.SUNREACH ? "courtyard_house" : style.home().name()));
            }
        }
        return buildings;
    }

    /**
     * Each tier and style, at the top level of the tier, with and without the market: each building has a plot that
     * holds it, the job slots of the level have a plot, the posts take the plots of the first jobs first,
     * the spare plots stay free, and the wide plot of the market stays free with no market.
     */
    @Test
    void eachBuildingAndPostHasAPlot() {
        for (VillageSize size : VillageSizeTable.DEFAULT.sizes()) {
            int level = LevelTable.DEFAULT.tiers().stream().filter(tier -> tier.id().equals(size.tier())).findFirst()
                    .orElseThrow().maxLevel();
            for (StreetStyle base : StreetStyle.ALL) {
                for (boolean market : List.of(true, false)) {
                    List<Building> buildings = buildings(base, level, market);
                    boolean hasMarket = buildings.stream()
                            .anyMatch(building -> building.kind().equals(VillageBuildings.MARKET));
                    StreetStyle style = PlotUses.withWide(base, buildings);
                    VillagePlan plan = VillagePlan.plan(size, size.plots(0, 0), style, PLAZA, Start.around(PLAZA),
                            box -> true, 1);
                    int posts = LevelTable.DEFAULT.traits(level).jobSlots();
                    PlotUses.Result result = PlotUses.assign(plan, buildings, posts);
                    String name = size.tier() + " " + base.name() + " market " + market;
                    assertEquals(List.of(), result.missing(), name);
                    assertEquals(posts, result.posts(), name);
                    List<Use> uses = result.uses();
                    assertEquals(plan.plots().size(), uses.size(), name);
                    long free = 0;
                    for (int i = 0; i < uses.size(); i++) {
                        Plot plot = plan.plots().get(i);
                        Use use = uses.get(i);
                        if (plot.spare() || (!hasMarket && plot.wide()
                                && plot.homes().get(1).name().equals(VillageBuildings.MARKET))) {
                            assertEquals(PlotUses.Type.FREE, use.type(), name);
                            free++;
                        }
                        if (plot.role() == PlotRole.JOBS_FIRST) {
                            assertEquals(new Use(PlotUses.Type.POST, "", 0), use, name);
                        }
                        if (plot.role() == PlotRole.BANK) {
                            assertEquals(PlotUses.Type.BANK, use.type(), name);
                        }
                        if (use.type() == PlotUses.Type.BUILDING) {
                            Building building = buildings.stream().filter(b -> b.kind().equals(use.kind()))
                                    .findFirst().orElseThrow();
                            assertTrue(plot.homes().get(plot.homes().size() - 1).name().equals(building.home()),
                                    name);
                        }
                    }
                    assertEquals(free, uses.stream().filter(use -> use.type() == PlotUses.Type.FREE).count(), name);
                    assertEquals(buildings.size(),
                            uses.stream().filter(use -> use.type() == PlotUses.Type.BUILDING).count(), name);
                    assertEquals(result, PlotUses.assign(plan, buildings, posts), name);
                }
            }
        }
    }

    /** A Sunreach style gets one courtyard plot for each building of 13 x 13 blocks, more than its count. */
    @Test
    void wideCountHoldsTheBuildings() {
        StreetStyle style = PlotUses.withWide(StreetStyle.SUNREACH, buildings(StreetStyle.SUNREACH, 20, true));
        assertEquals(List.of(1, 4), style.wide().stream().map(StreetStyle.Home::count).toList());
        assertEquals(StreetStyle.SUNREACH, PlotUses.withWide(StreetStyle.SUNREACH,
                buildings(StreetStyle.SUNREACH, 9, true)));
        assertEquals(StreetStyle.BASE, PlotUses.withWide(StreetStyle.BASE, buildings(StreetStyle.BASE, 20, true)));
    }

    /**
     * A village that puts a home with no bed on each plot where {@link PlotUses#leastBeds} allows it still gets the
     * beds that it needs: the bed homes are the fewest homes that give the beds.
     */
    @Test
    void homesGiveTheBedsThatTheVillageNeeds() {
        for (int plots = 0; plots <= 30; plots++) {
            for (int need = 0; need <= plots * 3; need++) {
                int beds = 0;
                int bedHomes = 0;
                for (int left = plots; left > 0; left--) {
                    if (PlotUses.leastBeds(need - beds, left, 3) > 0) {
                        beds += 3;
                        bedHomes++;
                    }
                }
                assertTrue(beds >= need, plots + " plots, " + need + " beds");
                assertEquals((need + 2) / 3, bedHomes, plots + " plots, " + need + " beds");
            }
        }
        assertEquals(0, PlotUses.leastBeds(0, 1, 3));
        assertEquals(1, PlotUses.leastBeds(1, 1, 3));
        assertEquals(0, PlotUses.leastBeds(3, 2, 3));
    }

    /**
     * A pool with homes of 0, 2 and 3 beds: a village that takes the home with the fewest beds that {@link
     * PlotUses#leastBeds} allows still gets the beds that it needs. A home of 2 beds comes only when the home plots
     * that stay give the last bed.
     */
    @Test
    void smallBedHomesKeepTheBedsThatTheVillageNeeds() {
        int[] pool = {0, 2, 3};
        for (int plots = 0; plots <= 30; plots++) {
            for (int need = 0; need <= plots * 3; need++) {
                int beds = 0;
                for (int left = plots; left > 0; left--) {
                    int least = PlotUses.leastBeds(need - beds, left, 3);
                    beds += Arrays.stream(pool).filter(home -> home >= least).min().orElseThrow();
                }
                assertTrue(beds >= need, plots + " plots, " + need + " beds");
            }
        }
        assertEquals(2, PlotUses.leastBeds(5, 2, 3));
        assertEquals(3, PlotUses.leastBeds(6, 2, 3));
        assertEquals(3, PlotUses.leastBeds(9, 2, 3));
    }

    /** A pool with no home with beds gives a home on each home plot: the next home can have no bed. */
    @Test
    void poolWithNoBedsGivesHomes() {
        for (int left = 0; left <= 10; left++) {
            assertEquals(0, PlotUses.leastBeds(30, left, 0));
        }
    }

    /** With too few plots, the posts take the free plots and the result gives the missing buildings. */
    @Test
    void missingPlotsAreInTheResult() {
        VillageSize size = VillageSizeTable.DEFAULT.sizes().iterator().next();
        VillagePlan plan = VillagePlan.plan(size, size.plots(0, 0), StreetStyle.BASE, PLAZA, Start.around(PLAZA),
                box -> true, 1);
        List<Building> many = new ArrayList<>();
        for (int i = 0; i < plan.plots().size(); i++) {
            many.add(new Building("storehouse", "house"));
        }
        PlotUses.Result result = PlotUses.assign(plan, many, 3);
        assertTrue(result.missing().size() > 0);
        assertTrue(result.posts() <= 3);
    }

    /**
     * With the plot classes, the market of the level on a plot of the class L leaves no plot of the market. A market on
     * the plot of the market keeps it, and a level with no market keeps the plot of the market for the growth.
     */
    @Test
    void marketOnAClassPlotLeavesNoMarketPlot() {
        StreetStyle hall = PlotUses.withClasses(StreetStyle.BASE, List.of(new Building("market", "plot_l"),
                new Building("church", "plot_l_deep")));
        assertEquals(List.of(0, 0, 0, 1, 1, 0, 0), hall.wide().stream().map(StreetStyle.Home::count).toList());
        StreetStyle square = PlotUses.withClasses(StreetStyle.BASE, List.of(new Building("market", "market")));
        assertEquals(1, square.wide().get(0).count());
        StreetStyle none = PlotUses.withClasses(StreetStyle.BASE, List.of(new Building("storehouse", "house")));
        assertEquals(1, none.wide().get(0).count());
    }

    /**
     * A building of the level with a job is a job post on the plot of its class: it takes the last post of the level,
     * and the other posts keep the plot of the first job post. With no job post left, it is a building with no post.
     */
    @Test
    void buildingWithAJobIsTheLastPost() {
        VillageSize size = VillageSizeTable.DEFAULT.sizes().stream().filter(other -> other.tier().equals("town"))
                .findFirst().orElseThrow();
        List<Building> buildings = List.of(new Building("stables", "plot_l_deep_edge", "folkhold_world:rancher"));
        StreetStyle style = PlotUses.withClasses(StreetStyle.BASE, buildings);
        VillagePlan plan = VillagePlan.plan(size, size.plots(0, 0), style, PLAZA, Start.around(PLAZA),
                box -> true, 1);
        PlotUses.Result result = PlotUses.assign(plan, buildings, 5);
        assertEquals(List.of(), result.missing());
        assertEquals(5, result.posts());
        List<Use> uses = result.uses();
        for (int i = 0; i < uses.size(); i++) {
            Plot plot = plan.plots().get(i);
            if (plot.wide() && plot.homes().get(1).name().equals("plot_l_deep_edge")) {
                assertEquals(new Use(PlotUses.Type.POST, "stables", 4), uses.get(i));
            }
            if (plot.role() == PlotRole.JOBS_FIRST) {
                assertEquals(new Use(PlotUses.Type.POST, "", 0), uses.get(i));
            }
        }
        assertEquals(5, uses.stream().filter(use -> use.type() == PlotUses.Type.POST).count());
        assertEquals(List.of(0, 1, 2, 3, 4), uses.stream().filter(use -> use.type() == PlotUses.Type.POST)
                .map(Use::post).sorted().toList());

        PlotUses.Result none = PlotUses.assign(plan, buildings, 0);
        assertEquals(0, none.posts());
        assertEquals(1, none.uses().stream().filter(use -> use.type() == PlotUses.Type.BUILDING
                && use.kind().equals("stables")).count());
    }
}
