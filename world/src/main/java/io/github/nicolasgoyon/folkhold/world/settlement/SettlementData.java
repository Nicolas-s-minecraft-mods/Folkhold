package io.github.nicolasgoyon.folkhold.world.settlement;

import io.github.nicolasgoyon.folkhold.core.data.TagSavedData;
import io.github.nicolasgoyon.folkhold.core.sim.economy.EconomyState;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobPosts;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobSkills;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobTradeUses;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.SettlementRegistry;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.SettlementState;
import io.github.nicolasgoyon.folkhold.core.sim.territory.TerritoryClaims;
import io.github.nicolasgoyon.folkhold.core.sim.territory.TerritoryClaims.Claimant;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlaces;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillageSize;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.economy.Economies;
import io.github.nicolasgoyon.folkhold.world.village.VillageSizes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The settlements of a world, the treasuries of the factions and the placement regions that the discovery
 * checked. Saved in the Overworld data ({@code folkhold_settlements.dat}).
 *
 * <p>The territory claims come from the settlements (position, level, state). The data calculates them again
 * when one of these changes, at the next call that needs them. The other changes (a treasury, a stock) keep them.
 */
public final class SettlementData extends SavedData {
    private static final String FILE_ID = "folkhold_settlements";
    private static final SavedDataType<SettlementData> TYPE =
            TagSavedData.type(FolkholdWorld.MOD_ID, FILE_ID, SettlementData::new, SettlementData::load, SettlementData::save);
    /**
     * The version of the saved format. {@code load} reads the tag of an earlier version (a tag with no version is
     * version 0) and the data saves with the current version. A tag of a later version loads with a warning.
     * Version 3 adds the job posts ({@code JobPosts}, see {@link JobPosts}) and the mark {@code LegacyJobs}. A
     * settlement with no posts has unknown posts: it has the job slots of its level until the next scan of its heart.
     * A settlement of format version 2 or lower with an initialized economy is a legacy village: it gets the mark.
     * Version 4 marks the saves with the job skills: a settlement of a lower version with an initialized economy and
     * no skill gets a start skill (see {@link #SKILLS_VERSION}).
     */
    static final int VERSION = 4;
    /** The first format version with the job posts. A save of a lower version has no list of posts. */
    static final int POSTS_VERSION = 3;
    /**
     * The first format version of the job skills. A settlement of a lower version with an initialized economy and no
     * key {@code JobSkills} is a village of a world from before the job skills. Its posts and its job ids get the start
     * experience of its wealth tier (see {@link JobSkills#startExperience}).
     */
    static final int SKILLS_VERSION = 4;

    private final SettlementRegistry registry = new SettlementRegistry();
    private final Set<Long> checkedRegions = new HashSet<>();
    private long tickNumber;
    private long nextTickAt = -1;
    @Nullable
    private TerritoryClaims claims;
    /** The claimants of the cached claims. */
    private List<Claimant> claimants = List.of();
    private final Map<String, Long> treasuries = new HashMap<>();

    /** An empty data. Package-private for the unit tests. The game uses {@link #get}. */
    SettlementData() {
    }

    public static SettlementData get(MinecraftServer server) {
        return TagSavedData.get(server, TYPE);
    }

    /**
     * The settlements. Call {@link #setDirty()} after a change.
     *
     * @return the registry
     */
    public SettlementRegistry registry() {
        return registry;
    }

    /**
     * The emeralds in the treasury of a faction. A faction with no treasury yet has the configured start value.
     *
     * @param factionId the id of the faction
     * @return the emeralds
     */
    public long treasury(String factionId) {
        return treasuries.getOrDefault(factionId, (long) WorldConfig.ECONOMY_START_TREASURY.get());
    }

    /**
     * Changes the treasury of a faction. The treasury does not go below 0.
     *
     * @param factionId the id of the faction
     * @param delta     the change in emeralds
     * @return the new value
     */
    public long addTreasury(String factionId, long delta) {
        long value = Math.max(0, treasury(factionId) + delta);
        treasuries.put(factionId, value);
        setDirty();
        return value;
    }

