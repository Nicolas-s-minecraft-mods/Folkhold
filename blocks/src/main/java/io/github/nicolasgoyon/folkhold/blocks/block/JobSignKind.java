package io.github.nicolasgoyon.folkhold.blocks.block;

import com.mojang.serialization.Codec;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.util.StringRepresentable;

/**
 * The kinds of job signs. Each kind has its own block ({@code job_sign_<name>}) with its own models, and its block
 * gives the job of the building. The description {@code tools/pixvox/building_signs.py} makes the resources of each
 * kind: it must have the same kinds.
 *
 * <p>A job with no kind, for example a job of a data pack, uses the blank sign (see {@link BlankJobSignBlock}).
 */
public enum JobSignKind implements StringRepresentable {
    BAKER,
    BEEKEEPER,
    BLACKSMITH,
    BUTCHER,
    CARPENTER,
    DIGGER,
    DYER,
    FARMER,
    FISHER,
    FLETCHER,
    FORAGER,
    GARDENER,
    GARDENER_JUNGLE,
    GOLD_SMELTER,
    LUMBERJACK,
    LUMBERJACK_ACACIA,
    LUMBERJACK_BIRCH,
    LUMBERJACK_CHERRY,
    LUMBERJACK_DARK_OAK,
    LUMBERJACK_JUNGLE,
    LUMBERJACK_MANGROVE,
    LUMBERJACK_SPRUCE,
    MASON,
    MINER,
    PAPERMAKER,
    PASTRY_COOK,
    RANCHER,
    SAWYER,
    SAWYER_SPRUCE,
    SHEPHERD,
    SMELTER,
    TANNER,
    TINKER,
    WEAVER,
    /** The sign of a herbalist cottage: the home of a forager. */
    HERBALIST("forager"),
    /** The sign of stables with a rancher. */
    STABLES("rancher");

    public static final Codec<JobSignKind> CODEC = StringRepresentable.fromEnum(JobSignKind::values);
    /** The start of the id of a job of the mod. */
    private static final String JOB_PREFIX = "folkhold_world:";

    private final String name;
    private final String job;

    JobSignKind() {
        this.name = name().toLowerCase(Locale.ROOT);
        this.job = name;
    }

    JobSignKind(String job) {
        this.name = name().toLowerCase(Locale.ROOT);
        this.job = job;
    }

    /** The name in the block id, for example {@code baker}. */
    @Override
    public String getSerializedName() {
        return name;
    }

    /** The job of the building, with no namespace: the name of the job file, for example {@code baker}. */
    public String job() {
        return job;
    }

    /** The block id path, for example {@code job_sign_baker}. */
    public String blockId() {
        return "job_sign_" + name;
    }

    /**
     * The kind with the name of a job.
     *
     * @param job the job id: {@code baker} or {@code folkhold_world:baker}
     * @return the kind, or empty for a job with no sign of its own
     */
    public static Optional<JobSignKind> ofJob(String job) {
        return ofName(job.startsWith(JOB_PREFIX) ? job.substring(JOB_PREFIX.length()) : job)
                .filter(kind -> kind.job.equals(kind.name));
    }

    /** The kind with a name, for example {@code stables}. */
    public static Optional<JobSignKind> ofName(String name) {
        for (JobSignKind kind : values()) {
            if (kind.name.equals(name)) {
                return Optional.of(kind);
            }
        }
        return Optional.empty();
    }
}
