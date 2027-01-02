package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.core.sim.village.WallLayout;
import io.github.nicolasgoyon.folkhold.core.sim.village.WallLayout.Cell;
import io.github.nicolasgoyon.folkhold.world.registry.ModStructures;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.neoforged.neoforge.common.world.PieceBeardifierModifier;

/**
 * A piece with no blocks of its own that covers the lava at the surface inside a wall of a village. The noise of the
 * terrain does not show a lava lake: the world generation adds the lakes before the village pieces. Thus the plan can
 * put a free space or a street next to a lake.
 *
 * <ul>
 *   <li>The piece has the outline of the wall (see {@link WallLayout#contains}). It changes only the columns on the
 *       line of the palisade or inside it. The terrain outside the wall does not change.</li>
 *   <li>In each column, the surface is the highest block that is not air and not a plant (see
 *       {@link TerrainPiece#isPlant}), from the top of the box down. When the surface is lava, the lava under it goes
 *       too: {@link #MAX_DEPTH} blocks at most. The sources and the flowing lava get dirt. Thus no source stays to
 *       flow back. The top block of the fill is the surface block of the nearest dry terrain (see
 *       {@link #topBlock}).</li>
 *   <li>From the plan version {@link PlanVersion#OPEN_LAVA}: under a surface of terrain, the lava with air or a plant
 *       above it gets dirt too, in the {@link #OPEN_DEPTH} blocks under the surface. This is a lake under an
 *       overhang next to an open hole: a villager can walk from the hole into this lava. The top block of this fill
 *       is dirt.</li>
 *   <li>Water, a block of another piece, and lava under a block with no air between them do not change.</li>
 *   <li>The world generation places a lake from a chunk into this chunk and the next chunks to the east and to the
 *       south. Thus the piece also checks the {@link #REACH} blocks after the chunk on these 2 sides: it covers a lake
 *       of the chunk also when the next chunks have their pieces already.</li>
 *   <li>The piece has no terrain adaptation: it does not change the shape of the terrain.</li>
 * </ul>
 */
public final class LavaCoverPiece extends StructurePiece implements PieceBeardifierModifier {
    /** A column gets dirt in this number of lava blocks at most, from its surface down. */
    public static final int MAX_DEPTH = 8;
    /**
     * Under a surface of terrain, the piece covers the open lava in this number of blocks under the surface: a lava
     * block with air above it, under an overhang.
     */
    public static final int OPEN_DEPTH = 8;
    /** The search of the top block of the fill goes this number of blocks from the column, at most. */
    public static final int SEARCH = 16;
    /** The number of blocks after the chunk, to the east and to the south, that the piece also checks. */
    public static final int REACH = 16;
    /** The search of the top block checks the blocks from this number of blocks above the lava surface. */
    private static final int SEARCH_ABOVE = 2;
    /** The search of the top block checks the blocks down to this number of blocks under the lava surface. */
    private static final int SEARCH_BELOW = 1;

    /** The corners of the outline of the wall, clockwise. */
    private final List<Cell> corners;
    /** The outline of the wall, for the test of the columns. */
    private final WallLayout outline;
    /**
     * True if the piece also covers the open lava under a surface of terrain: from the plan version
     * {@link PlanVersion#OPEN_LAVA}.
     */
    private final boolean open;

    /**
     * Makes the piece of a wall.
     *
     * @param wall the layout of the wall
     * @param box  the box of the piece: in the box of the outline, from under the lowest ground to above the highest
     *             surface of the village in the wall
     */
    public LavaCoverPiece(WallLayout wall, BoundingBox box) {
        super(ModStructures.LAVA_COVER.get(), 0, box);
        this.corners = List.copyOf(wall.corners());
        this.outline = WallLayout.outline(corners);
        this.open = VillagePlanVersion.atLeast(PlanVersion.OPEN_LAVA);
    }

