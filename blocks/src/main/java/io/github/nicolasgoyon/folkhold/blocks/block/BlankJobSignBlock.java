package io.github.nicolasgoyon.folkhold.blocks.block;

import com.mojang.serialization.MapCodec;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlockEntities;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The blank job sign: a sign with an empty shield. It is the sign of a job with no {@link JobSignKind}, for example a
 * job of a data pack. Its {@link JobSignBlockEntity} keeps the job. A blank sign with a job that has a kind changes to
 * the block of this kind.
 */
public class BlankJobSignBlock extends BuildingSignBlock implements EntityBlock {
    public static final MapCodec<BlankJobSignBlock> CODEC = simpleCodec(BlankJobSignBlock::new);

    public BlankJobSignBlock(Properties properties) {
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

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state,
            BlockEntityType<T> type) {
        if (level.isClientSide() || type != ModBlockEntities.JOB_SIGN.get()) {
            return null;
        }
        return (tickLevel, pos, tickState, sign) -> ((JobSignBlockEntity) sign).changeToKind(tickLevel);
    }
}
