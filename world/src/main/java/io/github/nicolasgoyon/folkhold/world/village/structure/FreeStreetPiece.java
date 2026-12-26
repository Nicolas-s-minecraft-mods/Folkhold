package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Facing;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.StreetSurface;
import io.github.nicolasgoyon.folkhold.world.registry.ModStructures;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.util.Mth;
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
 * The streets of a plan with a free outline in one chunk (see {@link StreetSurface}). The generation of the game does
 * not use this piece.
 *
 * <ul>
 *   <li>Each column of a street has a level: the Y of its top block. The piece clears the terrain above it, fills a hole
 *       under it with dirt and puts a block of path (see {@link VillagePathPiece}). Some blocks of path are gravel or
 *       coarse dirt.</li>
 *   <li>A column with a stair gets the stair of the style on its path, facing the higher column next to it.</li>
 *   <li>A lamp is a lantern on 2 blocks of the post of the style. It stands on the ground of its column, out of the
 *       street. A column with no solid ground near the level of the plan gets no lamp.</li>
 * </ul>
 *
 * <p>The piece does not change deep water and the blocks of the other pieces. It has no terrain adaptation.
 */
public final class FreeStreetPiece extends StructurePiece implements PieceBeardifierModifier {
    /** The search of the ground of a lamp goes this number of blocks above and below the level of the plan. */
    private static final int LAMP_SEARCH = 3;
    /** The values of a column in the save: X, Z, level and kind. */
    private static final int VALUES = 4;
    private static final int KIND_PATH = 0;
    private static final int KIND_LAMP = 1;
    /** The kind of a stair is this value plus the 2D value of its direction. */
    private static final int KIND_STAIR = 2;

    private final List<Column> columns;
    private final Materials materials;

    /**
     * The blocks of the streets of a style.
     *
     * @param stairs  the stair of a step
     * @param post    the block of a lamp post
     * @param lantern the light of a lamp
     */
    public record Materials(BlockState stairs, BlockState post, BlockState lantern) {
    }

    /**
     * A column of a street, or the column of a lamp.
     *
     * @param x     the X in the world
     * @param z     the Z in the world
     * @param level the Y of the top block of the ground
     * @param stair the direction of the stair, empty for no stair
     * @param lamp  true for the column of a lamp
     */
    public record Column(int x, int z, int level, Optional<Direction> stair, boolean lamp) {
        private int kind() {
            return lamp ? KIND_LAMP : stair.map(side -> KIND_STAIR + side.get2DDataValue()).orElse(KIND_PATH);
        }

        private static Column of(int x, int z, int level, int kind) {
            Optional<Direction> stair = kind < KIND_STAIR ? Optional.empty()
                    : Optional.of(Direction.from2DDataValue(kind - KIND_STAIR));
            return new Column(x, z, level, stair, kind == KIND_LAMP);
        }
    }

    /**
     * Makes a piece.
     *
     * @param columns   the columns, at least one
     * @param materials the blocks of the style
     */
    public FreeStreetPiece(List<Column> columns, Materials materials) {
        super(ModStructures.FREE_STREET.get(), 0, box(columns));
        this.columns = List.copyOf(columns);
        this.materials = materials;
    }

    /** Loads a piece. */
    public FreeStreetPiece(CompoundTag tag) {
        super(ModStructures.FREE_STREET.get(), tag);
        int[] values = tag.getIntArray("Columns").orElse(new int[0]);
        List<Column> loaded = new ArrayList<>();
        for (int i = 0; i + VALUES <= values.length; i += VALUES) {
            loaded.add(Column.of(values[i], values[i + 1], values[i + 2], values[i + 3]));
        }
        this.columns = List.copyOf(loaded);
        this.materials = new Materials(state(tag, "Stairs"), state(tag, "Post"), state(tag, "Lantern"));
    }

    /**
     * The pieces of the streets of a plan, one for each chunk with a street or a lamp.
     *
     * @param site      the site of the plan
     * @param surface   the surface of the streets
     * @param materials the blocks of the style
     * @return the pieces
     */
    public static List<FreeStreetPiece> of(VillageSiteGrid site, StreetSurface surface, Materials materials) {
        Map<Long, List<Column>> chunks = new TreeMap<>();
        for (int cell = 0; cell < site.grid().cells(); cell++) {
            if (surface.street(cell)) {
                // The height of a cell is the Y of the first free block above the ground.
                add(chunks, new Column(site.x(cell), site.z(cell), surface.height(cell) - 1,
                        surface.stair(cell).map(FreeStreetPiece::direction), false));
            }
        }
        for (int cell : surface.lamps()) {
            add(chunks, new Column(site.x(cell), site.z(cell), site.grid().height(cell) - 1, Optional.empty(), true));
        }
        return chunks.values().stream().map(columns -> new FreeStreetPiece(columns, materials)).toList();
    }