    /**
     * The territory chunks that the active settlements claim, with the claim radius of the level of each settlement
     * (see {@link #claimRadius(int)}).
     */
    public TerritoryClaims claims() {
        List<Claimant> current = new ArrayList<>();
        for (Settlement settlement : registry.all()) {
            if (settlement.isActive()) {
                int radius = claimRadius(settlement.level());
                current.add(new Claimant(settlement.id(), settlement.x(), settlement.z(), settlement.level(),
                        radius));
            }
        }
        if (claims == null || !current.equals(claimants)) {
            claims = TerritoryClaims.compute(current);
            claimants = current;
        }
        return claims;
    }

    /**
     * The claim radius of a settlement of a level, in chunks: the largest of these radii.
     * <ul>
     *   <li>The claim radius of the level ({@code claim_radius} in the level table).</li>
     *   <li>The minimum territory radius of the tier of the level ({@code min_territory_radius} in the village sizes,
     *       see {@link VillageSizes#find}). It contains the maximum radius of the village structure of the tier. A tier
     *       with no village size (for example a tier of a data pack) has no minimum.</li>
     *   <li>{@link TerritoryClaims#minimumRadius} of the village radius ({@link WorldConfig#VILLAGE_RADIUS}).</li>
     * </ul>
     *
     * @param level the level of the settlement
     * @return the radius in chunks
     */
    public static int claimRadius(int level) {
        int tierMinimum = VillageSizes.find(level).map(VillageSize::minTerritoryRadius).orElse(0);
        return Math.max(Math.max(TerritoryClaims.minimumRadius(WorldConfig.VILLAGE_RADIUS.get()), tierMinimum),
                LevelTables.get().traits(level).claimRadius());
    }

    /** The settlements that claim chunks now: the claimants of {@link #claims()}. */
    public List<Claimant> claimants() {
        claims();
        return Collections.unmodifiableList(claimants);
    }

    /** True if the discovery checked this placement region. */
    public boolean isRegionChecked(int regionX, int regionZ) {
        return checkedRegions.contains(SettlementRegistry.chunkKey(regionX, regionZ));
    }

    /** Records that the discovery checked this placement region. */
    public void markRegionChecked(int regionX, int regionZ) {
        if (checkedRegions.add(SettlementRegistry.chunkKey(regionX, regionZ))) {
            setDirty();
        }
    }

    /** Number of the last abstract tick. */
    public long tickNumber() {
        return tickNumber;
    }

    /** Game time of the next abstract tick, or -1 if the simulation did not start. */
    public long nextTickAt() {
        return nextTickAt;
    }

