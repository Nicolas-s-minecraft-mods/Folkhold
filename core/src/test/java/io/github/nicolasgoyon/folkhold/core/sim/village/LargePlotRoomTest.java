package io.github.nicolasgoyon.folkhold.core.sim.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlan.Box;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

/**
 * The room for the large plots (plan version {@link PlanVersion#LARGE_PLOT_ROOM}): the plan adds
 * {@link VillagePlan#LARGE_PLOT_PIECES} pieces at most to get a wide plot, and a large building with no plot of its
 * class gets a smaller building of its row. The plans use the ground rules of the world (see {@link PlanGround}).
 */
class LargePlotRoomTest {
    private static final int PLAZA = 15;
    private static final int LEVEL = 64;
    private static final int MARGIN = 4;
    private static final int SEEDS = 16;
    private static final String RANCHER = "folkhold_world:rancher";

    /** About 1 plot in 6 has bad terrain. */
    private static boolean someBad(Box box) {
        return Math.floorMod(box.minX() * 31 + box.minZ() * 17, 6) != 0;
    }

    private static PlotTerrain.Column flat(int x, int z) {
        return new PlotTerrain.Column(LEVEL, LEVEL, false);
    }

    /** The seed of the town on the hill (see {@link #hill}). */
    private static final long HILL_SEED = 8865034956231574663L;

    /**
     * A round hill of 24 blocks with a radius of about 22 blocks, on a slope of 0.28 block for each block. The plaza is
     * at the top of the hill.
     */
    private static PlotTerrain.Column hill(int x, int z) {
        double angle = 3.2705104928707662;
        double slope = 0.2846281007892798 * (x * Math.cos(angle) + z * Math.sin(angle));
        double dx = x - 0.10793236342155232;
        double dz = z + 0.4814878774216691;
        double radius = 21.96608735312016;
        double round = 24.112295244920592 * Math.exp(-(dx * dx + dz * dz) / (radius * radius));
        int surface = LEVEL + (int) Math.round(slope + round);
        return new PlotTerrain.Column(surface, surface, false);
    }

    /** The buildings of the core of a base town or capital, with the second manor of a capital on a plot. */
    private static List<PlotUses.Building> buildings(String tier, String secondManor, String stables) {
        boolean capital = tier.equals("capital");
        List<PlotUses.Building> buildings = new ArrayList<>(List.of(
                new PlotUses.Building("market", capital ? "plot_l" : "market"),
                new PlotUses.Building("church", "plot_l_deep"), new PlotUses.Building("tavern", "plot_l"),
                new PlotUses.Building("farmhouse", "plot_m_deep"), new PlotUses.Building("townhouse", "plot_m")));
        if (capital) {
            buildings.add(new PlotUses.Building("townhouse_2", "plot_m"));
            buildings.add(new PlotUses.Building("manor", "plot_l"));
            buildings.add(new PlotUses.Building("manor_2", secondManor));
        }
        buildings.add(new PlotUses.Building("stables", stables, RANCHER));
        return buildings;
    }

    /** A plan and the uses of its plots. */
    private record Result(VillagePlan plan, PlotUses.Result uses) {
    }

    /** The plan of the core of a tier on a ground, with a limit of the pieces for the wide plots. */
    private static Result plan(String tier, List<PlotUses.Building> buildings, PlotTerrain.Terrain terrain,
            Predicate<Box> bad, long seed, int widePieces) {
        VillageSize size = VillageSizeTable.DEFAULT.size(tier).orElseThrow();
        VillageSize core = new VillageSize(size.tier(), size.plots(), size.bedsPerPlot(), size.spareShare(),
                size.coreRadius(), size.rings(), size.wall(), size.minTerritoryRadius());
        int level = terrain.at(0, 0).surface();
        PlanGround ground = PlanGround.core(terrain, 0, 0, 0, level, size.coreRadius(), MARGIN);
        Predicate<Box> good = box -> PlotTerrain.check(box.minX(), box.minZ(), box.maxX(), box.maxZ(), terrain)
                == PlotTerrain.Result.GOOD && bad.test(box);
        StreetStyle classes = StreetStyle.BASE.withClasses(StreetStyle.classes(PlanVersion.LATEST));
        PlotUses.Plaza plaza = PlotUses.withPlaza(classes, buildings, List.of("church"));
        StreetStyle style = PlotUses.withClasses(plaza.style(), plaza.buildings(),
                StreetStyle.classes(PlanVersion.LATEST));
        VillagePlan plan = VillagePlan.plan(core, size.corePlots(size.plots(0, 0)), style, PLAZA,
                VillagePlan.Start.around(PLAZA), good, box -> false, ground, seed, true, widePieces);
        return new Result(plan, PlotUses.assign(plan, plaza.buildings(), 4));
    }

