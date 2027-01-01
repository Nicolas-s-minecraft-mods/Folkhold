package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.village.PlotTerrain;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.level.TerrainCache;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageRings;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;

/** The ravines of the terrain cache are the ravines of the generated chunks, and a village stays off them. */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class RavineGameTests {
    /** The distance of the search for a chunk with an open ravine, in chunks. */
    private static final int SEARCH = 48;
    /** The smallest number of open columns of the chunk of the test. */
    private static final int MIN_OPEN = 40;
    private static final int DEPTH = 3;
    /** The start chunk of a town on a ravine in the noise of the GameTest world. */
    private static final ChunkPos TOWN = new ChunkPos(131, 539);
    private static final int TOWN_LEVEL = 15;

    private RavineGameTests() {
    }

    /**
     * The test finds a chunk with an open ravine in the terrain cache, in a level of the Overworld noise. Then it
     * generates this chunk with its carvers. The open columns must be the same, with 5 % of error at most.
     */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "ravines")
    public static void cacheShowsTheRavinesOfTheChunks(GameTestHelper helper) throws ReflectiveOperationException {
        ServerLevel level = NoiseLevels.create(helper.getLevel().getServer());
        try {
            TerrainCache terrain = TerrainCache.of(context(level, ChunkPos.ZERO, biome -> true));
            ChunkPos chunk = findRavine(terrain)
                    .orElseThrow(() -> helper.assertionException("There must be an open ravine near the origin"));
            ChunkAccess blocks = level.getChunkSource().getChunk(chunk.x(), chunk.z(), ChunkStatus.CARVERS, true);
            int open = 0;
            int wrong = 0;
            for (int cell = 0; cell < 256; cell++) {
                int x = chunk.getMinBlockX() + cell % 16;
                int z = chunk.getMinBlockZ() + cell / 16;
                int surface = terrain.point(x, z).surface();
                boolean expected = open(blocks, x, z, surface);
                open += expected ? 1 : 0;
                wrong += expected == terrain.ravine(x, z, surface) ? 0 : 1;
            }
            FolkholdWorld.LOGGER.info("Ravine at {}: {} open columns, {} wrong columns", chunk, open, wrong);
            helper.assertTrue(open > 0 && wrong <= 256 / 20,
                    "The cache has " + wrong + " wrong columns in " + chunk + ", open columns: " + open);
        } finally {
            NoiseLevels.close(level);
        }
        helper.succeed();
    }

    /**
     * The plan of a town next to a ravine puts no building over it. The site is dry ground of the noise with a ravine
     * that goes through the ground of the town.
     */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "ravines")
    public static void townHasNoBuildingOverARavine(GameTestHelper helper) throws ReflectiveOperationException {
        ServerLevel level = NoiseLevels.create(helper.getLevel().getServer());
        try {
            FortifiedVillageStructure structure = (FortifiedVillageStructure) level.registryAccess()
                    .lookupOrThrow(Registries.STRUCTURE).getOrThrow(Settlements.VILLAGE_STRUCTURE).value();
            Structure.GenerationContext context = context(level, TOWN, structure.biomes()::contains);
            FortifiedVillageStructure.Layout layout = VillageRings
                    .planOfLevel(structure, context, TOWN_LEVEL, variant -> !variant.cave())
                    .orElseThrow(() -> helper.assertionException("The site must accept a village")).layout();
            TerrainCache terrain = TerrainCache.of(context);
            BoundingBox near = BoundingBox.encapsulatingBoxes(layout.village().stream()
                    .map(StructurePiece::getBoundingBox).toList()).orElseThrow();
            helper.assertTrue(openColumns(terrain, near) > MIN_OPEN, "The site must have an open ravine");
            for (PoolElementStructurePiece piece : layout.village()) {
                int open = openColumns(terrain, piece.getBoundingBox());
                helper.assertTrue(open == 0, "A building is over " + open + " columns of a ravine: "
                        + piece.getElement() + " at " + piece.getBoundingBox());
            }
        } finally {
            NoiseLevels.close(level);
        }
        helper.succeed();
    }

    /** The number of columns of a box with an open ravine in dry ground. */
    private static int openColumns(TerrainCache terrain, BoundingBox box) {
        int open = 0;
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                PlotTerrain.Column column = terrain.ground(Math.floorDiv(x, TerrainCache.GRID) * TerrainCache.GRID,
                        Math.floorDiv(z, TerrainCache.GRID) * TerrainCache.GRID);
                open += column.depth() == 0 && terrain.ravine(x, z, column.surface()) ? 1 : 0;
            }
        }
        return open;
    }

    /** The nearest chunk to the origin with a ravine in dry ground. */
    private static Optional<ChunkPos> findRavine(TerrainCache terrain) {
        for (int distance = 0; distance <= SEARCH; distance++) {
            for (int x = -distance; x <= distance; x++) {
                for (int z = -distance; z <= distance; z++) {
                    ChunkPos chunk = new ChunkPos(x, z);
                    if (Math.max(Math.abs(x), Math.abs(z)) == distance
                            && openColumns(terrain, box(chunk)) >= MIN_OPEN) {
                        return Optional.of(chunk);
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static BoundingBox box(ChunkPos chunk) {
        return new BoundingBox(chunk.getMinBlockX(), 0, chunk.getMinBlockZ(), chunk.getMaxBlockX(), 0,
                chunk.getMaxBlockZ());
    }

    /** True if the ground is open: its top block or the block below it, and the blocks below, are not solid. */
    private static boolean open(ChunkAccess blocks, int x, int z, int surface) {
        int top = free(blocks, x, surface - 1, z) ? surface - 1 : surface - 2;
        for (int y = top; y > top - DEPTH; y--) {
            if (!free(blocks, x, y, z)) {
                return false;
            }
        }
        return true;
    }

    private static boolean free(ChunkAccess blocks, int x, int y, int z) {
        BlockState state = blocks.getBlockState(new BlockPos(x, y, z));
        return state.isAir() || !state.getFluidState().isEmpty();
    }

    private static Structure.GenerationContext context(ServerLevel level, ChunkPos chunk,
            Predicate<Holder<Biome>> biomes) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        return new Structure.GenerationContext(level.registryAccess(), generator, generator.getBiomeSource(),
                level.getChunkSource().randomState(), level.getStructureManager(), level.getSeed(), chunk,
                level, biomes);
    }
}
