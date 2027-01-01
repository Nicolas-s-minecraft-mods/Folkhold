package io.github.nicolasgoyon.folkhold.blocks.block;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlockEntities;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The data of a {@link BlankJobSignBlock}: the id of the job of the building ({@value #JOB}). A structure template and
 * the item of a broken sign keep the data.
 *
 * <p>The optional key {@value #EMBLEM} gives the name of a {@link JobSignKind} for the job, for example
 * {@code folkhold_blocks:stables} for the job {@code rancher}. {@link #changeToKind} reads it.
 */
public class JobSignBlockEntity extends BlockEntity {
    /** The key of the job id in the data. */
    public static final String JOB = "job";
    /** The key of the name of the kind in the data. */
    public static final String EMBLEM = "emblem";

    private String job = "";
    private String emblem = "";

    public JobSignBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.JOB_SIGN.get(), pos, state);
    }

    /** The job id, or an empty string for a sign with no job. */
    public String job() {
        return job;
    }

    /** Sets the job id. */
    public void setJob(String job) {
        this.job = job;
        this.emblem = "";
        setChanged();
    }

    /** Puts the block of the kind of the job in the place of this sign. A sign of a job with no kind stays. */
    void changeToKind(Level level) {
        kind(job, emblem).ifPresent(kind -> level.setBlock(worldPosition,
                ModBlocks.jobSign(kind).withPropertiesOf(getBlockState()),
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
    }

    /**
     * The kind of the data of a blank sign.
     *
     * @param job    the job id, or an empty string
     * @param emblem the id with the name of a kind, or an empty string
     * @return the kind, or empty when the sign stays blank
     */
    public static Optional<JobSignKind> kind(String job, String emblem) {
        Optional<JobSignKind> ofJob = JobSignKind.ofJob(job);
        return ofJob.flatMap(kind -> JobSignKind.ofName(emblem.substring(emblem.indexOf(':') + 1))
                .filter(named -> named.job().equals(kind.job()))).or(() -> ofJob);
    }

    /** The item of a broken sign keeps the job (the loot table copies the block entity data). */
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (!job.isEmpty()) {
            CompoundTag tag = new CompoundTag();
            tag.putString(JOB, job);
            components.set(DataComponents.BLOCK_ENTITY_DATA, TypedEntityData.of(getType(), tag));
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!job.isEmpty()) {
            output.putString(JOB, job);
        }
        if (!emblem.isEmpty()) {
            output.putString(EMBLEM, emblem);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        job = input.getStringOr(JOB, "");
        emblem = input.getStringOr(EMBLEM, "");
    }
}
