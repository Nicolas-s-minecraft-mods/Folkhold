package io.github.nicolasgoyon.folkhold.core.sim.settlement;

import io.github.nicolasgoyon.folkhold.core.sim.economy.EconomyState;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobPosts;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobSkills;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobTradeUses;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlaces;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Abstract state of one village. The simulation uses it also when the chunks of the village are not loaded.
 *
 * <p>The village heart keeps the concrete state (garrison, alert, layout). The settlement keeps the abstract
 * state. The two have the same id.
 *
 * <p>The start chunk is the chunk where the village structure starts. It identifies the village before the
 * game generates its chunks.
 */
public final class Settlement {
    /** The value of {@link #lastFallPenalty()} for a settlement that did not pay a raid fall penalty. */
    public static final long NO_FALL_PENALTY = Long.MIN_VALUE;

    private String id;
    private final int startChunkX;
    private final int startChunkZ;
    private String factionId;
    private String name;
    private int x;
    private int z;
    private boolean hasHeart;
    private int heartY;
    private SettlementState state = SettlementState.ACTIVE;
    private int level = 1;
    private int experience;
    private String biome = "";
    private boolean nearWater;
    private final EconomyState economy = new EconomyState();
    private final JobSkills jobSkills = new JobSkills();
    private final JobTradeUses jobTradeUses = new JobTradeUses();
    private List<Gate> gates = List.of();
    private int beds = VillagePlaces.UNKNOWN;
    private List<JobPosts.Post> jobPosts;
    private Map<String, Integer> buildings;
    private boolean legacyJobs;
    private long lastFallPenalty = NO_FALL_PENALTY;

    /**
     * A gate of the palisade of the village: the caravans go in and out of the village there.
     *
     * @param x    block X of the middle of the gate
     * @param z    block Z of the middle of the gate
     * @param outX block X of the position outside the gate, after its stairs
     * @param outZ block Z of the position outside the gate, after its stairs
     */
    public record Gate(int x, int z, int outX, int outZ) {
    }

    /**
     * Makes an active settlement with no known heart.
     *
     * @param id          the id of the settlement (a UUID as text)
     * @param startChunkX chunk X of the structure start
     * @param startChunkZ chunk Z of the structure start
     * @param factionId   the id of the faction that owns the settlement
     * @param name        the name of the settlement
     * @param x           block X of the settlement (approximate before the heart is known)
     * @param z           block Z of the settlement (approximate before the heart is known)
     */
    public Settlement(String id, int startChunkX, int startChunkZ, String factionId, String name, int x, int z) {
        this.id = Objects.requireNonNull(id);
        this.startChunkX = startChunkX;
        this.startChunkZ = startChunkZ;
        this.factionId = Objects.requireNonNull(factionId);
        this.name = Objects.requireNonNull(name);
        this.x = x;
        this.z = z;
    }

    public String id() {
        return id;
    }

    /** Only {@link SettlementRegistry#changeId(String, String)} changes the id. */
    void setId(String id) {
        this.id = Objects.requireNonNull(id);
    }

    public int startChunkX() {
        return startChunkX;
    }

    public int startChunkZ() {
        return startChunkZ;
    }

    public String factionId() {
        return factionId;
    }

    public void setFactionId(String factionId) {
        this.factionId = Objects.requireNonNull(factionId);
    }

    public String name() {
        return name;
    }

    public void setName(String name) {
        this.name = Objects.requireNonNull(name);
    }

    /** Block X of the heart, or of the structure start before the heart is known. */
    public int x() {
        return x;
    }

    /** Block Z of the heart, or of the structure start before the heart is known. */
    public int z() {
        return z;
    }

    /**
     * Sets the position of a settlement with no known heart: the middle of the plaza of its village before the chunks
     * generate. A settlement with a known heart keeps its position.
     *
     * @param x block X of the middle of the plaza
     * @param z block Z of the middle of the plaza
     */
    public void setPlannedPosition(int x, int z) {
        if (!hasHeart) {
            this.x = x;
            this.z = z;
        }
    }

    /** True after the heart of the village loaded once. */
    public boolean hasHeart() {
        return hasHeart;
    }

    /** Block Y of the heart. The value is 0 if {@link #hasHeart()} is false. */
    public int heartY() {
        return heartY;
    }

    /**
     * Records the position of the heart. The position of the settlement becomes the position of the heart.
     *
     * @param x block X of the heart
     * @param y block Y of the heart
     * @param z block Z of the heart
     */
    public void setHeart(int x, int y, int z) {
        this.x = x;
        this.heartY = y;
        this.z = z;
        this.hasHeart = true;
    }

    public SettlementState state() {
        return state;
    }

    public void setState(SettlementState state) {
        this.state = Objects.requireNonNull(state);
    }

    /** True if the state is {@link SettlementState#ACTIVE}. */
    public boolean isActive() {
        return state == SettlementState.ACTIVE;
    }

    /** The level, from 1. */
    public int level() {
        return level;
    }

    /** The experience in the current level. */
    public int experience() {
        return experience;
    }

