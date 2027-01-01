package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.world.registry.ModStructures;
import io.github.nicolasgoyon.folkhold.world.village.VillageClearing;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.world.PieceBeardifierModifier;

/**
 * A piece with no blocks of its own that fills the open holes near a template piece of a village: a building, a street
 * or the plaza. The terrain adaptation of the village ({@code beard_thin}) removes the terrain above the ground of a
 * template near it. Under this terrain, a cave can be. The removal then opens the cave to the sky, for example
 * between a low building and the flat terrain of the wall. A villager walks into such a hole and does not find the way
 * out.
 *
 * <ul>
 *   <li>The box of the piece is the box of the template, with a band of {@link #MARGIN} blocks around it. The ground is
 *       the Y of the top block of the terrain at the template: the lowest layer of its box plus its ground level delta,
 *       minus 1.</li>
 *   <li>In each column of the band, an open hole under the ground gets the ground block (see
 *       {@link GroundFillPiece#fillHole}): the air from the ground down to a floor of terrain that is 2 blocks or more
 *       under the ground.</li>
 *   <li>The columns in the box of a template (the template of the piece or another template) do not change: the air of
 *       a template is a part of its design. From the plan version {@link PlanVersion#PATH_COLUMNS}, the columns of a
 *       path (see {@link VillagePathPiece}) also do not change: the path fills the holes under its rows itself.</li>
 *   <li>From the plan version {@link PlanVersion#HIGH_GROUND}, the piece of a building also cuts the high terrain
 *       next to it (see {@link #cutColumn}). A slope next to a low building can be at the height of its roof. A
 *       villager then walks or falls onto the eave, and the path finder gives no path off it. In the band of
 *       {@link #CUT_MARGIN} blocks around the box, the top of the terrain goes up 1 block at most for each block
 *       away from the box. Before the plan version {@link PlanVersion#HOUSE_HOLE_FILL}, only a building with a roof
 *       cuts (see {@link #ROOF_HEIGHT}). From this version, each building cuts: a bank in front of a low building,
 *       for example a field, also stops the villagers. The piece of a street does not cut: its box has no roof. The
 *       columns of the boxes of the other pieces (the palisade, the paths, the steps) do not change.</li>
 *   <li>The village makes the piece before the ramp profile of the streets moves the houses up or down (see
 *       {@link StreetRamps#moveHouses}). From the plan version {@link PlanVersion#HOUSE_HOLE_FILL}, the piece then
 *       gets the ground of its template where it stands (see {@link #follow}). Else the fill and the cut start from
 *       the ground before the move: a house that goes 1 block down can then have a bank of 2 blocks in front of
 *       its door.</li>
 *   <li>The piece has no terrain adaptation: it does not change the shape of the terrain.</li>
 * </ul>
 */
public final class HoleFillPiece extends StructurePiece implements PieceBeardifierModifier {
    /** The band around the box of the template, in blocks: the range of the strong part of the terrain adaptation. */
    public static final int MARGIN = 5;
    /** The band around the box of a building where the high terrain goes (see {@link #cutColumn}), in blocks. */
    public static final int CUT_MARGIN = 2;
    /**
     * A template with a box this number of blocks higher than its ground, or more, has a roof: it cuts before the plan
     * version {@link PlanVersion#HOUSE_HOLE_FILL}.
     */
    public static final int ROOF_HEIGHT = 3;
    /** The cut checks this number of blocks above the highest allowed top of the terrain. */
    public static final int MAX_CUT = 24;

    /** The Y of the top block of the ground. */
    private final int ground;
    /** The boxes of the templates in the box of the piece: their columns do not change. */
    private final List<BoundingBox> kept;
    /** True if the piece cuts the high terrain next to its building (see {@link #cutColumn}). */
    private final boolean cut;
    /** The boxes of the other pieces in the band of the cut: the cut does not change their columns. */
    private final List<BoundingBox> solid;

    /**
     * Makes the piece of a template.
     *
     * @param template  the template piece
     * @param templates the template pieces of the village: the piece keeps the columns of their boxes
     */
    public HoleFillPiece(PoolElementStructurePiece template, List<? extends StructurePiece> templates) {
        this(template, templates, List.of());
    }

    /**
     * Makes the piece of a template, with the boxes of the other pieces of the village for the cut of the high terrain.
     *
     * @param template  the template piece
     * @param templates the template pieces of the village, and the paths from the plan version
     *                  {@link PlanVersion#PATH_COLUMNS}: the piece keeps the columns of their boxes
     * @param others    the boxes of the other pieces of the village (the palisade, the paths, the steps): the cut
     *                  keeps their columns
     */
    public HoleFillPiece(PoolElementStructurePiece template, List<? extends StructurePiece> templates,
            List<BoundingBox> others) {
        this(template.getBoundingBox(), template.getBoundingBox().minY() + template.getGroundLevelDelta() - 1,
                templates.stream().map(StructurePiece::getBoundingBox).toList(), others,
                !VillageWall.isStreet(template));
    }

