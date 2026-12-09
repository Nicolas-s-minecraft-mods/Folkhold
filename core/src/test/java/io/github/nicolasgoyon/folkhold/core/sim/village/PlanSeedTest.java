package io.github.nicolasgoyon.folkhold.core.sim.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlan.Box;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

/**
 * The plan of a village is a function of its seed and its site only. The same seed and the same ground give the same
 * plan and the same uses of the plots, in each order of the calculations. The seed of a village in the world comes
 * from the seed of the world and the start chunk (see {@link #seed}).
 */
class PlanSeedTest {
    private static final int PLAZA = 15;
    private static final int LEVEL = 64;
    private static final int MARGIN = 4;
    /** The number of calculations of each plan in {@link #sameSeedAndSiteGiveTheSamePlan}. */
    private static final int REPEATS = 100;
    /** The number of calculations of each other plan in {@link #sameSeedAndSiteGiveTheSamePlan}. */
    private static final int OTHER_REPEATS = 8;
    /**
     * Start chunks of capitals on flat ground with no plot of 17 x 21 for the manor with a tower. The capitals of
     * these chunks get the manor hall of the earlier row of the plan (see
     * {@link #capitalWithNoXlPlotKeepsTheOtherLargePlots}).
     */
    private static final List<int[]> NO_XL_CHUNKS = List.of(new int[] {73416, -781321}, new int[] {-153153, -768949});
    /** A start chunk of a capital on flat ground with the plot of 17 x 21: the chunk of the GameTests. */
    private static final int[] XL_CHUNK = {60, 0};

    /** About 1 plot in 6 has bad terrain. */
    private static boolean someBad(Box box) {
        return Math.floorMod(box.minX() * 31 + box.minZ() * 17, 6) != 0;
    }

    /** The seed of a village of a world with the seed 0 at a start chunk (the seed of the village pieces). */
    static long seed(int chunkX, int chunkZ) {
        long chunk = (chunkX & 0xFFFFFFFFL) | ((chunkZ & 0xFFFFFFFFL) << 32);
        return chunk * 0x9E3779B97F4A7C15L;
    }

    /** A plan and the uses of its plots. */
    private record Result(VillagePlan plan, PlotUses.Result uses) {
    }

    /** An input of a plan: a tier, a ground and a seed. */
    private record Input(String tier, boolean bad, long seed) {
    }

    /** The buildings of the core of a base town, city or capital, with the second manor of a capital on a plot. */
    private static PlotUses.Plaza core(String tier, String secondManor) {
        boolean city = !tier.equals("town");
        List<PlotUses.Building> buildings = new ArrayList<>(List.of(
                new PlotUses.Building("market", city ? "plot_l" : "market"),
                new PlotUses.Building("church", "plot_l_deep"), new PlotUses.Building("tavern", "plot_l"),
                new PlotUses.Building("farmhouse", "plot_m_deep"), new PlotUses.Building("townhouse", "plot_m")));
        if (city) {
            buildings.add(new PlotUses.Building("townhouse_2", "plot_m"));
            buildings.add(new PlotUses.Building("manor", "plot_l"));
        }
        if (tier.equals("capital")) {
            buildings.add(new PlotUses.Building("manor_2", secondManor));
        }
        buildings.add(new PlotUses.Building("stables", "plot_l_deep_edge", "folkhold_world:rancher"));
        StreetStyle style = StreetStyle.BASE.withClasses(StreetStyle.classes(PlanVersion.LATEST));
        PlotUses.Plaza plaza = PlotUses.withPlaza(style, buildings, List.of("church"));
        return new PlotUses.Plaza(PlotUses.withClasses(plaza.style(), plaza.buildings(),
                StreetStyle.classes(PlanVersion.LATEST)), plaza.buildings());
    }

