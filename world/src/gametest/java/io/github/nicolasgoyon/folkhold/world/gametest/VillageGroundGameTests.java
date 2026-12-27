package io.github.nicolasgoyon.folkhold.world.gametest;

import com.mojang.datafixers.util.Pair;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import io.github.nicolasgoyon.folkhold.world.village.structure.StreetStepsPiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillagePathPiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageRings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.neoforged.neoforge.common.world.PieceBeardifierModifier;

/**
 * In-game measure of the ground around the paths of the faction villages on the vanilla Overworld noise (issue #799).
 * The test makes a level of the vanilla Overworld noise ({@link NoiseLevels}) with the seed of the playtest world of
 * the owner ({@link #SEED}), finds the faction villages near some positions ({@link #SEARCHES}), and
 * generates their chunks up to the features: the terrain, the terrain adaptation and the pieces. Then it scans the
 * blocks:
 *
 * <ul>
 *   <li>Step: a column next to a dirt path, out of the other pieces, with a top block 2 blocks or more lower
 *       ({@code low}) or higher ({@code high}) than the top of the path. The issue accepts 1 block.</li>
 *   <li>Place of a step: the distance from the path column to the nearest end of a street piece ({@code at end},
 *       {@code near end}, {@code mid}), the pieces near the path column ({@code building}, {@code arm} for a path from
 *       a gate, {@code junction} for a junction between 2 streets), and the distance of the path column and of the side
 *       column from the noise surface with no structure, in bands of 2 blocks. The key {@code path columns} with a band
 *       gives the path columns in this band.</li>
 *   <li>Step past the edge: a column at 2 blocks from a path, 2 blocks or more lower or higher than the column between
 *       it and the path.</li>
 *   <li>Wood in a low step: a stair or planks at the top of such a column (a hole with spruce blocks).</li>
 *   <li>Loose block: a stair, planks or a slab at the top of a column, out of the boxes of all the structure pieces of
 *       the scanned chunks.</li>
 *   <li>Stair in the air: a stair at the top of a column of the streets with no collision block below it.</li>
 *   <li>Coarse dirt in a path: a column of coarse dirt between 2 columns of dirt path.</li>
 *   <li>Street stair with no higher row, or against a cliff: a stair of the streets (on the lower row, facing the
 *       higher row) where the column in front of it is lower than the stair, or 2 blocks or more higher.</li>
 *   <li>Path block out of the streets: a dirt path at the top of a column of the village, out of the paths and of the
 *       template pieces.</li>
 *   <li>Foundations: the height of the dirt and the cobblestone under the corners of each building.</li>
 * </ul>
 *
 * <p>The log has a line {@code Village ground measure:} for each village, and the line {@code Village ground measure |}
 * for all the villages. The test runs only with the environment variable {@link PlotTerrainGameTests#MEASURE_VARIABLE}.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class VillageGroundGameTests {
    /** The seed of the playtest world of the owner (issue #799). */
    static final long SEED = -6649279558474420555L;
    /**
     * The positions of the searches of the villages: the steep village Grimfell of the playtest (2606 893), then
     * positions about 3 km from the center of the world, as the villages of the playtest.
     */
    static final List<BlockPos> SEARCHES = List.of(new BlockPos(2606, 185, 893), new BlockPos(3000, 64, 0),
            new BlockPos(0, 64, 3000), new BlockPos(-3000, 64, 0), new BlockPos(0, 64, -3000),
            new BlockPos(2100, 64, 2100), new BlockPos(-2100, 64, -2100));
    /** The seed of the world of the playtest with the holes near the streets (issue #799). */
    static final long HOLES_SEED = 2313585753942443114L;
    /** The start chunk of the capital of the playtest with the holes near the streets. */
    static final ChunkPos HOLES_START = new ChunkPos(956, -11);
    /**
     * The places of the holes near the streets of the capital: a shaft under a street of a ring band, a crevasse next
     * to the path of the east gate of the outer ring, and small holes next to this path (Y is not used).
     */
    static final Map<String, BoundingBox> HOLES = Map.of(
            "shaft under a band street", new BoundingBox(15385, 0, -177, 15390, 0, -172),
            "crevasse next to a gate path", new BoundingBox(15436, 0, -188, 15444, 0, -176),
            "small holes next to a gate path", new BoundingBox(15427, 0, -188, 15433, 0, -184));
    /** The radius of a search of a village, in chunks. */
    static final int SEARCH_RADIUS = 50;
    /** The scan goes this number of blocks around the box of the village. */
    private static final int MARGIN = 8;
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    private VillageGroundGameTests() {
    }

    /** The measure of the ground around the paths: see {@link VillageGroundGameTests}. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "village_ground_measure", required = false)
    public static void measureGroundAroundThePaths(GameTestHelper helper) throws ReflectiveOperationException {
        if (System.getenv(PlotTerrainGameTests.MEASURE_VARIABLE) == null) {
            helper.succeed();
            return;
        }
        WorldOptions options = NoiseLevels.options(helper.getLevel().getServer(), SEED, true);
        ServerLevel level = NoiseLevels.create(helper.getLevel().getServer());
        try {
            Holder<Structure> village = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                    .getOrThrow(Settlements.VILLAGE_STRUCTURE);
            Map<String, Integer> all = new HashMap<>();
            List<ChunkPos> found = new ArrayList<>();
            for (BlockPos from : SEARCHES) {
                Pair<BlockPos, Holder<Structure>> near = level.getChunkSource().getGenerator()
                        .findNearestMapStructure(level, HolderSet.direct(village), from, SEARCH_RADIUS, false);
                if (near == null || found.contains(ChunkPos.containing(near.getFirst()))) {
                    continue;
                }
                ChunkPos start = ChunkPos.containing(near.getFirst());
                found.add(start);
                Map<String, Integer> counts = scan(level, village.value(), start);
                counts.forEach((key, value) -> all.merge(key, value,
                        key.startsWith("highest") ? Math::max : Integer::sum));
                FolkholdWorld.LOGGER.info("Village ground measure: start chunk {}: {}", start, counts);
            }
            FolkholdWorld.LOGGER.info("Village ground measure | {} villages | {} |", found.size(), all);
            helper.assertTrue(!found.isEmpty(), "No village found");
        } finally {
            NoiseLevels.close(level);
            NoiseLevels.options(helper.getLevel().getServer(), options);
        }
        helper.succeed();
    }

    /**
     * The measure of the holes near the streets of a capital (issue #799): the capital of style {@code base} at the
     * start chunk {@link #HOLES_START} of the world {@link #HOLES_SEED}, with all its rings, as the command
     * {@code /folkhold village generate capital base} places it. The test sets the structure starts in their chunks,
     * then generates the chunks of the places of {@link #HOLES} up to the features. The log has a line
     * {@code Village holes measure:} for each place, with the top of each column (see {@link #top}). The terrain is the
     * terrain of the noise of the run: the playtest world of the issue has Tectonic and Lithostitched. The test runs
     * only with the environment variable {@link PlotTerrainGameTests#MEASURE_VARIABLE}.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "village_holes_measure", required = false)
    public static void measureHolesNearTheStreets(GameTestHelper helper) throws ReflectiveOperationException {
        if (System.getenv(PlotTerrainGameTests.MEASURE_VARIABLE) == null) {
            helper.succeed();
            return;
        }
        WorldOptions options = NoiseLevels.options(helper.getLevel().getServer(), HOLES_SEED, true);
        ServerLevel level = NoiseLevels.create(helper.getLevel().getServer());
        try {
            FortifiedVillageStructure structure = (FortifiedVillageStructure) level.registryAccess()
                    .lookupOrThrow(Registries.STRUCTURE).getOrThrow(Settlements.VILLAGE_STRUCTURE).value();
            Structure ringStructure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                    .getOrThrow(VillageRings.STRUCTURE).value();
            ChunkGenerator generator = level.getChunkSource().getGenerator();
            Structure.GenerationContext context = new Structure.GenerationContext(level.registryAccess(), generator,
                    generator.getBiomeSource(), level.getChunkSource().randomState(), level.getStructureManager(),
                    level.getSeed(), HOLES_START, level, structure.biomes()::contains);
            int capital = LevelTables.get().tiers().stream().filter(tier -> tier.id().equals("capital"))
                    .findFirst().orElseThrow().maxLevel();
            VillageRings.Planned planned = VillageRings.planOfLevel(structure, context, capital,
                    variant -> !variant.cave() && FortifiedVillageStructure.styleOf(variant).name().equals("base"))
                    .orElseThrow();
            List<Pair<Structure, StructureStart>> starts = new ArrayList<>();
            starts.add(Pair.of(structure, new StructureStart(structure, HOLES_START, 0,
                    new PiecesContainer(planned.layout().pieces()))));
            planned.districts().forEach((district, pieces) -> {
                if (!pieces.isEmpty()) {
                    starts.add(Pair.of(ringStructure, new StructureStart(ringStructure, new ChunkPos(
                            district.anchorX(HOLES_START.x()), district.anchorZ(HOLES_START.z())), 0,
                            new PiecesContainer(pieces))));
                }
            });
            for (Pair<Structure, StructureStart> start : starts) {
                NoiseLevels.starts(level, start.getSecond().getChunkPos()).setStartForStructure(start.getFirst(),
                        start.getSecond());
            }
            FolkholdWorld.LOGGER.info("Village holes measure: plaza {}, {} structure starts", planned.layout().center(),
                    starts.size());
            for (Map.Entry<String, BoundingBox> place : HOLES.entrySet()) {
                BoundingBox box = place.getValue();
                Map<Long, ChunkAccess> chunks = new HashMap<>();
                for (int cx = (box.minX() >> 4) - 1; cx <= (box.maxX() >> 4) + 1; cx++) {
                    for (int cz = (box.minZ() >> 4) - 1; cz <= (box.maxZ() >> 4) + 1; cz++) {
                        chunks.put(ChunkPos.pack(cx, cz), NoiseLevels.features(level, new ChunkPos(cx, cz)));
                    }
                }
                StringBuilder grid = new StringBuilder();
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    grid.append(" | z ").append(z).append(':');
                    for (int x = box.minX(); x <= box.maxX(); x++) {
                        int top = top(chunks, level, x, z);
                        grid.append(' ').append(top).append(block(chunks, x, top, z).is(Blocks.DIRT_PATH) ? "p" : "");
                    }
                }
                List<String> near = new ArrayList<>();
                for (Pair<Structure, StructureStart> start : starts) {
                    for (StructurePiece piece : start.getSecond().getPieces()) {
                        BoundingBox other = piece.getBoundingBox();
                        if (other.intersects(box.minX(), box.minZ(), box.maxX(), box.maxZ())) {
                            near.add((piece instanceof PoolElementStructurePiece pool ? pool.getElement().toString()
                                    : piece.getClass().getSimpleName()) + " x " + other.minX() + " to "
                                    + other.maxX() + " z " + other.minZ() + " to " + other.maxZ());
                        }
                    }
                }
                FolkholdWorld.LOGGER.info("Village holes measure: {} x {} to {}{} | pieces {}", place.getKey(),
                        box.minX(), box.maxX(), grid, near);
            }
        } finally {
            NoiseLevels.close(level);
            NoiseLevels.options(helper.getLevel().getServer(), options);
        }
        helper.succeed();
    }

    /** The counts of the scan of one village. */
    private static Map<String, Integer> scan(ServerLevel level, Structure village, ChunkPos startChunk) {
        Map<String, Integer> counts = new HashMap<>();
        StructureStart start = NoiseLevels.features(level, startChunk).getStartForStructure(village);
        if (start == null || !start.isValid()) {
            counts.put("no start", 1);
            return counts;
        }
        BoundingBox box = start.getBoundingBox().inflatedBy(MARGIN);
        Map<Long, ChunkAccess> chunks = new HashMap<>();
        List<BoundingBox> pieces = new ArrayList<>();
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                ChunkAccess chunk = NoiseLevels.features(level, new ChunkPos(cx, cz));
                chunks.put(ChunkPos.pack(cx, cz), chunk);
                for (StructureStart other : chunk.getAllStarts().values()) {
                    other.getPieces().forEach(piece -> pieces.add(piece.getBoundingBox()));
                }
                // The pieces of the structures that start out of the scan and reach into it.
                chunk.getAllReferences().forEach((structure, starts) -> starts.forEach(packed -> {
                    ChunkPos from = ChunkPos.unpack(packed);
                    if (from.x() < box.minX() >> 4 || from.x() > box.maxX() >> 4 || from.z() < box.minZ() >> 4
                            || from.z() > box.maxZ() >> 4) {
                        StructureStart other = NoiseLevels.starts(level, from).getStartForStructure(structure);
                        if (other != null) {
                            other.getPieces().forEach(piece -> pieces.add(piece.getBoundingBox()));
                        }
                    }
                }));
            }
        }
        // The boxes of the pieces out of the paths and the stairs of the streets: the box of the stairs of a street
        // covers its banks.
        List<BoundingBox> notPaths = start.getPieces().stream().filter(piece -> !(piece instanceof VillagePathPiece)
                && !(piece instanceof StreetStepsPiece))
                .map(StructurePiece::getBoundingBox).toList();
        counts.put("pieces", start.getPieces().size());
        counts.put("path pieces", (int) start.getPieces().stream().filter(VillagePathPiece.class::isInstance)
                .count());
        List<BoundingBox> streets = start.getPieces().stream()
                .filter(piece -> piece instanceof PoolElementStructurePiece pool
                        && pool.getElement().toString().contains("/street"))
                .map(StructurePiece::getBoundingBox).toList();
        int pathColumns = 0;
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                final int top = top(chunks, level, x, z);
                if (top == Integer.MIN_VALUE) {
                    continue;
                }
                BlockState state = block(chunks, x, top, z);
                BlockPos topPos = new BlockPos(x, top, z);
                if (isLoose(state) && pieces.stream().noneMatch(piece -> piece.isInside(topPos))) {
                    counts.merge("loose block", 1, Integer::sum);
                    sample(counts, "loose block", topPos + " " + state);
                }
                if (state.is(BlockTags.STAIRS) && isOnStreet(start, topPos)
                        && block(chunks, x, top - 1, z).getCollisionShape(chunks.get(ChunkPos.pack(x >> 4, z >> 4)),
                                topPos.below()).isEmpty()) {
                    counts.merge("stair in the air", 1, Integer::sum);
                    sample(counts, "stair in the air", topPos + " " + state + " in " + pieceNames(start, x, top, z));
                }
                if (state.getBlock() instanceof StairBlock && isOnStreet(start, topPos)) {
                    // A stair of a street is on the lower row and faces the higher row: the top of the column in
                    // front is at the level of the stair.
                    Direction facing = state.getValue(StairBlock.FACING);
                    int front = top(chunks, level, x + facing.getStepX(), z + facing.getStepZ());
                    if (front != Integer.MIN_VALUE && front < top) {
                        counts.merge("street stair with no higher row", 1, Integer::sum);
                        sample(counts, "street stair with no higher row", topPos + " " + state + " front " + front);
                    } else if (front != Integer.MIN_VALUE && front >= top + 2) {
                        counts.merge("street stair against a cliff", 1, Integer::sum);
                        sample(counts, "street stair against a cliff", topPos + " " + state + " front " + front);
                    }
                }
                if (state.is(Blocks.DIRT_PATH) && start.getBoundingBox().isInside(topPos)
                        && !isInAStreet(start, topPos)) {
                    // A dirt path out of the streets: for example on the side of a cliff, above the street.
                    counts.merge("path block out of the streets", 1, Integer::sum);
                    sample(counts, "path block out of the streets", topPos + " in " + pieceNames(start, x, top, z));
                }
                if (state.is(Blocks.COARSE_DIRT)
                        && ((isPath(chunks, level, x - 1, z) && isPath(chunks, level, x + 1, z))
                                || (isPath(chunks, level, x, z - 1) && isPath(chunks, level, x, z + 1)))) {
                    counts.merge("coarse dirt in a path", 1, Integer::sum);
                    sample(counts, "coarse dirt in a path", topPos + " in " + pieceNames(start, x, top, z));
                }
                if (!state.is(Blocks.DIRT_PATH) || start.getPieces().stream()
                        .noneMatch(piece -> piece.getBoundingBox().isInside(topPos))) {
                    continue;
                }
                pathColumns++;
                String band = endBand(streets, x, z);
                counts.merge("path columns " + band, 1, Integer::sum);
                for (Direction side : SIDES) {
                    int nx = x + side.getStepX();
                    int nz = z + side.getStepZ();
                    int neighbor = top(chunks, level, nx, nz);
                    if (neighbor == Integer.MIN_VALUE) {
                        continue;
                    }
                    BlockState next = block(chunks, nx, neighbor, nz);
                    if (next.is(Blocks.DIRT_PATH) || !next.getFluidState().isEmpty() || notPaths.stream()
                            .anyMatch(piece -> piece.isInside(nx, neighbor, nz))) {
                        continue;
                    }
                    if (!isTerrain(next) && !isWood(next)) {
                        // A light, a fence or another block on the ground: not the ground.
                        continue;
                    }
                    int step = neighbor - top;
                    if (step <= -2 || step >= 2) {
                        counts.merge("step " + band, 1, Integer::sum);
                        counts.merge("step " + causes(start, x, z), 1, Integer::sum);
                        counts.merge("step path off the noise " + Math.abs(top - noise(level, x, z)) / 2 * 2
                                + " side off the noise " + Math.abs(neighbor - noise(level, nx, nz)) / 2 * 2, 1,
                                Integer::sum);
                        sample(counts, "step " + band, "path " + new BlockPos(x, top, z) + " noise "
                                + noise(level, x, z)
                                + " side " + new BlockPos(nx, neighbor, nz) + " noise " + noise(level, nx, nz)
                                + " junctions " + junctionsNear(start, x, z) + " rigid " + rigidNear(start, x, z));
                    }
                    if (step <= -2) {
                        counts.merge("low step", 1, Integer::sum);
                        sample(counts, "low step", new BlockPos(nx, neighbor, nz) + " " + next + " below the path at "
                                + top + " in " + pieceNames(start, x, top, z));
                        if (isWood(next)) {
                            counts.merge("wood in a low step", 1, Integer::sum);
                        }
                    } else if (step >= 2) {
                        counts.merge("high step", 1, Integer::sum);
                        sample(counts, "high step", new BlockPos(nx, neighbor, nz) + " " + next + " above the path at "
                                + top + " in " + pieceNames(start, x, top, z));
                    } else if (step == -1) {
                        counts.merge("step of 1 down", 1, Integer::sum);
                    }
                    pastTheEdge(chunks, level, notPaths, counts, band, nx + side.getStepX(), nz + side.getStepZ(),
                            neighbor);
                }
            }
        }
        counts.put("path columns", pathColumns);
        foundations(chunks, start, counts);
        return counts;
    }

    /**
     * Counts a step past the edge of a street: the column at 2 blocks from a path column, 2 blocks or more lower or
     * higher than the column at 1 block ({@code side}). The count uses the same filters as the step next to the path.
     * The key {@code step past the edge} gives all these steps, and the keys with the band give their distance to the
     * nearest end of a street piece ({@link #endBand}).
     */
    private static void pastTheEdge(Map<Long, ChunkAccess> chunks, ServerLevel level, List<BoundingBox> notPaths,
            Map<String, Integer> counts, String band, int x, int z, int side) {
        int top = top(chunks, level, x, z);
        if (top == Integer.MIN_VALUE) {
            return;
        }
        BlockState state = block(chunks, x, top, z);
        if (state.is(Blocks.DIRT_PATH) || !state.getFluidState().isEmpty() || (!isTerrain(state) && !isWood(state))
                || notPaths.stream().anyMatch(piece -> piece.isInside(x, top, z))) {
            return;
        }
        int step = top - side;
        if (step <= -2 || step >= 2) {
            counts.merge("step past the edge", 1, Integer::sum);
            counts.merge("step past the edge " + band, 1, Integer::sum);
            sample(counts, "step past the edge", new BlockPos(x, top, z) + " " + state + " side at " + side);
        }
    }

    /**
     * The band of the distance from a column to the nearest end of a street piece: {@code at end} (2 blocks or less),
     * {@code near end} (3 to 5 blocks) or {@code mid} (6 blocks or more). The end of a piece is the short side of its
     * box, across the street.
     */
    private static String endBand(List<BoundingBox> streets, int x, int z) {
        int best = Integer.MAX_VALUE;
        for (BoundingBox box : streets) {
            boolean alongZ = box.getZSpan() >= box.getXSpan();
            for (int end : alongZ ? new int[] {box.minZ(), box.maxZ()} : new int[] {box.minX(), box.maxX()}) {
                int across = alongZ ? Math.max(0, Math.max(box.minX() - x, x - box.maxX()))
                        : Math.max(0, Math.max(box.minZ() - z, z - box.maxZ()));
                int along = Math.abs((alongZ ? z : x) - end);
                best = Math.min(best, Math.max(across, along));
            }
        }
        return best <= 2 ? "at end" : best <= 5 ? "near end" : "mid";
    }

    /** The Y of the top block of the noise terrain of a column, with no structure. */
    private static int noise(ServerLevel level, int x, int z) {
        return level.getChunkSource().getGenerator().getBaseHeight(x, z,
                Heightmap.Types.WORLD_SURFACE_WG, level,
                level.getChunkSource().randomState()) - 1;
    }

    /** The junctions of the pieces of a start at 6 blocks or less from a column: the position and the level. */
    private static List<String> junctionsNear(StructureStart start, int x, int z) {
        List<String> near = new ArrayList<>();
        for (StructurePiece piece : start.getPieces()) {
            if (piece instanceof PoolElementStructurePiece pool) {
                for (var junction : pool.getJunctions()) {
                    if (Math.abs(junction.getSourceX() - x) <= 6 && Math.abs(junction.getSourceZ() - z) <= 6) {
                        near.add(junction.getSourceX() + " " + junction.getSourceGroundY() + " "
                                + junction.getSourceZ() + " " + junction.getDestProjection());
                    }
                }
            }
        }
        return near;
    }

    /**
     * The pieces of a start that the beard reads as rigid boxes, at 6 blocks or less from a column: the rigid pool
     * pieces, the pieces with a terrain adjustment of their own ({@link PieceBeardifierModifier}) that is not
     * {@code none}, and the other pieces.
     */
    private static List<String> rigidNear(StructureStart start, int x, int z) {
        List<String> near = new ArrayList<>();
        for (StructurePiece piece : start.getPieces()) {
            BoundingBox box = piece.getBoundingBox();
            if (Math.max(0, Math.max(box.minX() - x, x - box.maxX())) > 6
                    || Math.max(0, Math.max(box.minZ() - z, z - box.maxZ())) > 6) {
                continue;
            }
            if (piece instanceof PieceBeardifierModifier modifier) {
                if (modifier.getTerrainAdjustment() != TerrainAdjustment.NONE) {
                    near.add(piece.getClass().getSimpleName() + " floor "
                            + (modifier.getBeardifierBox().minY() + modifier.getBeardifierGroundLevelDelta()) + " "
                            + modifier.getBeardifierBox());
                }
            } else if (piece instanceof PoolElementStructurePiece pool) {
                if (pool.getElement().getProjection() == StructureTemplatePool.Projection.RIGID) {
                    near.add(pool.getElement() + " floor " + (box.minY() + pool.getGroundLevelDelta()) + " " + box);
                }
            } else {
                near.add(piece.getClass().getSimpleName() + " floor " + box.minY() + " " + box);
            }
        }
        return near;
    }

    /**
     * The pieces near a path column: {@code building} for the box of a rigid building at 6 blocks or less, {@code arm}
     * for the box of a path from a gate, {@code junction} for a junction between 2 streets at 3 blocks or less.
     */
    private static String causes(StructureStart start, int x, int z) {
        boolean building = false;
        boolean arm = false;
        boolean junction = false;
        for (StructurePiece piece : start.getPieces()) {
            BoundingBox box = piece.getBoundingBox();
            int far = Math.max(Math.max(0, Math.max(box.minX() - x, x - box.maxX())),
                    Math.max(0, Math.max(box.minZ() - z, z - box.maxZ())));
            if (piece instanceof VillagePathPiece && far <= 1) {
                arm = true;
            }
            if (piece instanceof PoolElementStructurePiece pool) {
                boolean street = pool.getElement().toString().contains("/street");
                if (!street && far <= 6 && pool.getElement().getProjection()
                        == StructureTemplatePool.Projection.RIGID) {
                    building = true;
                }
                for (var link : pool.getJunctions()) {
                    if (street && link.getDestProjection()
                            == StructureTemplatePool.Projection.TERRAIN_MATCHING
                            && Math.max(Math.abs(link.getSourceX() - x), Math.abs(link.getSourceZ() - z)) <= 3) {
                        junction = true;
                    }
                }
            }
        }
        return "near [" + (building ? "building " : "") + (arm ? "arm " : "") + (junction ? "junction" : "") + "]";
    }

    /** The number of logged samples of each kind of artifact, for each village. */
    private static final int SAMPLES = 4;

    /** Logs a sample of an artifact: the first {@link #SAMPLES} of each kind. */
    private static void sample(Map<String, Integer> counts, String kind, String text) {
        if (counts.getOrDefault(kind, 0) <= SAMPLES) {
            FolkholdWorld.LOGGER.info("Village ground sample: {}: {}", kind, text);
        }
    }

    /** The kinds of the pieces of a start that contain a block. */
    private static List<String> pieceNames(StructureStart start, int x, int y, int z) {
        return start.getPieces().stream().filter(piece -> piece.getBoundingBox().isInside(x, y, z))
                .map(piece -> piece instanceof PoolElementStructurePiece pool
                        ? pool.getElement().toString() : piece.getClass().getSimpleName()).toList();
    }

    /**
     * Counts the height of the foundation under each corner of each building of a village: the blocks of dirt and of
     * cobblestone under the lowest layer of the piece, down to the first other block. The counts give the buildings
     * with a foundation of 4 blocks or more, of 8 or more, and the highest foundation.
     */
    private static void foundations(Map<Long, ChunkAccess> chunks, StructureStart start, Map<String, Integer> counts) {
        for (StructurePiece piece : start.getPieces()) {
            if (!(piece instanceof PoolElementStructurePiece pool)
                    || pool.getElement().toString().contains("/street")) {
                continue;
            }
            BoundingBox box = piece.getBoundingBox();
            int highest = 0;
            for (int[] corner : new int[][] {{box.minX(), box.minZ()}, {box.maxX(), box.minZ()},
                {box.minX(), box.maxZ()}, {box.maxX(), box.maxZ()}}) {
                ChunkAccess chunk = chunks.get(ChunkPos.pack(corner[0] >> 4, corner[1] >> 4));
                if (chunk == null) {
                    continue;
                }
                int depth = 0;
                for (int y = box.minY() - 1; y > box.minY() - 32; y--) {
                    BlockState below = chunk.getBlockState(new BlockPos(corner[0], y, corner[1]));
                    if (!below.is(Blocks.DIRT) && !below.is(Blocks.COBBLESTONE) && !below.is(Blocks.MOSSY_COBBLESTONE)
                            && !below.is(Blocks.COARSE_DIRT)) {
                        break;
                    }
                    depth++;
                }
                highest = Math.max(highest, depth);
            }
            if (highest >= 4) {
                counts.merge("building on a foundation of 4 or more", 1, Integer::sum);
            }
            if (highest >= 8) {
                counts.merge("building on a foundation of 8 or more", 1, Integer::sum);
                sample(counts, "building on a foundation of 8 or more", box + " " + pool.getElement() + " " + highest);
            }
            counts.merge("buildings", 1, Integer::sum);
            counts.merge("highest foundation", 0, Math::max);
            counts.put("highest foundation", Math.max(counts.get("highest foundation"), highest));
        }
    }

    /** True for a block of the ground: dirt, grass, sand, gravel, clay, mud or stone. */
    private static boolean isTerrain(BlockState state) {
        return state.is(BlockTags.SUBSTRATE_OVERWORLD) || state.is(BlockTags.SAND)
                || state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(Blocks.GRAVEL) || state.is(Blocks.CLAY) || state.is(BlockTags.TERRACOTTA);
    }

    /**
     * True for a block in the streets of a village and out of its buildings: in a path, a street piece or the stairs of
     * the streets, and in no other piece.
     */
    private static boolean isOnStreet(StructureStart start, BlockPos pos) {
        List<StructurePiece> in = start.getPieces().stream().filter(piece -> piece.getBoundingBox().isInside(pos))
                .toList();
        return !in.isEmpty() && in.stream().allMatch(piece -> piece instanceof VillagePathPiece
                || piece instanceof StreetStepsPiece
                || (piece instanceof PoolElementStructurePiece pool
                        && pool.getElement().toString().contains("/street")));
    }

    /**
     * True for a block in a piece of a village that can have a dirt path: a path, the stairs of the streets, or a
     * template piece (a street, a gate, the plaza, a tower). The pieces of the terrain ({@code TerrainPiece},
     * {@code GroundFillPiece}) do not count.
     */
    private static boolean isInAStreet(StructureStart start, BlockPos pos) {
        return start.getPieces().stream().filter(piece -> piece.getBoundingBox().isInside(pos))
                .anyMatch(piece -> piece instanceof VillagePathPiece
                        || piece instanceof StreetStepsPiece
                        || piece instanceof PoolElementStructurePiece);
    }

    /** True for a block of a building or a street: a stair, planks or a slab. */
    private static boolean isLoose(BlockState state) {
        return state.is(BlockTags.STAIRS) || state.is(BlockTags.PLANKS) || state.is(BlockTags.SLABS);
    }

    /** True when the top block of a column is a dirt path. */
    private static boolean isPath(Map<Long, ChunkAccess> chunks, ServerLevel level, int x, int z) {
        int top = top(chunks, level, x, z);
        return top != Integer.MIN_VALUE && block(chunks, x, top, z).is(Blocks.DIRT_PATH);
    }

    private static boolean isWood(BlockState state) {
        return state.is(BlockTags.WOODEN_STAIRS) || state.is(BlockTags.PLANKS) || state.is(BlockTags.WOODEN_SLABS);
    }

    /** The Y of the top block of a column that is not air and not a plant, or MIN_VALUE out of the chunks. */
    private static int top(Map<Long, ChunkAccess> chunks, ServerLevel level, int x, int z) {
        ChunkAccess chunk = chunks.get(ChunkPos.pack(x >> 4, z >> 4));
        if (chunk == null) {
            return Integer.MIN_VALUE;
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, (level.getMaxY() + 1) - 1, z);
        for (; pos.getY() > level.getMinY(); pos.move(Direction.DOWN)) {
            BlockState state = chunk.getBlockState(pos);
            if (!state.isAir() && (!state.getCollisionShape(chunk, pos).isEmpty() || !state.getFluidState().isEmpty())
                    && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS)) {
                return pos.getY();
            }
        }
        return Integer.MIN_VALUE;
    }

    private static BlockState block(Map<Long, ChunkAccess> chunks, int x, int y, int z) {
        return chunks.get(ChunkPos.pack(x >> 4, z >> 4)).getBlockState(new BlockPos(x, y, z));
    }
}
