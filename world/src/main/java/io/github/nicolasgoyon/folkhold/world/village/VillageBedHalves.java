package io.github.nicolasgoyon.folkhold.world.village;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Gives the two halves to each bed of a new village.
 *
 * <p>The game places a structure chunk by chunk. When the border of two chunks goes through a bed, one half waits for
 * the other half. If a block changes in the place of the second half before the game puts this half, the game removes
 * the first half. Thus the village has a bed with one half, and a villager has no home bed until a repair. The heart
 * puts the lost half back once, after it removes the trees (see {@link VillageClearing}).
 */
public final class VillageBedHalves {
    private VillageBedHalves() {
    }

    /**
     * Puts back the lost half of each bed of the template pieces of a village. A half is lost when its position has
     * air and its other half is in place. A bed with no half stays as it is, and the blocks of the players and of the
     * construction sites do not change.
     *
     * @param level     the level
     * @param heart     the position of the village heart
     * @param reference the reference of the village structure
     * @return the number of halves that the method puts back
     */
    public static int restore(ServerLevel level, BlockPos heart, VillageReference reference) {
        VillageRepairData data = VillageRepairData.get(level);
        int restored = 0;
        for (Map.Entry<BlockPos, BlockState> entry : VillageRepairs.expectedBlocks(level, reference).entrySet()) {
            BlockPos pos = entry.getKey();
            BlockState half = entry.getValue();
            if (!(half.getBlock() instanceof BedBlock) || !level.getBlockState(pos).isAir()
                    || data.keeps(heart, pos)) {
                continue;
            }
            BlockState other = level.getBlockState(pos.relative(BedBlock.getConnectedDirection(half)));
            if (other.is(half.getBlock()) && other.getValue(BedBlock.PART) != half.getValue(BedBlock.PART)
                    && other.getValue(BedBlock.FACING) == half.getValue(BedBlock.FACING)) {
                level.setBlock(pos, half, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                restored++;
            }
        }
        return restored;
    }
}