    /** The plan of the core of a tier on flat ground, with the ground rules of the world (see {@link PlanGround}). */
    private static Result plan(String tier, String secondManor, boolean bad, long seed) {
        VillageSize size = VillageSizeTable.DEFAULT.size(tier).orElseThrow();
        VillageSize core = new VillageSize(size.tier(), size.plots(), size.bedsPerPlot(), size.spareShare(),
                size.coreRadius(), size.rings(), size.wall(), size.minTerritoryRadius());
        PlotTerrain.Terrain flat = (x, z) -> new PlotTerrain.Column(LEVEL, LEVEL, false);
        PlanGround ground = PlanGround.core(flat, 0, 0, 0, LEVEL, size.coreRadius(), MARGIN);
        Predicate<Box> terrain = bad ? PlanSeedTest::someBad : box -> true;
        PlotUses.Plaza plaza = core(tier, secondManor);
        VillagePlan plan = VillagePlan.plan(core, size.corePlots(size.plots(0, 0)), plaza.style(), PLAZA,
                VillagePlan.Start.around(PLAZA), terrain, box -> false, ground, seed, true);
        return new Result(plan, PlotUses.assign(plan, plaza.buildings(), 4));
    }

    private static Result plan(Input input) {
        return plan(input.tier(), input.tier().equals("capital") ? "plot_xl" : "plot_l", input.bad(), input.seed());
    }

    /**
     * The same seed and the same ground give the same plan and the same uses: {@value #REPEATS} times for a capital
     * with no plot of 17 x 21, and {@value #OTHER_REPEATS} times for some other towns, cities and capitals. The test
     * calculates the plans in a random order: a plan does not depend on the plans before it.
     */
    @Test
    void sameSeedAndSiteGiveTheSamePlan() {
        List<Input> inputs = new ArrayList<>();
        inputs.add(new Input("capital", false, seed(NO_XL_CHUNKS.get(0)[0], NO_XL_CHUNKS.get(0)[1])));
        inputs.add(new Input("capital", false, seed(NO_XL_CHUNKS.get(1)[0], NO_XL_CHUNKS.get(1)[1])));
        for (String tier : List.of("town", "city", "capital")) {
            inputs.add(new Input(tier, false, seed(XL_CHUNK[0], XL_CHUNK[1])));
            inputs.add(new Input(tier, true, seed(NO_XL_CHUNKS.get(0)[0], NO_XL_CHUNKS.get(0)[1])));
        }
        List<Result> first = inputs.stream().map(PlanSeedTest::plan).toList();
        List<Integer> order = new ArrayList<>(Collections.nCopies(REPEATS, 0));
        for (int i = 1; i < inputs.size(); i++) {
            order.addAll(Collections.nCopies(OTHER_REPEATS, i));
        }
        Collections.shuffle(order, new Random(1479));
        for (int i : order) {
            assertEquals(first.get(i), plan(inputs.get(i)), inputs.get(i).toString());
        }
    }

    /**
     * The seed of a village changes with its start chunk: 2 next chunks give 2 different plans of a capital on flat
     * ground. Thus a test of a plan must use a fixed start chunk.
     */
    @Test
    void nextChunkGivesAnotherPlan() {
        Result plan = plan("capital", "plot_xl", false, seed(XL_CHUNK[0], XL_CHUNK[1]));
        Result next = plan("capital", "plot_xl", false, seed(XL_CHUNK[0] + 1, XL_CHUNK[1]));
        assertFalse(plan.plan().equals(next.plan()));
    }

    /**
     * The capital of the chunk of the GameTests holds the plot of 17 x 21 of the manor with a tower. A capital of a
     * chunk in {@link #NO_XL_CHUNKS} has no such plot on flat ground: the plan with the manor hall on a plot L holds
     * all the large plots of the capital. This is the fall back of the layout.
     */
    @Test
    void capitalWithNoXlPlotKeepsTheOtherLargePlots() {
        Result tower = plan("capital", "plot_xl", false, seed(XL_CHUNK[0], XL_CHUNK[1]));
        assertTrue(tower.plan().missingWide().isEmpty(), "chunk of the GameTests " + tower.plan().missingWide());
        assertEquals(List.of(), tower.uses().missing());
        for (int[] chunk : NO_XL_CHUNKS) {
            String name = "chunk " + chunk[0] + " " + chunk[1];
            Result noTower = plan("capital", "plot_xl", false, seed(chunk[0], chunk[1]));
            assertEquals(List.of("manor_2"), noTower.uses().missing(), name);
            Result hall = plan("capital", "plot_l", false, seed(chunk[0], chunk[1]));
            assertTrue(hall.plan().missingWide().isEmpty(), name + " " + hall.plan().missingWide());
            assertEquals(List.of(), hall.uses().missing(), name);
        }
    }
}
