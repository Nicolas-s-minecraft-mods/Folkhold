package io.github.nicolasgoyon.folkhold.world.block;

import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlock;
import io.github.nicolasgoyon.folkhold.core.data.TagValues;
import io.github.nicolasgoyon.folkhold.core.sim.economy.Job;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobAssignment;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobPosts;
import io.github.nicolasgoyon.folkhold.core.sim.faction.FactionSpec;
import io.github.nicolasgoyon.folkhold.core.sim.faction.VillageNames;
import io.github.nicolasgoyon.folkhold.core.sim.garrison.GarrisonTraits;
import io.github.nicolasgoyon.folkhold.core.sim.garrison.PostAssignment;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.core.sim.village.BuildingRebuild;
import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillageSize;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.construction.VillageRescues;
import io.github.nicolasgoyon.folkhold.world.economy.Economies;
import io.github.nicolasgoyon.folkhold.world.economy.EconomyData;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.economy.WorkerSkills;
import io.github.nicolasgoyon.folkhold.world.entity.ArcherEntity;
import io.github.nicolasgoyon.folkhold.world.entity.CaptainEntity;
import io.github.nicolasgoyon.folkhold.world.entity.FactionGolemEntity;
import io.github.nicolasgoyon.folkhold.world.entity.FactionUnit;
import io.github.nicolasgoyon.folkhold.world.entity.GuardEntity;
import io.github.nicolasgoyon.folkhold.world.entity.RiderEntity;
import io.github.nicolasgoyon.folkhold.world.entity.VillageCat;
import io.github.nicolasgoyon.folkhold.world.entity.ai.UsePassageGoal;
import io.github.nicolasgoyon.folkhold.world.faction.Cultures;
import io.github.nicolasgoyon.folkhold.world.faction.FactionVisuals;
import io.github.nicolasgoyon.folkhold.world.faction.Reputations;
import io.github.nicolasgoyon.folkhold.world.level.ReadyChunks;
import io.github.nicolasgoyon.folkhold.world.notice.Notices;
import io.github.nicolasgoyon.folkhold.world.registry.ModBlockEntities;
import io.github.nicolasgoyon.folkhold.world.registry.ModEntities;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementData;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.settlement.SimulationProfiler;
import io.github.nicolasgoyon.folkhold.world.village.AlertState;
import io.github.nicolasgoyon.folkhold.world.village.BlockedVillagers;
import io.github.nicolasgoyon.folkhold.world.village.FolkNavigation;
import io.github.nicolasgoyon.folkhold.world.village.Garrison;
import io.github.nicolasgoyon.folkhold.world.village.GarrisonRole;
import io.github.nicolasgoyon.folkhold.world.village.GroundTrapFill;
import io.github.nicolasgoyon.folkhold.world.village.Handymen;
import io.github.nicolasgoyon.folkhold.world.village.HangingGround;
import io.github.nicolasgoyon.folkhold.world.village.RaidHunts;
import io.github.nicolasgoyon.folkhold.world.village.RaidShelters;
import io.github.nicolasgoyon.folkhold.world.village.RingWall;
import io.github.nicolasgoyon.folkhold.world.village.RoundGuards;
import io.github.nicolasgoyon.folkhold.world.village.StoneWall;
import io.github.nicolasgoyon.folkhold.world.village.StrandedVillagers;
import io.github.nicolasgoyon.folkhold.world.village.VillageBedHalves;
import io.github.nicolasgoyon.folkhold.world.village.VillageBeds;
import io.github.nicolasgoyon.folkhold.world.village.VillageBraziers;
import io.github.nicolasgoyon.folkhold.world.village.VillageClearing;
import io.github.nicolasgoyon.folkhold.world.village.VillageExits;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import io.github.nicolasgoyon.folkhold.world.village.VillageGrowth;
import io.github.nicolasgoyon.folkhold.world.village.VillageHearts;
import io.github.nicolasgoyon.folkhold.world.village.VillageHomes;
import io.github.nicolasgoyon.folkhold.world.village.VillageLand;
import io.github.nicolasgoyon.folkhold.world.village.VillageLayout;
import io.github.nicolasgoyon.folkhold.world.village.VillageMarket;
import io.github.nicolasgoyon.folkhold.world.village.VillagePens;
import io.github.nicolasgoyon.folkhold.world.village.VillageRaids;
import io.github.nicolasgoyon.folkhold.world.village.VillageRebuild;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.VillageRepairData;
import io.github.nicolasgoyon.folkhold.world.village.VillageRepairs;
import io.github.nicolasgoyon.folkhold.world.village.VillageSizes;
import io.github.nicolasgoyon.folkhold.world.village.VillageTickets;
import io.github.nicolasgoyon.folkhold.world.village.VillageWalls;
import io.github.nicolasgoyon.folkhold.world.village.WallGates;
import io.github.nicolasgoyon.folkhold.world.village.WallRings;
import io.github.nicolasgoyon.folkhold.world.village.WallStations;
import io.github.nicolasgoyon.folkhold.world.village.WallZones;
import io.github.nicolasgoyon.folkhold.world.village.WarHorn;
import io.github.nicolasgoyon.folkhold.world.village.building.JobSigns;
import io.github.nicolasgoyon.folkhold.world.village.schedule.IdleVillagers;
import io.github.nicolasgoyon.folkhold.world.village.schedule.VillageWorkers;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillagePlanVersion;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.EventHooks;

/**
 * State of a village: id, faction, alert state and garrison. The units of the village keep the position of this block.
 *
 * <p>When a player is in the activation radius, the heart creates the missing units of its garrison.
 *
 * <p>The work of the heart reads and changes the blocks of the village. The heart does this work only when all the
 * chunks of the scan area are ready ({@link #scanArea}): the server thread never waits for the generation of a
 * chunk. While a player is in the activation radius, the heart keeps the chunks of its village loaded with chunk
 * tickets ({@link #holdArea}): the work starts at all the view distances.
 */
public class VillageHeartBlockEntity extends BlockEntity {
    private static final String ID_TAG = "VillageId";
    private static final String ALERT_TAG = "Alert";
    private static final String LAST_THREAT_TAG = "LastThreat";
    private static final String GARRISON_TAG = "Garrison";
    private static final String PENS_TAG = "Pens";
    private static final String RESCUES_TAG = "Rescues";
    /** The heart checks its garrison every 2 seconds. */
    private static final int GARRISON_INTERVAL = 40;
    /** In an alert, the heart rings the bells every 5 seconds. */
    private static final int BELL_INTERVAL = 100;
    /** A unit with a target shares it with the other units of the village at most once each second. */
    private static final int SHARE_INTERVAL = 20;
    /** The heart checks the rotation of the archers every 20 seconds. */
    private static final int ROTATION_INTERVAL = 400;
    /** The heart checks the end of the alert once each second. */
    private static final int CHECK_INTERVAL = 20;
    /** The heart refreshes the chunk tickets of its village every 5 seconds (see {@link #holdArea}). */
    private static final int TICKET_INTERVAL = 100;
    /** At night, the heart does not close a gate with a monster or a raider at this distance or nearer, in blocks. */
    private static final double GATE_ENEMY_DISTANCE = 16.0;
    /** The heart checks the pens of its job buildings at this interval, in ticks (see {@link VillagePens}). */
    private static final int PEN_INTERVAL = 200;
    /** The name of the search of the units in the simulation profiler (see {@link #getUnits()}). */
    public static final String UNITS_PROFILER_NAME = "village units (area search)";

    private UUID villageId = UUID.randomUUID();
    private AlertState alertState = AlertState.CALM;
    private long lastThreatTick;
    private final Garrison garrison = new Garrison();
    private final VillagePens pens = new VillagePens();
    private final Map<UUID, Offense> offenses = new HashMap<>();
    /**
     * Players that attacked the village, with the game time when the hostility ends. All units of the village
     * attack these players on sight. Not saved: a server restart clears the list.
     */
    private final Map<UUID, Long> hostilePlayers = new HashMap<>();
    private final VillageLayout layout = new VillageLayout();
    private static final String LAYOUT_TAG = "Layout";
    private static final String EXITS_TAG = "ExitStairs";
    private static final String NIGHT_TAG = "NightMode";
    private static final String CATS_TAG = "CatsSpawned";
    private static final String CLEARED_TAG = "Cleared";
    private static final String SNOW_CLEARED_TAG = "SnowCleared";
    private static final String GROUND_FILLED_TAG = "GroundFilled";
    private static final String CAT_SPAWN_TAG = "LastCatSpawn";
    private static final String VILLAGERS_TAG = "VillagersSpawned";
    private static final String VILLAGER_SPAWN_TAG = "LastVillagerSpawn";
    private static final String VILLAGERS_FILLING_TAG = "VillagersFilling";
    /** The heart creates this number of villagers at most at each check of the garrison. */
    public static final int VILLAGER_GROUP = 4;
    private static final String FACTION_TAG = "Faction";
    private static final String NAME_TAG = "Name";
    private static final String MARKET_PLOT_TAG = "MarketPlot";
    private static final String LAND_TAG = "LandPieces";
    private static final String LAST_HOME_TAG = "LastHomeTick";
    private static final String LAST_REBUILD_TAG = "LastRebuildTick";
    private static final String GROWN_HOMES_TAG = "GrownHomes";
    private static final String STONE_WALL_TAG = "StoneWall";
    private static final String RING_WALL_TAG = "RingWall";

