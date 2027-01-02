package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.level.Tier;
import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.core.sim.village.WallLayout;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.BuildingType;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Plaza;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.VillageOutline;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageSizes;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeOutlinePiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.LavaCoverPiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillagePlanVersion;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageSiteGrid;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageWall;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;

/**
 * In-game tests for the cover of the lava at the surface inside the walls of a village ({@link LavaCoverPiece}), on the
 * flat terrain of the GameTest world.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class LavaCoverGameTests {
    /**
     * The start chunk of the village of the pool test is this number of chunks east of the chunk (0, 0) (see
     * {@link TestSupport#villageStart(int)}). The test places blocks: no village of another test is near it.
     */
    private static final int POOL_DISTANCE = 760;
    /**
     * The start chunk of the village of the ring test is this number of chunks east of the chunk (0, 0). The test
     * places no block.
     */
    private static final int RING_DISTANCE = 680;
    /** The start chunk of the village of the overhang test is this number of chunks east of the test. */
    private static final int OVERHANG_DISTANCE = 650;
    /** The lava under the overhang is this number of blocks under the top block of the terrain. */
    private static final int OVERHANG = 3;
    /** The site of the free outline is this number of chunks from the chunk (0, 0), on each axis. */
    private static final int FREE_DISTANCE = 1100;
    /** The size of the site of the free outline, in blocks. The ground is its west half. */
    private static final int FREE_SIZE = 48;
    /** The width of a lava pool, in blocks. */
    private static final int POOL = 4;
    /** The depth of a lava pool, in blocks. */
    private static final int POOL_DEPTH = 2;
    /** The pool outside the wall is this number of blocks outside the box of all the pieces. */
    private static final int OUTSIDE = 8;
    /** The step of the columns that the ring test checks, in blocks. */
    private static final int RING_STEP = 4;

    private LavaCoverGameTests() {
    }

    /**
     * A village of the top level of the first tier with no ring, with a lava pool of 4 x 4 blocks and 2 blocks deep on
     * a free space inside its first wall, and a second pool outside the wall. The test places the pieces of the first
     * wall after the pools, as the world generation places the pieces after the lava lakes.
     *
     * <ul>
     *   <li>The first wall has a {@link LavaCoverPiece}. A world of the plan version before
     *       {@link PlanVersion#LAVA_COVER} gets no such piece.</li>
     *   <li>Inside the wall, no lava stays in the pool. The top block of the pool is grass, as the terrain around it.
     *   </li>
     *   <li>Outside the wall, the lava of the second pool stays: the terrain outside the wall does not change.</li>
     * </ul>
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "village_lava_cover")
    public static void wallCoversTheLavaInsideIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure structure = structure(level);
        Tier tier = LevelTables.get().tiers().stream()
                .filter(candidate -> VillageSizes.forLevel(candidate.maxLevel()).rings() == 0)
                .reduce((first, second) -> second).orElseThrow();
        Structure.GenerationContext context = context(helper, POOL_DISTANCE);
        int version = VillagePlanVersion.current();
        FortifiedVillageStructure.Layout earlier;
        try {
            VillagePlanVersion.set(PlanVersion.LAVA_COVER - 1);
            earlier = structure.layout(context, land(structure), false, tier.maxLevel()).orElseThrow();
        } finally {
            VillagePlanVersion.set(version);
        }
        helper.assertTrue(earlier.firstWall().pieces().stream().noneMatch(LavaCoverPiece.class::isInstance),
                "A world of an earlier plan version must get no lava cover");
        FortifiedVillageStructure.Layout layout = structure.layout(context, land(structure), false, tier.maxLevel())
                .orElseThrow();
        List<StructurePiece> wall = layout.firstWall().pieces();
        helper.assertTrue(wall.stream().filter(LavaCoverPiece.class::isInstance).count() == 1,
                "The first wall must have one lava cover");
        List<StructurePiece> all = layout.pieces();
        WallLayout outline = layout.firstWall().layout();
        BlockPos inside = freeSquare(outline, all).orElseThrow(
                () -> new IllegalStateException("No free space for a pool inside the wall " + outline.outline()));
        BoundingBox box = BoundingBox.encapsulatingBoxes(all.stream().map(StructurePiece::getBoundingBox).toList())
                .orElseThrow();
        BlockPos outside = new BlockPos(box.maxX() + OUTSIDE, 0, box.minZ() + OUTSIDE);
        int surface = surface(level, inside);
        helper.assertTrue(surface(level, outside) == surface, "The terrain must be flat: " + surface + " and "
                + surface(level, outside));
        pool(level, inside, surface);
        pool(level, outside, surface);

        place(level, structure, context.chunkPos(), wall);

        List<String> problems = new ArrayList<>();
        for (int dx = 0; dx < POOL; dx++) {
            for (int dz = 0; dz < POOL; dz++) {
                for (int dy = 0; dy < POOL_DEPTH; dy++) {
                    BlockPos in = inside.offset(dx, 0, dz).atY(surface - dy);
                    if (!level.getFluidState(in).isEmpty()) {
                        problems.add("lava inside the wall at " + in);
                    }
                    BlockPos out = outside.offset(dx, 0, dz).atY(surface - dy);
                    if (!level.getBlockState(out).is(Blocks.LAVA)) {
                        problems.add("no lava outside the wall at " + out + ": " + level.getBlockState(out));
                    }
                }
                BlockPos top = inside.offset(dx, 0, dz).atY(surface);
                if (!level.getBlockState(top).is(Blocks.GRASS_BLOCK)) {
                    problems.add("top block " + level.getBlockState(top) + " at " + top);
                }
            }
        }
        helper.assertTrue(problems.isEmpty(), "Problems of the lava cover: " + problems);
        helper.succeed();
    }

    /**
     * The ground of a village with a free outline covers a lava pool inside it. The top block of the pool is grass, as
     * the terrain around it. A second pool, outside the ground, stays.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "free_village_lava")
    public static void groundOfAFreeVillageCoversItsLava(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        VillageSiteGrid site = FreeSites.hill(level, TestSupport.villageStart(FREE_DISTANCE, FREE_DISTANCE),
                FREE_SIZE, x -> 0);
        BitSet cells = new BitSet();
        for (int z = 0; z < FREE_SIZE; z++) {
            cells.set(z * FREE_SIZE, z * FREE_SIZE + FREE_SIZE / 2);
        }
        int surface = FreeSites.feet(site, 0, site.grid().height(0)).getY() - 1;
        BlockPos inside = new BlockPos(site.minX() + FREE_SIZE / 4, 0, site.minZ() + FREE_SIZE / 2);
        BlockPos outside = inside.offset(FREE_SIZE / 2, 0, 0);
        pool(level, inside, surface);
        pool(level, outside, surface);

        FreeSites.build(level, new FreeOutlinePiece(site, new VillageOutline(FREE_SIZE, cells,
                new Plaza(0, 0, site.grid().height(0)), List.of()), new FreeOutlinePiece.Style(1,
                        new BuildingType.Footprint(9, 9), FreeSites.MATERIALS)));

        List<String> problems = new ArrayList<>();
        for (int dx = 0; dx < POOL; dx++) {
            for (int dz = 0; dz < POOL; dz++) {
                BlockState top = level.getBlockState(inside.offset(dx, 0, dz).atY(surface));
                if (!top.is(Blocks.GRASS_BLOCK)) {
                    problems.add("top block " + top + " at " + dx + " " + dz);
                }
                for (int dy = 0; dy < POOL_DEPTH; dy++) {
                    if (!level.getFluidState(inside.offset(dx, 0, dz).atY(surface - dy)).isEmpty()) {
                        problems.add("lava inside at " + dx + " " + dy + " " + dz);
                    }
                    if (!level.getBlockState(outside.offset(dx, 0, dz).atY(surface - dy)).is(Blocks.LAVA)) {
                        problems.add("no lava outside at " + dx + " " + dy + " " + dz);
                    }
                }
            }
        }
        helper.assertTrue(problems.isEmpty(), "Problems of the lava cover: " + problems);
        helper.succeed();
    }

    /**
     * A village of the top level of the first tier with no ring, with a lava pool under an overhang of the terrain on a
     * free space inside its first wall: in each column of the pool, the top block of the terrain stays, the 2 blocks
     * under it are air, and the block under them is a lava source. The test places the pieces of the first wall of
     * the plan version before {@link PlanVersion#OPEN_LAVA}, then the pieces of the last plan version.
     *
     * <ul>
     *   <li>With the earlier version, the lava under the overhang stays: the wall of an old world does not change.</li>
     *   <li>With the last version, no lava stays under the overhang. The top block of the terrain stays.</li>
     * </ul>
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "village_lava_cover")
    public static void wallCoversTheOpenLavaUnderAnOverhang(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure structure = structure(level);
        Tier tier = LevelTables.get().tiers().stream()
                .filter(candidate -> VillageSizes.forLevel(candidate.maxLevel()).rings() == 0)
                .reduce((first, second) -> second).orElseThrow();
        Structure.GenerationContext context = context(helper, OVERHANG_DISTANCE);
        int version = VillagePlanVersion.current();
        FortifiedVillageStructure.Layout earlier;
        try {
            VillagePlanVersion.set(PlanVersion.OPEN_LAVA - 1);
            earlier = structure.layout(context, land(structure), false, tier.maxLevel()).orElseThrow();
        } finally {
            VillagePlanVersion.set(version);
        }
        FortifiedVillageStructure.Layout layout = structure.layout(context, land(structure), false, tier.maxLevel())
                .orElseThrow();
        List<StructurePiece> all = layout.pieces();
        WallLayout outline = layout.firstWall().layout();
        BlockPos inside = freeSquare(outline, all).orElseThrow(
                () -> new IllegalStateException("No free space for a pool inside the wall " + outline.outline()));
        int surface = surface(level, inside);
        for (int dx = 0; dx < POOL; dx++) {
            for (int dz = 0; dz < POOL; dz++) {
                BlockPos column = inside.offset(dx, 0, dz);
                level.setBlock(column.atY(surface - 1), Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(column.atY(surface - 2), Blocks.AIR.defaultBlockState(), 2);
                level.setBlock(column.atY(surface - OVERHANG), Blocks.LAVA.defaultBlockState(), 2);
            }
        }

        place(level, structure, context.chunkPos(), earlier.firstWall().pieces());
        List<String> problems = new ArrayList<>();
        for (int dx = 0; dx < POOL; dx++) {
            for (int dz = 0; dz < POOL; dz++) {
                BlockPos lava = inside.offset(dx, 0, dz).atY(surface - OVERHANG);
                if (!level.getBlockState(lava).is(Blocks.LAVA)) {
                    problems.add("no lava with the earlier version at " + lava + ": " + level.getBlockState(lava));
                }
            }
        }
        place(level, structure, context.chunkPos(), layout.firstWall().pieces());
        for (int dx = 0; dx < POOL; dx++) {
            for (int dz = 0; dz < POOL; dz++) {
                BlockPos lava = inside.offset(dx, 0, dz).atY(surface - OVERHANG);
                if (!level.getFluidState(lava).isEmpty()) {
                    problems.add("lava under the overhang at " + lava);
                }
                BlockPos top = inside.offset(dx, 0, dz).atY(surface);
                if (!level.getBlockState(top).is(Blocks.GRASS_BLOCK)) {
                    problems.add("top block " + level.getBlockState(top) + " at " + top);
                }
            }
        }
        helper.assertTrue(problems.isEmpty(), "Problems of the cover of the lava under the overhang: " + problems);
        helper.succeed();
    }

    /**
     * The village of the top level of the first tier with rings: the lava covers of its core and of its ring
     * districts cover each column inside its outer ring, checked on a grid of 4 blocks.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "village_lava_cover")
    public static void coversGoToAllTheRings(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure structure = structure(level);
        Tier tier = LevelTables.get().tiers().stream()
                .filter(candidate -> VillageSizes.forLevel(candidate.maxLevel()).rings() > 0).findFirst()
                .orElseThrow();
        Structure.GenerationContext context = context(helper, RING_DISTANCE);
        FortifiedVillageStructure.Layout layout = structure.layout(context, land(structure), false, tier.maxLevel())
                .orElseThrow();
        helper.assertFalse(layout.rings().isEmpty(), "The village of the tier " + tier.id() + " must have rings");
        List<LavaCoverPiece> covers = new ArrayList<>();
        layout.pieces().stream().filter(LavaCoverPiece.class::isInstance).map(LavaCoverPiece.class::cast)
                .forEach(covers::add);
        VillageWall.districts(layout.rings(), context.chunkPos()).values().forEach(pieces -> pieces.stream()
                .filter(LavaCoverPiece.class::isInstance).map(LavaCoverPiece.class::cast).forEach(covers::add));
        WallLayout outer = layout.rings().get(layout.rings().size() - 1).layout();
        WallLayout.Box box = outer.outline();
        List<String> missing = new ArrayList<>();
        for (int x = box.minX(); x <= box.maxX(); x += RING_STEP) {
            for (int z = box.minZ(); z <= box.maxZ(); z += RING_STEP) {
                int cx = x;
                int cz = z;
                if (outer.contains(x, z) && covers.stream().noneMatch(cover -> cover.covers(cx, cz))) {
                    missing.add(x + " " + z);
                }
            }
        }
        helper.assertTrue(missing.isEmpty(), "Columns inside the rings with no lava cover: " + missing.size() + " "
                + missing.subList(0, Math.min(10, missing.size())));
        helper.succeed();
    }

    /** The north-west corner of a free square of the pool size inside a wall: no piece box is over its columns. */
    private static Optional<BlockPos> freeSquare(WallLayout wall, List<StructurePiece> pieces) {
        WallLayout.Box box = wall.outline();
        for (int x = box.minX() + POOL; x + 2 * POOL <= box.maxX(); x++) {
            for (int z = box.minZ() + POOL; z + 2 * POOL <= box.maxZ(); z++) {
                BoundingBox square = new BoundingBox(x - 1, -10000, z - 1, x + POOL, 10000, z + POOL);
                if (wall.contains(x - 1, z - 1) && wall.contains(x + POOL, z + POOL)
                        && pieces.stream().filter(piece -> !(piece instanceof LavaCoverPiece))
                                .noneMatch(piece -> piece.getBoundingBox().intersects(square))) {
                    return Optional.of(new BlockPos(x, 0, z));
                }
            }
        }
        return Optional.empty();
    }

    /** The Y of the top block of the terrain at a column. */
    private static int surface(ServerLevel level, BlockPos column) {
        level.getChunk(column.getX() >> 4, column.getZ() >> 4);
        return level.getHeight(Heightmap.Types.WORLD_SURFACE, column.getX(), column.getZ()) - 1;
    }

    /** Puts lava sources in the top blocks of a square of terrain. */
    private static void pool(ServerLevel level, BlockPos corner, int surface) {
        for (int dx = 0; dx < POOL; dx++) {
            for (int dz = 0; dz < POOL; dz++) {
                for (int dy = 0; dy < POOL_DEPTH; dy++) {
                    level.setBlock(corner.offset(dx, 0, dz).atY(surface - dy), Blocks.LAVA.defaultBlockState(), 2);
                }
            }
        }
    }

    private static FortifiedVillageStructure structure(ServerLevel level) {
        return (FortifiedVillageStructure) level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(Settlements.VILLAGE_STRUCTURE).value();
    }

    /** The base variant of the structure, on land. */
    private static FortifiedVillageStructure.Variant land(FortifiedVillageStructure structure) {
        return new FortifiedVillageStructure.Variant(HolderSet.direct(), structure.startPool(), structure.wall(),
                structure.homes(), Optional.empty());
    }

    /** The context of the generation of a start chunk, a number of chunks east of the chunk (0, 0). */
    private static Structure.GenerationContext context(GameTestHelper helper, int distance) {
        ServerLevel level = helper.getLevel();
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        ChunkPos start = TestSupport.villageStart(distance);
        return new Structure.GenerationContext(level.registryAccess(), generator, generator.getBiomeSource(),
                level.getChunkSource().randomState(), level.getStructureManager(), level.getSeed(), start, level,
                biome -> true);
    }

    /** Places the pieces of a structure in the chunks of their box. */
    private static void place(ServerLevel level, Structure structure, ChunkPos start, List<StructurePiece> pieces) {
        StructureStart placed = new StructureStart(structure, start, 0, new PiecesContainer(pieces));
        BoundingBox box = placed.getBoundingBox();
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
            for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                placed.placeInChunk(level, level.structureManager(), level.getChunkSource().getGenerator(),
                        level.getRandom(), new BoundingBox(x << 4, level.getMinY(), z << 4, (x << 4) + 15,
                                (level.getMaxY() + 1), (z << 4) + 15), new ChunkPos(x, z));
            }
        }
    }
}