    /** The seeds of the tests: {@value #SEEDS} seeds of a fixed random. */
    private static long[] seeds() {
        Random random = new Random(1258);
        long[] seeds = new long[SEEDS];
        for (int i = 0; i < SEEDS; i++) {
            seeds[i] = random.nextLong();
        }
        return seeds;
    }

    /**
     * With {@link VillagePlan#LARGE_PLOT_PIECES}, the core of a capital on flat ground and with some bad plots holds
     * the plot of 17 x 21 of the manor with a tower and all the other large plots, for each seed. With
     * {@link VillagePlan#WIDE_PIECES}, some of these plans have no plot of 17 x 21.
     */
    @Test
    void morePiecesGiveTheXlPlot() {
        List<PlotUses.Building> buildings = buildings("capital", "plot_xl", "plot_l_deep_edge");
        int missedBefore = 0;
        for (long seed : seeds()) {
            for (Predicate<Box> bad : List.<Predicate<Box>>of(box -> true, LargePlotRoomTest::someBad)) {
                Result room = plan("capital", buildings, LargePlotRoomTest::flat, bad, seed,
                        VillagePlan.LARGE_PLOT_PIECES);
                assertTrue(room.plan().missingWide().isEmpty(), "seed " + seed + " " + room.plan().missingWide());
                assertEquals(List.of(), room.uses().missing(), "seed " + seed);
                Result before = plan("capital", buildings, LargePlotRoomTest::flat, bad, seed,
                        VillagePlan.WIDE_PIECES);
                missedBefore += before.plan().missingWide().isEmpty() ? 0 : 1;
            }
        }
        assertTrue(missedBefore > 0, "With " + VillagePlan.WIDE_PIECES + " pieces, no plan misses a wide plot");
    }

    /**
     * {@link VillagePlan#LARGE_PLOT_PIECES} never costs a plot, a home or a wide plot: a plan of a town or a capital
     * misses as many wide plots as with {@link VillagePlan#WIDE_PIECES}, or fewer. The plan can change: an attempt of
     * the plan that gets its wide plots with more pieces can be the best attempt.
     */
    @Test
    void morePiecesLoseNoWidePlot() {
        for (String tier : List.of("town", "capital")) {
            List<PlotUses.Building> buildings = buildings(tier, "plot_xl", "plot_l_deep_edge");
            for (long seed : seeds()) {
                for (Predicate<Box> bad : List.<Predicate<Box>>of(box -> true, LargePlotRoomTest::someBad)) {
                    VillagePlan before = plan(tier, buildings, LargePlotRoomTest::flat, bad, seed,
                            VillagePlan.WIDE_PIECES).plan();
                    VillagePlan room = plan(tier, buildings, LargePlotRoomTest::flat, bad, seed,
                            VillagePlan.LARGE_PLOT_PIECES).plan();
                    String name = tier + " seed " + seed;
                    assertEquals(0, room.missingPlots() + room.missingHomes(), name);
                    assertTrue(missing(room) <= missing(before), name + " " + room.missingWide() + " / "
                            + before.missingWide());
                }
            }
        }
    }

    /** The number of missing wide plots of a plan. */
    private static int missing(VillagePlan plan) {
        return plan.missingWide().values().stream().mapToInt(Integer::intValue).sum();
    }

    /**
     * On the hill, the core of a town has no edge plot of 13 x 21 for the large stables. The stables then take the
     * stable barn of their row: a job post of the rancher on a home plot of the core, and the plan has all its other
     * large plots.
     */
    @Test
    void stablesWithNoEdgePlotTakeTheBarn() {
        long seed = HILL_SEED;
        Result large = plan("town", buildings("town", "", "plot_l_deep_edge"), LargePlotRoomTest::hill, box -> true,
                seed, VillagePlan.LARGE_PLOT_PIECES);
        assertEquals(List.of("plot_l_deep_edge"), List.copyOf(large.plan().missingWide().keySet()));
        assertEquals(List.of("stables"), large.uses().missing());
        Result barn = plan("town", buildings("town", "", StreetStyle.BASE.home().name()), LargePlotRoomTest::hill,
                box -> true, seed, VillagePlan.LARGE_PLOT_PIECES);
        assertTrue(barn.plan().missingWide().isEmpty(), barn.plan().missingWide().toString());
        assertEquals(List.of(), barn.uses().missing());
        assertFalse(barn.uses().uses().stream().noneMatch(use -> use.type() == PlotUses.Type.POST
                && use.kind().equals("stables")), "The barn is a job post");
    }
}