    /** Name of the village, or null before the village has a faction. */
    @Nullable
    private String villageName;
    /** Id of the faction that owns the village, or null before the first activation. */
    @Nullable
    private String factionId;
    /** A guard on night watch stays at this distance from the gate, toward the heart. */
    private static final int GATE_WATCH_DISTANCE = 2;
    /** The largest distance of the job sign of a job of the water to the water, in blocks. */
    private static final int WATER_REACH = 30;
    /** A faction golem guards a gate at this distance from the middle of the gate, toward the heart. */
    private static final int GOLEM_GATE_DISTANCE = 4;
    /** The first distance of a guard station from a gate or a tower post, toward the heart, in blocks. */
    private static final int STATION_MIN_DISTANCE = 3;
    /** The last distance of a guard station from a gate or a tower post, toward the heart, in blocks. */
    private static final int STATION_MAX_DISTANCE = 8;
    /** A station is on the ground at this number of blocks above the gate or the post or less. */
    private static final int STATION_RISE = 2;
    /** A station is on the ground at this number of blocks under the gate or the post or less. */
    private static final int STATION_DROP = 16;
    /** Two stations are this number of blocks apart or more (horizontal distance). */
    private static final int STATION_SPACING = 4;
    /** A guard on a round goes to the next station at this horizontal distance from its station or less, in blocks. */
    private static final int ROUND_ARRIVED = 3;
    /** The stations of the rounds, in the order of their angle around the heart. Not saved. */
    private List<BlockPos> roundRoute = List.of();
    /** The guards on a round. Not saved: the heart gives the rounds again at each check of the garrison. */
    private Set<UUID> roundGuards = Set.of();
    /** True after the heart closed the gates and lit the braziers for the night. */
    private boolean nightMode;
    /** The period of the day of the last check of the braziers, or null before the first check. Not saved. */
    @Nullable
    private VillageBraziers.Period brazierPeriod;
    /** The handymen at work on the braziers. Not saved: the heart gives the work again after a load. */
    private final Handymen handymen = new Handymen();
    /** The structure pieces of the village for the repairs, or null. Not saved: the heart finds them after a load. */
    @Nullable
    private VillageReference repairReference;
    /** True after the search of {@link #repairReference}. */
    private boolean repairReferenceSearched;
    /** The blocked villagers of the village. Not saved: the villagers wait for the delay again after a load. */
    private final BlockedVillagers blockedVillagers = new BlockedVillagers();
    /** The rescues of the blocked villagers by the builders. The heart saves the blocks of the rescue. */
    private final VillageRescues rescues = new VillageRescues();
    /** The moves of the blocked villagers with no rescue out of their places. Not saved. */
    private final StrandedVillagers strandedVillagers = new StrandedVillagers();
    /** The zones of the wall where the villagers do not walk, or null before the first use. Not saved. */
    @Nullable
    private WallZones wallZones;
    /** The gates of the walls, or null before the first use. Not saved. */
    @Nullable
    private WallGates wallGates;
    /**
     * The beds with no way from their villagers, with the game time of the end of the rule (see
     * {@link VillageHomes#reroute}). The map is not saved.
     */
    private final Map<BlockPos, Long> noWayBeds = new HashMap<>();
    /** The still villagers at night (see {@link VillageHomes#reroute}). The map is not saved. */
    private final Map<UUID, VillageHomes.Watch> restWatches = new HashMap<>();
    /** The positions of the fence gates of the layout (see {@link #gateSet}), or null before the first use. */
    @Nullable
    private LongSet gateSet;
    /** The fence gates of the layout at the last build of {@link #gateSet}. */
    private List<BlockPos> gateSetSource = List.of();
    /** True if the last check of the growth found no free plot for the market. Not saved: the next check sets it. */
    private boolean marketNoSpace;
    /**
     * True if the last check of the growth found no free plot for a new home: no house-workshop of the tried jobs has
     * a piece and a free plot. Not saved: the next check sets it.
     */
    private boolean homeNoSpace;
    /**
     * The kinds of the buildings for which the last check of the growth found no free plot (no piece of the kind, or
     * no free plot that holds it). Not saved: the next check sets it.
     */
    private final Set<String> buildingNoSpace = new HashSet<>();
    /** The plot of the market of the village, or null before the growth starts the market. */
    @Nullable
    private VillageMarket.Plot marketPlot;
    /**
     * The homes of the village structure that grow in place (see {@link VillageGrowth}): the piece of the step of each
     * home, at the origin and with the turn of its piece of the structure.
     */
    private final List<VillageReference.Piece> grownHomes = new ArrayList<>();
    /** The parts of the first wall in stone (see {@link StoneWall}). */
    private final StoneWall.State stoneWall = new StoneWall.State();
    /** The new rings of the village at runtime (see {@link RingWall}). */
    private final RingWall.State ringWall = new RingWall.State();
    /** The game time of the start of the last new home of the growth, or -1 with no such home. */
    private long lastHomeTick = -1;
    private long lastRebuildTick = BuildingRebuild.NEVER;
    /**
     * The fields and the mills that the builders of the village started outside the palisade (see {@link VillageLand}).
     */
    private final List<VillageReference.Piece> landPieces = new ArrayList<>();
    /** The positions of the last repairs, with the game time of their end. Not saved. */
    private final Map<BlockPos, Long> repaired = new HashMap<>();
    /** True when the stairs of the gates are built (see {@link VillageExits}). */
    private boolean exitStairs;
    /** True after the first cats of the village appeared. */
    private boolean catsSpawned;
    /** True after the heart removed the trees of the village (see {@link VillageClearing}). */
    private boolean cleared;
    /** True after the heart replaced the powder snow of the village (see {@link VillageClearing}). */
    private boolean snowCleared;
    /** True after the heart filled the ground traps of the village (see {@link GroundTrapFill}). */
    private boolean groundFilled;
    /** Game time of the last creation of cats. */
    private long lastCatSpawn;
    /** True after the first inhabitants of the village appeared. */
    private boolean villagersSpawned;
    /** True while the heart creates the villagers of an incomplete fill (see {@link #ensureVillagers}). */
    private boolean villagersFilling;
    /** Game time of the last creation of villagers. */
    private long lastVillagerSpawn;
    /** The homes of the last record of the job posts (see {@link #recordJobPosts}), or null. Not saved. */
    @Nullable
    private VillageBeds.Homes homes;
    /** The places of the daily schedule of the workers. Not saved: the next check calculates them again. */
    private final VillageWorkers workers = new VillageWorkers();
    /**
     * The trade place of the last calculation, or null. Not saved: a scan, a request for a scan and a new reference
     * of the village structure clear it.
     */
    @Nullable
    private TradePlaceCache tradePlaceCache;
    /** The number of calculations of the trade place. Not saved. For the tests. */
    private int tradePlaceCalculations;
    /** Game time of the last ring of the bells. Not saved. */
    private long lastBellTick = Long.MIN_VALUE / 2;
    /** The game time of the last sound of the war horn (see {@link WarHorn}). Not saved. */
    private long lastHornTick = Long.MIN_VALUE / 2;
    /** Game time of the last shared target. Not saved. */
    private long lastShareTick = Long.MIN_VALUE / 2;
    /** True after the heart is linked to its settlement. Not saved: the heart links again after a load. */
    private boolean settlementBound;
    /** Players who pillaged the bank of the village. They open the bank chests with no confirmation. Not saved. */
    private final Set<UUID> pillagers = new HashSet<>();
    /** The player who breaks the heart, or null. Not saved. */
    @Nullable
    private ServerPlayer breaker;

