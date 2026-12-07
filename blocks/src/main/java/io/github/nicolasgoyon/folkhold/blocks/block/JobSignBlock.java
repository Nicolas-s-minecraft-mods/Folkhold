package io.github.nicolasgoyon.folkhold.blocks.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The sign of the building of a job: the frame of a {@link BuildingSignBlock} with the emblem of the job under its
 * arm. The {@link JobSignBlockEntity} keeps the job id, the icon item and the emblem. A job with no emblem model shows
 * a blank shield with the icon item on it. One block serves all the jobs.
 *
 * <p>The library does not read the job id. The world mod reads it.
 */
public class JobSignBlock extends BuildingSignBlock implements EntityBlock {
    public static final MapCodec<JobSignBlock> CODEC = simpleCodec(JobSignBlock::new);

    public JobSignBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new JobSignBlockEntity(pos, state);
    }
}