    private static void add(Map<Long, List<Column>> chunks, Column column) {
        chunks.computeIfAbsent(ChunkPos.pack(column.x() >> 4, column.z() >> 4), key -> new ArrayList<>()).add(column);
    }

    private static Direction direction(Facing side) {
        return switch (side) {
            case EAST -> Direction.EAST;
            case NORTH -> Direction.NORTH;
            case SOUTH -> Direction.SOUTH;
            case WEST -> Direction.WEST;
        };
    }

    private static BlockState state(CompoundTag tag, String name) {
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK, tag.getCompoundOrEmpty(name));
    }

    private static BoundingBox box(List<Column> columns) {
        return BoundingBox.encapsulatingPositions(columns.stream().<BlockPos>mapMulti((column, positions) -> {
            positions.accept(new BlockPos(column.x(), column.level() - VillagePathPiece.SEARCH, column.z()));
            positions.accept(new BlockPos(column.x(), column.level() + VillagePathPiece.SEARCH, column.z()));
        }).toList()).orElseThrow(() -> new IllegalArgumentException("A street needs at least one column"));
    }

    /** The columns of the piece. */
    public List<Column> columns() {
        return columns;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        int[] values = new int[columns.size() * VALUES];
        int next = 0;
        for (Column column : columns) {
            values[next++] = column.x();
            values[next++] = column.z();
            values[next++] = column.level();
            values[next++] = column.kind();
        }
        tag.putIntArray("Columns", values);
        tag.put("Stairs", NbtUtils.writeBlockState(materials.stairs()));
        tag.put("Post", NbtUtils.writeBlockState(materials.post()));
        tag.put("Lantern", NbtUtils.writeBlockState(materials.lantern()));
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
            RandomSource random, BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
        VillagePathPiece.PathBlocks blocks = VillagePathPiece.of(level);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        List<Column> inBox = columns.stream().filter(column -> column.x() >= box.minX() && column.x() <= box.maxX()
                && column.z() >= box.minZ() && column.z() <= box.maxZ()).toList();
        for (Column column : inBox) {
            if (!column.lamp()) {
                VillagePathPiece.placeRow(blocks, pos, column.x(), column.z(), column.level(), false, false);
                mix(blocks, pos.set(column.x(), column.level(), column.z()));
            }
        }
        for (Column column : inBox) {
            column.stair().ifPresent(side -> VillagePathPiece.placeStair(blocks, pos, column.x(), column.level(),
                    column.z(), materials.stairs(), side));
            if (column.lamp()) {
                placeLamp(level, pos, column);
            }
        }
    }

    /** Changes 10 % of the dirt paths to gravel and 10 % to coarse dirt. The position gives the block. */
    private static void mix(VillagePathPiece.PathBlocks blocks, BlockPos pos) {
        if (!blocks.get(pos).is(Blocks.DIRT_PATH)) {
            return;
        }
        int roll = Math.floorMod(Mth.murmurHash3Mixer(pos.getX() * 73_856_093 ^ pos.getZ() * 19_349_663), 10);
        if (roll < 2) {
            blocks.set(pos.immutable(), (roll == 0 ? Blocks.GRAVEL : Blocks.COARSE_DIRT).defaultBlockState());
        }
    }

    private void placeLamp(WorldGenLevel level, BlockPos.MutableBlockPos pos, Column column) {
        for (int ground = column.level() + LAMP_SEARCH; ground >= column.level() - LAMP_SEARCH; ground--) {
            BlockState state = level.getBlockState(pos.set(column.x(), ground, column.z()));
            if (state.isAir() || TerrainPiece.isPlant(state)) {
                continue;
            }
            if (TerrainPiece.isTerrain(state) && state.getFluidState().isEmpty() && ground < column.level() + LAMP_SEARCH) {
                set(level, pos.set(column.x(), ground + 1, column.z()), materials.post());
                set(level, pos.set(column.x(), ground + 2, column.z()), materials.post());
                set(level, pos.set(column.x(), ground + 3, column.z()), materials.lantern());
            }
            return;
        }
    }

    private static void set(WorldGenLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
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
