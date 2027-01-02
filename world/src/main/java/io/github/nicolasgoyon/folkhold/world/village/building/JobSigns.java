package io.github.nicolasgoyon.folkhold.world.village.building;

import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlockEntity;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignKind;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobPosts;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * The job signs in the structures and in the level. The block of a job sign gives the job. The blank job sign has the
 * job in its data: it is the sign of a job with no {@link JobSignKind}, for example a job of a data pack.
 */
public final class JobSigns {
    /** The id of the blank job sign. The id of the sign of a kind starts with this id and a {@code _}. */
    private static final String BLANK = "folkhold_blocks:job_sign";

    private JobSigns() {
    }

    /** True for the id of a job sign block. */
    public static boolean isJobSign(String block) {
        return block.equals(BLANK) || block.startsWith(BLANK + "_");
    }

    /** All the job sign blocks. */
    public static Stream<Block> blocks() {
        return Stream.concat(ModBlocks.JOB_SIGNS.values().stream(), Stream.of(ModBlocks.JOB_SIGN))
                .map(block -> block.get());
    }

    /** The id of the sign block of a job. */
    public static String blockId(String job) {
        return BuiltInRegistries.BLOCK.getKey(ModBlocks.jobSign(job)).toString();
    }

    /** The block entity data of the sign of a job in a structure, or null for a sign with no block entity. */
    @Nullable
    public static CompoundTag data(String job) {
        if (JobSignKind.ofJob(job).isPresent()) {
            return null;
        }
        CompoundTag nbt = new CompoundTag();
        nbt.putString("id", BLANK);
        nbt.putString(JobSignBlockEntity.JOB, job);
        return nbt;
    }

    /**
     * The job id of a job sign of a structure.
     *
     * @param block the id of the block
     * @param nbt   the data of the block entity, or null
     * @return the job id with its namespace, or an empty string for a sign with no job
     */
    public static String job(String block, @Nullable CompoundTag nbt) {
        String job = nbt == null ? "" : nbt.getStringOr(JobSignBlockEntity.JOB, "");
        if (block.startsWith(BLANK + "_")) {
            job = JobSignKind.ofName(block.substring(BLANK.length() + 1)).map(JobSignKind::job).orElse("");
        }
        return JobPosts.jobId(job, FolkholdWorld.MOD_ID);
    }

    /** The job id of a job sign of the level (empty with no job), or no value when the block is not a job sign. */
    public static Optional<String> jobAt(BlockGetter level, BlockPos pos) {
        return JobSignBlock.jobAt(level, pos).map(job -> JobPosts.jobId(job, FolkholdWorld.MOD_ID));
    }

    /** The job signs of a template, in the order of its blocks, with their positions in the template. */
    public static List<StructureTemplate.StructureBlockInfo> of(StructureTemplate template) {
        return template.palettes.isEmpty() ? List.of() : template.palettes.get(0).blocks().stream()
                .filter(info -> JobSignBlock.isJobSign(info.state())).toList();
    }

    /** The job id of a job sign of a template (see {@link #of}). */
    public static String job(StructureTemplate.StructureBlockInfo sign) {
        return job(BuiltInRegistries.BLOCK.getKey(sign.state().getBlock()).toString(), sign.nbt());
    }
}