    public VillageHeartBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.VILLAGE_HEART.get(), pos, state);
    }

    public UUID getVillageId() {
        return villageId;
    }

    /** True if the heart applied the night: the gates of the village are closed (see {@link #applyDayNight}). */
    public boolean isNightMode() {
        return nightMode;
    }

    public AlertState getAlertState() {
        return alertState;
    }

    /**
     * Records a threat. The village goes to {@link AlertState#ALERT} if it is calm.
     * The units of the village that have no target attack the attacker, if there is one.
     *
     * @param attacker the entity that attacked a unit of the village, or null if the threat is only seen
     */
    public void reportThreat(@Nullable LivingEntity attacker) {
        if (level == null || level.isClientSide()) {
            return;
        }
        if (attacker instanceof Player player && level.getServer() != null
                && Reputations.tier(level.getServer(), player, this).isFriendly()) {
            return;
        }
        lastThreatTick = level.getGameTime();
        if (alertState == AlertState.CALM) {
            setAlertState(AlertState.ALERT);
        }
        if (attacker instanceof Player player) {
            markHostile(player);
        }
        if (attacker != null) {
            for (FactionUnit unit : getUnits()) {
                if (unit.getTarget() == null && unit != attacker && unit.canTargetFromHome(attacker)) {
                    unit.setTarget(attacker);
                }
            }
        }
    }

    /**
     * Puts the player in the list of hostile players of the village, or extends the hostility. The hostility
     * ends after the calm delay (see {@link WorldConfig#CALM_DELAY_SECONDS}) without a new threat from the player.
     *
     * @param player the player
     */
    public void markHostile(Player player) {
        if (level == null || level.isClientSide()) {
            return;
        }
        hostilePlayers.put(player.getUUID(), level.getGameTime() + WorldConfig.CALM_DELAY_SECONDS.get() * 20L);
    }

    /**
     * True if all units of the village attack this player on sight: the player attacked the village, the
     * hostility did not end, and the reputation of the player is not friendly.
     *
     * @param player the player
     * @return true if the player is hostile to the village
     */
    public boolean isHostilePlayer(Player player) {
        Long until = hostilePlayers.get(player.getUUID());
        if (until == null || level == null) {
            return false;
        }
        boolean friendly = level.getServer() != null
                && Reputations.tier(level.getServer(), player, this).isFriendly();
        if (level.getGameTime() > until || friendly) {
            hostilePlayers.remove(player.getUUID());
            return false;
        }
        return true;
    }

    /**
     * Records an offense of a neutral player in the village (a broken block, an opened container).
     * The first offense in the offense window gives a warning. The next offenses make the units attack.
     * Each offense lowers the reputation.
     *
     * @param player the player
     */
    public void recordOffense(ServerPlayer player) {
        if (level == null || level.isClientSide() || factionId == null) {
            return;
        }
        long now = level.getGameTime();
        long window = WorldConfig.REPUTATION_OFFENSE_WINDOW_SECONDS.get() * 20L;
        Offense offense = offenses.computeIfAbsent(player.getUUID(), id -> new Offense());
        if (now - offense.lastTick > window) {
            offense.count = 0;
        }
        offense.count++;
        offense.lastTick = now;
        Reputations.apply(player.level().getServer(), player, factionId, villageId.toString(),
                WorldConfig.REPUTATION_OFFENSE.get());
        if (offense.count == 1) {
            warn(player);
        } else {
            reportThreat(player);
        }
    }

    /** Number of offenses of the player in the current offense window. */
    public int offenseCount(Player player) {
        Offense offense = offenses.get(player.getUUID());
        return offense == null ? 0 : offense.count;
    }

    private void warn(ServerPlayer player) {
        List<FactionUnit> units = getUnits();
        FactionUnit speaker = units.stream()
                .filter(FactionUnit::canSpeak)
                .min((a, b) -> Double.compare(a.distanceToSqr(player), b.distanceToSqr(player)))
                .orElse(null);
        Component name = speaker != null ? speaker.getDisplayName()
                : Component.translatable("entity.folkhold_world.guard");
        Notices.send(player, Component.translatable("message.folkhold_world.warning", name),
                Component.translatable("message.folkhold_world.warning.details"), Notices.Tone.BAD);
        if (speaker != null) {
            speaker.getLookControl().setLookAt(player);
            speaker.playSound(SoundEvents.VILLAGER_NO, 1.0F, 0.8F);
        }
    }

    /** Offenses of one player. Not saved: a server restart clears them. */
    private static final class Offense {
        private int count;
        private long lastTick;
    }

    /**
     * Changes the alert state and saves the change. When the village leaves the calm state, each archer goes to the
     * nearest free tower (see {@link #assignAlertPosts()}), the bells ring, and the war horn of the village sounds
     * (see {@link WarHorn}).
     */
    public void setAlertState(AlertState state) {
        if (alertState != state) {
            boolean wasCalm = alertState == AlertState.CALM;
            alertState = state;
            setChanged();
            if (wasCalm) {
                assignAlertPosts();
                ringBells();
                soundWarHorn();
            }
        }
    }

    /** Sounds the war horn of the village, when the culture of its faction has one (see {@link WarHorn}). */
    private void soundWarHorn() {
        if (level instanceof ServerLevel serverLevel && WarHorn.hasHorn(serverLevel, this)) {
            lastHornTick = level.getGameTime();
            WarHorn.sound(serverLevel, this);
        }
    }

    /**
     * Rings the alarm bells of the village. The vanilla villagers near a bell go into the houses, as in a raid. A
     * bell in a chunk that is not ready does not ring. The loaded workers of the village also hear the bells far from
     * a bell: they stop their daily schedule and hide (see {@link VillageWorkers#hearAlarm}).
     */
    public void ringBells() {
        if (level == null || level.isClientSide()) {
            return;
        }
        lastBellTick = level.getGameTime();
        for (BlockPos bell : layout.bells()) {
            if (!ReadyChunks.isReady(level, bell)) {
                continue;
            }
            BlockState state = level.getBlockState(bell);
            if (state.getBlock() instanceof BellBlock bellBlock) {
                bellBlock.attemptToRing(null, level, bell, null);
            }
        }
        if (level instanceof ServerLevel serverLevel) {
            VillageWorkers.hearAlarm(serverLevel, VillageFolk.inhabitants(serverLevel, worldPosition));
        }
    }

    /**
     * Gives the target of one unit to the other units of the village that have no target, also to the units far
     * from the target. A unit of the village calls this method when it has a target.
     *
     * @param target the target
     */
    public void shareTarget(LivingEntity target) {
        if (level == null || level.isClientSide() || level.getGameTime() - lastShareTick < SHARE_INTERVAL) {
            return;
        }
        lastShareTick = level.getGameTime();
        for (FactionUnit unit : getUnits()) {
            if (unit.getTarget() == null && unit != target && unit.canTargetFromHome(target)) {
                unit.setTarget(target);
            }
        }
    }

    /** The loaded archers of the village. */
    private List<ArcherEntity> archers() {
        return getUnits().stream().filter(ArcherEntity.class::isInstance).map(ArcherEntity.class::cast).toList();
    }

    private List<PostAssignment.Post> postList() {
        List<PostAssignment.Post> result = new ArrayList<>();
        for (int i = 0; i < layout.posts().size(); i++) {
            BlockPos post = layout.posts().get(i);
            int view = i < layout.views().size() ? layout.views().get(i) : 0;
            result.add(new PostAssignment.Post(post.getX(), post.getY(), post.getZ(), view));
        }
        return result;
    }

    private void movePost(FactionUnit unit, BlockPos post) {
        if (!post.equals(unit.getPostPos())) {
            unit.setPostPos(post);
            unit.setHomePos(post);
            garrison.setPost(unit.getUUID(), post);
            setChanged();
        }
    }

    /**
     * Each loaded archer goes to the nearest free valid tower. If possible, only one archer goes on each tower.
     */
    public void assignAlertPosts() {
        if (!layout.isScanned()) {
            return;
        }
        List<ArcherEntity> archers = archers();
        List<PostAssignment.Position> positions = archers.stream()
                .map(archer -> new PostAssignment.Position(archer.getBlockX(), archer.getBlockY(), archer.getBlockZ()))
                .toList();
        int[] posts = PostAssignment.assignNearest(positions, postList(), VillageLayout.MIN_VIEW);
        for (int i = 0; i < archers.size(); i++) {
            if (posts[i] >= 0) {
                movePost(archers.get(i), layout.posts().get(posts[i]));
            }
        }
    }

    /**
     * Calm rotation: each loaded archer moves to another free valid tower with the given chance. The view score
     * of a tower is its weight.
     *
     * @param random the random source
     * @param chance the chance for each archer to move (0 to 1)
     */
    public void rotateArchers(RandomSource random, double chance) {
        if (!layout.isScanned()) {
            return;
        }
        List<PostAssignment.Post> posts = postList();
        List<ArcherEntity> archers = archers();
        for (ArcherEntity archer : archers) {
            if (archer.getTarget() != null || random.nextDouble() >= chance) {
                continue;
            }
            Set<Integer> taken = new HashSet<>();
            for (ArcherEntity other : archers) {
                if (other != archer && other.getPostPos() != null) {
                    taken.add(layout.posts().indexOf(other.getPostPos()));
                }
            }
            int current = archer.getPostPos() == null ? -1 : layout.posts().indexOf(archer.getPostPos());
            SplittableRandom pick = new SplittableRandom(random.nextLong());
            PostAssignment.pickCalm(posts, taken, current, VillageLayout.MIN_VIEW, pick)
                    .ifPresent(index -> movePost(archer, layout.posts().get(index)));
        }
    }

    /**
     * The loaded units of this village: units in the area of the village that are linked to this heart. The
     * simulation profiler records the time of the search ({@link #UNITS_PROFILER_NAME}).
     */
    public List<FactionUnit> getUnits() {
        if (level == null) {
            return List.of();
        }
        long start = System.nanoTime();
        List<FactionUnit> units = level.getEntitiesOfClass(FactionUnit.class, VillageHearts.area(level, worldPosition),
                unit -> worldPosition.equals(unit.getVillagePos()));
        SimulationProfiler.record(UNITS_PROFILER_NAME, System.nanoTime() - start);
        return units;
    }

    public Garrison getGarrison() {
        return garrison;
    }

    /** The id of the faction that owns the village, or null before the first activation. */
    @Nullable
    public String getFactionId() {
        return factionId;
    }

    /**
     * The name of the village, from the culture of its faction (see {@link VillageNames}). The heart makes the name
     * the first time and saves it.
     *
     * @return the name, or null before the village has a faction (or on the client)
     */
    @Nullable
    public String getVillageName() {
        if (villageName == null && level != null) {
            FactionVisuals.faction(level.getServer(), factionId)
                    .flatMap(faction -> Cultures.byId(faction.cultureId()))
                    .ifPresent(culture -> {
                        villageName = VillageNames.name(culture.info(),
                                villageId.getMostSignificantBits() ^ villageId.getLeastSignificantBits());
                        setChanged();
                    });
        }
        return villageName;
    }

    /**
     * Links the heart to its settlement (see {@link Settlements#bind}). After this call, the village has a
     * faction and a name.
     */
    public void ensureSettlement() {
        if (!settlementBound && level instanceof ServerLevel serverLevel) {
            Settlements.bind(serverLevel, this);
            settlementBound = true;
        }
    }

    /**
     * Gives the id, the faction and the name of the settlement to the heart. {@link Settlements#bind} calls this
     * method, and {@link Settlements#restore} calls it before the binding, so that a new heart links to the
     * settlement it restores.
     *
     * @param id        the id of the settlement
     * @param faction   the id of the faction of the settlement
     * @param name      the name of the settlement
     */
    public void adoptSettlement(UUID id, String faction, String name) {
        if (!id.equals(villageId) || !faction.equals(factionId) || !name.equals(villageName)) {
            villageId = id;
            factionId = faction;
            villageName = name;
            setChanged();
        }
    }

    /** The posts, gates and braziers of the village. The heart scans them before the first garrison. */
    public VillageLayout getLayout() {
        return layout;
    }

    /** The pens of the job buildings of the village, with their animals. */
    public VillagePens getPens() {
        return pens;
    }

    /**
     * Puts the gates of the palisade into the settlement: the routes of the caravans go through them (see
     * {@link io.github.nicolasgoyon.folkhold.core.sim.group.RouteGates}). A gate in a chunk that is not loaded is not
     * in the list.
     */
    public void recordGates() {
        if (!(level instanceof ServerLevel serverLevel) || !layout.isScanned()) {
            return;
        }
        List<Settlement.Gate> gates = new ArrayList<>();
        for (VillageExits.Approach approach : VillageExits.approaches(serverLevel, worldPosition, layout.gates())) {
            BlockPos middle = approach.gates().get(approach.gates().size() / 2);
            gates.add(new Settlement.Gate(middle.getX(), middle.getZ(), approach.point().getX(),
                    approach.point().getZ()));
        }
        Settlements.of(serverLevel.getServer(), this).ifPresent(settlement -> {
            if (!gates.isEmpty() && settlement.setGates(gates)) {
                SettlementData.get(serverLevel.getServer()).setDirty();
            }
        });
    }

    /**
     * Records the beds of the homes of the village in the settlement (see {@link VillageBeds}), from the last scan of
     * the village.
     */
    public void recordBeds() {
        if (!(level instanceof ServerLevel serverLevel) || !layout.isScanned()) {
            return;
        }
        int beds = VillageBeds.homeBeds(serverLevel, layout.beds(), repairReference(serverLevel).orElse(null));
        Settlements.of(serverLevel.getServer(), this).ifPresent(settlement -> {
            if (settlement.setBeds(beds)) {
                SettlementData.get(serverLevel.getServer()).setDirty();
            }
        });
    }

    /**
     * Records the number of buildings of each kind in the settlement, from the building signs of the last scan of the
     * village. The gates of the tiers read them (see
     * {@link io.github.nicolasgoyon.folkhold.world.settlement.SettlementLevels}).
     */
    public void recordBuildings() {
        if (!(level instanceof ServerLevel serverLevel) || !layout.isScanned()) {
            return;
        }
        Settlements.of(serverLevel.getServer(), this).ifPresent(settlement -> {
            if (settlement.setBuildings(Optional.of(layout.buildings()))) {
                SettlementData.get(serverLevel.getServer()).setDirty();
            }
        });
    }

    /**
     * Records the job posts of the village in the settlement (see {@link JobPosts}), from the last scan of the village.
     * The posts with a job that trades come first (see {@link JobPosts#order}). A heart with no village structure has
     * no homes to find: its posts stay unknown, and the village keeps the job slots of its level. All the beds of its
     * scan are its home beds.
     *
     * <p>In a village with a free outline, a post of a job of the water (see {@link Job#nearWater}) with water near its
     * sign makes the settlement a settlement next to water, for all its life.
     */
    public void recordJobPosts() {
        if (!(level instanceof ServerLevel serverLevel) || !layout.isScanned()) {
            return;
        }
        Optional<VillageReference> reference = repairReference(serverLevel);
        if (reference.isEmpty()) {
            homes = new VillageBeds.Homes(List.of(), Map.of(), List.copyOf(layout.beds()), 0);
            return;
        }
        homes = VillageBeds.homes(serverLevel, worldPosition, layout.jobSigns(), layout.beds(), reference.get());
        List<JobPosts.Post> scanned = homes.posts();
        Settlements.of(serverLevel.getServer(), this).ifPresent(settlement -> {
            List<JobPosts.Post> posts = JobPosts.order(settlement.jobPosts(), scanned, Merchants::trades);
            if (settlement.setJobPosts(Optional.of(posts))) {
                SettlementData.get(serverLevel.getServer()).setDirty();
            }
            if (!settlement.nearWater() && !reference.get().grounds().isEmpty() && posts.stream()
                    .anyMatch(post -> isAtWater(serverLevel, post))) {
                settlement.setNearWater(true);
                SettlementData.get(serverLevel.getServer()).setDirty();
            }
        });
    }

    /**
     * True if a post has a job of the water and the surface of water is {@link #WATER_REACH} blocks from its sign or
     * less.
     */
    private static boolean isAtWater(ServerLevel level, JobPosts.Post post) {
        Job job = EconomyData.jobs().get(post.jobId());
        if (job == null || !job.nearWater()) {
            return false;
        }
        BlockPos sign = new BlockPos(post.x(), post.y(), post.z());
        return BlockPos.betweenClosedStream(sign.offset(-WATER_REACH, 0, -WATER_REACH),
                sign.offset(WATER_REACH, 0, WATER_REACH)).anyMatch(pos -> level.isLoaded(pos) && level.getFluidState(
                        level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, pos).below()).is(FluidTags.WATER));
    }

    /**
     * Gives a new job to each job post that needs a job (see {@link Economies#needsNewJob} and
     * {@link JobAssignment#renew}): a job sign with no job (for example a blank job sign that a player places in a
     * home), or a job that is not valid in the biome. The heart writes the new job and its icon (the first output item
     * of the job) on the job sign. The blocks of the building do not change. The other jobs do not change: a post with
     * a minimum level above the level of the village, or with no job file, is inactive. The heart does not change the
     * blocks of a legacy village. A post with a sign in a chunk that is not loaded keeps its job until a later check.
     */
    public void renewJobPosts() {
        if (!(level instanceof ServerLevel serverLevel) || !layout.isScanned()) {
            return;
        }
        MinecraftServer server = serverLevel.getServer();
        Settlements.of(server, this).ifPresent(settlement -> {
            if (settlement.legacyJobs() || settlement.jobPosts().isEmpty()) {
                return;
            }
            List<JobPosts.Post> posts = settlement.jobPosts().get();
            Predicate<String> needsJob = job -> Economies.needsNewJob(server, settlement, job);
            if (posts.stream().map(JobPosts.Post::jobId).noneMatch(needsJob)) {
                return;
            }
            List<JobPosts.Post> renewed = JobAssignment.renew(posts, needsJob,
                    Economies.eligibleJobs(server, settlement), Merchants::trades,
                    Settlements.seed(settlement.id()), post -> writeJobSign(serverLevel, post));
            if (!renewed.equals(posts)) {
                settlement.setJobPosts(Optional.of(JobPosts.order(Optional.of(renewed), renewed, Merchants::trades)));
                SettlementData.get(server).setDirty();
                setChanged();
            }
        });
    }

    /** Puts the sign of the job of a post in the place of its job sign. Returns false when the sign is not there. */
    private boolean writeJobSign(ServerLevel serverLevel, JobPosts.Post post) {
        BlockPos pos = new BlockPos(post.x(), post.y(), post.z());
        Optional<String> old = serverLevel.isLoaded(pos) ? JobSigns.jobAt(serverLevel, pos) : Optional.empty();
        if (old.isEmpty()) {
            return false;
        }
        FolkholdWorld.LOGGER.info("Village {}: the job post at {} gets the job {} (job of the sign: '{}')",
                worldPosition, pos, post.jobId(), old.get());
        JobSignBlock.setJob(serverLevel, pos, post.jobId());
        layout.setJob(pos, post.jobId());
        return true;
    }

    /**
     * Removes the trees of the village, replaces its powder snow with snow blocks, and fills its ground traps, once,
     * before its first garrison (see {@link VillageClearing} and {@link GroundTrapFill}). Each of the 3 steps occurs
     * once, and a call does one step at most: the large reads of blocks do not occur in the same tick. A heart with no
     * village structure has nothing to clear. The first step also gives the two halves to each bed (see
     * {@link VillageBedHalves}). The heart waits while a chunk of a step is not ready. The fill of the
     * ground traps applies only in a world of the plan version {@link PlanVersion#GROUND_TRAPS} or later: the villages
     * of an older world keep their ground. The water rule of the fill (the removal of the currents and the leaks)
     * applies only in a world of the plan version {@link PlanVersion#WATER_CURRENTS} or later. The plaza rule of the
     * fill (a dry plaza with a bank against the water) applies only in a world of the plan version
     * {@link PlanVersion#PLAZA_WATER} or later. The column rule of the fill (a cover of a water cell fills its column)
     * applies only in a world of the plan version {@link PlanVersion#COVER_COLUMNS} or later. The solid rule of the
     * fill (a block with no support below it does not fall) applies only in a world of the plan version
     * {@link PlanVersion#SOLID_COVERS} or later. The exit rule of the fill (the dry rule of the check and the stairs
     * out of the low places) applies only in a world of the plan version {@link PlanVersion#GROUND_EXITS} or later. In
     * a world of the plan version {@link PlanVersion#HANGING_GROUND} or later, the heart first holds the natural sand
     * and gravel with no support (see {@link HangingGround}). A village with no template piece, for example a palisade
     * of a test, gets no fill.
     *
     * @param serverLevel the level of the heart
     */
    public void clearTrees(ServerLevel serverLevel) {
        Optional<VillageReference> reference = repairReference(serverLevel);
        if (reference.isEmpty()) {
            cleared = true;
            snowCleared = true;
            groundFilled = true;
            setChanged();
            return;
        }
        if (!cleared) {
            Optional<Integer> removed = VillageClearing.clear(serverLevel, worldPosition, reference.get());
            if (removed.isPresent()) {
                FolkholdWorld.LOGGER.debug("Village {}: {} blocks of trees removed", worldPosition, removed.get());
                int halves = VillageBedHalves.restore(serverLevel, worldPosition, reference.get());
                FolkholdWorld.LOGGER.debug("Village {}: {} halves of beds restored", worldPosition, halves);
                cleared = true;
                setChanged();
            }
            return;
        }
        if (!snowCleared) {
            Optional<Integer> replaced = VillageClearing.replacePowderSnow(serverLevel, worldPosition,
                    reference.get());
            if (replaced.isPresent()) {
                FolkholdWorld.LOGGER.debug("Village {}: {} blocks of powder snow replaced", worldPosition,
                        replaced.get());
                snowCleared = true;
                setChanged();
            }
            return;
        }
        if (!groundFilled) {
            if (VillagePlanVersion.atLeast(PlanVersion.GROUND_TRAPS) && !reference.get().pieces().isEmpty()) {
                int held = VillagePlanVersion.atLeast(PlanVersion.HANGING_GROUND)
                        ? HangingGround.hold(serverLevel, worldPosition, reference.get()) : 0;
                FolkholdWorld.LOGGER.debug("Village {}: {} blocks of hanging ground held", worldPosition, held);
                GroundTrapFill.Report report = GroundTrapFill.fill(serverLevel, worldPosition, reference.get(),
                        VillagePlanVersion.atLeast(PlanVersion.WATER_CURRENTS),
                        VillagePlanVersion.atLeast(PlanVersion.PLAZA_WATER),
                        VillagePlanVersion.atLeast(PlanVersion.COVER_COLUMNS),
                        VillagePlanVersion.atLeast(PlanVersion.SOLID_COVERS),
                        VillagePlanVersion.atLeast(PlanVersion.GROUND_EXITS));
                FolkholdWorld.LOGGER.info("Village {}: {} ground trap cells, {} covers, {} steps, {} stairs and {} "
                        + "water changes in {} rounds, {} trap cells and {} currents and leaks after the "
                        + "fill", worldPosition,
                        report.before(), report.covers(), report.steps(), report.stairs(), report.water(),
                        report.rounds(), report.after(), report.wet());
            }
            groundFilled = true;
            setChanged();
        }
    }

    /**
     * True after the heart removed the trees of the village, replaced its powder snow and filled its ground traps (see
     * {@link #clearTrees}).
     *
     * @return true when the first garrison does not wait for the clearing
     */
    public boolean isCleared() {
        return cleared && snowCleared && groundFilled;
    }

    /**
     * Asks for a new scan of the village (see {@link VillageLayout}): the next check of the garrison scans the
     * blocks again. Examples: the end of a construction site, a bed that a player places or breaks.
     */
    public void requestScan() {
        layout.invalidate();
        tradePlaceCache = null;
        setChanged();
    }

    /**
     * Creates the missing units of the garrison now (see {@link Garrison#ensure}). Before the first garrison and after
     * a request (see {@link #requestScan()}), the heart scans the village. The method does nothing while a chunk of
     * the scan area is not ready ({@link #scanArea}).
     *
     * @param now the game time to use
     */
    public void ensureGarrison(long now) {
        if (!(level instanceof ServerLevel serverLevel)
                || !VillageLayout.isAreaReady(serverLevel, scanArea(serverLevel))) {
            return;
        }
        ensureSettlement();
        if (!layout.isScanned()) {
            layout.scan(serverLevel, scanArea(serverLevel));
            tradePlaceCache = null;
            recordMarketPlot(serverLevel);
            paintBanners();
            setChanged();
        }
        layout.questBoards().forEach(board -> QuestBoardFeature.startUpdates(serverLevel, board));
        if (!exitStairs && VillageExits.build(serverLevel, worldPosition, layout.gates()) >= 0) {
            exitStairs = true;
            setChanged();
        }
        recordGates();
        recordBeds();
        recordBuildings();
        recordJobPosts();
        renewJobPosts();
        if (alertState == AlertState.CALM && ensureCats(serverLevel, now)) {
            setChanged();
        }
        if (alertState == AlertState.CALM && ensureVillagers(serverLevel, now)) {
            setChanged();
        }
        Map<GarrisonRole, List<BlockPos>> posts = Map.of(GarrisonRole.ARCHER, layout.validPosts(),
                GarrisonRole.GOLEM, golemPosts());
        if (garrison.ensure(serverLevel, worldPosition, factionId, alertState == AlertState.CALM, now, posts,
                garrisonTraits())) {
            setChanged();
        }
        assignStations();
    }

    /**
     * The garrison of the level of the settlement of the heart (see {@code garrison} in the level table), with the
     * extra units of the culture of the faction of the heart ({@code culture_garrison}). A heart with no settlement
     * uses the level 1.
     */
    public GarrisonTraits garrisonTraits() {
        int settlementLevel = 1;
        String culture = null;
        if (level != null && level.getServer() != null) {
            settlementLevel = Settlements.of(level.getServer(), this).map(Settlement::level).orElse(1);
            culture = FactionVisuals.faction(level.getServer(), factionId).map(FactionSpec::cultureId).orElse(null);
        }
        return LevelTables.get().traits(settlementLevel).garrison().forCulture(culture);
    }

    /** The loaded cats of this village. */
    public List<VillageCat> getCats() {
        if (level == null) {
            return List.of();
        }
        return level.getEntitiesOfClass(VillageCat.class, VillageHearts.area(level, worldPosition),
                cat -> worldPosition.equals(cat.getVillagePos()));
    }

    /**
     * Number of cats of the village: the number of the level (see {@code cats} in the level table), and at least
     * one cat for each gate.
     */
    public int catCount() {
        int fromLevel = 1;
        if (level != null && level.getServer() != null) {
            fromLevel = Settlements.of(level.getServer(), this)
                    .map(settlement -> LevelTables.get().traits(settlement.level()).cats())
                    .orElse(1);
        }
        return Math.max(fromLevel, catAnchors().size() - 1);
    }

    /**
     * The anchors of the cats: one position inside each gate, then the position next to the heart. The gate
     * blocks of one gate are side by side, so the method keeps one block for each group of gate blocks.
     */
    public List<BlockPos> catAnchors() {
        List<BlockPos> anchors = new ArrayList<>();
        List<BlockPos> seen = new ArrayList<>();
        for (BlockPos gate : floorGates()) {
            boolean sameGate = seen.stream().anyMatch(other -> other.distManhattan(gate) <= 2);
            seen.add(gate);
            if (!sameGate) {
                anchors.add(gateWatchPosition(gate));
            }
        }
        anchors.add(worldPosition.offset(2, 0, 2));
        return anchors;
    }

    /**
     * Creates the missing cats of the village. The first cats appear at once. A dead cat comes back after the
     * refill delay of the garrison.
     *
     * @param serverLevel the level
     * @param now         the current game time
     * @return true if the heart must save
     */
    private boolean ensureCats(ServerLevel serverLevel, long now) {
        List<VillageCat> cats = getCats();
        int missing = catCount() - cats.size();
        long refill = WorldConfig.GARRISON_REFILL_DELAY_SECONDS.get() * 20L;
        if (missing <= 0 || (catsSpawned && now - lastCatSpawn < refill)) {
            return false;
        }
        List<BlockPos> anchors = catAnchors();
        for (int i = 0; i < missing; i++) {
            BlockPos anchor = anchors.get((cats.size() + i) % anchors.size());
            VillageCat cat = ModEntities.VILLAGE_CAT.get().create(serverLevel, EntitySpawnReason.EVENT);
            if (cat == null) {
                continue;
            }
            cat.snapTo(anchor.getX() + 0.5, anchor.getY(), anchor.getZ() + 0.5,
                    serverLevel.getRandom().nextFloat() * 360.0F, 0.0F);
            cat.setAnchorPos(anchor);
            cat.setVillagePos(worldPosition);
            EventHooks.finalizeMobSpawn(cat, serverLevel, serverLevel.getCurrentDifficultyAt(anchor),
                    EntitySpawnReason.STRUCTURE, null);
            serverLevel.addFreshEntity(cat);
        }
        catsSpawned = true;
        lastCatSpawn = now;
        return true;
    }

    /**
     * Creates the missing villagers of the village: the inhabitants ({@link VillageFolk#inhabitantCount}) with the
     * professions of the settlement ({@link VillageFolk#professions}). When the jobs change, the inhabitants get the
     * new professions at once ({@link VillageFolk#assign}). Then the inhabitants get their beds ({@link VillageHomes})
     * and the workers get the places of their daily schedule ({@link VillageWorkers}) and the skill level of their
     * posts ({@link WorkerSkills}).
     *
     * <ul>
     *   <li>The villagers appear in groups of {@link #VILLAGER_GROUP} at most, one group at each call. A large
     *       village fills in some seconds, with no spike of work on the server.</li>
     *   <li>The first villagers of the village and the rest of an incomplete fill come at the next calls. After a
     *       complete fill, the missing villagers (a dead villager, a larger population) come after the refill delay
     *       of the garrison.</li>
     * </ul>
     *
     * @param serverLevel the level
     * @param now         the current game time
     * @return true if the heart must save
     */
    private boolean ensureVillagers(ServerLevel serverLevel, long now) {
        Optional<Settlement> settlement = Settlements.of(serverLevel.getServer(), this).filter(Settlement::isActive);
        if (settlement.isEmpty()) {
            return false;
        }
        List<VillageFolk.Seat> seats = VillageFolk.seats(settlement.get(),
                VillageFolk.inhabitantCount(settlement.get()));
        List<Villager> inhabitants = VillageFolk.inhabitants(serverLevel, worldPosition);
        List<BlockPos> beds = homeBeds(settlement.get(), seats);
        // A village has an inhabitant only if it has a bed for it: only a place with a bed is a wanted villager.
        List<VillagerProfession> wanted = new ArrayList<>();
        for (int i = 0; i < seats.size() && i < beds.size(); i++) {
            if (beds.get(i) != null) {
                wanted.add(seats.get(i).profession());
            }
        }
        List<VillagerProfession> missingInhabitants =
                VillageFolk.assign(VillageFolk.members(serverLevel, worldPosition),
                wanted);
        VillageHomes.freeEmptyBeds(serverLevel, worldPosition, homeBedList());
        VillageHomes.claim(serverLevel, worldPosition, inhabitants, seats, beds, noWayBeds.keySet(), homeBedList());
        VillageHomes.lieDown(serverLevel, inhabitants);
        List<PathfinderMob> mobs = new ArrayList<>(inhabitants);
        mobs.addAll(getUnits());
        blockedVillagers.update(worldPosition, mobs, now);
        VillageHomes.reroute(serverLevel, inhabitants, layout.beds(), noWayBeds, restWatches,
                blockedVillagers::isBlocked);
        VillageHomes.restWithNoBed(serverLevel, worldPosition, inhabitants);
        IdleVillagers.update(serverLevel, inhabitants);
        workers.update(serverLevel, this, inhabitants, seats, beds, settlement.get().jobPosts().orElse(List.of()));
        WorkerSkills.applyAll(settlement.get(), inhabitants);
        FolkNavigation.leaveWall(worldPosition, wallZones(serverLevel), inhabitants);
        List<UUID> pinnedIds = blockedVillagers.pinned();
        FolkNavigation.leaveCurrent(serverLevel, worldPosition, mobs.stream()
                .filter(mob -> pinnedIds.contains(mob.getUUID())).toList());
        List<UUID> pinnedAgainIds = blockedVillagers.pinnedAgain();
        FolkNavigation.leaveCurrentToPlace(serverLevel, blockedVillagers, mobs.stream()
                .filter(mob -> pinnedAgainIds.contains(mob.getUUID())).toList());
        List<UUID> blockedIds = blockedVillagers.blocked();
        FolkNavigation.stepDown(serverLevel, worldPosition, mobs.stream()
                .filter(mob -> blockedIds.contains(mob.getUUID())).toList());
        FolkNavigation.jumpOffWall(worldPosition, wallZones(serverLevel), inhabitants.stream()
                .filter(villager -> blockedIds.contains(villager.getUUID())).toList());
        rescues.update(serverLevel, worldPosition, blockedVillagers.blocked(), now);
        strandedVillagers.update(serverLevel, worldPosition, inhabitants, blockedVillagers, rescues, now);
        int missing = missingInhabitants.size();
        if (missing == 0) {
            boolean changed = villagersFilling;
            villagersFilling = false;
            return changed;
        }
        long refill = WorldConfig.GARRISON_REFILL_DELAY_SECONDS.get() * 20L;
        if (villagersSpawned && !villagersFilling && now - lastVillagerSpawn < refill) {
            return false;
        }
        int spawned = 0;
        for (VillagerProfession profession : missingInhabitants) {
            if (spawned >= VILLAGER_GROUP) {
                break;
            }
            VillageFolk.spawn(serverLevel, worldPosition, profession);
            spawned++;
        }
        // Each new villager gets the bed of its place at once: no vanilla rule gives it an other bed first.
        VillageHomes.claim(serverLevel, worldPosition, VillageFolk.inhabitants(serverLevel, worldPosition), seats, beds,
                noWayBeds.keySet(), homeBedList());
        villagersSpawned = true;
        villagersFilling = spawned < missing;
        lastVillagerSpawn = now;
        return true;
    }

    /**
     * Gives to the loaded inhabitants the beds of their places (see {@link VillageHomes}): the household of a home
     * sleeps in the home. A village with no list of posts keeps the vanilla rules for the beds.
     *
     * @return the number of villagers with a new bed
     */
    public int claimHomeBeds() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return 0;
        }
        return Settlements.of(serverLevel.getServer(), this).map(settlement -> {
            List<VillageFolk.Seat> seats = VillageFolk.seats(settlement, VillageFolk.inhabitantCount(settlement));
            return VillageHomes.claim(serverLevel, worldPosition, VillageFolk.inhabitants(serverLevel, worldPosition),
                    seats, homeBeds(settlement, seats), noWayBeds.keySet(), homeBedList());
        }).orElse(0);
    }

    /**
     * Gives to the loaded workers their daily schedule, their job sign and their meeting point (see
     * {@link VillageWorkers}).
     *
     * @return the number of changes in the brains of the workers
     */
    public int updateWorkers() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return 0;
        }
        return Settlements.of(serverLevel.getServer(), this).map(settlement -> {
            List<VillageFolk.Seat> seats = VillageFolk.seats(settlement, VillageFolk.inhabitantCount(settlement));
            return workers.update(serverLevel, this, VillageFolk.inhabitants(serverLevel, worldPosition), seats,
                    homeBeds(settlement, seats), settlement.jobPosts().orElse(List.of()));
        }).orElse(0);
    }

    /** The places of the daily schedule of the workers. */
    public VillageWorkers workers() {
        return workers;
    }

    /** The beds of the homes of the village (see {@link VillageBeds.Homes#beds}), or none before the first scan. */
    private List<BlockPos> homeBedList() {
        return homes == null ? List.of() : homes.beds();
    }

    /**
     * The bed of each place (see {@link VillageHomes#beds}). In a village with no list of posts, each place gets a bed
     * of the village. Before the first record of the homes, no place has a bed.
     */
    private List<BlockPos> homeBeds(Settlement settlement, List<VillageFolk.Seat> seats) {
        if (homes == null) {
            return List.of();
        }
        return VillageHomes.beds(seats, settlement.jobPosts().orElse(List.of()), homes);
    }

    /** Gives the banner of the faction to the banners of the village. */
    private void paintBanners() {
        if (level == null) {
            return;
        }
        FactionVisuals.faction(level.getServer(), factionId)
                .ifPresent(faction -> layout.banners().forEach(pos -> FactionVisuals.paintBanner(level, pos, faction)));
    }

    /**
     * Records the death of a unit of this village.
     *
     * @param unitId the id of the unit
     */
    public void onUnitDied(UUID unitId) {
        if (level != null && garrison.onUnitDied(unitId, level.getGameTime())) {
            setChanged();
        }
    }

    /**
     * Keeps the chunks of the village loaded and alive for {@link VillageTickets#LIFESPAN} ticks (see
     * {@link VillageTickets}).
     * The chunks are the chunks of the box of the clearing (see {@link VillageClearing#box}), or of the scan area for a
     * heart with no village structure. The box of the clearing contains the scan area, the band of the powder snow and
     * the approaches of the gates. Thus the clearing, the scan, the garrison and the villagers do not wait for the
     * view distance of a player. The entities of these chunks tick, up to the limit {@code villageTickingChunks}: a
     * villager in the outer band of a capital does not stop out of the simulation distance of the player.
     *
     * @param serverLevel the level of the heart
     * @return the number of chunks with a ticket
     */
    public int holdArea(ServerLevel serverLevel) {
        BoundingBox box = repairReference(serverLevel).flatMap(VillageClearing::box)
                .orElseGet(() -> scanArea(serverLevel));
        return VillageTickets.hold(serverLevel, worldPosition, box, WorldConfig.VILLAGE_TICKING_CHUNKS.get());
    }

    /**
     * The scan area of the village (see {@link VillageLayout#area}): the area of the village structure, or a box around
     * the heart.
     *
     * @param serverLevel the level of the heart
     * @return the box
     */
    public BoundingBox scanArea(ServerLevel serverLevel) {
        return VillageLayout.area(worldPosition, repairReference(serverLevel).orElse(null));
    }

    /**
     * The structure pieces of the village for the repairs (see {@link VillageRepairs}). The heart looks for them once
     * after a load.
     *
     * @param serverLevel the level of the heart
     * @return the pieces, or empty for a heart outside a village structure
     */
    public Optional<VillageReference> repairReference(ServerLevel serverLevel) {
        if (!repairReferenceSearched) {
            repairReferenceSearched = true;
            repairReference = VillageReference.find(serverLevel, worldPosition).orElse(null);
        }
        Optional<VillageReference> rings = ringWall.reference(serverLevel);
        return Optional.ofNullable(repairReference)
                .map(stoneWall::apply)
                .map(reference -> rings.map(reference::with).orElse(reference))
                .map(reference -> reference.withReplaced(grownHomes));
    }

    /**
     * The new rings of the village at runtime: the pieces of the planned rings and the parts with a site (see
     * {@link RingWall}). The reference of the repairs has the parts with a site (see {@link #repairReference}).
     */
    public RingWall.State ringWall() {
        return ringWall;
    }

    /**
     * The parts of the new rings changed: the zones of the wall come again from the reference, and the area of the
     * village follows the reference.
     *
     * @param serverLevel the level of the heart
     */
    public void onRingWallChanged(ServerLevel serverLevel) {
        wallZones = null;
        wallGates = null;
        tradePlaceCache = null;
        VillageHearts.register(serverLevel, worldPosition,
                repairReference(serverLevel).flatMap(VillageReference::area));
        setChanged();
    }

    /**
     * The stone wall of the village: the parts of its first wall that its builders changed into stone (see
     * {@link StoneWall}). The reference of the repairs has these parts (see {@link #repairReference}).
     */
    public StoneWall.State stoneWall() {
        return stoneWall;
    }

    /** The parts of the stone wall changed: the zones of the wall come again from the reference. */
    public void onStoneWallChanged() {
        wallZones = null;
        wallGates = null;
        setChanged();
    }

    /**
     * The homes of the village structure with another piece: the piece of the step of each home that grows in place
     * (see {@link VillageGrowth}), and the new piece of each rebuilt building (see {@link VillageRebuild}). The
     * reference of the repairs has these pieces (see {@link #repairReference}).
     *
     * @return the pieces, in the order of their last change
     */
    public List<VillageReference.Piece> grownHomes() {
        return Collections.unmodifiableList(grownHomes);
    }

    /**
     * Records the piece of the next step of a home that grows in place, or the new piece of a rebuilt building. The
     * piece takes the place of the piece with the same origin and the same turn.
     *
     * @param piece the new piece
     */
    public void addGrownHome(VillageReference.Piece piece) {
        grownHomes.removeIf(found -> found.origin().equals(piece.origin()) && found.rotation() == piece.rotation());
        grownHomes.add(piece);
        wallZones = null;
        wallGates = null;
        setChanged();
    }

    /** The rescues of the blocked villagers by the builders of the village (see {@link VillageRescues}). */
    public VillageRescues rescues() {
        return rescues;
    }

    /** The blocked villagers of the village (see {@link BlockedVillagers}). The heart screen shows their number. */
    public BlockedVillagers blockedVillagers() {
        return blockedVillagers;
    }

    /**
     * The zones of the wall of the village where its villagers do not walk (see {@link WallZones} and
     * {@link FolkNavigation}): the towers and the tops of the palisade, from the structure pieces of the village.
     *
     * @param serverLevel the level of the heart
     * @return the zones, or {@link WallZones#NONE} for a heart outside a village structure
     */
    public WallZones wallZones(ServerLevel serverLevel) {
        if (wallZones == null) {
            wallZones = repairReference(serverLevel)
                    .map(reference -> WallZones.of(serverLevel.getStructureManager(), reference))
                    .orElse(WallZones.NONE);
        }
        return wallZones;
    }

    /**
     * The gates of the walls of the village, from the structure pieces of the village.
     *
     * @param serverLevel the level of the heart
     * @return the gates, or {@link WallGates#NONE} for a heart outside a village structure
     */
    public WallGates wallGates(ServerLevel serverLevel) {
        if (wallGates == null) {
            wallGates = repairReference(serverLevel)
                    .map(reference -> WallGates.of(serverLevel, reference))
                    .orElse(WallGates.NONE);
        }
        return wallGates;
    }

    /**
     * The positions of the fence gates of the gates of the village (see {@link VillageLayout#gates}), as a set of
     * {@link BlockPos#asLong} values. The set follows the last scan of the layout. The path finder of the villagers
     * reads it (see {@link FolkNavigation}).
     *
     * @return the positions, read only
     */
    public LongSet gateSet() {
        List<BlockPos> gates = layout.gates();
        if (gateSet == null || !gateSetSource.equals(gates)) {
            LongSet set = new LongOpenHashSet(gates.size());
            gates.forEach(gate -> set.add(gate.asLong()));
            gateSet = LongSets.unmodifiable(set);
            gateSetSource = List.copyOf(gates);
        }
        return gateSet;
    }

    /**
     * Sets the structure pieces of the village for the repairs, for example for a village that a test places.
     *
     * @param reference the pieces, or null for no repairs
     */
    public void setRepairReference(@Nullable VillageReference reference) {
        repairReference = reference;
        repairReferenceSearched = true;
        wallZones = null;
        wallGates = null;
        tradePlaceCache = null;
        if (level != null) {
            VillageHearts.register(level, worldPosition,
                    Optional.ofNullable(reference).flatMap(VillageReference::area));
        }
    }

    /** True if the last check of the growth found no free plot for the market (see {@link VillageMarket.State}). */
    public boolean isMarketNoSpace() {
        return marketNoSpace;
    }

    /** Records the result of the last check of the growth for the market (see {@link VillageGrowth}). */
    public void setMarketNoSpace(boolean noSpace) {
        marketNoSpace = noSpace;
    }

    /**
     * True if the last check of the growth found no free plot for a new home (see {@link VillageGrowth}): the village
     * needs a home or a first post, and no house-workshop of the tried jobs has a piece and a free plot. The heart
     * screen shows it.
     */
    public boolean isHomeNoSpace() {
        return homeNoSpace;
    }

    /**
     * The homes of the last record of the job posts (see {@link #recordJobPosts}). The heart screen shows the number
     * of homes with no post.
     *
     * @return the homes, or empty before the first record after a load
     */
    public Optional<VillageBeds.Homes> homes() {
        return Optional.ofNullable(homes);
    }

    /**
     * True if the last check of the growth found no free plot for a building of a kind (see {@link VillageGrowth}).
     * The heart screen shows it (see
     * {@link io.github.nicolasgoyon.folkhold.world.village.VillageGrowthInfo}).
     *
     * @param kind the kind of the building, for example {@code storehouse}
     * @return true with no free plot
     */
    public boolean isBuildingNoSpace(String kind) {
        return buildingNoSpace.contains(kind);
    }

    /** Records the result of the last check of the growth for a building of a kind (see {@link VillageGrowth}). */
    public void setBuildingNoSpace(String kind, boolean noSpace) {
        if (noSpace) {
            buildingNoSpace.add(kind);
        } else {
            buildingNoSpace.remove(kind);
        }
    }

    /** Records the result of the last check of the growth for a new home (see {@link VillageGrowth}). */
    public void setHomeNoSpace(boolean noSpace) {
        homeNoSpace = noSpace;
    }

    /**
     * The game time of the start of the last new home of the growth (see {@link VillageGrowth#homeNeed}).
     *
     * @return the game time, or -1 when the growth started no new home
     */
    public long lastHomeTick() {
        return lastHomeTick;
    }

    /**
     * The game time of the start of the last rebuild of a building (see {@link VillageRebuild}).
     *
     * @return the game time, or {@link BuildingRebuild#NEVER}
     */
    public long lastRebuildTick() {
        return lastRebuildTick;
    }

    /** Records the start of a rebuild. */
    public void setLastRebuildTick(long tick) {
        lastRebuildTick = tick;
        setChanged();
    }

    /** Records the start of a new home of the growth. */
    public void setLastHomeTick(long tick) {
        if (lastHomeTick != tick) {
            lastHomeTick = tick;
            setChanged();
        }
    }

    /**
     * The plot of the market of the village (see {@link VillageMarket.Plot}). The growth builds the market again on
     * this plot when the market is broken or not finished.
     *
     * @return the plot, or empty before the growth starts the market
     */
    public Optional<VillageMarket.Plot> marketPlot() {
        return Optional.ofNullable(marketPlot);
    }

    /**
     * Scans the village again now when a market sign of the scan is not a market any more: a player, a raid or an
     * explosion broke the market sign or the market post. No block event tells the heart about all these changes.
     * Then the market is not in the scan, and the growth builds it again on its plot (see {@link VillageGrowth}). The
     * growth calls this method before its steps: with the setting {@code construction.growth} on, builders and no
     * site. A market sign or a market post in a chunk that is not ready is not broken.
     *
     * @param serverLevel the level of the heart
     * @return true if the heart scanned the village
     */
    public boolean checkMarkets(ServerLevel serverLevel) {
        boolean broken = layout.markets().stream().anyMatch(pos -> VillageLayout.isMarketBroken(serverLevel, pos));
        if (!broken || !VillageLayout.isAreaReady(serverLevel, scanArea(serverLevel))) {
            return false;
        }
        layout.scan(serverLevel, scanArea(serverLevel));
        tradePlaceCache = null;
        recordMarketPlot(serverLevel);
        recordBuildings();
        paintBanners();
        setChanged();
        return true;
    }

    /**
     * Records the plot of a market of the village structure after a scan: the market piece that holds the first market
     * sign. A heart with a plot keeps it.
     */
    private void recordMarketPlot(ServerLevel serverLevel) {
        if (marketPlot != null || layout.markets().isEmpty()) {
            return;
        }
        repairReference(serverLevel)
                .flatMap(reference -> VillageMarket.generatedPlot(serverLevel, reference, layout.markets().get(0)))
                .ifPresent(this::setMarketPlot);
    }

    /**
     * The fields and the mills that the builders of the village started outside the palisade (see
     * {@link VillageLand}), in the order of their start.
     *
     * @return the land pieces
     */
    public List<VillageReference.Piece> landPieces() {
        return Collections.unmodifiableList(landPieces);
    }

    /**
     * Records a field or a mill that the builders of the village start (see {@link VillageLand}).
     *
     * @param piece the land piece
     */
    public void addLandPiece(VillageReference.Piece piece) {
        landPieces.add(piece);
        setChanged();
    }

    /**
     * Sets the plot of the market of the village (see {@link VillageGrowth}).
     *
     * @param plot the plot, or null for no plot
     */
    public void setMarketPlot(@Nullable VillageMarket.Plot plot) {
        if (!Objects.equals(marketPlot, plot)) {
            marketPlot = plot;
            setChanged();
        }
    }

    /**
     * The trade place of the village: the area of its market, or the area of its plaza with no market (see
     * {@link VillageMarket}). The heart keeps the result until the next scan, a request for a scan, a change of the
     * market signs of the scan or a new reference of the village structure. Thus a trade or a check of the workers
     * does not calculate the place again.
     *
     * @param serverLevel the level of the heart
     * @return the trade place
     */
    public VillageMarket.TradePlace tradePlace(ServerLevel serverLevel) {
        TradePlaceCache cache = tradePlaceCache;
        if (cache == null || !cache.markets().equals(layout.markets())) {
            tradePlaceCalculations++;
            cache = new TradePlaceCache(List.copyOf(layout.markets()), VillageMarket.tradePlace(serverLevel, this));
            tradePlaceCache = cache;
        }
        return cache.place();
    }

    /** The number of calculations of the trade place since the creation of this heart. For the tests. */
    public int tradePlaceCalculations() {
        return tradePlaceCalculations;
    }

    /** A trade place and the market signs of the scan that gave it. */
    private record TradePlaceCache(List<BlockPos> markets, VillageMarket.TradePlace place) {
    }

    /**
     * The state of the market of the village (see {@link VillageMarket}).
     *
     * @param serverLevel the level of the heart
     * @return the state
     */
    public VillageMarket.State marketState(ServerLevel serverLevel) {
        return VillageMarket.state(serverLevel, this);
    }

    /** True if a repair of the village ended at a position less than {@link VillageRepairs#RETRY_TICKS} ago. */
    public boolean isRecentlyRepaired(BlockPos pos, long now) {
        Long end = repaired.get(pos);
        return end != null && now - end < VillageRepairs.RETRY_TICKS;
    }

    /**
     * Records the end of a repair: the heart keeps its positions, and gives the color of the faction to the banners
     * again.
     *
     * @param positions the positions of the repair
     * @param now       the game time
     */
    public void onRepaired(Set<BlockPos> positions, long now) {
        repaired.values().removeIf(end -> now - end >= VillageRepairs.RETRY_TICKS);
        positions.forEach(pos -> repaired.put(pos.immutable(), now));
        paintBanners();
    }

    /**
     * Applies the day or the night state to the village.
     *
     * <ul>
     *   <li>Night: the gates close, the braziers burn, and the guards (not the captain, not the units with a
     *       post) watch the gates. A gate with an entity in it, or on the path of a mob near it, stays open (see
     *       {@link UsePassageGoal#isFree}). Thus a gate does not close on a villager that walks through it to its
     *       bed. The check of the heart closes this gate when it is free (see {@link #closeGates}).</li>
     *   <li>Day: the gates open, and the guards go back to their day stations (see {@link #assignStations()}). In a
     *       village with no handymen, the braziers go out. In a village with handymen, the braziers burn until the
     *       handymen put them out in the morning (see {@link VillageBraziers}).</li>
     *   <li>A campfire of the layout becomes a brazier of the block library, which does not burn the entities.</li>
     * </ul>
     *
     * @param night true for the night state
     */
    public void applyDayNight(boolean night) {
        if (level == null || level.isClientSide()) {
            return;
        }
        nightMode = night;
        setChanged();
        boolean soundPlayed = false;
        for (BlockPos gate : layout.gates()) {
            BlockState gateState = level.getBlockState(gate);
            if (gateState.getBlock() instanceof FenceGateBlock && gateState.getValue(FenceGateBlock.OPEN) == night
                    && (!night || UsePassageGoal.isFree(level, gate))) {
                level.setBlock(gate, gateState.setValue(FenceGateBlock.OPEN, !night), Block.UPDATE_ALL);
                if (!soundPlayed) {
                    level.playSound(null, gate, night ? SoundEvents.FENCE_GATE_CLOSE : SoundEvents.FENCE_GATE_OPEN,
                            SoundSource.BLOCKS, 1.0F, 1.0F);
                    soundPlayed = true;
                }
            }
        }
        if (night || !(level instanceof ServerLevel serverLevel) || !Handymen.exist(serverLevel, worldPosition)) {
            setBraziers(night);
        }
        assignStations();
        assignGateWatch(night);
    }

    /**
     * Closes the open fence gates of the gates of the village at night, at each check of the heart in a calm
     * village. A gate with an entity in it, or on the path of a mob near it, stays open (see
     * {@link UsePassageGoal#isFree}). A gate with a monster or a raider at {@value #GATE_ENEMY_DISTANCE} blocks or
     * nearer also stays open: a raider keeps the gate that it forced. Thus a gate stays closed at night when the mob
     * that opened it did not close it, for example a unit with an entity near the gate at the end of its goal. A
     * villager or a unit with a path through the gate opens it again.
     *
     * @return the number of fence gates that the heart closed
     */
    public int closeGates() {
        if (level == null || level.isClientSide()) {
            return 0;
        }
        int count = 0;
        for (BlockPos gate : layout.gates()) {
            BlockState gateState = level.getBlockState(gate);
            if (gateState.getBlock() instanceof FenceGateBlock && gateState.getValue(FenceGateBlock.OPEN)
                    && UsePassageGoal.isFree(level, gate) && level.getEntitiesOfClass(Mob.class,
                            new AABB(gate).inflate(GATE_ENEMY_DISTANCE), mob -> mob instanceof Enemy).isEmpty()) {
                level.setBlock(gate, gateState.setValue(FenceGateBlock.OPEN, false), Block.UPDATE_ALL);
                if (count == 0) {
                    level.playSound(null, gate, SoundEvents.FENCE_GATE_CLOSE, SoundSource.BLOCKS, 1.0F, 1.0F);
                }
                count++;
            }
        }
        return count;
    }

    /** Lights all the braziers of the village, or puts them all out. */
    private void setBraziers(boolean lit) {
        if (level == null) {
            return;
        }
        for (BlockPos brazier : layout.braziers()) {
            VillageBraziers.set(level, brazier, lit);
        }
    }

    /**
     * The work of the braziers at each check. At the start of the day, the heart puts out the braziers that burn: the
     * braziers that the handymen did not put out in the morning. Then the heart gives the work of the current period
     * to the handymen: in the evening they light the braziers, in the morning they put them out.
     */
    private void updateBraziers(ServerLevel serverLevel) {
        VillageBraziers.Period period = VillageBraziers.period(serverLevel.getOverworldClockTime(), nightMode);
        if (period != brazierPeriod) {
            brazierPeriod = period;
            if (period == VillageBraziers.Period.DAY) {
                setBraziers(false);
            }
        }
        Optional<Boolean> lit = switch (period) {
            case EVENING -> Optional.of(true);
            case MORNING -> Optional.of(false);
            case DAY, NIGHT -> Optional.empty();
        };
        handymen.update(serverLevel, worldPosition, layout.braziers(), lit);
    }

    /**
     * Gives a night position to each loaded guard with no post (not the captain) and to each loaded rider, or removes
     * it by day.
     *
     * <ul>
     *   <li>A guard with a station watches the gate of the wall of its station that is nearest to its station. The
     *       wall of a gate and of a station comes from {@link #walls}. Thus the guard does not go
     *       through the gates of the other walls at the start of the night, and the heart can close them.</li>
     *   <li>A guard with no station, or with a station on a wall with no gate, watches the gates of the village in
     *       turn.</li>
     *   <li>A rider stays near the heart: its patrol outside the walls stops at night (see
     *       {@link io.github.nicolasgoyon.folkhold.world.entity.ai.RiderPatrolGoal}).</li>
     * </ul>
     *
     * @param night true for the night state
     */
    private void assignGateWatch(boolean night) {
        List<BlockPos> gates = floorGates();
        Map<BlockPos, BlockPos> wallWatches = night && !gates.isEmpty() ? wallGateWatches() : Map.of();
        int index = 0;
        for (FactionUnit unit : getUnits()) {
            if (unit instanceof RiderEntity) {
                unit.setNightPos(night ? worldPosition : null);
                continue;
            }
            if (!(unit instanceof GuardEntity) || unit instanceof CaptainEntity || unit.getPostPos() != null) {
                continue;
            }
            if (night && !gates.isEmpty()) {
                BlockPos station = unit.getStationPos();
                BlockPos watch = station == null ? null : wallWatches.get(station);
                if (watch == null) {
                    watch = gateWatchPosition(gates.get(index % gates.size()));
                    index++;
                }
                unit.setNightPos(watch);
            } else {
                unit.setNightPos(null);
            }
        }
    }

    /**
     * The night watch position of each station: the watch position of the gate of the same wall that is nearest to
     * the station. The middle of each gate, at the floor of the gate, gives its wall and its watch position. A station
     * on a wall with no gate is not in the map.
     */
    private Map<BlockPos, BlockPos> wallGateWatches() {
        List<Station> stations = stations();
        List<BlockPos> gates = new ArrayList<>();
        for (List<BlockPos> gate : gateGroups()) {
            BlockPos middle = gate.get(gate.size() / 2);
            gates.add(middle.atY(gate.stream().mapToInt(BlockPos::getY).min().orElse(middle.getY())));
        }
        List<Station> sources = new ArrayList<>(stations);
        gates.forEach(gate -> sources.add(new Station(gate, gate, true)));
        int[] walls = walls(sources);
        Map<BlockPos, BlockPos> watches = new HashMap<>();
        for (int i = 0; i < stations.size(); i++) {
            BlockPos station = stations.get(i).pos();
            int wall = walls[i];
            IntStream.range(0, gates.size()).filter(gate -> walls[stations.size() + gate] == wall)
                    .mapToObj(gate -> gateWatchPosition(gates.get(gate)))
                    .min(Comparator.comparingDouble(watch -> watch.distSqr(station)))
                    .ifPresent(watch -> watches.put(station, watch));
        }
        return watches;
    }

    /**
     * Gives a day station to each loaded guard with no post (not the captain), see {@link #guardStations()}.
     *
     * <ul>
     *   <li>Rounds: in a village with rings, a share of the guards walks rounds (see {@link RoundGuards}). Their
     *       route is the list of the stations in the order of their angle around the heart (see
     *       {@link #advanceRounds()}). At least one guard keeps a station, and a route has 3 stations or more. A guard
     *       on a round keeps its station of the route, else it starts at its own part of the route.</li>
     *   <li>The other guards, in the order of their UUIDs, go to the walls (see {@link #walls}). Each wall
     *       gets a share of the guards in proportion to its stations, and 1 guard at least (see
     *       {@link WallStations}). The guards of a wall share its stations in turn, the gates first: each station of
     *       the wall gets a guard before a station gets a second guard.</li>
     *   <li>With the option {@code guardStations} off, or with no station, the guards have no station and stay near
     *       their home.</li>
     * </ul>
     */
    private void assignStations() {
        List<Station> all = WorldConfig.GUARD_STATIONS.get() ? stations() : List.of();
        List<BlockPos> stations = all.stream().map(Station::pos).toList();
        List<FactionUnit> guards = getUnits().stream()
                .filter(unit -> unit instanceof GuardEntity && !(unit instanceof CaptainEntity)
                        && unit.getPostPos() == null)
                .sorted(Comparator.comparing(FactionUnit::getUUID))
                .toList();
        int rounds = stations.size() >= 3
                ? RoundGuards.count(guards.size(), rings(), WorldConfig.ROUND_GUARD_SHARE.get()) : 0;
        roundRoute = rounds > 0 ? byAngle(stations) : List.of();
        Set<UUID> onRounds = new HashSet<>();
        for (int i = 0; i < rounds; i++) {
            FactionUnit guard = guards.get(i);
            if (!roundRoute.contains(guard.getStationPos())) {
                guard.setStationPos(roundRoute.get(i * roundRoute.size() / rounds));
            }
            onRounds.add(guard.getUUID());
        }
        roundGuards = Set.copyOf(onRounds);
        List<List<Station>> walls = stationWalls(all);
        int[] shares = WallStations.shares(guards.size() - rounds,
                walls.stream().mapToInt(List::size).toArray());
        int next = rounds;
        for (int wall = 0; wall < walls.size(); wall++) {
            List<Station> wallStations = walls.get(wall);
            List<BlockPos> gates = byAngle(wallStations.stream().filter(Station::gate).map(Station::pos).toList());
            List<BlockPos> towers = byAngle(wallStations.stream().filter(station -> !station.gate())
                    .map(Station::pos).toList());
            for (BlockPos station : WallStations.assign(gates, towers, shares[wall])) {
                guards.get(next++).setStationPos(station);
            }
        }
        for (int i = next; i < guards.size(); i++) {
            guards.get(i).setStationPos(null);
        }
    }

    /**
     * The stations of each wall (see {@link #walls}). Each list has the stations of the gates first, then the stations
     * of the towers.
     */
    private List<List<Station>> stationWalls(List<Station> stations) {
        int[] walls = walls(stations);
        List<List<Station>> result = new ArrayList<>();
        for (int i = 0; i < stations.size(); i++) {
            while (result.size() <= walls[i]) {
                result.add(new ArrayList<>());
            }
            result.get(walls[i]).add(stations.get(i));
        }
        return result;
    }

    /**
     * The index of the wall of the gate or the tower of each station.
     *
     * <ul>
     *   <li>In a village with a free outline, 0 is for the inner walls: they have openings, thus they are one group.
     *       The closed walls have the next indexes, from the heart to the outer wall (see {@link WallRings}).</li>
     *   <li>In another village, 0 is the first wall, and the rings have the next indexes (see
     *       {@link WallStations#walls}).</li>
     * </ul>
     */
    private int[] walls(List<Station> stations) {
        if (level instanceof ServerLevel serverLevel) {
            WallZones zones = wallZones(serverLevel);
            int closed = zones.grounds().size();
            if (closed > 0) {
                WallRings rings = zones.rings(gateSet(), worldPosition);
                // A tower stands in the ground of its closed wall.
                return stations.stream().mapToInt(station -> station.gate() ? rings.wallOf(station.source())
                        : Math.min(closed, rings.region(station.source()) + 1)).toArray();
            }
        }
        return WallStations.walls(
                stations.stream().mapToInt(station -> station.source().getX() - worldPosition.getX()).toArray(),
                stations.stream().mapToInt(station -> station.source().getZ() - worldPosition.getZ()).toArray());
    }

    /** The stations of each wall, the first wall first (see {@link #walls}). For the tests. */
    public List<List<BlockPos>> guardStationsByWall() {
        return stationWalls(stations()).stream().map(wall -> wall.stream().map(Station::pos).toList()).toList();
    }

    /**
     * Moves each loaded guard on a round to the next station of the route when it is near its station. The heart
     * calls this method at each check, by day, while the village is calm.
     */
    private void advanceRounds() {
        if (!(level instanceof ServerLevel serverLevel) || roundRoute.isEmpty()) {
            return;
        }
        for (UUID id : roundGuards) {
            if (serverLevel.getEntity(id) instanceof FactionUnit guard && guard.getTarget() == null) {
                BlockPos station = guard.getStationPos();
                int index = station == null ? -1 : roundRoute.indexOf(station);
                if (index < 0) {
                    continue;
                }
                double dx = guard.getX() - (station.getX() + 0.5);
                double dz = guard.getZ() - (station.getZ() + 0.5);
                if (dx * dx + dz * dz <= ROUND_ARRIVED * ROUND_ARRIVED) {
                    guard.setStationPos(roundRoute.get((index + 1) % roundRoute.size()));
                }
            }
        }
    }

    /** The guards on a round, see {@link #assignStations()}. For the tests. */
    public Set<UUID> roundGuards() {
        return roundGuards;
    }

    /** The stations of the rounds in the order of their angle around the heart. For the tests. */
    public List<BlockPos> roundRoute() {
        return roundRoute;
    }

    /** The stations in the order of their angle around the heart. */
    private List<BlockPos> byAngle(List<BlockPos> stations) {
        return stations.stream()
                .sorted(Comparator.comparingDouble(station -> Math.atan2(station.getZ() - worldPosition.getZ(),
                        station.getX() - worldPosition.getX())))
                .toList();
    }

    /** The number of rings of the tier of the settlement of the heart (0 for a hamlet and a village). */
    private int rings() {
        if (level == null || level.getServer() == null) {
            return 0;
        }
        int settlementLevel = Settlements.of(level.getServer(), this).map(Settlement::level).orElse(1);
        String tier = LevelTables.get().tier(settlementLevel).id();
        return VillageSizes.get().size(tier).map(VillageSize::rings).orElse(0);
    }

    /**
     * The day stations of the guards: one position inside each gate, then one position at the foot of each tower with
     * a valid post, inside the wall. A station is on the ground under the open sky, at
     * {@link #STATION_MIN_DISTANCE} to {@link #STATION_MAX_DISTANCE} blocks from the gate or the post, toward the
     * heart. A gate or a tower with no such position gives no station. A tower station near another station is not a
     * station.
     *
     * @return the stations, the gates first
     */
    public List<BlockPos> guardStations() {
        return stations().stream().map(Station::pos).toList();
    }

    /**
     * A day station of the guards.
     *
     * @param pos    the position of the station
     * @param source the middle of the gate or the post of the tower
     * @param gate   true for the station of a gate
     */
    private record Station(BlockPos pos, BlockPos source, boolean gate) {
    }

    /** The day stations of the guards, with their gates and towers (see {@link #guardStations()}). */
    private List<Station> stations() {
        List<Station> stations = new ArrayList<>();
        List<BlockPos> positions = new ArrayList<>();
        if (level == null) {
            return stations;
        }
        for (List<BlockPos> gate : gateGroups()) {
            BlockPos middle = gate.get(gate.size() / 2);
            int bottom = gate.stream().mapToInt(BlockPos::getY).min().orElse(middle.getY());
            station(middle.atY(bottom)).filter(pos -> isFreeStation(positions, pos)).ifPresent(pos -> {
                positions.add(pos);
                stations.add(new Station(pos, middle, true));
            });
        }
        for (BlockPos post : layout.validPosts()) {
            station(post).filter(pos -> isFreeStation(positions, pos)).ifPresent(pos -> {
                positions.add(pos);
                stations.add(new Station(pos, post, false));
            });
        }
        return stations;
    }

    /**
     * The first station position toward the heart from a gate or a post, see {@link #guardStations()}. The search
     * follows the way in of a gate of a wall, then the main axis toward the heart, then the other axis. A tower in a
     * corner of the wall can have its stair on one axis.
     */
    private Optional<BlockPos> station(BlockPos from) {
        int dx = Integer.signum(worldPosition.getX() - from.getX());
        int dz = Integer.signum(worldPosition.getZ() - from.getZ());
        List<BlockPos> steps = new ArrayList<>();
        wallOut(from).ifPresent(out -> steps.add(BlockPos.ZERO.relative(out.getOpposite())));
        BlockPos alongX = new BlockPos(dx, 0, 0);
        BlockPos alongZ = new BlockPos(0, 0, dz);
        boolean xFirst = Math.abs(worldPosition.getX() - from.getX()) >= Math.abs(worldPosition.getZ() - from.getZ());
        for (BlockPos step : xFirst ? List.of(alongX, alongZ) : List.of(alongZ, alongX)) {
            if (!step.equals(BlockPos.ZERO)) {
                steps.add(step);
            }
        }
        for (BlockPos step : steps) {
            for (int distance = STATION_MIN_DISTANCE; distance <= STATION_MAX_DISTANCE; distance++) {
                BlockPos column = from.offset(step.getX() * distance, 0, step.getZ() * distance);
                for (int dy = STATION_RISE; dy >= -STATION_DROP; dy--) {
                    BlockPos pos = column.above(dy);
                    if (isStationGround(pos)) {
                        return Optional.of(pos);
                    }
                }
            }
        }
        return Optional.empty();
    }

    /** True if a guard can stand at a position under the open sky, in a ready chunk, out of a fluid. */
    private boolean isStationGround(BlockPos pos) {
        if (level == null || !ReadyChunks.isReady(level, pos)) {
            return false;
        }
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)
                && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
                && level.getFluidState(pos).isEmpty()
                && level.canSeeSky(pos);
    }

    /** True if a position is {@link #STATION_SPACING} blocks or more from each station (horizontal distance). */
    private static boolean isFreeStation(List<BlockPos> stations, BlockPos pos) {
        return stations.stream().noneMatch(other -> {
            int dx = other.getX() - pos.getX();
            int dz = other.getZ() - pos.getZ();
            return dx * dx + dz * dz < STATION_SPACING * STATION_SPACING;
        });
    }

    /**
     * The fence gates that the guards watch, at the floor level: the fence gates of the walls with no fence gate of the
     * village below them. A gate can have fence gates stacked in its opening, and the stacked fence gates are above the
     * floor. The fence gate of a pen is not a gate of a wall. A village with no gate of a wall gives all its fence
     * gates.
     */
    public List<BlockPos> floorGates() {
        List<BlockPos> gates = layout.gates();
        List<BlockPos> floor = gates.stream().filter(gate -> !gates.contains(gate.below())).toList();
        List<BlockPos> walls = floor.stream().filter(gate -> wallOut(gate).isPresent()).toList();
        return walls.isEmpty() ? floor : walls;
    }

    /**
     * The night watch position of a gate block: at {@link #GATE_WATCH_DISTANCE} blocks from the gate, toward the heart.
     *
     * @param gate a fence gate of the village
     * @return the watch position
     */
    public BlockPos gateWatchPosition(BlockPos gate) {
        return towardHeart(gate, GATE_WATCH_DISTANCE);
    }

    /** The way out of a gate of a wall, empty for another fence gate. */
    private Optional<Direction> wallOut(BlockPos gate) {
        return level instanceof ServerLevel serverLevel ? wallGates(serverLevel).out(gate) : Optional.empty();
    }

    /**
     * The position at the given distance from a gate block, in the village: on the way in of a gate of a wall, else on
     * the main axis to the heart.
     */
    private BlockPos towardHeart(BlockPos gate, int distance) {
        Optional<Direction> out = wallOut(gate);
        if (out.isPresent()) {
            return gate.relative(out.get().getOpposite(), distance);
        }
        int dx = worldPosition.getX() - gate.getX();
        int dz = worldPosition.getZ() - gate.getZ();
        if (Math.abs(dx) >= Math.abs(dz)) {
            return gate.offset(Integer.signum(dx) * distance, 0, 0);
        }
        return gate.offset(0, 0, Integer.signum(dz) * distance);
    }

    /**
     * The posts of the faction golems: one position inside each gate, at {@link #GOLEM_GATE_DISTANCE} blocks from the
     * middle of the gate, toward the heart. A position where a golem does not fit is not a post. The golems with no
     * post stay near the heart.
     */
    public List<BlockPos> golemPosts() {
        List<BlockPos> posts = new ArrayList<>();
        if (level == null) {
            return posts;
        }
        for (List<BlockPos> gate : gateGroups()) {
            BlockPos middle = gate.get(gate.size() / 2);
            int bottom = gate.stream().mapToInt(BlockPos::getY).min().orElse(middle.getY());
            BlockPos post = towardHeart(middle.atY(bottom), GOLEM_GATE_DISTANCE);
            if (ReadyChunks.isReady(level, post) && FactionGolemEntity.fitsAt(level, post)) {
                posts.add(post);
            }
        }
        return posts;
    }

    /**
     * The gate blocks of the village, in one list for each gate. The gate blocks of one gate are side by side. Each
     * list keeps the order of the scan, so the middle block of the list is the middle of the gate.
     */
    private List<List<BlockPos>> gateGroups() {
        List<List<BlockPos>> groups = new ArrayList<>();
        for (BlockPos gate : layout.gates()) {
            List<BlockPos> group = groups.stream()
                    .filter(blocks -> blocks.stream().anyMatch(other -> other.distManhattan(gate) <= 1))
                    .findFirst()
                    .orElse(null);
            if (group == null) {
                group = new ArrayList<>();
                groups.add(group);
            }
            group.add(gate);
        }
        return groups;
    }

    /** True if the player pillaged the bank of this village since the heart loaded. */
    public boolean hasPillaged(Player player) {
        return pillagers.contains(player.getUUID());
    }

    /** Records that the player pillaged the bank of this village. */
    public void addPillager(Player player) {
        pillagers.add(player.getUUID());
    }

    /**
     * Records the player who breaks the heart.
     *
     * @param player the player
     */
    void setBreaker(ServerPlayer player) {
        breaker = player;
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        onDestroyed();
    }

    /**
     * Called when the block is removed. The units lose their village.
     *
     * <ul>
     *   <li>No living captain in the village: the village becomes ruins (see {@link Settlements#ruin}).</li>
     *   <li>A living captain: the village becomes ruins when this captain dies.</li>
     * </ul>
     */
    void onDestroyed() {
        List<FactionUnit> units = getUnits();
        if (level instanceof ServerLevel serverLevel) {
            VillageRepairData.get(serverLevel).forget(worldPosition);
        }
        if (level instanceof ServerLevel serverLevel && factionId != null) {
            List<CaptainEntity> captains = units.stream()
                    .filter(unit -> unit instanceof CaptainEntity && unit.isAlive())
                    .map(CaptainEntity.class::cast)
                    .toList();
            if (captains.isEmpty()) {
                Settlements.ruin(serverLevel, villageId.toString(), worldPosition, breaker);
            } else {
                captains.forEach(captain -> captain.setRuinsOnDeath(villageId.toString()));
            }
        }
        for (FactionUnit unit : units) {
            unit.setVillagePos(null);
        }
    }

    /**
     * The periodic work of a heart. The gates of the intervals have an offset from the position of the heart, so
     * the hearts of a world do their work on different ticks.
     */
    public static void serverTick(Level level, BlockPos pos, BlockState state, VillageHeartBlockEntity heart) {
        if (level instanceof ServerLevel serverLevel) {
            heart.handymen.tick(serverLevel);
            heart.rescues.tick(serverLevel, heart);
        }
        long time = level.getGameTime() + Math.floorMod(pos.hashCode(), ROTATION_INTERVAL);
        if (time % CHECK_INTERVAL != 0) {
            return;
        }
        if (!(level instanceof ServerLevel areaLevel)) {
            return;
        }
        // The registration in onLoad can happen before the level is ready, and the heart finds its structure after
        // the load. Register again with the structure area: it costs nothing.
        VillageHearts.register(level, pos, heart.repairReference(areaLevel).flatMap(VillageReference::area));
        double activation = WorldConfig.GARRISON_ACTIVATION_RADIUS.get();
        boolean playerNear = level.hasNearbyAlivePlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                activation);
        // The game loads the chunks to the view distance of the players only, and ticks the entities to their
        // simulation distance only: the box of a capital goes farther.
        if (playerNear && time % TICKET_INTERVAL == 0) {
            heart.holdArea(areaLevel);
        }
        if (!VillageLayout.isAreaReady(level, heart.scanArea(areaLevel))) {
            return;
        }
        if (!heart.isCleared()) {
            heart.clearTrees(areaLevel);
        }
        // The first garrison waits for the clearing: the units do not appear on powder snow.
        if (time % GARRISON_INTERVAL == 0 && heart.isCleared() && playerNear) {
            heart.ensureGarrison(level.getGameTime());
        }
        int rotationSeconds = WorldConfig.ARCHER_ROTATION_SECONDS.get();
        if (rotationSeconds > 0 && heart.alertState == AlertState.CALM && heart.layout.isScanned()
                && time % ROTATION_INTERVAL == 0) {
            heart.rotateArchers(level.getRandom(), (double) ROTATION_INTERVAL / (rotationSeconds * 20.0));
        }
        if (heart.layout.isScanned() && level.isDarkOutside() != heart.nightMode) {
            heart.applyDayNight(level.isDarkOutside());
        } else if (heart.layout.isScanned() && heart.nightMode && heart.alertState == AlertState.CALM) {
            heart.closeGates();
        }
        if (heart.layout.isScanned() && !level.isDarkOutside() && heart.alertState == AlertState.CALM) {
            heart.advanceRounds();
        }
        if (heart.layout.isScanned() && level instanceof ServerLevel serverLevel) {
            heart.updateBraziers(serverLevel);
            if (time % PEN_INTERVAL == 0
                    && heart.pens.check(serverLevel, heart.layout.jobSigns(), level.getGameTime())) {
                heart.setChanged();
            }
            long repairTicks = WorldConfig.CONSTRUCTION_REPAIR_CHECK_SECONDS.get() * 20L;
            if (heart.alertState == AlertState.CALM && !heart.rescues.isActive() && time % repairTicks < CHECK_INTERVAL
                    && VillageRepairs.check(serverLevel, heart).isEmpty()
                    && VillageGrowth.check(serverLevel, heart).isEmpty()
                    && StoneWall.check(serverLevel, heart).isEmpty()
                    && RingWall.check(serverLevel, heart).isEmpty()
                    && VillageLand.check(serverLevel, heart).isEmpty()) {
                VillageRebuild.check(serverLevel, heart);
            }
        }
        if (heart.layout.isScanned() && level instanceof ServerLevel serverLevel) {
            RaidShelters.raidAt(serverLevel, pos).ifPresent(raid -> {
                RaidShelters.shelter(serverLevel, VillageFolk.inhabitants(serverLevel, pos), heart.layout.beds());
                VillageWalls walls = VillageRaids.walls(serverLevel, pos);
                RaidHunts.gather(heart.getUnits(), walls);
                RaidHunts.hunt(heart.getUnits(), raid, walls,
                        level.getGameTime() - heart.lastThreatTick >= RaidHunts.QUIET_TICKS);
            });
        }
        long calmDelayTicks = WorldConfig.CALM_DELAY_SECONDS.get() * 20L;
        if (heart.alertState != AlertState.CALM && level.getGameTime() - heart.lastBellTick >= BELL_INTERVAL) {
            heart.ringBells();
        }
        long hornTicks = WarHorn.intervalTicks();
        if (heart.alertState != AlertState.CALM && hornTicks > 0
                && level.getGameTime() - heart.lastHornTick >= hornTicks) {
            heart.soundWarHorn();
        }
        if (heart.alertState != AlertState.CALM && level.getGameTime() - heart.lastThreatTick > calmDelayTicks) {
            heart.setAlertState(AlertState.CALM);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null) {
            VillageHearts.register(level, worldPosition);
        }
    }

    @Override
    public void setRemoved() {
        if (level != null) {
            VillageHearts.unregister(level, worldPosition);
        }
        if (level instanceof ServerLevel serverLevel) {
            handymen.stop(serverLevel);
            rescues.stop(serverLevel);
        }
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        if (level != null) {
            VillageHearts.unregister(level, worldPosition);
        }
        if (level instanceof ServerLevel serverLevel) {
            handymen.stop(serverLevel);
            rescues.stop(serverLevel);
        }
        super.onChunkUnloaded();
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        CompoundTag tag = new CompoundTag();
        tag.store(ID_TAG, UUIDUtil.CODEC, villageId);
        tag.putString(ALERT_TAG, alertState.serializedName());
        tag.putLong(LAST_THREAT_TAG, lastThreatTick);
        tag.put(GARRISON_TAG, garrison.save());
        tag.put(PENS_TAG, pens.save());
        tag.put(RESCUES_TAG, rescues.save());
        tag.put(LAYOUT_TAG, layout.save());
        tag.putBoolean(NIGHT_TAG, nightMode);
        tag.putBoolean(EXITS_TAG, exitStairs);
        tag.putBoolean(CATS_TAG, catsSpawned);
        tag.putBoolean(CLEARED_TAG, cleared);
        tag.putBoolean(SNOW_CLEARED_TAG, snowCleared);
        tag.putBoolean(GROUND_FILLED_TAG, groundFilled);
        tag.putLong(CAT_SPAWN_TAG, lastCatSpawn);
        tag.putBoolean(VILLAGERS_TAG, villagersSpawned);
        tag.putLong(VILLAGER_SPAWN_TAG, lastVillagerSpawn);
        tag.putBoolean(VILLAGERS_FILLING_TAG, villagersFilling);
        if (factionId != null) {
            tag.putString(FACTION_TAG, factionId);
        }
        if (villageName != null) {
            tag.putString(NAME_TAG, villageName);
        }
        if (marketPlot != null) {
            tag.put(MARKET_PLOT_TAG, marketPlot.save());
        }
        if (!landPieces.isEmpty()) {
            tag.put(LAND_TAG, VillageLand.save(landPieces));
        }
        if (lastHomeTick >= 0) {
            tag.putLong(LAST_HOME_TAG, lastHomeTick);
        }
        if (lastRebuildTick >= 0) {
            tag.putLong(LAST_REBUILD_TAG, lastRebuildTick);
        }
        if (!stoneWall.isEmpty()) {
            tag.put(STONE_WALL_TAG, stoneWall.save());
        }
        if (!ringWall.isEmpty()) {
            tag.put(RING_WALL_TAG, ringWall.save(level instanceof ServerLevel serverLevel ? serverLevel : null));
        }
        if (!grownHomes.isEmpty()) {
            tag.put(GROWN_HOMES_TAG, VillageLand.save(grownHomes));
        }
        TagValues.write(output, tag);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        CompoundTag tag = TagValues.read(input);
        tag.read(ID_TAG, UUIDUtil.CODEC).ifPresent(id -> villageId = id);
        alertState = AlertState.fromSerializedName(tag.getStringOr(ALERT_TAG, "")).orElseGet(() -> {
            if (tag.contains(ALERT_TAG)) {
                FolkholdWorld.LOGGER.warn("Unknown alert state '{}' at {}: the village is calm",
                        tag.getStringOr(ALERT_TAG, ""), worldPosition);
            }
            return AlertState.CALM;
        });
        lastThreatTick = tag.getLongOr(LAST_THREAT_TAG, 0L);
        garrison.load(tag.getListOrEmpty(GARRISON_TAG));
        pens.load(tag.getListOrEmpty(PENS_TAG));
        rescues.load(BuiltInRegistries.BLOCK, tag.getCompoundOrEmpty(RESCUES_TAG));
        layout.load(tag.getCompoundOrEmpty(LAYOUT_TAG));
        tradePlaceCache = null;
        nightMode = tag.getBooleanOr(NIGHT_TAG, false);
        exitStairs = tag.getBooleanOr(EXITS_TAG, false);
        catsSpawned = tag.getBooleanOr(CATS_TAG, false);
        cleared = tag.getBooleanOr(CLEARED_TAG, false);
        snowCleared = tag.getBooleanOr(SNOW_CLEARED_TAG, false);
        groundFilled = tag.getBooleanOr(GROUND_FILLED_TAG, false);
        lastCatSpawn = tag.getLongOr(CAT_SPAWN_TAG, 0L);
        villagersSpawned = tag.getBooleanOr(VILLAGERS_TAG, false);
        lastVillagerSpawn = tag.getLongOr(VILLAGER_SPAWN_TAG, 0L);
        villagersFilling = tag.getBooleanOr(VILLAGERS_FILLING_TAG, false);
        factionId = tag.contains(FACTION_TAG) ? tag.getStringOr(FACTION_TAG, "") : null;
        villageName = tag.contains(NAME_TAG) ? tag.getStringOr(NAME_TAG, "") : null;
        marketPlot = tag.contains(MARKET_PLOT_TAG)
                ? VillageMarket.Plot.load(tag.getCompoundOrEmpty(MARKET_PLOT_TAG)).orElse(null)
                : null;
        landPieces.clear();
        landPieces.addAll(VillageLand.load(tag.getListOrEmpty(LAND_TAG)));
        lastHomeTick = tag.getLongOr(LAST_HOME_TAG, -1);
        lastRebuildTick = tag.getLongOr(LAST_REBUILD_TAG, BuildingRebuild.NEVER);
        grownHomes.clear();
        grownHomes.addAll(VillageLand.load(tag.getListOrEmpty(GROWN_HOMES_TAG)));
        stoneWall.load(BuiltInRegistries.BLOCK, tag.getCompoundOrEmpty(STONE_WALL_TAG));
        ringWall.load(tag.getCompoundOrEmpty(RING_WALL_TAG));
    }
}
