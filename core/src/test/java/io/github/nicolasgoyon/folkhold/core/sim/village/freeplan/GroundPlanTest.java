package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.function.IntPredicate;
import java.util.zip.CRC32;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class GroundPlanTest {
    private static final GroundPlan.Size HAMLET = new GroundPlan.Size(3000, List.of());

    /** The plan is the plan of the 2D prototype, cell by cell. */
    @ParameterizedTest
    @MethodSource("io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.TestSites#names")
    void planIsThePlanOfThePrototype(String name) {
        SiteGrid site = TestSites.site(name);
        JsonObject expected = TestSites.plans().getAsJsonObject(name);
        GroundPlan plan = GroundPlan.of(site, TestSites.size(expected));

        JsonObject plaza = expected.getAsJsonObject("plaza");
        assertEquals(new Plaza(plaza.get("x").getAsInt(), plaza.get("z").getAsInt(), plaza.get("height").getAsInt()),
                plan.plaza());
        assertEquals(expected.getAsJsonArray("walls").size(), plan.walls().size());
        for (int k = 0; k < plan.walls().size(); k++) {
            JsonObject cells = expected.getAsJsonArray("walls").get(k).getAsJsonObject();
            Wall wall = plan.walls().get(k);
            assertAll("wall " + k,
                    () -> assertCells(cells.getAsJsonObject("inside"), site, wall::inside),
                    () -> assertCells(cells.getAsJsonObject("palisade"), site, wall::palisade),
                    () -> assertCells(cells.getAsJsonObject("natural"), site, wall::natural));
        }
        List<Gate> gates = expected.getAsJsonArray("gates").asList().stream().map(e -> {
            JsonObject gate = e.getAsJsonObject();
            return new Gate(gate.get("cell").getAsInt(), Gate.Kind.valueOf(gate.get("kind").getAsString().toUpperCase(
                    Locale.ROOT)), gate.getAsJsonArray("span").asList().stream().map(c -> c.getAsInt())
                    .toList());
        }).toList();
        assertEquals(gates, plan.gates());
        JsonElement bridge = expected.get("bridge");
        assertEquals(!bridge.isJsonNull(), plan.bridge().isPresent());
        plan.bridge().ifPresent(found -> {
            JsonObject cells = bridge.getAsJsonObject();
            assertEquals(cells.get("near").getAsInt(), found.near(site.size()));
            assertEquals(cells.get("far").getAsInt(), found.far(site.size()));
            assertEquals(cells.get("rows").getAsInt(), found.rows());
        });
    }

    /** A river in the middle of the ground gets a bridge only when the village can have the 2 banks. */
    @Test
    void onlyAVillageOnTwoBanksHasABridge() {
        int size = 208;
        int river = 118;
        boolean[] water = new boolean[size * size];
        for (int i = 0; i < water.length; i++) {
            water[i] = i % size >= river && i % size < river + 8;
        }
        SiteGrid site = new SiteGrid(size, new int[size * size], water, new boolean[size * size]);
        GroundPlan.Size city = new GroundPlan.Size(20_000, List.of());
        GroundPlan one = GroundPlan.of(site, city);
        GroundPlan two = GroundPlan.of(site.withTwoBanks(), city);
        int far = 104 * size + river + 12;

        assertTrue(one.bridge().isEmpty());
        assertFalse(one.outerWall().inside(far));
        assertEquals(8, two.bridge().orElseThrow().rows());
        assertTrue(two.outerWall().inside(far));
        assertTrue(two.gates().stream().anyMatch(gate -> gate.kind() == Gate.Kind.LAND
                && gate.cell() % size > river == two.plaza().centerX() < river));

        int[] heights = new int[size * size];
        for (int i = 0; i < heights.length; i++) {
            heights[i] = water[i] ? 1 : 0;
        }
        SiteGrid low = new SiteGrid(size, heights, water, new boolean[size * size]).withTwoBanks();
        assertEquals(1, GroundPlan.of(low, city).bridge().orElseThrow().height(), "The deck is not under the water");
    }

    private static void assertCells(JsonObject expected, SiteGrid site, IntPredicate cells) {
        CRC32 crc = new CRC32();
        int count = 0;
        for (int i = 0; i < site.cells(); i++) {
            count += cells.test(i) ? 1 : 0;
            crc.update(cells.test(i) ? 1 : 0);
        }
        assertEquals(expected.get("cells").getAsInt(), count);
        assertEquals(expected.get("crc").getAsLong(), crc.getValue());
    }

    /** A cliff next to the village is a part of the wall with no palisade, and it gets no gate. */
    @Test
    void cliffIsANaturalBarrier() {
        SiteGrid site = TestSites.dry(120, (x, z) -> x < 80 ? 10 : 30);
        GroundPlan plan = GroundPlan.of(site, new GroundPlan.Size(8000, List.of()));
        Wall wall = plan.outerWall();
        int natural = 0;
        for (int i = 0; i < site.cells(); i++) {
            natural += wall.natural(i) ? 1 : 0;
            assertFalse(wall.inside(i) && i % 120 >= 80, "The village does not go up the cliff");
            assertFalse(wall.palisade(i) && i % 120 == 79, "The cliff side has no palisade");
        }
        assertTrue(natural > 10);
        assertFalse(plan.gates().isEmpty());
        assertTrue(plan.gates().stream().allMatch(g -> g.kind() == Gate.Kind.LAND && wall.palisade(g.cell())));
    }

    /** A village on a small shelf keeps to the shelf. It is smaller than its area, and it has no gate. */
    @Test
    void shortGroundGivesASmallerVillage() {
        SiteGrid site = TestSites.dry(80, (x, z) -> {
            boolean shelf = Math.abs(x - 40) < 15 && Math.abs(z - 40) < 15;
            return shelf ? 20 : (x + z) % 2 * 40;
        });
        GroundPlan plan = GroundPlan.of(site, new GroundPlan.Size(100_000, List.of(0.45)));
        assertEquals(2, plan.walls().size());
        assertTrue(plan.outerWall().inside(40 * 80 + 40));
        assertFalse(plan.outerWall().inside(0));
        assertEquals(List.of(), plan.gates());
    }

    /** A large village stays in the reach of its site. Its wall goes around it, with gates and no natural barrier. */
    @Test
    void villageStaysInTheReachOfItsSite() {
        SiteGrid site = TestSites.dry(160, (x, z) -> x / 20).within(60);
        GroundPlan plan = GroundPlan.of(site, new GroundPlan.Size(100_000, List.of()));
        Wall wall = plan.outerWall();
        int inside = 0;
        for (int i = 0; i < site.cells(); i++) {
            inside += wall.inside(i) ? 1 : 0;
            int z = i / 160;
            assertFalse(wall.inside(i) && Math.hypot(i % 160 - 79.5, z - 79.5) > 61, "A cell out of the reach");
            assertFalse(wall.natural(i));
        }
        assertTrue(inside > 10_000, "Cells in the wall: " + inside);
        assertTrue(plan.gates().size() > 1);
    }

    @Test
    void wrongInputIsAnError() {
        assertThrows(IllegalArgumentException.class, () -> new GroundPlan.Size(0, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new SiteGrid(3, new int[8], new boolean[9], new boolean[9]));
        SiteGrid small = TestSites.dry(12, (x, z) -> 0);
        assertThrows(IllegalArgumentException.class, () -> GroundPlan.of(small, HAMLET));
    }

    /** The ground of a capital on a mountain site takes a short time. The limit is wide for a slow machine. */
    @Test
    void capitalPlanIsFast() {
        SiteGrid site = TestSites.site("mountain-1");
        GroundPlan.Size capital = new GroundPlan.Size(26_000, List.of(0.2, 0.45, 0.7));
        GroundPlan.of(site, capital);
        assertTimeout(Duration.ofSeconds(2), () -> GroundPlan.of(site, capital));
    }
}