    /**
     * Makes a piece.
     *
     * @param template the box of the template
     * @param ground   the Y of the top block of the ground
     * @param boxes    the boxes of the templates of the village: the piece keeps their columns
     */
    public HoleFillPiece(BoundingBox template, int ground, List<BoundingBox> boxes) {
        this(template, ground, boxes, List.of(), true);
    }

    /**
     * Makes a piece. The piece cuts the high terrain next to a building with a roof, from the plan version
     * {@link PlanVersion#HIGH_GROUND}.
     *
     * @param template the box of the template
     * @param ground   the Y of the top block of the ground
     * @param boxes    the boxes of the templates of the village: the piece keeps their columns
     * @param others   the boxes of the other pieces of the village: the cut keeps their columns
     * @param building true for a building, false for a street
     */
    private HoleFillPiece(BoundingBox template, int ground, List<BoundingBox> boxes, List<BoundingBox> others,
            boolean building) {
        super(ModStructures.HOLE_FILL.get(), 0, new BoundingBox(template.minX() - MARGIN,
                ground - GroundFillPiece.MAX_HOLE, template.minZ() - MARGIN, template.maxX() + MARGIN, ground,
                template.maxZ() + MARGIN));
        this.ground = ground;
        List<BoundingBox> near = new ArrayList<>();
        for (BoundingBox box : boxes) {
            if (box.maxX() >= boundingBox.minX() && box.minX() <= boundingBox.maxX()
                    && box.maxZ() >= boundingBox.minZ() && box.minZ() <= boundingBox.maxZ()) {
                near.add(box);
            }
        }
        near.add(template);
        this.kept = List.copyOf(near);
        this.cut = building && VillagePlanVersion.atLeast(PlanVersion.HIGH_GROUND)
                && (template.maxY() - ground >= ROOF_HEIGHT
                        || VillagePlanVersion.atLeast(PlanVersion.HOUSE_HOLE_FILL));
        List<BoundingBox> nearOthers = new ArrayList<>();
        for (BoundingBox box : others) {
            if (box.maxX() >= template.minX() - CUT_MARGIN && box.minX() <= template.maxX() + CUT_MARGIN
                    && box.maxZ() >= template.minZ() - CUT_MARGIN && box.minZ() <= template.maxZ() + CUT_MARGIN) {
                nearOthers.add(box);
            }
        }
        this.solid = cut ? List.copyOf(nearOthers) : List.of();
    }

    /** Makes a copy of a piece with another ground. */
    private HoleFillPiece(HoleFillPiece piece, int ground) {
        super(ModStructures.HOLE_FILL.get(), 0, new BoundingBox(piece.boundingBox.minX(),
                ground - GroundFillPiece.MAX_HOLE, piece.boundingBox.minZ(), piece.boundingBox.maxX(), ground,
                piece.boundingBox.maxZ()));
        this.ground = ground;
        this.kept = piece.kept;
        this.cut = piece.cut;
        this.solid = piece.solid;
    }

    /** Loads a piece. */
    public HoleFillPiece(CompoundTag tag) {
        super(ModStructures.HOLE_FILL.get(), tag);
        this.ground = tag.getIntOr("Ground", 0);
        List<BoundingBox> boxes = new ArrayList<>();
        for (Tag entry : tag.getListOrEmpty("Kept")) {
            int[] values = ((IntArrayTag) entry).getAsIntArray();
            if (values.length == 6) {
                boxes.add(new BoundingBox(values[0], values[1], values[2], values[3], values[4], values[5]));
            }
        }
        this.kept = List.copyOf(boxes);
        this.cut = tag.getBooleanOr("Cut", false);
        this.solid = readBoxes(tag.getListOrEmpty("Solid"));
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("Ground", ground);
        tag.put("Kept", writeBoxes(kept));
        if (cut) {
            tag.putBoolean("Cut", true);
            tag.put("Solid", writeBoxes(solid));
        }
    }

    private static ListTag writeBoxes(List<BoundingBox> boxes) {
        ListTag list = new ListTag();
        for (BoundingBox box : boxes) {
            list.add(new IntArrayTag(new int[] {box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(),
                box.maxZ()}));
        }
        return list;
    }

    private static List<BoundingBox> readBoxes(ListTag list) {
        List<BoundingBox> boxes = new ArrayList<>();
        for (Tag entry : list) {
            int[] values = ((IntArrayTag) entry).getAsIntArray();
            if (values.length == 6) {
                boxes.add(new BoundingBox(values[0], values[1], values[2], values[3], values[4], values[5]));
            }
        }
        return List.copyOf(boxes);
    }

    /** True if the piece cuts the high terrain next to its building (see {@link #cutColumn}). */
    public boolean cuts() {
        return cut;
    }

    /** The Y of the top block of the ground. */
    public int ground() {
        return ground;
    }

