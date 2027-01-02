package io.github.nicolasgoyon.folkhold.blocks.block;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The sign of the building of a job. Each {@link JobSignKind} is one block, and the block gives the job. A job with no
 * kind uses the {@link BlankJobSignBlock}.
 *
 * <p>The library does not use the job. The world mod reads it.
 */
public class JobSignBlock extends BuildingSignBlock {
    public static final MapCodec<JobSignBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            JobSignKind.CODEC.fieldOf("kind").forGetter(block -> block.kind),
            propertiesCodec()).apply(instance, JobSignBlock::new));

    private final JobSignKind kind;

    public JobSignBlock(JobSignKind kind, Properties properties) {
        super(properties);
        this.kind = kind;
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    /**
     * The job of a sign of the level.
     *
     * @return the job (an empty string for a blank sign with no job), or empty when the block is not a job sign
     */
    public static Optional<String> jobAt(BlockGetter level, BlockPos pos) {
        Block block = level.getBlockState(pos).getBlock();
        if (block instanceof JobSignBlock sign) {
            return Optional.of(sign.kind.job());
        }
        if (block instanceof BlankJobSignBlock) {
            return Optional.of(level.getBlockEntity(pos) instanceof JobSignBlockEntity sign ? sign.job() : "");
        }
        return Optional.empty();
    }

    /** True for the sign of a job and for the blank job sign. */
    public static boolean isJobSign(BlockState state) {
        return state.getBlock() instanceof JobSignBlock || state.getBlock() instanceof BlankJobSignBlock;
    }

    /**
     * Puts the sign of a job in the place of a job sign: the block of the job, or the blank sign with the job in its
     * data. The facing, the form and the frame stay.
     *
     * @param job the job id: {@code baker} or {@code folkhold_world:baker}
     * @return false when the position has no job sign
     */
    public static boolean setJob(Level level, BlockPos pos, String job) {
        BlockState state = level.getBlockState(pos);
        if (!isJobSign(state)) {
            return false;
        }
        level.setBlock(pos, ModBlocks.jobSign(job).withPropertiesOf(state), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof JobSignBlockEntity sign) {
            sign.setJob(job);
        }
        return true;
    }
}
