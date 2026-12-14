package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.world.registry.ModStructures;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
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
 *       a template is a part of its design.</li>
 *   <li>The piece has no terrain adaptation: it does not change the shape of the terrain.</li>
 * </ul>
 */
public final class HoleFillPiece extends StructurePiece implements PieceBeardifierModifier {
    /** The band around the box of the template, in blocks: the range of the strong part of the terrain adaptation. */
    public static final int MARGIN = 5;

    /** The Y of the top block of the ground. */
    private final int ground;
    /** The boxes of the templates in the box of the piece: their columns do not change. */
    private final List<BoundingBox> kept;

    /**
     * Makes the piece of a template.
     *
     * @param template  the template piece
     * @param templates the template pieces of the village: the piece keeps the columns of their boxes
     */
    public HoleFillPiece(PoolElementStructurePiece template, List<? extends StructurePiece> templates) {
        this(template.getBoundingBox(), template.getBoundingBox().minY() + template.getGroundLevelDelta() - 1,
                templates.stream().map(StructurePiece::getBoundingBox).toList());
    }

    /**
     * Makes a piece.
     *
     * @param template the box of the template
     * @param ground   the Y of the top block of the ground
     * @param boxes    the boxes of the templates of the village: the piece keeps their columns
     */
    public HoleFillPiece(BoundingBox template, int ground, List<BoundingBox> boxes) {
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
    }

    /** Loads a piece. */
    public HoleFillPiece(CompoundTag tag) {
        super(ModStructures.HOLE_FILL.get(), tag);
        this.ground = tag.getInt("Ground");
        List<BoundingBox> boxes = new ArrayList<>();
        for (Tag entry : tag.getList("Kept", Tag.TAG_INT_ARRAY)) {
            int[] values = ((IntArrayTag) entry).getAsIntArray();
            if (values.length == 6) {
                boxes.add(new BoundingBox(values[0], values[1], values[2], values[3], values[4], values[5]));
            }
        }
        this.kept = List.copyOf(boxes);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("Ground", ground);
        ListTag list = new ListTag();
        for (BoundingBox box : kept) {
            list.add(new IntArrayTag(new int[] {box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(),
                box.maxZ()}));
        }
        tag.put("Kept", list);
    }

    /** The Y of the top block of the ground. */
    public int ground() {
        return ground;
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
    public int getGroundLevelDelta() {
        return 0;
    }
}
