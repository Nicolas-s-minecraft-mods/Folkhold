package io.github.nicolasgoyon.folkhold.world.village.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.sim.village.PlotTerrain;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.GroundPlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.SiteGrid;
import io.github.nicolasgoyon.folkhold.world.level.TerrainCache;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** The grid of a village site is the ground of the vanilla Overworld noise with the seed 783. */
class VillageSiteGridTest {
    private static final LevelHeightAccessor HEIGHT = LevelHeightAccessor.create(-64, 384);
    /** Sites on hills, on a coast and next to rivers. */
    private static final List<BlockPos> SITES = List.of(new BlockPos(1784, 0, 8), new BlockPos(2968, 0, 8),
            new BlockPos(7704, 0, 8), new BlockPos(8, 0, 600));
    private static final int RADIUS = 48;
    /** The distance between 2 cells of the comparison. It is not a multiple of the size of the grid. */
    private static final int SAMPLE = 37;
    /** The areas of the ground of a hamlet, a village, a town and a city of the draft. */
    private static final List<GroundPlan.Size> SIZES = List.of(new GroundPlan.Size(4309, List.of()),
            new GroundPlan.Size(9009, List.of()), new GroundPlan.Size(14_745, List.of(0.45)),
            new GroundPlan.Size(20_582, List.of(0.3, 0.62)));

    private static NoiseBasedChunkGenerator generator;
    private static RandomState random;

    @BeforeAll
    static void noise() {
        HolderLookup.Provider registries = VanillaRegistries.createLookup();
        Holder<NoiseGeneratorSettings> settings = registries.lookupOrThrow(Registries.NOISE_SETTINGS)
                .getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        generator = new NoiseBasedChunkGenerator(MultiNoiseBiomeSource.createFromPreset(
                registries.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                        .getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD)), settings);
        random = RandomState.create(settings.value(), registries.lookupOrThrow(Registries.NOISE), 783L);
    }

    private static TerrainCache cache() {
        return TerrainCache.of(generator, random, HEIGHT);
    }

    /** At least 95 % of the cells have the height of the generator, or 1 block of difference, and its water. */
    @Test
    void cellsAreTheGroundOfTheGenerator() {
        int cells = 0;
        int near = 0;
        int water = 0;
        int sameWater = 0;
        for (BlockPos site : SITES) {
            VillageSiteGrid ground = VillageSiteGrid.read(cache(), site.getX(), site.getZ(), RADIUS);
            TerrainCache columns = cache();
            for (int cell = 0; cell < ground.grid().cells(); cell += SAMPLE) {
                PlotTerrain.Column column = columns.point(ground.x(cell), ground.z(cell));
                cells++;
                near += Math.abs(column.surface() - ground.grid().height(cell)) <= 1 ? 1 : 0;
                water += column.depth() > 0 ? 1 : 0;
                sameWater += column.depth() > 0 == ground.grid().water(cell) ? 1 : 0;
            }
        }
        assertTrue(water > cells / 20, "Cells with water: " + water + " of " + cells);
        assertTrue(near >= cells * 0.95, "Cells with a good height: " + near + " of " + cells);
        assertTrue(sameWater >= cells * 0.95, "Cells with the good water: " + sameWater + " of " + cells);
    }

    /** The cells of the grid columns are exact. */
    @Test
    void gridColumnsAreExact() {
        VillageSiteGrid ground = VillageSiteGrid.read(cache(), 1784, 8, 32);
        TerrainCache columns = cache();
        SiteGrid grid = ground.grid();
        int exact = 0;
        for (int cell = 0; cell < grid.cells(); cell += 5) {
            if (ground.x(cell) % TerrainCache.GRID == 0 && ground.z(cell) % TerrainCache.GRID == 0) {
                exact++;
                PlotTerrain.Column column = columns.point(ground.x(cell), ground.z(cell));
                assertEquals(column.surface(), grid.height(cell));
                assertEquals(column.depth() > 0 && !column.lava(), grid.water(cell));
            }
        }
        assertTrue(exact > 0);
    }

    /** The middle of the grid is the position of the site, and the plan has gates on the ground of the game. */
    @Test
    void groundPlanUsesTheGrid() {
        VillageSiteGrid ground = VillageSiteGrid.read(cache(), 2968, 8, 96);
        int middle = 96 * 192 + 96;
        assertEquals(2968, ground.x(middle));
        assertEquals(8, ground.z(middle));
        GroundPlan plan = GroundPlan.of(ground.grid(), SIZES.getFirst());
        assertFalse(plan.gates().isEmpty());
        assertEquals(1, plan.walls().size());
    }

    @Test
    void wrongRadiusIsAnError() {
        TerrainCache cache = cache();
        assertThrows(IllegalArgumentException.class, () -> VillageSiteGrid.read(cache, 0, 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> VillageSiteGrid.read(cache, 0, 0, VillageSiteGrid.MAX_RADIUS + 1));
    }

    /**
     * Measure: the time of the grid for each radius, the time of the ground plan of each size, and the distance of the
     * farthest cell of its wall from the middle.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "FOLKHOLD_VILLAGE_MEASURE", matches = ".+")
    void measureTheTimes() {
        for (BlockPos site : SITES) {
            for (int radius = 32; radius <= VillageSiteGrid.MAX_RADIUS; radius += 32) {
                long start = System.nanoTime();
                VillageSiteGrid.read(cache(), site.getX(), site.getZ(), radius);
                print("grid | " + site.toShortString() + " | radius " + radius + " | " + millis(start) + " ms");
            }
            SiteGrid grid = VillageSiteGrid.read(cache(), site.getX(), site.getZ(), VillageSiteGrid.MAX_RADIUS).grid();
            for (GroundPlan.Size size : SIZES) {
                long start = System.nanoTime();
                GroundPlan plan = GroundPlan.of(grid, size);
                long time = millis(start);
                int reach = 0;
                int area = 0;
                for (int cell = 0; cell < grid.cells(); cell++) {
                    if (plan.outerWall().inside(cell)) {
                        area++;
                        reach = Math.max(reach, Math.max(Math.abs(cell % grid.size() - VillageSiteGrid.MAX_RADIUS),
                                Math.abs(cell / grid.size() - VillageSiteGrid.MAX_RADIUS)));
                    }
                }
                print("plan | " + site.toShortString() + " | area " + size.area() + " | " + time
                        + " ms | reach " + reach
                        + " | cells " + area);
            }
        }
    }

    private static long millis(long start) {
        return (System.nanoTime() - start) / 1_000_000L;
    }

    private static void print(String line) {
        System.out.println("Village site grid | " + line);
    }
}