    /**
     * True if the piece is the piece of a template: the box of the piece is the box of the template with the band of
     * {@link #MARGIN} blocks around it, on the horizontal plane.
     *
     * @param template the template piece
     * @return true for the piece of the template
     */
    public boolean isFor(StructurePiece template) {
        BoundingBox box = template.getBoundingBox();
        return box.minX() - MARGIN == boundingBox.minX() && box.maxX() + MARGIN == boundingBox.maxX()
                && box.minZ() - MARGIN == boundingBox.minZ() && box.maxZ() + MARGIN == boundingBox.maxZ();
    }

    /**
     * The piece at the ground of its template after a move of the template up or down (see {@link #isFor}). The fill
     * and the cut then start from the ground of the template where it stands.
     *
     * @param template the template piece, at its last position
     * @return this piece if its ground is the ground of the template, else a copy with the ground of the template
     */
    public HoleFillPiece follow(PoolElementStructurePiece template) {
        int at = template.getBoundingBox().minY() + template.getGroundLevelDelta() - 1;
        return at == ground ? this : new HoleFillPiece(this, at);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
            RandomSource random, BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = Math.max(box.minX(), boundingBox.minX()); x <= Math.min(box.maxX(), boundingBox.maxX()); x++) {
            for (int z = Math.max(box.minZ(), boundingBox.minZ()); z <= Math.min(box.maxZ(), boundingBox.maxZ());
                    z++) {
                if (!isKept(x, z)) {
                    GroundFillPiece.fillHole(level, pos, x, z, ground);
                }
            }
        }
        if (cut) {
            cutBand(level, pos, box);
        }
    }

    /** Cuts the high terrain in the band of {@link #CUT_MARGIN} blocks around the box of the building. */
    private void cutBand(WorldGenLevel level, BlockPos.MutableBlockPos pos, BoundingBox box) {
        int minX = boundingBox.minX() + MARGIN;
        int maxX = boundingBox.maxX() - MARGIN;
        int minZ = boundingBox.minZ() + MARGIN;
        int maxZ = boundingBox.maxZ() - MARGIN;
        for (int x = Math.max(box.minX(), minX - CUT_MARGIN); x <= Math.min(box.maxX(), maxX + CUT_MARGIN); x++) {
            for (int z = Math.max(box.minZ(), minZ - CUT_MARGIN); z <= Math.min(box.maxZ(), maxZ + CUT_MARGIN);
                    z++) {
                int away = Math.max(Math.max(minX - x, x - maxX), Math.max(minZ - z, z - maxZ));
                if (away > 0 && !isKept(x, z) && !isSolid(x, z)) {
                    cutColumn(level, pos, x, z, ground + away);
                }
            }
        }
    }

    /**
     * Cuts the high terrain of a column: when terrain is above a highest top, the blocks above this top go. These
     * blocks are the terrain (see {@link TerrainPiece#isTerrain}), the ores, the plants, the leaves and the logs of the
     * trees. A column with no terrain above the top does not change. Another block (a
     * block of a piece, water) in the column, or terrain higher than the check, keeps the column as it is. When the
     * top of the terrain was a block of soil and the new top is dirt, the new top gets the soil block.
     *
     * @param level level
     * @param pos   a position to use for the reads
     * @param x     the X of the column
     * @param z     the Z of the column
     * @param top   the highest Y of the top block of the terrain
     */
    static void cutColumn(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, int top) {
        BlockState surface = null;
        boolean high = false;
        for (int y = top + MAX_CUT + 1; y > top; y--) {
            BlockState state = level.getBlockState(pos.set(x, y, z));
            if (state.isAir()) {
                continue;
            }
            if (!isCut(state)) {
                return;
            }
            if (y == top + MAX_CUT + 1) {
                return;
            }
            if (TerrainPiece.isTerrain(state) || state.is(Tags.Blocks.ORES)) {
                high = true;
                if (surface == null) {
                    surface = state;
                }
            }
        }
        if (!high) {
            return;
        }
        for (int y = top + MAX_CUT; y > top; y--) {
            if (!level.getBlockState(pos.set(x, y, z)).isAir()) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        int y = top;
        while (y > top - GroundFillPiece.MAX_HOLE && level.getBlockState(pos.set(x, y, z)).isAir()) {
            y--;
        }
        if (surface != null && TerrainPiece.isSoil(surface) && !surface.is(Blocks.DIRT)
                && level.getBlockState(pos.set(x, y, z)).is(Blocks.DIRT)) {
            level.setBlock(pos, surface.getBlock().defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** True for a block that the cut removes: terrain, an ore, a plant, leaves, a log or a giant mushroom. */
    private static boolean isCut(BlockState state) {
        return TerrainPiece.isTerrain(state) || state.is(Tags.Blocks.ORES) || TerrainPiece.isPlant(state)
                || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || VillageClearing.isMushroom(state);
    }

    /** True if a column is in the box of another piece of the village. */
    private boolean isSolid(int x, int z) {
        for (BoundingBox box : solid) {
            if (x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ()) {
                return true;
            }
        }
        return false;
    }

    /** True if a column is in the box of a template. */
    private boolean isKept(int x, int z) {
        for (BoundingBox box : kept) {
            if (x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ()) {
                return true;
            }
        }
        return false;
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
