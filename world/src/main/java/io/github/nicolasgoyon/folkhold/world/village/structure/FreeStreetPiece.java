package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Entry;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Facing;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.FreePlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.StreetSurface;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.WallSurface;
import io.github.nicolasgoyon.folkhold.world.registry.ModStructures;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.neoforged.neoforge.common.world.PieceBeardifierModifier;

/**
 * The streets of a plan with a free outline in one chunk (see {@link StreetSurface}).
 *
 * <ul>
 *   <li>Each column of a street has a level: the Y of its top block. The piece clears the terrain above it, fills a
 *       hole under it with dirt and puts a block of path (see {@link VillagePathPiece}). Some blocks of path are gravel
 *       or coarse dirt.</li>
 *   <li>A column with a stair gets the stair of the style on its path, facing the higher column next to it.</li>
 *   <li>A lamp is a lantern on 2 blocks of the post of the style. It stands on the ground of its column, out of the
 *       street. A column with no solid ground near the level of the plan gets no lamp.</li>
 *   <li>A cut is a column next to a building with high ground. The piece clears the terrain above its level and keeps
 *       the top block of the terrain. The ground of a tower has the same use: it is flat.</li>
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
    private static final int KIND_CUT = 6;
    private static final int KIND_DECK = 7;
    /** A post goes under a deck on each square of this number of blocks. */
    private static final int POST_SPACING = 4;

    private final List<Column> columns;
    private final Materials materials;

    /**
     * The blocks of the streets of a style.
     *
     * @param stairs  the stair of a step
     * @param post    the block of a lamp post
     * @param lantern the light of a lamp
     * @param decks   the blocks of the streets on stilts, empty for a village with no such street
     */
    public record Materials(BlockState stairs, BlockState post, BlockState lantern, Optional<PierBlocks> decks) {
        /** The blocks of a village with no street on stilts. */
        public Materials(BlockState stairs, BlockState post, BlockState lantern) {
            this(stairs, post, lantern, Optional.empty());
        }

        /** Reads the blocks of a piece. */
        static Materials load(CompoundTag tag) {
            return new Materials(state(tag, "Stairs"), state(tag, "Post"), state(tag, "Lantern"),
                    tag.getCompound("Decks").map(decks -> PierBlocks.load(BuiltInRegistries.BLOCK, decks)));
        }

        /** Writes the blocks of a piece. */
        void save(CompoundTag tag) {
            tag.put("Stairs", NbtUtils.writeBlockState(stairs));
            tag.put("Post", NbtUtils.writeBlockState(post));
            tag.put("Lantern", NbtUtils.writeBlockState(lantern));
            decks.ifPresent(blocks -> tag.put("Decks", blocks.save()));
        }
    }

    /** The use of a column. */
    public enum Use {
        /** A street, or the path of a door. */
        PATH,
        /** A street, or the path of a door, on stilts over the water. */
        DECK,
        /** A lamp next to a street. */
        LAMP,
        /** The end of the high ground next to a building, or the flat ground of a tower. */
        CUT
    }

    /**
     * A column of the ground of the village.
     *
     * @param x     the X in the world
     * @param z     the Z in the world
     * @param level the Y of the top block of the ground
     * @param stair the direction of the stair, empty for no stair
     * @param use   the use of the column
     */
    public record Column(int x, int z, int level, Optional<Direction> stair, Use use) {
        /** True for the column of a lamp. */
        public boolean lamp() {
            return use == Use.LAMP;
        }

        /** True for a column next to a building with high ground. */
        public boolean cut() {
            return use == Use.CUT;
        }

        private int kind() {
            return switch (use) {
                case LAMP -> KIND_LAMP;
                case CUT -> KIND_CUT;
                case DECK -> KIND_DECK;
                case PATH -> stair.map(side -> KIND_STAIR + side.get2DDataValue()).orElse(KIND_PATH);
            };
        }

        private static Column of(int x, int z, int level, int kind) {
            return switch (kind) {
                case KIND_PATH -> new Column(x, z, level, Optional.empty(), Use.PATH);
                case KIND_LAMP -> new Column(x, z, level, Optional.empty(), Use.LAMP);
                case KIND_CUT -> new Column(x, z, level, Optional.empty(), Use.CUT);
                case KIND_DECK -> new Column(x, z, level, Optional.empty(), Use.DECK);
                default -> new Column(x, z, level, Optional.of(Direction.from2DDataValue(kind - KIND_STAIR)), Use.PATH);
            };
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
        this.materials = Materials.load(tag);
    }

    /**
     * The pieces of the streets of a plan, one for each chunk with a column.
     *
     * @param site      the site of the plan
     * @param plan      the plan
     * @param surface   the surface of the streets
     * @param entries   the ways from the doors of the buildings to the streets
     * @param walls     the walls: the ground in front of their gates is a path, and the ground of their towers is flat
     * @param materials the blocks of the style
     * @return the pieces
     */
    public static List<FreeStreetPiece> of(VillageSiteGrid site, FreePlan plan, StreetSurface surface,
            List<Entry> entries, List<WallSurface> walls, Materials materials) {
        int size = site.grid().size();
        // The height of a cell is the Y of the first free block above the ground.
        Map<Integer, Column> columns = new TreeMap<>();
        // The piece of the bridge gives its deck.
        Set<Integer> deck = plan.ground().bridge().map(bridge -> Set.copyOf(bridge.cells(size))).orElse(Set.of());
        for (int cell = 0; cell < site.grid().cells(); cell++) {
            // The piece of the plaza gives its ground.
            if (surface.street(cell) && !deck.contains(cell)
                    && !plan.ground().plaza().contains(cell % size, cell / size)) {
                columns.put(cell, new Column(site.x(cell), site.z(cell), surface.height(cell) - 1,
                        site.grid().stilts(cell) ? Optional.empty()
                                : surface.stair(cell).map(FreeStreetPiece::direction),
                        site.grid().stilts(cell) ? Use.DECK : Use.PATH));
            }
        }
        for (Entry entry : entries) {
            for (int cell : entry.path()) {
                columns.putIfAbsent(cell, column(site, cell, entry.height(),
                        site.grid().stilts(cell) ? Use.DECK : Use.PATH));
            }
        }
        for (WallSurface wall : walls) {
            wall.fronts().forEach((cell, height) -> columns.putIfAbsent(cell, column(site, cell, height, Use.PATH)));
        }
        walls.stream().flatMap(wall -> wall.towers().stream()).forEach(tower -> tower.cells(site.grid()).forEach(
                cell -> columns.putIfAbsent(cell, column(site, cell, tower.height(), Use.CUT))));
        SortedMap<Integer, Integer> cuts = plan.cuts(entries);
        cuts.forEach((cell, height) -> columns.putIfAbsent(cell, column(site, cell, height, Use.CUT)));
        Map<Long, List<Column>> chunks = new TreeMap<>();
        columns.values().forEach(column -> add(chunks, column));
        for (int cell : surface.lamps()) {
            // A lamp does not stand on the path of a door.
            if (!columns.containsKey(cell) || cuts.containsKey(cell)) {
                add(chunks, column(site, cell, cuts.getOrDefault(cell, site.grid().height(cell)), Use.LAMP));
            }
        }
        return chunks.values().stream().map(list -> new FreeStreetPiece(list, materials)).toList();
    }

    private static Column column(VillageSiteGrid site, int cell, int height, Use use) {
        return new Column(site.x(cell), site.z(cell), height - 1, Optional.empty(), use);
    }

    private static void add(Map<Long, List<Column>> chunks, Column column) {
        chunks.computeIfAbsent(ChunkPos.pack(column.x() >> 4, column.z() >> 4), key -> new ArrayList<>()).add(column);
    }

    /** The direction of a side of the grid. */
    static Direction direction(Facing side) {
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

    /** The positions of the columns of the streets and of the paths, at the Y 0. */
    public List<BlockPos> streetColumns() {
        return columns.stream().filter(column -> (column.use() == Use.PATH || column.use() == Use.DECK))
                .map(column -> new BlockPos(column.x(), 0, column.z())).toList();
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
        materials.save(tag);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
            RandomSource random, BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
        place(VillagePathPiece.of(level), box);
    }

    /**
     * Puts the blocks of the piece in a box (see the rules of the class).
     *
     * @param blocks the blocks of the level, or a record of the changes of the builders
     * @param box    the box
     */
    public void place(VillagePathPiece.PathBlocks blocks, BoundingBox box) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        List<Column> inBox = columns.stream().filter(column -> column.x() >= box.minX() && column.x() <= box.maxX()
                && column.z() >= box.minZ() && column.z() <= box.maxZ()).toList();
        for (Column column : inBox) {
            if (column.use() == Use.DECK) {
                placeDeck(blocks, column);
            } else if (!column.lamp()) {
                VillagePathPiece.placeRow(blocks, pos, column.x(), column.z(), column.level(), column.cut(), false);
                if (!column.cut()) {
                    mix(blocks, pos.set(column.x(), column.level(), column.z()));
                }
            }
        }
        for (Column column : inBox) {
            column.stair().ifPresent(side -> VillagePathPiece.placeStair(blocks, pos, column.x(), column.level(),
                    column.z(), materials.stairs(), side));
            if (column.lamp()) {
                placeLamp(blocks, pos, column);
            }
        }
    }

    /** Puts a block of the deck, with no plant and no terrain above it, and a post under some of the blocks. */
    private void placeDeck(VillagePathPiece.PathBlocks blocks, Column column) {
        PierBlocks wood = materials.decks().orElseThrow();
        blocks.set(new BlockPos(column.x(), column.level(), column.z()), wood.deck());
        for (int y = column.level() + 1; y <= column.level() + Decks.HEADROOM + 1; y++) {
            BlockPos above = new BlockPos(column.x(), y, column.z());
            BlockState state = blocks.get(above);
            if (TerrainPiece.isPlant(state) || TerrainPiece.isTerrain(state)) {
                blocks.set(above, Blocks.AIR.defaultBlockState());
            }
        }
        if (Math.floorMod(column.x(), POST_SPACING) == 0 && Math.floorMod(column.z(), POST_SPACING) == 0) {
            pile(blocks, column, column.level() - 1, wood.post());
        }
    }

    /** Puts a post from a level down to the floor of the water. */
    private static void pile(VillagePathPiece.PathBlocks blocks, Column column, int top, BlockState post) {
        for (int y = top; y > top - Decks.MAX_DEPTH; y--) {
            BlockPos pos = new BlockPos(column.x(), y, column.z());
            BlockState state = blocks.get(pos);
            if (!state.isAir() && state.getFluidState().isEmpty() && !TerrainPiece.isPlant(state)) {
                return;
            }
            blocks.set(pos, post);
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

    private void placeLamp(VillagePathPiece.PathBlocks blocks, BlockPos.MutableBlockPos pos, Column column) {
        for (int ground = column.level() + LAMP_SEARCH; ground >= column.level() - LAMP_SEARCH; ground--) {
            BlockState state = blocks.get(pos.set(column.x(), ground, column.z()));
            if (state.isAir() || TerrainPiece.isPlant(state)) {
                continue;
            }
            if (materials.decks().isPresent() && !state.getFluidState().isEmpty()) {
                pile(blocks, column, column.level(), materials.decks().get().post());
                blocks.set(new BlockPos(column.x(), column.level() + 1, column.z()), materials.post());
                blocks.set(new BlockPos(column.x(), column.level() + 2, column.z()), materials.lantern());
                return;
            }
            if (TerrainPiece.isTerrain(state) && state.getFluidState().isEmpty()
                    && ground < column.level() + LAMP_SEARCH) {
                blocks.set(pos.set(column.x(), ground + 1, column.z()).immutable(), materials.post());
                blocks.set(pos.set(column.x(), ground + 2, column.z()).immutable(), materials.post());
                blocks.set(pos.set(column.x(), ground + 3, column.z()).immutable(), materials.lantern());
            }
            return;
        }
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
