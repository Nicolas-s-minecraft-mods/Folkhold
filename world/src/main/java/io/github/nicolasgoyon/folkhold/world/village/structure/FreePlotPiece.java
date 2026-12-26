package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.world.registry.ModStructures;
import io.github.nicolasgoyon.folkhold.world.village.VillagePlots;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.neoforged.neoforge.common.world.PieceBeardifierModifier;

/**
 * A spare plot of a plan with a free outline: a terrace for a later building (see {@link VillagePlots.Area}). The
 * generation of the game does not use this piece.
 *
 * <p>The piece makes the ground flat at the floor of the plot. It clears the terrain above the floor, fills the space
 * under it and keeps the top block of the terrain. The growth of the village reads the plot from the piece, thus a
 * building of the builders needs no base.
 */
public final class FreePlotPiece extends StructurePiece implements PieceBeardifierModifier {
    private final VillagePlots.Area area;
    private final Direction facing;
    private final Identifier target;

    /**
     * Makes a piece.
     *
     * @param area   the area of the plot
     * @param facing the direction from the street to the plot
     * @param target the name of the connector of a building for this plot
     */
    public FreePlotPiece(VillagePlots.Area area, Direction facing, Identifier target) {
        super(ModStructures.FREE_PLOT.get(), 0, new BoundingBox(area.minX(), area.floor() - VillagePathPiece.SEARCH,
                area.minZ(), area.maxX(), area.floor() + VillagePathPiece.SEARCH, area.maxZ()));
        this.area = area;
        this.facing = facing;
        this.target = target;
    }

    /** Loads a piece. */
    public FreePlotPiece(CompoundTag tag) {
        super(ModStructures.FREE_PLOT.get(), tag);
        this.area = new VillagePlots.Area(boundingBox.minX(), boundingBox.minZ(), boundingBox.maxX(),
                boundingBox.maxZ(), tag.getIntOr("Floor", 0));
        this.facing = Direction.from2DDataValue(tag.getIntOr("Facing", 0));
        this.target = Identifier.parse(tag.getStringOr("Target", "minecraft:empty"));
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("Floor", area.floor());
        tag.putInt("Facing", facing.get2DDataValue());
        tag.putString("Target", target.toString());
    }

    /** The plot, with no building. */
    public VillagePlots.Plot plot() {
        return VillagePlots.Plot.free(area, facing, target);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
            RandomSource random, BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
        place(VillagePathPiece.of(level), box);
    }

    /**
     * Makes the ground flat in a box.
     *
     * @param blocks the blocks of the level, or a record of the changes of the builders
     * @param box    the box
     */
    public void place(VillagePathPiece.PathBlocks blocks, BoundingBox box) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = Math.max(box.minX(), area.minX()); x <= Math.min(box.maxX(), area.maxX()); x++) {
            for (int z = Math.max(box.minZ(), area.minZ()); z <= Math.min(box.maxZ(), area.maxZ()); z++) {
                VillagePathPiece.placeRow(blocks, pos, x, z, area.floor() - 1, true, false);
            }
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