    /**
     * Records the state of the scheduler.
     *
     * @param tickNumber the number of the last abstract tick
     * @param nextTickAt the game time of the next abstract tick
     */
    public void saveSchedule(long tickNumber, long nextTickAt) {
        if (this.tickNumber != tickNumber || this.nextTickAt != nextTickAt) {
            this.tickNumber = tickNumber;
            this.nextTickAt = nextTickAt;
            setDirty();
        }
    }

    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("Version", VERSION);
        ListTag list = new ListTag();
        for (Settlement settlement : registry.all()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("Id", settlement.id());
            entry.putInt("StartX", settlement.startChunkX());
            entry.putInt("StartZ", settlement.startChunkZ());
            entry.putString("Faction", settlement.factionId());
            entry.putString("Name", settlement.name());
            entry.putInt("X", settlement.x());
            entry.putInt("Z", settlement.z());
            if (settlement.hasHeart()) {
                entry.putInt("HeartY", settlement.heartY());
            }
            entry.putString("State", settlement.state().serializedName());
            entry.putInt("Level", settlement.level());
            entry.putInt("Experience", settlement.experience());
            entry.putString("Biome", settlement.biome());
            if (settlement.nearWater()) {
                entry.putBoolean("NearWater", true);
            }
            if (!settlement.gates().isEmpty()) {
                int[] gates = new int[settlement.gates().size() * 4];
                for (int g = 0; g < settlement.gates().size(); g++) {
                    Settlement.Gate gate = settlement.gates().get(g);
                    gates[4 * g] = gate.x();
                    gates[4 * g + 1] = gate.z();
                    gates[4 * g + 2] = gate.outX();
                    gates[4 * g + 3] = gate.outZ();
                }
                entry.putIntArray("Gates", gates);
            }
            entry.putInt("Beds", settlement.beds());
            settlement.buildings().ifPresent(counts -> {
                CompoundTag buildings = new CompoundTag();
                counts.forEach(buildings::putInt);
                entry.put("Buildings", buildings);
            });
            settlement.jobPosts().ifPresent(posts -> {
                ListTag jobPosts = new ListTag();
                for (JobPosts.Post post : posts) {
                    CompoundTag postTag = new CompoundTag();
                    postTag.putString("Job", post.jobId());
                    postTag.putIntArray("Sign", new int[] {post.x(), post.y(), post.z()});
                    postTag.putInt("Beds", post.homeBeds());
                    jobPosts.add(postTag);
                }
                entry.put("JobPosts", jobPosts);
            });
            if (settlement.legacyJobs()) {
                entry.putBoolean("LegacyJobs", true);
            }
            if (!settlement.jobSkills().isEmpty()) {
                entry.put("JobSkills", saveSkills(settlement.jobSkills()));
            }
            if (!settlement.jobTradeUses().isEmpty()) {
                entry.put("JobTradeUses", saveTradeUses(settlement.jobTradeUses()));
            }
            if (settlement.lastFallPenalty() != Settlement.NO_FALL_PENALTY) {
                entry.putLong("LastFallPenalty", settlement.lastFallPenalty());
            }
            entry.put("Economy", saveEconomy(settlement.economy()));
            list.add(entry);
        }
        tag.put("Settlements", list);
        CompoundTag treasuryTag = new CompoundTag();
        treasuries.forEach(treasuryTag::putLong);
        tag.put("Treasuries", treasuryTag);
        tag.putLong("TickNumber", tickNumber);
        tag.putLong("NextTickAt", nextTickAt);
        tag.putLongArray("CheckedRegions", checkedRegions.stream().mapToLong(Long::longValue).toArray());
        return tag;
    }

    /** Reads the data from a saved tag. Package-private for the unit tests. */
    static SettlementData load(CompoundTag tag, HolderLookup.Provider registries) {
        SettlementData data = new SettlementData();
        int version = tag.getIntOr("Version", 0);
        if (version > VERSION) {
            FolkholdWorld.LOGGER.warn("{} has the format version {}, this version of the mod reads version {}",
                    FILE_ID, version, VERSION);
        }
        ListTag list = tag.getListOrEmpty("Settlements");
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompoundOrEmpty(i);
            Settlement settlement = new Settlement(entry.getStringOr("Id", ""), entry.getIntOr("StartX", 0),
                    entry.getIntOr("StartZ", 0), entry.getStringOr("Faction", ""), entry.getStringOr("Name", ""),
                    entry.getIntOr("X", 0), entry.getIntOr("Z", 0));
            if (entry.contains("HeartY")) {
                settlement.setHeart(entry.getIntOr("X", 0), entry.getIntOr("HeartY", 0), entry.getIntOr("Z", 0));
            }
            settlement.setState(SettlementState.fromSerializedName(entry.getStringOr("State", "")).orElseGet(() -> {
                FolkholdWorld.LOGGER.warn("Unknown state '{}' for the settlement {}: the settlement is active",
                        entry.getStringOr("State", ""), settlement.id());
                return SettlementState.ACTIVE;
            }));
            if (entry.contains("Level")) {
                settlement.setProgress(Math.max(1, entry.getIntOr("Level", 0)), Math.max(0, entry.getIntOr("Experience", 0)));
            } else {
                settlement.setProgress(Settlements.startLevel(settlement.id()), 0);
            }
            settlement.setBiome(entry.getStringOr("Biome", ""));
            settlement.setNearWater(entry.getBooleanOr("NearWater", false));
            int[] gates = entry.getIntArray("Gates").orElse(new int[0]);
            List<Settlement.Gate> loadedGates = new ArrayList<>();
            for (int g = 0; g + 3 < gates.length; g += 4) {
                loadedGates.add(new Settlement.Gate(gates[g], gates[g + 1], gates[g + 2], gates[g + 3]));
            }
            settlement.setGates(loadedGates);
            settlement.setBeds(entry.contains("Beds") ? entry.getIntOr("Beds", 0) : VillagePlaces.UNKNOWN);
            if (entry.contains("Buildings")) {
                CompoundTag buildings = entry.getCompoundOrEmpty("Buildings");
                Map<String, Integer> counts = new HashMap<>();
                buildings.keySet().forEach(kind -> counts.put(kind, Math.max(0, buildings.getIntOr(kind, 0))));
                settlement.setBuildings(Optional.of(counts));
            }
            boolean hasPosts = entry.contains("JobPosts");
            if (hasPosts) {
                settlement.setJobPosts(Optional.of(loadPosts(entry.getListOrEmpty("JobPosts"))));
            }
            loadSkills(settlement.jobSkills(), entry.getCompoundOrEmpty("JobSkills"));
            loadTradeUses(settlement.jobTradeUses(), entry.getListOrEmpty("JobTradeUses"));
            settlement.setLastFallPenalty(entry.contains("LastFallPenalty") ? entry.getLongOr("LastFallPenalty", 0L)
                    : Settlement.NO_FALL_PENALTY);
            loadEconomy(settlement.economy(), entry.getCompoundOrEmpty("Economy"));
            if (version < SKILLS_VERSION && !entry.contains("JobSkills") && settlement.economy().isInitialized()) {
                settlement.jobSkills().giveStart(settlement.jobPosts().orElse(List.of()), settlement.economy().jobs(),
                        JobSkills.startExperience(Economies.wealthTier(settlement)));
            }
            settlement.setLegacyJobs(entry.getBooleanOr("LegacyJobs", false)
                    || (version < POSTS_VERSION && !hasPosts && settlement.economy().isInitialized()));
            if (data.registry.byId(settlement.id()).isEmpty()) {
                data.registry.add(settlement);
            }
        }
        CompoundTag treasuryTag = tag.getCompoundOrEmpty("Treasuries");
        for (String key : treasuryTag.keySet()) {
            data.treasuries.put(key, treasuryTag.getLongOr(key, 0L));
        }
        data.tickNumber = tag.getLongOr("TickNumber", 0L);
        data.nextTickAt = tag.contains("NextTickAt") ? tag.getLongOr("NextTickAt", 0L) : -1;
        for (long key : tag.getLongArray("CheckedRegions").orElse(new long[0])) {
            data.checkedRegions.add(key);
        }
        return data;
    }

    private static CompoundTag saveEconomy(EconomyState economy) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("Initialized", economy.isInitialized());
        tag.putInt("Population", economy.population());
        ListTag jobs = new ListTag();
        economy.jobs().forEach(job -> jobs.add(StringTag.valueOf(job)));
        tag.put("Jobs", jobs);
        CompoundTag stock = new CompoundTag();
        economy.stock().asMap().forEach(stock::putInt);
        tag.put("Stock", stock);
        tag.putDouble("JobsWorking", economy.jobsWorking());
        tag.putInt("Cycles", economy.cycles());
        return tag;
    }

    /**
     * Writes the skill of the job posts: {@code Posts} (a list of {@code Sign}, {@code Job} and {@code Experience})
     * and {@code Slots} (the experience of the job slots with no post, by job id).
     */
    private static CompoundTag saveSkills(JobSkills skills) {
        ListTag posts = new ListTag();
        skills.posts().forEach((place, skill) -> {
            CompoundTag postTag = new CompoundTag();
            postTag.putIntArray("Sign", new int[] {place.x(), place.y(), place.z()});
            postTag.putString("Job", skill.jobId());
            postTag.putInt("Experience", skill.experience());
            posts.add(postTag);
        });
        CompoundTag slots = new CompoundTag();
        skills.slots().forEach(slots::putInt);
        CompoundTag tag = new CompoundTag();
        tag.put("Posts", posts);
        tag.put("Slots", slots);
        return tag;
    }

    /**
     * Reads the skill of the job posts. A settlement with no key {@code JobSkills} has no skill: each post starts at
     * Novice. A village of a save from before the job skills then gets a start skill (see {@link #SKILLS_VERSION}).
     */
    private static void loadSkills(JobSkills skills, CompoundTag tag) {
        ListTag posts = tag.getListOrEmpty("Posts");
        for (int i = 0; i < posts.size(); i++) {
            CompoundTag postTag = posts.getCompoundOrEmpty(i);
            int[] sign = postTag.getIntArray("Sign").orElse(new int[0]);
            String job = postTag.getStringOr("Job", "");
            if (sign.length == 3 && !job.isEmpty()) {
                skills.set(new JobSkills.Place(sign[0], sign[1], sign[2]), job, postTag.getIntOr("Experience", 0));
            }
        }
        CompoundTag slots = tag.getCompoundOrEmpty("Slots");
        slots.keySet().forEach(job -> skills.setSlot(job, slots.getIntOr(job, 0)));
    }

    /**
     * Writes the uses of the job trades of the week: a list of {@code Source} (see {@link JobTradeUses}), {@code Job},
     * {@code Week} and {@code Uses} (the uses by trade key).
     */
    private static ListTag saveTradeUses(JobTradeUses uses) {
        ListTag list = new ListTag();
        uses.sources().forEach((source, week) -> {
            CompoundTag sourceTag = new CompoundTag();
            sourceTag.putString("Source", source);
            sourceTag.putString("Job", week.jobId());
            sourceTag.putLong("Week", week.week());
            CompoundTag counts = new CompoundTag();
            week.uses().forEach(counts::putInt);
            sourceTag.put("Uses", counts);
            list.add(sourceTag);
        });
        return list;
    }

    /** Reads the uses of the job trades of the week. A save with no key has no uses. */
    private static void loadTradeUses(JobTradeUses uses, ListTag list) {
        for (int i = 0; i < list.size(); i++) {
            CompoundTag sourceTag = list.getCompoundOrEmpty(i);
            CompoundTag counts = sourceTag.getCompoundOrEmpty("Uses");
            Map<String, Integer> values = new HashMap<>();
            counts.keySet().forEach(key -> values.put(key, Math.max(0, counts.getIntOr(key, 0))));
            String source = sourceTag.getStringOr("Source", "");
            if (!source.isEmpty()) {
                uses.set(source, new JobTradeUses.Week(sourceTag.getStringOr("Job", ""), sourceTag.getLongOr("Week", 0L), values));
            }
        }
    }

    /** Reads the job posts of a settlement. A post with no sign position or no job is skipped. */
    private static List<JobPosts.Post> loadPosts(ListTag list) {
        List<JobPosts.Post> posts = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            CompoundTag postTag = list.getCompoundOrEmpty(i);
            int[] sign = postTag.getIntArray("Sign").orElse(new int[0]);
            String job = postTag.getStringOr("Job", "");
            if (sign.length == 3 && !job.isEmpty()) {
                posts.add(new JobPosts.Post(job, sign[0], sign[1], sign[2], Math.max(1, postTag.getIntOr("Beds", 0))));
            }
        }
        return posts;
    }

    /**
     * Reads the economy of a settlement. The load ignores the keys that it does not know, for example the key
     * {@code FoodCovered} of the saves of an older version: the economy has no food need.
     */
    private static void loadEconomy(EconomyState economy, CompoundTag tag) {
        economy.setInitialized(tag.getBooleanOr("Initialized", false));
        economy.setPopulation(tag.getIntOr("Population", 0));
        ListTag jobs = tag.getListOrEmpty("Jobs");
        List<String> jobIds = new ArrayList<>();
        for (int i = 0; i < jobs.size(); i++) {
            jobIds.add(jobs.getStringOr(i, ""));
        }
        economy.setJobs(jobIds);
        CompoundTag stock = tag.getCompoundOrEmpty("Stock");
        for (String item : stock.keySet()) {
            economy.stock().set(item, stock.getIntOr(item, 0));
        }
        economy.setLastCycle(tag.contains("JobsWorking") ? tag.getDoubleOr("JobsWorking", 0.0) : 1.0);
        economy.setCycles(tag.getIntOr("Cycles", 0));
    }
}