    /**
     * Sets the level and the experience.
     *
     * @param level      the level (1 or more)
     * @param experience the experience in this level (0 or more)
     */
    public void setProgress(int level, int experience) {
        if (level < 1 || experience < 0) {
            throw new IllegalArgumentException("Invalid progress: level " + level + ", experience " + experience);
        }
        this.level = level;
        this.experience = experience;
    }

    /** The biome id at the position of the settlement, or an empty text if it is not known. */
    public String biome() {
        return biome;
    }

    public void setBiome(String biome) {
        this.biome = Objects.requireNonNull(biome);
    }

    /** True if a job post of a job of the water is next to water (see {@code Job.nearWater}). */
    public boolean nearWater() {
        return nearWater;
    }

    public void setNearWater(boolean nearWater) {
        this.nearWater = nearWater;
    }

    public EconomyState economy() {
        return economy;
    }

    /** The skill of the job posts and of the job slots with no post (see {@link JobSkills}). */
    public JobSkills jobSkills() {
        return jobSkills;
    }

    /** The uses of the job trades of the week of the posts and of the job slots with no post. */
    public JobTradeUses jobTradeUses() {
        return jobTradeUses;
    }

    /** The gates of the palisade, as the heart saw them the last time. Empty if the heart did not see them. */
    public List<Gate> gates() {
        return gates;
    }

    /**
     * Sets the gates of the palisade.
     *
     * @param gates the gates
     * @return true if the gates changed
     */
    public boolean setGates(List<Gate> gates) {
        List<Gate> copy = List.copyOf(gates);
        if (copy.equals(this.gates)) {
            return false;
        }
        this.gates = copy;
        return true;
    }

    /**
     * The beds of the homes of the village, as the heart counted them the last time (see {@link VillagePlaces}).
     * {@link VillagePlaces#UNKNOWN} if the heart did not count them.
     */
    public int beds() {
        return beds;
    }

    /**
     * Sets the beds of the homes of the village.
     *
     * @param beds the number of beds, or {@link VillagePlaces#UNKNOWN}
     * @return true if the number changed
     */
    public boolean setBeds(int beds) {
        int value = Math.max(VillagePlaces.UNKNOWN, beds);
        if (value == this.beds) {
            return false;
        }
        this.beds = value;
        return true;
    }

    /**
     * The job posts of the village, in their order (see {@link JobPosts}), as the heart found them the last time.
     * Empty if the heart did not scan the homes of the village.
     */
    public Optional<List<JobPosts.Post>> jobPosts() {
        return Optional.ofNullable(jobPosts);
    }

    /**
     * Sets the job posts of the village. A post with a new job at a known position starts at 0 experience (see
     * {@link JobSkills#update}).
     *
     * @param posts the posts in their order, or empty if the posts are unknown
     * @return true if the posts changed
     */
    public boolean setJobPosts(Optional<List<JobPosts.Post>> posts) {
        List<JobPosts.Post> value = posts.map(List::copyOf).orElse(null);
        if (Objects.equals(value, jobPosts)) {
            return false;
        }
        jobPosts = value;
        if (value != null) {
            jobSkills.update(value);
        }
        return true;
    }

    /**
     * The number of buildings of each kind in the village, for example {@code storehouse}, as the heart counted the
     * building signs the last time. Empty if the heart did not scan the village.
     */
    public Optional<Map<String, Integer>> buildings() {
        return Optional.ofNullable(buildings);
    }

    /**
     * Sets the number of buildings of each kind in the village.
     *
     * @param counts the counts, or empty if the buildings are unknown
     * @return true if the counts changed
     */
    public boolean setBuildings(Optional<Map<String, Integer>> counts) {
        Map<String, Integer> value = counts.map(Map::copyOf).orElse(null);
        if (Objects.equals(value, buildings)) {
            return false;
        }
        buildings = value;
        return true;
    }

    /**
     * True for a legacy village: its save had an economy and no list of posts. It keeps the legacy job slots (see
     * {@link JobPosts#legacySlots}).
     */
    public boolean legacyJobs() {
        return legacyJobs;
    }

    public void setLegacyJobs(boolean legacyJobs) {
        this.legacyJobs = legacyJobs;
    }

    /**
     * The game time of the last raid fall penalty of the settlement (the loss of experience and stocks), or
     * {@link #NO_FALL_PENALTY} if the settlement did not pay a fall penalty.
     */
    public long lastFallPenalty() {
        return lastFallPenalty;
    }

    /**
     * Sets the game time of the last raid fall penalty.
     *
     * @param gameTime the game time, or {@link #NO_FALL_PENALTY}
     */
    public void setLastFallPenalty(long gameTime) {
        this.lastFallPenalty = gameTime;
    }

    /** Square of the horizontal distance from the settlement to a position, in blocks. */
    public long distanceSquared(int blockX, int blockZ) {
        long dx = (long) blockX - x;
        long dz = (long) blockZ - z;
        return dx * dx + dz * dz;
    }

    @Override
    public String toString() {
        return name + " (" + id + ", " + factionId + ", " + state.serializedName() + ", level " + level + ", " + x
                + " " + z + ")";
    }
}