    /** Loads a piece. */
    public LavaCoverPiece(CompoundTag tag) {
        super(ModStructures.LAVA_COVER.get(), tag);
        int[] values = tag.getIntArray("Corners").orElse(new int[0]);
        List<Cell> cells = new ArrayList<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            cells.add(new Cell(values[i], values[i + 1]));
        }
        this.corners = List.copyOf(cells);
        this.outline = WallLayout.outline(corners);
        this.open = tag.getBooleanOr("Open", false);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        int[] values = new int[corners.size() * 2];
        for (int i = 0; i < corners.size(); i++) {
            values[2 * i] = corners.get(i).x();
            values[2 * i + 1] = corners.get(i).z();
        }
        tag.putIntArray("Corners", values);
        if (open) {
            tag.putBoolean("Open", true);
        }
    }

    /** True if the column (x, z) is on the line of the palisade or inside it. */
    public boolean covers(int x, int z) {
        return boundingBox.isInside(x, boundingBox.minY(), z) && outline.contains(x, z);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
            RandomSource random, BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
        cover(level, box, boundingBox, outline::contains, open);
    }

    /**
     * Covers the lava of the columns of an area (see the rules of the class).
     *
     * @param level  the level
     * @param box    the box of the chunk: the method also checks the {@link #REACH} blocks after it
     * @param area   the box of the area: no block out of it changes
     * @param inside true for a column (x, z) of the area
     * @param open   true to cover also the open lava under a surface of terrain
     */
    static void cover(WorldGenLevel level, BoundingBox box, BoundingBox area, BiPredicate<Integer, Integer> inside,
            boolean open) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int maxX = Math.min(box.maxX() + REACH, area.maxX());
        int maxZ = Math.min(box.maxZ() + REACH, area.maxZ());
        for (int x = Math.max(box.minX(), area.minX()); x <= maxX; x++) {
            for (int z = Math.max(box.minZ(), area.minZ()); z <= maxZ; z++) {
                if (inside.test(x, z)) {
                    coverColumn(level, pos, x, z, area, open);
                }
            }
        }
    }

    /**
     * Covers the lava of a column: the lava at its surface, or the open lava under a surface of terrain (see the rules
     * of the class).
     */
    private static void coverColumn(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, BoundingBox area,
            boolean open) {
        for (int y = area.maxY(); y >= area.minY(); y--) {
            BlockState state = level.getBlockState(pos.set(x, y, z));
            if (state.isAir() || TerrainPiece.isPlant(state)) {
                continue;
            }
            if (state.getFluidState().is(FluidTags.LAVA)) {
                fill(level, pos, x, y, z, area.minY(), topBlock(level, pos, x, y, z));
            } else if (open && TerrainPiece.isTerrain(state)) {
                coverUnder(level, pos, x, y, z, area.minY());
            }
            return;
        }
    }

    /**
     * Covers the open lava under the surface of terrain of a column at (x, surface, z): a lava block with air or a
     * plant above it, in the {@link #OPEN_DEPTH} blocks under the surface. The top block of the fill is dirt.
     */
    private static void coverUnder(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int surface, int z,
            int minY) {
        boolean open = false;
        for (int y = surface - 1; y >= surface - OPEN_DEPTH && y >= minY; y--) {
            BlockState state = level.getBlockState(pos.set(x, y, z));
            if (open && state.getFluidState().is(FluidTags.LAVA)) {
                fill(level, pos, x, y, z, minY, Blocks.DIRT.defaultBlockState());
                return;
            }
            open = state.isAir() || TerrainPiece.isPlant(state);
        }
    }

    /**
     * Puts dirt in the lava of a column from (x, y, z) down: {@link #MAX_DEPTH} blocks at most. The block at (x, y, z)
     * gets the top block.
     */
    private static void fill(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int y, int z, int minY,
            BlockState top) {
        int bottom = y;
        while (bottom > y - MAX_DEPTH && bottom > minY
                && level.getFluidState(pos.set(x, bottom - 1, z)).is(FluidTags.LAVA)) {
            bottom--;
        }
        for (int fill = bottom; fill < y; fill++) {
            level.setBlock(pos.set(x, fill, z), Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        level.setBlock(pos.set(x, y, z), top, Block.UPDATE_CLIENTS);
    }

    /**
     * The top block of the fill of a column with its lava surface at (x, y, z): the first surface block of soil or of
     * sand (see {@link TerrainPiece#isSoil}) near the column, with air or a plant above it. The search goes from the
     * nearest blocks to the farthest blocks ({@link #SEARCH} blocks at most), to the north, the east, the south and the
     * west, from {@link #SEARCH_ABOVE} blocks above the lava surface to {@link #SEARCH_BELOW} block under it. Dirt if
     * the search finds no block.
     */
    static BlockState topBlock(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int y, int z) {
        for (int distance = 1; distance <= SEARCH; distance++) {
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                int nx = x + direction.getStepX() * distance;
                int nz = z + direction.getStepZ() * distance;
                for (int ny = y + SEARCH_ABOVE; ny >= y - SEARCH_BELOW; ny--) {
                    BlockState state = level.getBlockState(pos.set(nx, ny, nz));
                    if (!TerrainPiece.isSoil(state) && !state.is(BlockTags.SAND)) {
                        continue;
                    }
                    BlockState above = level.getBlockState(pos.set(nx, ny + 1, nz));
                    if (above.isAir() || TerrainPiece.isPlant(above)) {
                        return state.getBlock().defaultBlockState();
                    }
                }
            }
        }
        return Blocks.DIRT.defaultBlockState();
    }

    /**
     * The piece of a wall.
     *
     * @param wall   the layout of the wall
     * @param pieces the pieces of the village in the wall and of the wall: the box of the piece goes from
     *               {@link #MAX_DEPTH} blocks under their lowest block to their highest block
     * @return the piece
     */
    static LavaCoverPiece of(WallLayout wall, List<? extends StructurePiece> pieces) {
        WallLayout.Box outline = wall.outline();
        int minY = pieces.stream().mapToInt(piece -> piece.getBoundingBox().minY()).min().orElse(0) - MAX_DEPTH;
        int maxY = pieces.stream().mapToInt(piece -> piece.getBoundingBox().maxY()).max().orElse(0);
        return new LavaCoverPiece(wall, new BoundingBox(outline.minX(), minY, outline.minZ(), outline.maxX(),
                Math.max(minY, maxY), outline.maxZ()));
    }

    @Override
    public BoundingBox getBeardifierBox() {
        return boundingBox;
    }

    @Override
    public TerrainAdjustment getTerrainAdjustment() {
        return TerrainAdjustment.NONE;
    }

    @Override
    public int getBeardifierGroundLevelDelta() {
        return 0;
    }

    /** The interface requires this method. The game reads {@link #getBeardifierGroundLevelDelta()}. */
    @Override
    @SuppressWarnings("removal")
    public int getGroundLevelDelta() {
        return getBeardifierGroundLevelDelta();
    }
}
