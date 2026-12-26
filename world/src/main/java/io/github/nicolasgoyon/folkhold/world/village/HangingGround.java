package io.github.nicolasgoyon.folkhold.world.village;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Holds the natural ground that hangs in a village: sand, red sand and gravel with no support below.
 *
 * <p>The generation of the world makes sand over the free blocks of a cave or over the water of a pond. This sand stays
 * in place until a block next to it changes. Then the full column falls. In a village, it falls some seconds after the
 * fill of the ground traps (see {@link GroundTrapFill}): the ground opens, and a hole or a pond that the fill did not
 * see becomes a trap. Thus the heart holds this ground before the fill: the lowest block of each column that hangs
 * becomes the block that does not fall, for example sandstone for sand (see {@link GroundTrapFill#solid}). The blocks
 * above it have a support then, and they stay the same.</p>
 *
 * <p>The blocks in the box of a template piece do not change.</p>
 */
public final class HangingGround {
    /** The check of a column stops at this depth below the heart, in blocks. */
    public static final int DEPTH = 32;

    private HangingGround() {
    }

    /**
     * Holds the ground that hangs inside the outer wall of a village.
     *
     * @param level     the level
     * @param heart     the position of the heart
     * @param reference the reference of the village structure
     * @return the number of changed blocks
     */
    public static int hold(ServerLevel level, BlockPos heart, VillageReference reference) {
        WallZones zones = WallZones.of(level.getStructureManager(), reference);
        return hold(level, heart, VillageLayout.area(heart, reference),
                GroundTrapFill.area(heart, reference, zones), VillageClearing.pieceBoxes(level, reference));
    }

    /**
     * Holds the ground that hangs in the columns of an area.
     *
     * @param level  the level
     * @param heart  the position of the heart
     * @param box    the box of the columns: its Y range has no effect
     * @param area   the columns of the village in the box
     * @param pieces the boxes of the template pieces: their blocks do not change
     * @return the number of changed blocks
     */
    public static int hold(Level level, BlockPos heart, BoundingBox box, GroundTraps.Area area,
            List<BoundingBox> pieces) {
        int bottom = Math.max(level.getMinY() + 1, heart.getY() - DEPTH);
        int changes = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                if (!area.contains(x, z)) {
                    continue;
                }
                BlockState below = level.getBlockState(pos.set(x, bottom - 1, z));
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                for (int y = bottom; y < top; y++) {
                    BlockState state = level.getBlockState(pos.set(x, y, z));
                    if (falls(state) && FallingBlock.isFree(below) && !GroundTrapFill.isInPiece(pieces, pos)) {
                        level.setBlock(pos, GroundTrapFill.solid(state), Block.UPDATE_CLIENTS);
                        changes++;
                    }
                    below = state;
                }
            }
        }
        return changes;
    }

    /** True for the blocks of natural ground that fall. */
    private static boolean falls(BlockState state) {
        return state.getBlock() instanceof FallingBlock && (state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL));
    }
}
