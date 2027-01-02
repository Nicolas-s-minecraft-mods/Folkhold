package io.github.nicolasgoyon.folkhold.world.construction;

import io.github.nicolasgoyon.folkhold.core.sim.construction.BuildBlock;
import io.github.nicolasgoyon.folkhold.core.sim.construction.BuildPos;
import io.github.nicolasgoyon.folkhold.core.sim.construction.ConstructionPlanner;
import io.github.nicolasgoyon.folkhold.core.sim.construction.Plan;
import io.github.nicolasgoyon.folkhold.core.sim.construction.Reach;
import io.github.nicolasgoyon.folkhold.core.sim.construction.SiteSchedule;
import io.github.nicolasgoyon.folkhold.core.sim.construction.Step;
import io.github.nicolasgoyon.folkhold.core.sim.construction.StepType;
import io.github.nicolasgoyon.folkhold.core.sim.construction.Target;
import io.github.nicolasgoyon.folkhold.core.sim.construction.WalkSearch;
import io.github.nicolasgoyon.folkhold.core.sim.construction.WalkSearch.Way;
import io.github.nicolasgoyon.folkhold.core.sim.construction.WorkZone;
import io.github.nicolasgoyon.folkhold.core.sim.economy.ItemCatalog;
import io.github.nicolasgoyon.folkhold.core.sim.economy.Prices;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.economy.Economies;
import io.github.nicolasgoyon.folkhold.world.economy.EconomyData;
import io.github.nicolasgoyon.folkhold.world.level.ReadyChunks;
import io.github.nicolasgoyon.folkhold.world.network.ConstructionEndPayload;
import io.github.nicolasgoyon.folkhold.world.network.ModNetwork;
import io.github.nicolasgoyon.folkhold.world.registry.ModProfessions;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.AlertState;
import io.github.nicolasgoyon.folkhold.world.village.VillageClearing;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import io.github.nicolasgoyon.folkhold.world.village.VillageHearts;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.VillageRepairData;
import io.github.nicolasgoyon.folkhold.world.village.VillageRepairs;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A construction site of the builders of a village (see {@link BuilderSites}): the builders build a structure
 * template block by block (see {@link BuilderWorker}).
 *
 * <ol>
 *   <li>Clearing: the site removes the trees of its work zone, with their full trunks and their leaves (see
 *       {@link VillageClearing#clearSite}).</li>
 *   <li>Fences: the builders put a ring of fences around the work zone (see {@link WorkZone}), with an opening on the
 *       side of the village.</li>
 *   <li>Construction: the builders apply the steps of the plan of the structure (see {@link ConstructionPlanner}), in
 *       their order.</li>
 *   <li>Cleanup: the builders remove the scaffolding of the site that stays, from the top.</li>
 *   <li>Removal of the fences.</li>
 * </ol>
 *
 * <ul>
 *   <li>The builders work only during the day and when the village is calm. At night or during an alert, they go
 *       down from the scaffolding and stop.</li>
 *   <li>When a player is in the work zone, the builders stop, look at the player and ask the player to go out.</li>
 *   <li>The sites of one village come one after the other: the builders work only on the first site. A new site comes
 *       after the other sites. A repair with its materials in the stock can come before a site that waits for its
 *       materials (see {@link VillageRepairs#check}).</li>
 *   <li>The fences can go in any order: each builder takes the fence nearest to it.</li>
 *   <li>A block of the plan does not go into an entity. The entity moves out after some time.</li>
 *   <li>The site keeps its template, its position, its phase, its fences, its scaffolding and the positions of the
 *       blocks of its plans (see {@link #isWallTop}). After a load, the site makes a new plan from the blocks of the
 *       level: the blocks in place give no steps. For the new plan, the blocks of the plans before it are blocks of the
 *       plan (see {@link ConstructionPlanner#isWallTop}).</li>
 *   <li>The builders take the materials of the blocks of the plan from the stock of the village (see
 *       {@link SiteMaterials}). The fences and the scaffolding use no materials. A removed block drops no item in the
 *       level: the village keeps its drops as items of the economy (see {@link #removedItems}).</li>
 *   <li>A repair site (see {@link VillageRepairs}) builds only some positions of the structure pieces of its village:
 *       the damaged blocks. Its box is the box of these positions.</li>
 *   <li>In a repair site, a removal of a block that a later placement of the plan replaces waits until the stock has
 *       the materials of all such placements of the plan (see {@link #replacementInStock}). For example, the stone wall
 *       (see {@link io.github.nicolasgoyon.folkhold.world.village.StoneWall}) puts stone in place of the logs of the
 *       palisade. With no stone in the stock, the logs stay: the removals do not open a gap in the wall while the
 *       site waits for its materials.</li>
 *   <li>At the end of a construction site, the repairs of the village keep the blocks of its box (see
 *       {@link VillageRepairData}).</li>
 *   <li>The builders never change a block that a player placed (see {@link VillageRepairData#isPlayerBlock}): its
 *       step goes with no change.</li>
 *   <li>Chunks not loaded: during the day, the builders of the first site of a village go on with the work in the
 *       abstract. The site counts the steps of this work (see {@link WorldConfig#BUILDERS} and
 *       {@link WorldConfig#CONSTRUCTION_BUILDER_TICKS}). When the chunks load, the site applies these steps, with a
 *       limit for each tick ({@link WorldConfig#CONSTRUCTION_CATCH_UP_STEPS}). Then the builders go on. A step that
 *       an entity blocks, or that waits for materials, stops this work.</li>
 * </ul>
 */
public final class BuilderSite {
    /** The template id of the repair sites, in the messages and in the saved data. */
    public static final Identifier REPAIR = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "repair");
    /** The block of the fences around the work zone. */
    public static final Block FENCE = Blocks.SPRUCE_FENCE;
    /** The message of the builders to a player in the work zone. */
    public static final String LEAVE_KEY = "message.folkhold_world.builders.leave";
    /** A step that an entity blocks waits this number of ticks, then the entity moves out. */
    static final int BLOCKED_TIMEOUT = 40;
    /** The builders ask a player in the work zone to go out every this number of ticks. */
    static final int WARN_TICKS = 100;
    private static final String KEY = "message.folkhold_world.construction.";
    private static final String FENCE_STATE = "minecraft:spruce_fence";
    /** The site looks for the builders of its village every this number of ticks. */
    private static final int SCAN_TICKS = 20;
    /** The ground of a fence is at most this number of blocks above the bottom of the box. */
    private static final int FENCE_SEARCH_UP = 1;
    /** An entity in the block of a step moves to a free position at this horizontal distance or nearer. */
    private static final int ASIDE_RADIUS = 3;
    /** A builder does not stand on a block of its step: the space below its feet, in blocks. */
    private static final double FLOOR_MARGIN = 0.25;
    /** A scaffolding column has this number of blocks at most. */
    private static final int MAX_COLUMN = 64;
    /** The height of the space of an entity on the top of a column, in blocks. */
    private static final int ENTITY_SPACE = 3;
    /**
     * The search of a way from the ground on the blocks of the level stays for this number of ticks at most. The site
     * tells it about the blocks of its steps, but not about the other changes of the level.
     */
    private static final int WAYS_TICKS = 200;
    /** The time of the head shake of a builder that says no, in ticks. */
    private static final int UNHAPPY_TICKS = 40;
    /** The site checks the quests for its materials every this number of ticks. */
    private static final int QUEST_TICKS = 200;
    /** A site keeps this number of steps at most of the work of the builders while its chunks are not loaded. */
    static final double MAX_PENDING_STEPS = 100_000.0;
    /** A need of a material below this part of an item is no need. */
    private static final double NEED_EPSILON = 1.0E-6;

    /** The phase of a site. */
    public enum Phase {
        /** The builders put the fences around the work zone. */
        FENCES,
        /** The builders apply the steps of the plan. */
        BUILD,
        /** The builders remove the scaffolding of the site that stays, from the top. */
        CLEANUP,
        /** The builders remove the fences. */
        REMOVE_FENCES;

        /** The name of the phase in the messages and in the saved data. */
        public String serializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** What the site does now. */
    public enum Status {
        /** The site did not start its first tick. */
        STARTING,
        /** A site of the village that comes before this site is not finished. */
        QUEUED,
        /** A chunk of the site or of the heart of the village is not ready. */
        NOT_LOADED,
        /** It is night. */
        NIGHT,
        /** The village is in alert. */
        ALERT,
        /** A player is in the work zone. */
        PLAYER,
        /** No builder of the village is near. */
        NO_BUILDERS,
        /** The builders wait for materials of the stock of the village (see {@link SiteMaterials}). */
        MATERIALS,
        /** The builders work. */
        WORKING,
        /** A command stopped the site: the site removes its fences and its scaffolding when its chunks are ready. */
        STOPPING,
        /** The site applies the work of the builders while its chunks were not loaded. */
        CATCHING_UP;

        /** The name of the status in the messages. */
        public String serializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** The result of a step that a builder applies. */
    enum Applied {
        /** The step applied. */
        APPLIED,
        /** An entity is in the block of the step, or a step before it did not apply. */
        BLOCKED,
        /** The stock of the village does not have the materials of the step. */
        WAITING
    }

    private final int id;
    private final Identifier template;
    private final BlockPos origin;
    private final Rotation rotation;
    private final Mirror mirror;
    private final BlockPos heart;
    @Nullable
    private final UUID operator;
    /** The structure pieces of the village for a repair site, or null for a construction site. */
    @Nullable
    private final VillageReference repairReference;
    /** The damaged positions of a repair site. Empty for a construction site. */
    private final Set<BlockPos> repairPositions;
    /** True for a site that builds in the place of an old building (see {@link #replacement}). */
    private boolean replacement;
    /** The number of layers that the site clears above its template (see {@link #replacement}). */
    private int clearAbove;
    private Phase phase = Phase.FENCES;
    private boolean stopping;
    /** True after the site removed the trees of its work zone (see {@link #clearTrees}). */
    private boolean treesCleared;
    /** The steps of the work of the builders while the chunks of the site are not loaded. */
    private double pendingSteps;
    /** The fences that the site put in the level. */
    private final Set<BlockPos> fences = new LinkedHashSet<>();
    /** The scaffolding blocks that the site put in the level. */
    private final Set<BlockPos> scaffolding = new LinkedHashSet<>();
    /** The index of the placement step of each position of the steps, with the other part of a block of two parts. */
    private Map<BlockPos, Integer> placements = Map.of();
    /** The index of the removal step of each position of the steps, with the other part of a block of two parts. */
    private Map<BlockPos, Integer> removals = Map.of();

    @Nullable
    private BoundingBox box;
    @Nullable
    private WorkZone zone;
    private Reach reach = Reach.DEFAULT;
    @Nullable
    private List<Step> steps;
    @Nullable
    private ConstructionRun run;
    @Nullable
    private SiteSchedule<UUID> schedule;
    private final Map<UUID, BuilderWorker> workers = new LinkedHashMap<>();
    private final Map<UUID, Long> warned = new HashMap<>();
    private final SiteMaterials materials = new SiteMaterials();
    /** The village of the builders in this tick, or null with no economy. */
    @Nullable
    private Settlement settlement;
    private Status status = Status.STARTING;
    private boolean dirty;
    /** The search of a way from the ground on the blocks of the level, or null before the next search. */
    @Nullable
    private WalkSearch ways;
    private long waysTime;
    /**
     * The positions where a step of a plan of the site places a block or a fluid, with the other part of a block of
     * two parts. Empty before the first plan of the site. A new plan after a load adds its positions: the positions of
     * the plans before it stay. The site keeps them. A builder does not stand on the top of a new wall (see
     * {@link #isWallTop}).
     */
    private Set<BlockPos> planBlocks = Set.of();

    BuilderSite(int id, Identifier template, BlockPos origin, Rotation rotation, Mirror mirror, BlockPos heart,
            @Nullable UUID operator) {
        this(id, template, origin, rotation, mirror, heart, operator, null, Set.of());
    }

    private BuilderSite(int id, Identifier template, BlockPos origin, Rotation rotation, Mirror mirror,
            BlockPos heart, @Nullable UUID operator, @Nullable VillageReference repairReference,
            Set<BlockPos> repairPositions) {
        this.id = id;
        this.template = template;
        this.origin = origin.immutable();
        this.rotation = rotation;
        this.mirror = mirror;
        this.heart = heart.immutable();
        this.operator = operator;
        this.repairReference = repairReference;
        this.repairPositions = Collections.unmodifiableSet(new LinkedHashSet<>(repairPositions));
    }

    /**
     * A repair site: the builders give their reference blocks to the damaged positions of a village.
     *
     * @param id        the id of the site in its level
     * @param heart     the position of the village heart
     * @param reference the structure pieces of the village
     * @param positions the damaged positions, 1 or more
     * @return the site
     */
    static BuilderSite repair(int id, BlockPos heart, VillageReference reference, Set<BlockPos> positions) {
        BlockPos min = BoundingBox.encapsulatingPositions(positions)
                .map(box -> new BlockPos(box.minX(), box.minY(), box.minZ()))
                .orElseThrow(() -> new IllegalArgumentException("A repair site needs positions"));
        return new BuilderSite(id, REPAIR, min, Rotation.NONE, Mirror.NONE, heart, null, reference, positions);
    }

    /**
     * A site that builds a template in the place of an old building with the same footprint. The site also removes the
     * blocks of the layers of the old building above the template. It uses no materials: no stock has all the materials
     * of a building, and a site that waits would leave a household with no home.
     *
     * @param id         the id of the site in its level
     * @param template   the id of the structure template
     * @param origin     the position of the origin of the template
     * @param rotation   the turn of the template
     * @param heart      the position of the village heart
     * @param clearAbove the number of layers to clear above the template, 0 or more
     * @return the site
     */
    static BuilderSite replacement(int id, Identifier template, BlockPos origin, Rotation rotation, BlockPos heart,
            int clearAbove) {
        BuilderSite site = new BuilderSite(id, template, origin, rotation, Mirror.NONE, heart, null);
        site.replacement = true;
        site.clearAbove = Math.max(0, clearAbove);
        return site;
    }

    /** True for a repair site (see {@link VillageRepairs}). */
    public boolean isRepair() {
        return repairReference != null;
    }

    /** The damaged positions of a repair site, or no positions for a construction site. */
    public Set<BlockPos> repairPositions() {
        return repairPositions;
    }

    /** The id of the site in its level. */
    public int id() {
        return id;
    }

    public Identifier template() {
        return template;
    }

    /** The position of the origin of the template in the level. */
    public BlockPos origin() {
        return origin;
    }

    /** The turn of the template. */
    public Rotation rotation() {
        return rotation;
    }

    /** The position of the heart of the village of the builders. */
    public BlockPos heart() {
        return heart;
    }

    public Phase phase() {
        return phase;
    }

    public Status status() {
        return status;
    }

    /** The number of builders on the site now. */
    public int builderCount() {
        return workers.size();
    }

    /** The number of applied steps of the current phase. */
    public int appliedSteps() {
        return schedule == null ? 0 : schedule.appliedCount();
    }

    /** The number of steps of the current phase, or 0 before the site prepares the phase. */
    public int totalSteps() {
        return schedule == null ? 0 : schedule.total();
    }

    /** The fences of the site in the level. */
    public Set<BlockPos> fences() {
        return Set.copyOf(fences);
    }

    /** The scaffolding blocks of the site in the level. */
    public Set<BlockPos> scaffolding() {
        return Set.copyOf(scaffolding);
    }

    /** The work zone, or empty before the first tick of the site. */
    public Optional<WorkZone> zone() {
        return Optional.ofNullable(zone);
    }

    SiteSchedule<UUID> schedule() {
        if (schedule == null) {
            throw new IllegalStateException("The site has no steps now");
        }
        return schedule;
    }

    /**
     * The work of a villager on this site as text, for the messages of the tests: the phase, the next step of the
     * site, and the state of the builder.
     *
     * @param builder the UUID of the villager
     * @return the text
     */
    public String describeBuilder(UUID builder) {
        BuilderWorker worker = workers.get(builder);
        SiteSchedule<UUID> current = schedule;
        String next = current == null ? "none" : current.next() + "/" + current.total();
        return "phase " + phase + ", next step " + next + ", "
                + (worker == null ? "not a worker" : worker.describe());
    }

    @Nullable
    BuilderWorker worker(UUID builder) {
        return workers.get(builder);
    }

    /**
     * One tick of the site.
     *
     * @param level the level of the site
     * @param data  the sites of the level: the site marks them as changed
     * @param first true if the site is the first site of its village: the builders work only on this site
     * @return true when the site ended: the builders finished it, a command stopped it, or it cannot continue
     */
    boolean tick(ServerLevel level, BuilderSiteData data, boolean first) {
        boolean ended = tickPhase(level, first);
        if (dirty || ended) {
            data.setDirty();
            dirty = false;
        }
        return ended;
    }

    private boolean tickPhase(ServerLevel level, boolean first) {
        if (box == null && !resolveBox(level)) {
            FolkholdWorld.LOGGER.warn("Builder site {}: the template {} does not exist, the site stops", id, template);
            end(level, false);
            return true;
        }
        if (!isAreaReady(level) || !ReadyChunks.isReady(level, heart)) {
            if (first && !stopping && isWorkTime(level)) {
                addAbstractWork();
            }
            pause(level, stopping ? Status.STOPPING : Status.NOT_LOADED);
            return false;
        }
        if (stopping) {
            end(level, false);
            return true;
        }
        if (!(level.getBlockEntity(heart) instanceof VillageHeartBlockEntity village)) {
            FolkholdWorld.LOGGER.info("Builder site {}: the village at {} has no heart, the site stops", id, heart);
            end(level, false);
            return true;
        }
        if (!first) {
            pause(level, Status.QUEUED);
            return false;
        }
        if (!treesCleared && !clearTrees(level, village)) {
            pause(level, Status.NOT_LOADED);
            return false;
        }
        if (pendingSteps >= 1.0) {
            settlement = economyOf(level, village);
            if (schedule == null) {
                prepare(level);
            }
            if (schedule().finished()) {
                if (!nextPhase()) {
                    end(level, true);
                    return true;
                }
                return false;
            }
            pause(level, Status.CATCHING_UP);
            catchUp(level);
            return false;
        }
        if (!isWorkTime(level)) {
            pause(level, Status.NIGHT);
            return false;
        }
        if (village.getAlertState() != AlertState.CALM) {
            pause(level, Status.ALERT);
            return false;
        }
        settlement = economyOf(level, village);
        if (schedule == null) {
            prepare(level);
        }
        if (schedule().finished()) {
            if (!nextPhase()) {
                end(level, true);
                return true;
            }
            return false;
        }
        long now = level.getGameTime();
        if (Math.floorMod(now + id, SCAN_TICKS) == 0) {
            findBuilders(level);
        }
        Settlement economy = settlement;
        if (phase == Phase.BUILD && economy != null && Math.floorMod(now + id, QUEST_TICKS) == 0) {
            materials.offerQuests(level.getServer(), economy, needs(level, economy), now, isRepair());
        }
        List<ServerPlayer> intruders = playersInZone(level);
        status = !intruders.isEmpty() ? Status.PLAYER : workers.isEmpty() ? Status.NO_BUILDERS : Status.WORKING;
        materials.clearMissing();
        for (BuilderWorker worker : List.copyOf(workers.values())) {
            Villager villager = villager(level, worker);
            if (villager == null) {
                removeWorker(worker);
                continue;
            }
            worker.tick(level, this, villager, nearest(intruders, villager));
        }
        if (status == Status.WORKING && !materials.missing().isEmpty()) {
            status = Status.MATERIALS;
        }
        warn(level, intruders, now);
        return false;
    }

    /** The village of a heart with an economy, or null: the builders of a village with no economy use no materials. */
    @Nullable
    static Settlement economyOf(ServerLevel level, VillageHeartBlockEntity village) {
        return Settlements.of(level.getServer(), village).filter(Settlement::isActive)
                .filter(found -> found.economy().isInitialized()).orElse(null);
    }

    /**
     * The materials of the steps of the plan that did not apply, by item id. For a rare or a valuable block, the
     * material is the block. For the other blocks, the materials are items of the economy, less the parts of items
     * that the site keeps.
     */
    private Map<String, SiteMaterials.Need> needs(ServerLevel level, Settlement village) {
        Map<String, Double> quantities = new TreeMap<>();
        Map<String, Double> rarePrices = new HashMap<>();
        SiteSchedule<UUID> current = schedule();
        for (int i = current.next(); i < current.total(); i++) {
            if (current.isApplied(i)) {
                continue;
            }
            for (BuilderMaterials.Material material : materialsOf(level, i, false)) {
                switch (material.kind()) {
                    case RARE -> {
                        quantities.merge(material.item(), 1.0, Double::sum);
                        rarePrices.put(material.item(), material.price());
                    }
                    case COMMON -> material.cost().forEach((item, quantity) -> quantities.merge(item, quantity,
                            Double::sum));
                    case FREE -> {
                    }
                }
            }
        }
        Map<String, Double> kept = materials.buffer();
        ItemCatalog catalog = EconomyData.catalog();
        Map<String, SiteMaterials.Need> needs = new TreeMap<>();
        quantities.forEach((item, quantity) -> {
            int count = (int) Math.ceil(quantity - kept.getOrDefault(item, 0.0) - NEED_EPSILON);
            if (count <= 0) {
                return;
            }
            boolean rare = rarePrices.containsKey(item);
            double price = rare ? rarePrices.get(item) : Prices.price(catalog.info(item),
                    village.economy().stock().count(item), village.economy().population(), Economies.settings());
            needs.put(item, new SiteMaterials.Need(count, price, rare));
        });
        return needs;
    }

    /**
     * The materials of a step: the items of the block state of a placement of the plan (see
     * {@link BuilderMaterials#placement}). The other steps use no materials. A repair that replants a crop with no
     * seeds in the stock uses no materials when the setting allows it (see {@link VillageRepairs#isFreeReplant}). The
     * block in place counts only when no removal step of the plan removes it before the placement: else the placement
     * goes on air.
     *
     * @param level    the level
     * @param index    the index of the step
     * @param absolute true for the cost of the state on air, with no block in place
     */
    private List<BuilderMaterials.Material> materialsOf(ServerLevel level, int index, boolean absolute) {
        Step step = stepAt(index);
        ConstructionRun plan = run;
        if (phase != Phase.BUILD || step.type() != StepType.PLACE || plan == null || isFree()) {
            return List.of();
        }
        BlockPos pos = BlockKinds.toBlockPos(step.pos());
        Integer removal = removals.get(pos);
        boolean removed = absolute || (removal != null && removal < index && !schedule().isApplied(removal));
        BlockState current = removed ? Blocks.AIR.defaultBlockState() : level.getBlockState(pos);
        return plan.state(step.state()).map(state -> {
            List<BuilderMaterials.Material> list = BuilderMaterials.placement(level, pos, state, current);
            return isRepair() && VillageRepairs.isFreeReplant(state, materials.inStock(list, settlement))
                    ? List.<BuilderMaterials.Material>of() : list;
        }).orElse(List.of());
    }

    /**
     * True if the village keeps the items of a change at a position: a village with an economy, out of the fences and
     * the scaffolding of the site, and not a site with free materials.
     */
    private boolean keepsItems(BlockPos pos) {
        return settlement != null && !fences.contains(pos) && !scaffolding.contains(pos)
                && !isFree();
    }

    /** True for a site that uses no materials: a replacement, or a repair with free materials in the settings. */
    private boolean isFree() {
        return replacement || (isRepair() && WorldConfig.CONSTRUCTION_FREE_REPAIRS.get());
    }

    /** True if the stock of the village has the materials of a step (see {@link SiteMaterials}). */
    boolean hasMaterials(ServerLevel level, int index) {
        return materials.has(materialsOf(level, index, false), settlement, level.getGameTime())
                && replacementInStock(level, index);
    }

    /**
     * True if a step can remove its block now: a step that is not a removal of a repair site, a removal with no later
     * placement at its position, or a removal with the materials of all the placements that replace the removed blocks
     * of the plan in the stock. The check records the missing materials: the site asks for them (see
     * {@link SiteMaterials}). A block that goes for a short time and comes back is not in these materials when its
     * removal gives its items (see {@link #comesBack}), for example a lantern on a log that becomes stone.
     *
     * @param level the level
     * @param index the index of the step
     * @return false while the stock does not have the materials of the block that replaces the removed block
     */
    private boolean replacementInStock(ServerLevel level, int index) {
        Step step = stepAt(index);
        if (!isRepair() || phase != Phase.BUILD || step.type() != StepType.REMOVE) {
            return true;
        }
        Integer placement = placements.get(BlockKinds.toBlockPos(step.pos()));
        if (placement == null || placement < index) {
            return true;
        }
        // All the replacements of the removals together: the stock must have them before the first removal.
        Set<Integer> replacements = new TreeSet<>();
        removals.forEach((pos, removal) -> {
            Integer place = placements.get(pos);
            if (place != null && place > removal && !schedule().isApplied(place)
                    && !comesBack(level, pos, removal, place)) {
                replacements.add(place);
            }
        });
        List<BuilderMaterials.Material> needed = new ArrayList<>();
        replacements.forEach(place -> needed.addAll(materialsOf(level, place, true)));
        return materials.has(needed, settlement, level.getGameTime());
    }

    /**
     * True if a block of the level goes for a short time and comes back, and its removal gives all the items of its
     * placement to the village (see {@link BuilderMaterials#givesBackItsItems}).
     */
    private boolean comesBack(ServerLevel level, BlockPos pos, int removal, int place) {
        ConstructionRun plan = run;
        BlockState current = level.getBlockState(pos);
        return plan != null && !schedule().isApplied(removal) && keepsItems(pos)
                && plan.state(stepAt(place).state()).filter(current::equals).isPresent()
                && BuilderMaterials.givesBackItsItems(level, pos, current);
    }

    /** The items that the builders wait for now, by item id. */
    public Set<String> missingMaterials() {
        return materials.missing();
    }

    /** The ids of the open delivery quests of the site, by item id. */
    public Map<String, String> materialQuests() {
        return materials.quests();
    }

    /** One tick of work of the builders while the chunks of the site are not loaded. */
    private void addAbstractWork() {
        double perTick = WorldConfig.BUILDERS.get() / (double) WorldConfig.CONSTRUCTION_BUILDER_TICKS.get();
        pendingSteps = Math.min(MAX_PENDING_STEPS, pendingSteps + perTick);
        dirty = true;
    }

    /**
     * Applies the steps of the work of the builders while the chunks of the site were not loaded: at most
     * {@link WorldConfig#CONSTRUCTION_CATCH_UP_STEPS} steps in this tick. A step that an entity blocks, or that waits
     * for materials, stops this work: the builders go on.
     */
    private void catchUp(ServerLevel level) {
        SiteSchedule<UUID> current = schedule();
        int budget = (int) Math.min(WorldConfig.CONSTRUCTION_CATCH_UP_STEPS.get(), pendingSteps);
        dirty = true;
        for (int i = 0; i < budget && !current.finished(); i++) {
            if (apply(level, current.next(), false) != Applied.APPLIED) {
                pendingSteps = 0.0;
                return;
            }
            pendingSteps -= 1.0;
        }
    }

    /**
     * The steps of the work of the builders that the site did not apply yet: the work while the chunks of the site were
     * not loaded.
     */
    public double pendingSteps() {
        return pendingSteps;
    }

    /** True during the work time of the builders: the day. */
    private static boolean isWorkTime(ServerLevel level) {
        return level.isBrightOutside();
    }

    /** Finds the box and the work zone: from the size of the template, or from the positions of a repair. */
    private boolean resolveBox(ServerLevel level) {
        if (repairReference != null) {
            box = BoundingBox.encapsulatingPositions(repairPositions).orElse(null);
            reach = WorldConfig.constructionReach();
            BoundingBox repairBox = box;
            if (repairBox == null) {
                return false;
            }
            zone = new WorkZone(repairBox.minX(), repairBox.minY(), repairBox.minZ(), repairBox.maxX(),
                    repairBox.maxY(), repairBox.maxZ(), reach.horizontal());
            return true;
        }
        Optional<StructureTemplate> found = level.getStructureManager().get(template);
        Vec3i size = found.map(StructureTemplate::getSize).orElse(Vec3i.ZERO);
        if (size.getX() <= 0 || size.getY() <= 0 || size.getZ() <= 0) {
            return false;
        }
        BoundingBox built = GhostPlacement.box(size, rotation, mirror, origin);
        box = new BoundingBox(built.minX(), built.minY(), built.minZ(), built.maxX(), built.maxY() + clearAbove,
                built.maxZ());
        reach = WorldConfig.constructionReach();
        zone = new WorkZone(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ(),
                reach.horizontal());
        return true;
    }

    /** True if the chunks of the work zone and of the positions around it are ready (see {@link ReadyChunks}). */
    private boolean isAreaReady(ServerLevel level) {
        WorkZone current = zone;
        return current != null && ReadyChunks.isAreaReady(level, current.ringMinX() - 1, current.ringMinZ() - 1,
                current.ringMaxX() + 1, current.ringMaxZ() + 1);
    }

    /**
     * Stops the work: the builders go down from the scaffolding, then the vanilla behaviors of the villagers run
     * again.
     */
    private void pause(ServerLevel level, Status reason) {
        status = reason;
        Iterator<BuilderWorker> iterator = workers.values().iterator();
        while (iterator.hasNext()) {
            BuilderWorker worker = iterator.next();
            Villager villager = villager(level, worker);
            if (villager == null || worker.leave(level, villager)) {
                if (villager != null) {
                    worker.release(villager, heart);
                }
                if (schedule != null) {
                    schedule.release(worker.id());
                }
                iterator.remove();
            }
        }
        warned.clear();
    }

    /**
     * Adds the builders of the village that can work, and removes the builders that cannot work any more. A builder
     * that did not leave another site yet does not come: it goes down from the scaffolding of that site first. The
     * search area is the area of the village and the work zone (see {@link #builderArea}).
     */
    private void findBuilders(ServerLevel level) {
        List<BuilderSite> others = BuilderSites.of(level, heart).stream().filter(site -> site != this).toList();
        Set<UUID> available = new HashSet<>();
        for (Villager villager : VillageFolk.of(level, heart, ModProfessions.BUILDER.get(), builderArea(level))) {
            if (BuilderWorker.isAvailable(villager)
                    && others.stream().allMatch(site -> site.worker(villager.getUUID()) == null)) {
                available.add(villager.getUUID());
                workers.computeIfAbsent(villager.getUUID(), BuilderWorker::new);
            }
        }
        for (BuilderWorker worker : List.copyOf(workers.values())) {
            if (!available.contains(worker.id()) && !worker.isOnTheWay()) {
                Villager villager = villager(level, worker);
                if (villager != null) {
                    worker.release(villager, heart);
                }
                removeWorker(worker);
            }
        }
    }

    /**
     * The area where the site finds its builders: the area of the village (see {@link VillageHearts#area}), and the
     * work zone of the site with the horizontal reach of a builder around it. A builder stands at this distance from
     * a block of the zone at most, for example from a fence of the ring. A part of this area can be out of the area of
     * the village, for example on the outer side of the wall. A builder there stays a builder of the site. Else the
     * builder leaves the site at the next search and goes back directly to its place before its direct move (see
     * {@link BuilderWorker#release}). Then it joins the site again and goes directly to the position again.
     */
    private AABB builderArea(ServerLevel level) {
        AABB area = VillageHearts.area(level, heart);
        WorkZone current = zone;
        if (current == null) {
            return area;
        }
        double margin = reach.horizontal();
        return area.minmax(new AABB(current.ringMinX(), current.minY() - WorkZone.BELOW, current.ringMinZ(),
                current.ringMaxX() + 1.0, current.maxY() + WorkZone.ABOVE + 1.0, current.ringMaxZ() + 1.0)
                .inflate(margin, 0.0, margin));
    }

    private void removeWorker(BuilderWorker worker) {
        workers.remove(worker.id());
        if (schedule != null) {
            schedule.release(worker.id());
        }
    }

    @Nullable
    private static Villager villager(ServerLevel level, BuilderWorker worker) {
        return level.getEntity(worker.id()) instanceof Villager villager && villager.isAlive() ? villager : null;
    }

    /** The players in the work zone, except the spectators. */
    private List<ServerPlayer> playersInZone(ServerLevel level) {
        List<ServerPlayer> found = new ArrayList<>();
        WorkZone current = zone;
        if (current == null) {
            return found;
        }
        for (ServerPlayer player : level.players()) {
            if (player.isAlive() && !player.isSpectator()
                    && current.contains(player.getX(), player.getY(), player.getZ())) {
                found.add(player);
            }
        }
        return found;
    }

    @Nullable
    private static ServerPlayer nearest(List<ServerPlayer> players, Entity entity) {
        ServerPlayer best = null;
        double bestDistance = Double.MAX_VALUE;
        for (ServerPlayer player : players) {
            double distance = player.distanceToSqr(entity);
            if (distance < bestDistance) {
                best = player;
                bestDistance = distance;
            }
        }
        return best;
    }

    /**
     * Asks the players in the work zone to go out. The nearest builder says no with its head. The player gets the
     * message above the hotbar, every {@link #WARN_TICKS} ticks.
     */
    private void warn(ServerLevel level, List<ServerPlayer> intruders, long now) {
        Set<UUID> inside = new HashSet<>();
        for (ServerPlayer player : intruders) {
            inside.add(player.getUUID());
            Long last = warned.get(player.getUUID());
            if (last != null && now - last < WARN_TICKS) {
                continue;
            }
            Villager speaker = nearestBuilder(level, player);
            if (speaker == null) {
                continue;
            }
            warned.put(player.getUUID(), now);
            player.sendOverlayMessage(Component.translatable(LEAVE_KEY, speaker.getDisplayName()));
            speaker.setUnhappyCounter(UNHAPPY_TICKS);
            speaker.makeSound(SoundEvents.VILLAGER_NO);
        }
        warned.keySet().retainAll(inside);
    }

    @Nullable
    private Villager nearestBuilder(ServerLevel level, Entity entity) {
        Villager best = null;
        double bestDistance = Double.MAX_VALUE;
        for (BuilderWorker worker : workers.values()) {
            Villager villager = villager(level, worker);
            if (villager != null && villager.distanceToSqr(entity) < bestDistance) {
                best = villager;
                bestDistance = villager.distanceToSqr(entity);
            }
        }
        return best;
    }

    /**
     * Removes the trees of the work zone once, before the fences: the box, the band of the builders and the ring of
     * fences, from {@link WorkZone#BELOW} layers below the box to {@link WorkZone#ABOVE} layers above it (see
     * {@link VillageClearing#clearSite}). The natural features higher than the lowest layer of the box also go. The
     * trees of a free plot stay until a site uses the plot. A repair site and a site after its fences remove no tree.
     *
     * @return false while a chunk of the clearing is not ready
     */
    private boolean clearTrees(ServerLevel level, VillageHeartBlockEntity village) {
        WorkZone current = zone;
        if (!isRepair() && phase == Phase.FENCES && current != null) {
            BoundingBox ring = new BoundingBox(current.ringMinX(), current.minY() - WorkZone.BELOW, current.ringMinZ(),
                    current.ringMaxX(), current.maxY() + WorkZone.ABOVE, current.ringMaxZ());
            Optional<Integer> removed = VillageClearing.clearSite(level, heart,
                    village.repairReference(level).orElse(null), ring, current.minY());
            if (removed.isEmpty()) {
                return false;
            }
            FolkholdWorld.LOGGER.debug("Builder site {}: {} blocks of trees removed", id, removed.get());
        }
        treesCleared = true;
        dirty = true;
        return true;
    }

    /** Makes the steps of the current phase. */
    private void prepare(ServerLevel level) {
        switch (phase) {
            case FENCES -> prepareFences(level);
            case BUILD -> prepareBuild(level);
            case CLEANUP -> prepareCleanup(level);
            case REMOVE_FENCES -> prepareFenceRemoval(level);
        }
    }

    /** The fences of the ring of the work zone, on the ground, from the opening on the side of the village. */
    private void prepareFences(ServerLevel level) {
        List<Step> list = new ArrayList<>();
        for (WorkZone.Column column : zone().orElseThrow().fenceColumns(heart.getX(), heart.getZ())) {
            fenceGround(level, column).filter(pos -> !fences.contains(pos))
                    .ifPresent(pos -> list.add(simpleStep(StepType.PLACE, pos, FENCE_STATE)));
        }
        setSteps(list, false, null);
    }

    /**
     * The position of the fence of a column of the ring: the first free position on a floor. The search goes from
     * {@link #FENCE_SEARCH_UP} blocks above the bottom of the box down to {@link WorkZone#BELOW} blocks below it. A
     * column with no such position gets no fence.
     */
    private Optional<BlockPos> fenceGround(ServerLevel level, WorkZone.Column column) {
        BoundingBox current = box;
        if (current == null) {
            return Optional.empty();
        }
        for (int y = current.minY() + FENCE_SEARCH_UP; y >= current.minY() - WorkZone.BELOW; y--) {
            BlockPos pos = new BlockPos(column.x(), y, column.z());
            BlockState state = level.getBlockState(pos);
            BlockPos below = pos.below();
            if (state.canBeReplaced() && state.getFluidState().isEmpty()
                    && level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
                return Optional.of(pos);
            }
        }
        return Optional.empty();
    }

    /** The plan of the structure, from the blocks of the level now. */
    private void prepareBuild(ServerLevel level) {
        Optional<Plan> found = plan(level);
        if (found.isEmpty()) {
            setSteps(List.of(), true, null);
            return;
        }
        Plan plan = found.get();
        Set<BlockPos> placed = new HashSet<>(planBlocks);
        placed.addAll(placedPositions(plan.steps()));
        planBlocks = Set.copyOf(placed);
        // The tops of the walls change with the blocks of the plan: the next search reads them again.
        ways = null;
        dirty = true;
        FolkholdWorld.LOGGER.debug("Builder site {}: plan of {} steps with {} warnings", id, plan.steps().size(),
                plan.warnings().size());
        setSteps(plan.steps(), true, new ConstructionRun(level, plan, 1));
    }

    /**
     * The plan of the structure from the blocks of the level now. The blocks of the plans of the site before it are
     * blocks of the plan (see {@link #planBlocks}): a builder does not stand on the top of a wall that the site built
     * before a load.
     *
     * @param level the level of the site
     * @return the plan, or empty when the template of the site is not found
     */
    public Optional<Plan> plan(ServerLevel level) {
        Target target;
        if (repairReference != null) {
            target = repairTarget(level, repairReference);
        } else {
            Optional<StructureTemplate> found = level.getStructureManager().get(template);
            if (found.isEmpty()) {
                return Optional.empty();
            }
            target = ConstructionTargets.fromTemplate(level, found.get(), origin,
                    GhostPlacement.settings(rotation, mirror));
            BoundingBox current = box;
            if (clearAbove > 0 && current != null) {
                Map<BuildPos, BuildBlock> blocks = new HashMap<>(target.blocks());
                BlockPos.betweenClosedStream(current.minX(), current.maxY() - clearAbove + 1, current.minZ(),
                        current.maxX(), current.maxY(), current.maxZ())
                        .forEach(pos -> blocks.put(BlockKinds.toBuildPos(pos), BuildBlock.AIR));
                target = new Target(blocks);
            }
        }
        Set<BuildPos> placedBefore = new HashSet<>();
        for (BlockPos pos : planBlocks) {
            placedBefore.add(BlockKinds.toBuildPos(pos));
        }
        return Optional.of(ConstructionPlanner.plan(target, ConstructionTargets.view(level), reach, placedBefore));
    }

    /**
     * The positions where the steps of a plan place a block or a fluid, with the other part of a block of two parts:
     * the blocks that the plan put (see {@link ConstructionPlanner}).
     */
    private static Set<BlockPos> placedPositions(List<Step> steps) {
        Set<BlockPos> positions = new HashSet<>();
        for (Step step : steps) {
            if (step.type() == StepType.PLACE || step.type() == StepType.ADD_FLUID) {
                positions.add(BlockKinds.toBlockPos(step.pos()));
                step.partner().ifPresent(partner -> positions.add(BlockKinds.toBlockPos(partner)));
            }
        }
        return Set.copyOf(positions);
    }

    /**
     * The target of a repair site: the blocks of the structure pieces of the village at the damaged positions. A piece
     * replaces the blocks of the pieces before it. The palisades come after the template pieces, and the surface of
     * the streets last. A crop is a young crop (see {@link VillageRepairs#replanted}).
     */
    private Target repairTarget(ServerLevel level, VillageReference reference) {
        Map<BuildPos, BuildBlock> blocks = new HashMap<>();
        for (VillageReference.Piece piece : reference.pieces()) {
            level.getStructureManager().get(piece.template()).ifPresent(found -> blocks.putAll(
                    ConstructionTargets.fromTemplate(level, found, piece.origin(),
                            GhostPlacement.settings(piece.rotation(), Mirror.NONE), repairPositions::contains,
                            VillageRepairs::replanted).blocks()));
        }
        reference.palisadeBlocks().forEach((pos, state) -> {
            if (repairPositions.contains(pos)) {
                blocks.put(BlockKinds.toBuildPos(pos), BlockKinds.describe(pos, state, Optional.empty()));
            }
        });
        reference.streets().forEach((pos, state) -> {
            if (repairPositions.contains(pos)) {
                blocks.putIfAbsent(BlockKinds.toBuildPos(pos), BlockKinds.describe(pos, state, Optional.empty()));
            }
        });
        return new Target(blocks);
    }

    /**
     * The removal of the scaffolding of the site that stays, from the top. A new plan after a load does not remove
     * the scaffolding of the plan before it.
     */
    private void prepareCleanup(ServerLevel level) {
        List<Step> list = new ArrayList<>();
        List<BlockPos> cells = scaffolding.stream().filter(pos -> isScaffolding(level, pos))
                .sorted(Comparator.<BlockPos>comparingInt(BlockPos::getY).reversed()).toList();
        scaffolding.retainAll(cells);
        for (BlockPos cell : cells) {
            list.add(simpleStep(StepType.REMOVE_SCAFFOLDING, cell, BuildBlock.AIR_STATE));
        }
        dirty = true;
        setSteps(list, true, null);
    }

    /** The removal of the fences of the site, in any order. */
    private void prepareFenceRemoval(ServerLevel level) {
        List<Step> list = new ArrayList<>();
        fences.removeIf(pos -> !level.getBlockState(pos).is(FENCE));
        for (BlockPos fence : fences) {
            list.add(simpleStep(StepType.REMOVE, fence, BuildBlock.AIR_STATE));
        }
        dirty = true;
        setSteps(list, false, null);
    }

    private static Step simpleStep(StepType type, BlockPos pos, String state) {
        return new Step(type, BlockKinds.toBuildPos(pos), state, Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty());
    }

    private void setSteps(List<Step> list, boolean ordered, @Nullable ConstructionRun newRun) {
        steps = List.copyOf(list);
        run = newRun;
        schedule = new SiteSchedule<>(steps.size(), ordered);
        Map<BlockPos, Integer> found = new HashMap<>();
        Map<BlockPos, Integer> removed = new HashMap<>();
        for (int i = 0; i < steps.size(); i++) {
            Step step = steps.get(i);
            Map<BlockPos, Integer> target = step.type() == StepType.PLACE ? found
                    : step.type() == StepType.REMOVE ? removed : null;
            if (target != null) {
                target.put(BlockKinds.toBlockPos(step.pos()), i);
                int index = i;
                step.partner().ifPresent(partner -> target.put(BlockKinds.toBlockPos(partner), index));
            }
        }
        placements = Map.copyOf(found);
        removals = Map.copyOf(removed);
    }

    /**
     * Goes to the next phase. The builders claim the steps of the new phase at the next ticks.
     *
     * @return false at the end of the last phase
     */
    private boolean nextPhase() {
        Phase next = switch (phase) {
            case FENCES -> Phase.BUILD;
            case BUILD -> Phase.CLEANUP;
            case CLEANUP -> Phase.REMOVE_FENCES;
            case REMOVE_FENCES -> null;
        };
        if (next == null) {
            return false;
        }
        phase = next;
        steps = null;
        run = null;
        schedule = null;
        placements = Map.of();
        removals = Map.of();
        ways = null;
        dirty = true;
        return true;
    }

    private Step stepAt(int index) {
        List<Step> current = steps;
        if (current == null) {
            throw new IllegalStateException("The site has no steps now");
        }
        return current.get(index);
    }

    /** The blocks of a step: its block, and the other part of a block of two parts. */
    private List<BlockPos> cells(int index) {
        Step step = stepAt(index);
        BlockPos pos = BlockKinds.toBlockPos(step.pos());
        return step.partner().map(partner -> List.of(pos, BlockKinds.toBlockPos(partner))).orElse(List.of(pos));
    }

    /** The blocks of a step and of the steps before it that wait: a builder does not stand in them. */
    private List<BlockPos> busyCells(int index) {
        SiteSchedule<UUID> current = schedule();
        if (!current.ordered()) {
            return cells(index);
        }
        List<BlockPos> busy = new ArrayList<>();
        for (int i = current.next(); i <= index; i++) {
            if (i == index || !current.isApplied(i)) {
                busy.addAll(cells(i));
            }
        }
        return busy;
    }

    /** The block that a builder looks at during a step. */
    BlockPos lookPos(int index) {
        return BlockKinds.toBlockPos(stepAt(index).pos());
    }

    /** The cost of a step for a builder: the squared distance from the builder to the block of the step. */
    double claimCost(int index, Villager villager) {
        return lookPos(index).distToCenterSqr(villager.position());
    }

    /** The time of the work on a step, in ticks. The steps of the scaffolding take half the time. */
    int ticksFor(int index) {
        int ticks = WorldConfig.CONSTRUCTION_BUILDER_TICKS.get();
        return isScaffoldingStep(stepAt(index)) ? Math.max(1, ticks / 2) : ticks;
    }

    private static boolean isScaffoldingStep(Step step) {
        return step.type() == StepType.PLACE_SCAFFOLDING || step.type() == StepType.REMOVE_SCAFFOLDING;
    }

    /**
     * The block that must be in the reach zone of a builder for a step. For a step of the scaffolding, it is the
     * bottom of the column: a builder adds or removes the blocks of a column from its bottom, as a player does. For
     * the other steps, it is the block of the step.
     */
    BlockPos reachTarget(ServerLevel level, int index) {
        Step step = stepAt(index);
        BlockPos pos = BlockKinds.toBlockPos(step.pos());
        if (isScaffoldingStep(step) && isScaffolding(level, pos.below())) {
            return columnBase(level, pos.below());
        }
        return pos;
    }

    /**
     * True if a builder can work on a step from where it is. The builder stands on a floor, and the block of the step
     * is in its reach zone. The builder is not in the blocks of the step or on them, and not in the blocks of the
     * steps before it that wait. It is not in a scaffolding block: another builder can climb the column.
     */
    boolean canWorkFrom(ServerLevel level, Villager villager, int index) {
        if (schedule == null || !villager.onGround() || isScaffolding(level, villager.blockPosition())) {
            return false;
        }
        BlockPos target = reachTarget(level, index);
        if (!reach.contains(BlockKinds.toBuildPos(villager.blockPosition()), BlockKinds.toBuildPos(target))) {
            return false;
        }
        AABB body = villager.getBoundingBox();
        AABB space = new AABB(body.minX, body.minY - FLOOR_MARGIN, body.minZ, body.maxX, body.maxY, body.maxZ);
        for (BlockPos cell : busyCells(index)) {
            if (space.intersects(new AABB(cell))) {
                return false;
            }
        }
        return true;
    }

    /** The position to stand of the plan for a step, or empty: a step of the scaffolding has no such position. */
    Optional<BlockPos> plannedStand(int index) {
        return stepAt(index).stand().map(BlockKinds::toBlockPos);
    }

    /**
     * The position where a builder stands for a step: the position of the plan if it is free. Else, the free position
     * nearest to the builder with the block of the step in its reach zone, and with a way from the ground (see
     * {@link WalkSearch}). A position with a clear way comes before a position with a way over the top of a new wall.
     * On a scaffolding column, the way goes to the bottom of the column. When the step can apply and no free position
     * has a way, it is the nearest free position: the builder goes there directly (see {@link BuilderWorker}).
     *
     * @return the position, or null with no such position
     */
    @Nullable
    BlockPos standFor(ServerLevel level, int index, Villager villager) {
        Optional<BlockPos> planned = plannedStand(index);
        if (planned.isPresent() && isStandFor(level, planned.get(), index)) {
            return planned.get();
        }
        BlockPos target = reachTarget(level, index);
        List<BlockPos> free = new ArrayList<>();
        int horizontal = reach.horizontal();
        for (int dy = -reach.above(); dy <= reach.below(); dy++) {
            for (int dx = -horizontal; dx <= horizontal; dx++) {
                for (int dz = -horizontal; dz <= horizontal; dz++) {
                    BlockPos feet = target.offset(dx, dy, dz);
                    if (isStandFor(level, feet, index)) {
                        free.add(feet);
                    }
                }
            }
        }
        if (free.isEmpty()) {
            return null;
        }
        free.sort(Comparator.comparingDouble(feet -> feet.distToCenterSqr(villager.position())));
        BlockPos overWall = null;
        for (BlockPos feet : free) {
            Way way = way(level, feet);
            if (way == Way.CLEAR) {
                return feet;
            }
            if (way == Way.OVER_WALL && overWall == null) {
                overWall = feet;
            }
        }
        if (overWall != null) {
            return overWall;
        }
        return schedule().canApply(index) ? free.get(0) : null;
    }

    /**
     * True if a builder can go from the ground to a position to stand, on a clear way or over the top of a new wall
     * (see {@link #way}).
     */
    boolean hasWay(ServerLevel level, BlockPos feet) {
        return way(level, feet) != Way.NONE;
    }

    /**
     * The way from the ground to a position to stand, on the blocks of the level now (see {@link WalkSearch}). The
     * search first looks for a clear way, then for a way over the top of a new wall (see {@link #isWallTop}). On a
     * scaffolding column, the way goes to the bottom of the column.
     */
    Way way(ServerLevel level, BlockPos feet) {
        return ways(level).way(BlockKinds.toBuildPos(feet));
    }

    /**
     * The search of a way from the ground on the blocks of the level now, in the box of the site and the reach around
     * it. The search stays for some ticks: each applied step tells it about its blocks (see {@link #apply}).
     */
    private WalkSearch ways(ServerLevel level) {
        WalkSearch current = ways;
        BoundingBox bounds = box;
        long now = level.getGameTime();
        if (current == null || now - waysTime > WAYS_TICKS) {
            List<BuildPos> corners = bounds == null ? List.of()
                    : List.of(new BuildPos(bounds.minX(), bounds.minY(), bounds.minZ()),
                            new BuildPos(bounds.maxX(), bounds.maxY(), bounds.maxZ()));
            current = WalkSearch.around(corners, reach,
                    pos -> BlockKinds.walk(level.getBlockState(BlockKinds.toBlockPos(pos))),
                    pos -> isScaffolding(level, BlockKinds.toBlockPos(pos)),
                    pos -> isWallTop(level, BlockKinds.toBlockPos(pos)));
            ways = current;
            waysTime = now;
        }
        return current;
    }

    /**
     * The position near which a builder waits for a step when no position to stand is free (see {@link #standFor}).
     * For a position of the plan, it is the ground below the position: the bottom of its scaffolding column. Else, it
     * is the block of the step, or the bottom of its column for a step of the scaffolding.
     */
    BlockPos waitPos(ServerLevel level, int index) {
        return plannedStand(index).map(planned -> groundBelow(level, planned))
                .orElseGet(() -> reachTarget(level, index));
    }

    /**
     * True if a builder can stand at a position for a step. The position is free (see {@link #isStandFree}) and not in
     * the blocks of the step. The block of the step is in the reach zone. The block below is not the top of a new wall
     * (see {@link #isWallTop}).
     */
    boolean isStandFor(ServerLevel level, BlockPos feet, int index) {
        if (!reach.contains(BlockKinds.toBuildPos(feet), BlockKinds.toBuildPos(reachTarget(level, index)))) {
            return false;
        }
        List<BlockPos> busy = busyCells(index);
        if (busy.contains(feet) || busy.contains(feet.above()) || busy.contains(feet.below())) {
            return false;
        }
        return isStandFree(level, feet) && !isWallTop(level, feet.below());
    }

    /**
     * True if a block is the top of a new wall: a builder does not stand on it, and walks on it only when no other way
     * is near (see {@link BuilderNavigation}). The rule is the rule of the plan (see
     * {@link ConstructionPlanner#isWallTop}), with the same inputs: the blocks of the plans of the site (see
     * {@link #planBlocks}), and the floors of the level now (see {@link #isPlanFloor}). Examples: the top of a wall of
     * 1 block, the top of a pillar of the plan. The floor of a house on the ground and the floor of an upper storey are
     * not the top of a wall.
     *
     * @param level the blocks of the level, or the blocks of a search of a path
     * @param block the position of the block
     */
    public boolean isWallTop(BlockGetter level, BlockPos block) {
        Set<BlockPos> blocks = planBlocks;
        if (!blocks.contains(block)) {
            return false;
        }
        return ConstructionPlanner.isWallTop(BlockKinds.toBuildPos(block),
                pos -> blocks.contains(BlockKinds.toBlockPos(pos)),
                pos -> isPlanFloor(level, BlockKinds.toBlockPos(pos)));
    }

    /**
     * True if a builder can stand on a block for the plan: the scaffolding, or a block with a sturdy top face (see
     * {@link BlockKinds#isFloor}).
     */
    private static boolean isPlanFloor(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.is(Blocks.SCAFFOLDING) || BlockKinds.isFloor(state);
    }

    /**
     * True if an entity can stand at a position. The feet and the head have no collision, no lava and no
     * scaffolding, and a floor is below. A floor is a block with its top at the top of the block (a full block, a top
     * slab), or scaffolding.
     */
    public static boolean isStandFree(Level level, BlockPos feet) {
        return isPassable(level, feet) && isPassable(level, feet.above()) && isFloor(level, feet.below());
    }

    private static boolean isPassable(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty() && !state.getFluidState().is(FluidTags.LAVA)
                && !state.is(Blocks.SCAFFOLDING);
    }

    private static boolean isFloor(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.is(Blocks.SCAFFOLDING)) {
            return true;
        }
        VoxelShape shape = state.getCollisionShape(level, pos);
        return !shape.isEmpty() && Math.abs(shape.max(Direction.Axis.Y) - 1.0) < 1.0E-6;
    }

    /**
     * True if another builder of the site climbs or goes down the column of a scaffolding block, or is 1 block or more
     * above its bottom. Two builders at the bottom do not wait for each other: the first one climbs.
     */
    boolean isColumnTaken(ServerLevel level, BlockPos base, BuilderWorker self) {
        for (BuilderWorker other : workers.values()) {
            Villager villager = other == self ? null : villager(level, other);
            if (villager != null && villager.getBlockX() == base.getX() && villager.getBlockZ() == base.getZ()
                    && (other.isOnTheWay() || villager.getY() >= base.getY() + 1.0)) {
                return true;
            }
        }
        return false;
    }

    /** True if a step puts a block with a collision box: an entity in the block of this step blocks it. */
    private boolean placesSolidBlock(ServerLevel level, int index) {
        Step step = stepAt(index);
        return switch (phase) {
            case FENCES -> true;
            case BUILD -> step.type() == StepType.PLACE && run != null && run.state(step.state())
                    .map(state -> !state.getCollisionShape(level, BlockKinds.toBlockPos(step.pos())).isEmpty())
                    .orElse(false);
            case CLEANUP, REMOVE_FENCES -> false;
        };
    }

    /**
     * The living entities that block a step: the entities in the blocks of a step that puts a block with a collision
     * box, and the entities on the column of a step that removes a scaffolding block. An entity on the column is in the
     * removed block or in a block of the column above it, or on the top of the column: it falls when the block goes. An
     * entity on the floor of the removed block does not fall.
     */
    private List<LivingEntity> blockers(ServerLevel level, int index) {
        if (stepAt(index).type() == StepType.REMOVE_SCAFFOLDING) {
            BlockPos cell = BlockKinds.toBlockPos(stepAt(index).pos());
            BlockPos top = cell;
            for (int i = 0; i < MAX_COLUMN && isScaffolding(level, top.above()); i++) {
                top = top.above();
            }
            return level.getEntitiesOfClass(LivingEntity.class, new AABB(cell.getX(), cell.getY(), cell.getZ(),
                    cell.getX() + 1, top.getY() + ENTITY_SPACE, cell.getZ() + 1),
                    entity -> canBlock(entity) && entity.getY() > cell.getY() + FLOOR_MARGIN);
        }
        if (!placesSolidBlock(level, index)) {
            return List.of();
        }
        List<LivingEntity> found = new ArrayList<>();
        for (BlockPos cell : cells(index)) {
            found.addAll(level.getEntitiesOfClass(LivingEntity.class, new AABB(cell), BuilderSite::canBlock));
        }
        return found;
    }

    private static boolean canBlock(LivingEntity entity) {
        return entity.isAlive() && !entity.isSpectator() && !(entity instanceof ArmorStand);
    }

    /** True if an entity is in the blocks of a step: the step waits. */
    boolean isBlocked(ServerLevel level, int index) {
        return !blockers(level, index).isEmpty();
    }

    /**
     * Moves the entities in the blocks of a step to a free position near them. A player does not move: the builders do
     * not work while a player is in the work zone. A builder on the column of a removed scaffolding block goes down the
     * column.
     */
    void moveBlockersAside(ServerLevel level, int index) {
        Set<BlockPos> busy = new HashSet<>(cells(index));
        boolean removal = stepAt(index).type() == StepType.REMOVE_SCAFFOLDING;
        for (LivingEntity entity : blockers(level, index)) {
            if (entity instanceof Player) {
                continue;
            }
            BuilderWorker builder = workers.get(entity.getUUID());
            if (removal && builder != null && entity instanceof Villager villager) {
                builder.leaveColumn(level, villager);
                continue;
            }
            BlockPos aside = asidePos(level, entity.blockPosition(), busy);
            if (aside != null) {
                FolkholdWorld.LOGGER.debug("Builder site {}: {} moves out of step {} to {}", id, entity, index, aside);
                teleport(entity, aside);
            }
            if (builder != null) {
                builder.forgetPosition();
            }
        }
    }

    @Nullable
    private static BlockPos asidePos(ServerLevel level, BlockPos from, Set<BlockPos> busy) {
        BlockPos best = null;
        int bestDistance = Integer.MAX_VALUE;
        for (int dy = -2; dy <= 2; dy++) {
            for (int dx = -ASIDE_RADIUS; dx <= ASIDE_RADIUS; dx++) {
                for (int dz = -ASIDE_RADIUS; dz <= ASIDE_RADIUS; dz++) {
                    BlockPos feet = from.offset(dx, dy, dz);
                    int distance = dx * dx + dy * dy + dz * dz;
                    if (distance < bestDistance && !busy.contains(feet) && !busy.contains(feet.above())
                            && isStandFree(level, feet)) {
                        best = feet;
                        bestDistance = distance;
                    }
                }
            }
        }
        return best;
    }

    /**
     * Applies a step. The builders take the materials of the step from the stock of the village. Then the block
     * changes, with the sound of a placement or the particles of a break.
     *
     * @return the result: the step applied, or why it waits
     */
    Applied apply(ServerLevel level, int index) {
        return apply(level, index, true);
    }

    /**
     * Applies a step, as {@link #apply(ServerLevel, int)}.
     *
     * @param effects true for the sound and the particles of the change
     */
    private Applied apply(ServerLevel level, int index, boolean effects) {
        SiteSchedule<UUID> current = schedule();
        if (!current.canApply(index) || isBlocked(level, index)) {
            return Applied.BLOCKED;
        }
        Step step = stepAt(index);
        BlockPos pos = BlockKinds.toBlockPos(step.pos());
        BlockState before = level.getBlockState(pos);
        switch (phase) {
            case FENCES -> placeFence(level, pos);
            case BUILD -> {
                ConstructionRun plan = run;
                if (plan == null || plan.applied() != index) {
                    FolkholdWorld.LOGGER.error("Builder site {}: step {} is not the next step of the plan", id, index);
                    return Applied.BLOCKED;
                }
                if (VillageRepairData.get(level).isPlayerBlock(heart, pos)) {
                    // The builders never change a block that a player placed: the step goes with no change.
                    dirty = true;
                    plan.skipNext();
                    current.markApplied(index);
                    return Applied.APPLIED;
                }
                if (!replacementInStock(level, index) || !materials.take(materialsOf(level, index, false), settlement,
                        level.getServer(), level.getGameTime())) {
                    return Applied.WAITING;
                }
                dirty = true;
                BuilderMaterials.Removal removed = removedItems(level, step, pos);
                Map<String, Double> surplus = step.type() == StepType.PLACE && keepsItems(pos)
                        ? plan.state(step.state()).map(state -> BuilderMaterials.surplus(level, pos, state))
                                .orElse(Map.of())
                        : Map.of();
                plan.applyNext();
                materials.keepContents(removed.contents(), settlement, level.getServer())
                        .forEach(content -> BuilderMaterials.drop(level, content.pos(), content.stack()));
                materials.keep(removed.items(), settlement, level.getServer());
                materials.keep(surplus, settlement, level.getServer());
                if (step.type() == StepType.PLACE_SCAFFOLDING) {
                    dirty |= scaffolding.add(pos);
                } else if (step.type() == StepType.REMOVE_SCAFFOLDING) {
                    dirty |= scaffolding.remove(pos);
                }
            }
            case CLEANUP -> {
                if (before.is(Blocks.SCAFFOLDING)) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
                dirty |= scaffolding.remove(pos);
            }
            case REMOVE_FENCES -> {
                if (before.is(FENCE)) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                }
                dirty |= fences.remove(pos);
            }
        }
        if (effects) {
            effects(level, pos, before);
        }
        current.markApplied(index);
        WalkSearch search = ways;
        if (search != null) {
            for (BlockPos cell : cells(index)) {
                search.blockChanged(BlockKinds.toBuildPos(cell));
            }
        }
        return Applied.APPLIED;
    }

    /**
     * The items of the economy that the village keeps from the block of a step, before the step applies (see
     * {@link BuilderMaterials#removedItems}). Only a removal step gives items. The contents of a removed container go
     * into the stock, or fall in the level.
     *
     * <ul>
     *   <li>The fences and the scaffolding of the site give nothing.</li>
     *   <li>A village with no economy and a repair with free materials keep nothing: all the contents fall.</li>
     *   <li>A replacement also keeps nothing. Its building has no item at the start: a player put the contents there
     *       during the work, thus they stay on the ground with no time limit.</li>
     *   <li>A removal also keeps nothing when the block of the plan at this position uses no materials on air: a
     *       block of the tag {@link BuilderMaterials#FREE}, or a block with no item and no stable drops. Else a block
     *       that changes again and again at such a position gives items from nothing at each repair, because the
     *       placement costs nothing. The other placements cost the items that the removal of the same block gives
     *       (see {@link BuilderMaterials#itemsOf}), for example a flower pot and a plant. The test uses the cost on
     *       air: the plan can remove a block that is equal to its target and place it again, for example a torch on
     *       a removed support or a sign with other text.</li>
     * </ul>
     */
    private BuilderMaterials.Removal removedItems(ServerLevel level, Step step, BlockPos pos) {
        if (step.type() != StepType.REMOVE) {
            return BuilderMaterials.Removal.NONE;
        }
        Integer placement = placements.get(pos);
        boolean keep = keepsItems(pos) && (placement == null || !materialsOf(level, placement, true).isEmpty());
        Block block = level.getBlockState(pos).getBlock();
        List<BlockPos> positions = new ArrayList<>(List.of(pos));
        step.partner().map(BlockKinds::toBlockPos).filter(other -> level.getBlockState(other).is(block))
                .ifPresent(positions::add);
        return BuilderMaterials.removedItems(level, positions, keep, replacement);
    }

    /** Puts a fence at a position that is still free. The fence connects to the fences next to it. */
    private void placeFence(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.canBeReplaced() && state.getFluidState().isEmpty()) {
            level.setBlock(pos, Block.updateFromNeighbourShapes(FENCE.defaultBlockState(), level, pos),
                    Block.UPDATE_ALL);
            dirty |= fences.add(pos);
        }
    }

    /** The sound of a placement, of a fluid, or the particles and the sound of a break. */
    private static void effects(ServerLevel level, BlockPos pos, BlockState before) {
        BlockState after = level.getBlockState(pos);
        if (after == before) {
            return;
        }
        if (after.isAir()) {
            if (!before.isAir()) {
                level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(before));
            }
            return;
        }
        if (!after.getFluidState().isEmpty() && (after.getBlock() instanceof LiquidBlock
                || after.getBlock() == before.getBlock())) {
            level.playSound(null, pos, after.getFluidState().is(FluidTags.LAVA) ? SoundEvents.BUCKET_EMPTY_LAVA
                    : SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1.0F, 1.0F);
            return;
        }
        SoundType sound = after.getSoundType(level, pos, null);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F,
                sound.getPitch() * 0.8F);
    }

    /**
     * Marks the site as stopped by a command. When its chunks are ready, the site removes its fences and its
     * scaffolding, and ends.
     */
    void requestStop() {
        stopping = true;
        dirty = true;
    }

    /**
     * Ends the site now if its chunks are ready: the builders leave, and the fences and the scaffolding of the site go
     * away. Else the site ends at a later tick (see {@link #requestStop}).
     *
     * @return true if the site ended
     */
    boolean stopNow(ServerLevel level) {
        requestStop();
        if (box == null && !resolveBox(level)) {
            end(level, false);
            return true;
        }
        if (!isAreaReady(level)) {
            return false;
        }
        end(level, false);
        return true;
    }

    /**
     * The end of the site. The builders leave. A site that did not finish removes its fences and its scaffolding now.
     * After a finished site, the heart scans the village again: a new building can give places (see
     * {@link VillageHeartBlockEntity#requestScan()}). The operator that placed the site gets the end of the
     * construction: its client removes the ghost.
     */
    private void end(ServerLevel level, boolean finished) {
        for (BuilderWorker worker : workers.values()) {
            Villager villager = villager(level, worker);
            if (villager != null) {
                worker.release(villager, heart);
            }
        }
        workers.clear();
        if (!finished) {
            removeBlocks(level);
        }
        VillageHeartBlockEntity heartEntity = ReadyChunks.isReady(level, heart)
                && level.getBlockEntity(heart) instanceof VillageHeartBlockEntity found ? found : null;
        Settlement village = heartEntity != null ? economyOf(level, heartEntity) : null;
        if (village != null) {
            materials.giveBack(village, level.getServer());
        }
        if (finished && heartEntity != null) {
            heartEntity.requestScan();
        }
        materials.withdrawOffers(level.getServer());
        if (repairReference != null) {
            VillageRepairs.onRepairEnded(level, heart, repairPositions);
        } else if (box != null) {
            VillageRepairData.get(level).addConstruction(heart, new BoundingBox(box.minX(), box.minY(), box.minZ(),
                    box.maxX(), box.maxY() - clearAbove, box.maxZ()));
        }
        UUID player = operator;
        ServerPlayer online = player == null ? null : level.getServer().getPlayerList().getPlayer(player);
        if (online != null) {
            ModNetwork.send(online, new ConstructionEndPayload(template, origin, finished));
            if (finished) {
                online.sendSystemMessage(Component.translatable(KEY + "builders_finished", template.toString()));
            }
        }
    }

    /** Removes the scaffolding of the site from the top, then its fences. */
    private void removeBlocks(ServerLevel level) {
        List<BlockPos> cells = scaffolding.stream().sorted(Comparator.<BlockPos>comparingInt(BlockPos::getY).reversed())
                .toList();
        for (BlockPos cell : cells) {
            if (ReadyChunks.isReady(level, cell) && isScaffolding(level, cell)) {
                level.setBlock(cell, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        for (BlockPos fence : fences) {
            if (ReadyChunks.isReady(level, fence) && level.getBlockState(fence).is(FENCE)) {
                level.setBlock(fence, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        scaffolding.clear();
        fences.clear();
    }

    static boolean isScaffolding(Level level, BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.SCAFFOLDING);
    }

    /** True if an entity stands on scaffolding, or is in a scaffolding column above its bottom. */
    static boolean isOnScaffolding(Level level, Entity entity) {
        return isScaffolding(level, entity.blockPosition().below());
    }

    /** The bottom block of the scaffolding column of a scaffolding block. */
    static BlockPos columnBase(Level level, BlockPos cell) {
        BlockPos.MutableBlockPos pos = cell.mutable();
        for (int i = 0; i < MAX_COLUMN && isScaffolding(level, pos.below()); i++) {
            pos.move(Direction.DOWN);
        }
        return pos.immutable();
    }

    /** The position of the feet on the ground below a position: in the bottom block of a scaffolding column. */
    static BlockPos groundBelow(Level level, BlockPos pos) {
        BlockPos.MutableBlockPos feet = pos.mutable();
        for (int i = 0; i < MAX_COLUMN && feet.getY() > level.getMinY(); i++) {
            BlockPos below = feet.below();
            if (!isScaffolding(level, below) && isFloor(level, below)) {
                break;
            }
            feet.move(Direction.DOWN);
        }
        return feet.immutable();
    }

    /**
     * Moves an entity to a position directly, with no fall damage. The entity stops at the position: it keeps no speed,
     * and a mob keeps no path, no walk input and no jump (see {@link #stopMoving}). Else an entity that walks or jumps
     * at this time moves on from the position, for example off the top of a scaffolding column.
     */
    static void teleport(LivingEntity entity, BlockPos feet) {
        entity.teleportTo(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
        entity.resetFallDistance();
        entity.setDeltaMovement(Vec3.ZERO);
        if (entity instanceof Mob mob) {
            stopMoving(mob);
        }
    }

    /**
     * Stops the walk of a mob where it is: its path, its walk input and its jump. The move control of a mob that jumps
     * keeps the walk input until the mob is on the ground again. A builder that climbs or goes down a column is not on
     * the ground. If nothing stops the walk, the builder walks on in the air, for example above the top of the column.
     */
    static void stopMoving(Mob mob) {
        mob.getNavigation().stop();
        // A wanted position at the mob, with no speed: the next tick of the move control sets the walk input to 0.
        mob.getMoveControl().setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0.0);
        mob.setJumping(false);
        mob.setZza(0.0F);
        mob.setXxa(0.0F);
    }

    /** The data of the site in the saved data of the level. */
    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Id", id);
        tag.putString("Template", template.toString());
        tag.putLong("Origin", origin.asLong());
        tag.putString("Rotation", rotation.name());
        tag.putString("Mirror", mirror.name());
        tag.putLong("Heart", heart.asLong());
        if (operator != null) {
            tag.store("Operator", UUIDUtil.CODEC, operator);
        }
        if (replacement) {
            tag.putBoolean("Replacement", true);
            tag.putInt("ClearAbove", clearAbove);
        }
        tag.putString("Phase", phase.serializedName());
        tag.putBoolean("Stopping", stopping);
        tag.putBoolean("TreesCleared", treesCleared);
        if (pendingSteps > 0.0) {
            tag.putDouble("PendingSteps", pendingSteps);
        }
        tag.putLongArray("Fences", fences.stream().mapToLong(BlockPos::asLong).toArray());
        tag.putLongArray("Scaffolding", scaffolding.stream().mapToLong(BlockPos::asLong).toArray());
        // The positions go in a fixed order: the same site gives the same data.
        tag.putLongArray("PlanBlocks", planBlocks.stream().mapToLong(BlockPos::asLong).sorted().toArray());
        tag.put("Materials", materials.save());
        if (repairReference != null) {
            CompoundTag repair = repairReference.save();
            repair.putLongArray("Positions", repairPositions.stream().mapToLong(BlockPos::asLong).toArray());
            tag.put("Repair", repair);
        }
        return tag;
    }

    /**
     * A site from the saved data of the level.
     *
     * @param tag the data of the site
     * @return the site, or empty for data that is not valid
     */
    public static Optional<BuilderSite> load(CompoundTag tag) {
        Identifier template = Identifier.tryParse(tag.getStringOr("Template", ""));
        Optional<Rotation> rotation = enumValue(Rotation.class, tag.getStringOr("Rotation", ""));
        Optional<Mirror> mirror = enumValue(Mirror.class, tag.getStringOr("Mirror", ""));
        Optional<Phase> phase = enumValue(Phase.class, tag.getStringOr("Phase", "").toUpperCase(Locale.ROOT));
        if (template == null || template.getPath().isEmpty() || rotation.isEmpty() || mirror.isEmpty()
                || phase.isEmpty() || !tag.contains("Origin") || !tag.contains("Heart")) {
            return Optional.empty();
        }
        UUID operator = tag.read("Operator", UUIDUtil.CODEC).orElse(null);
        VillageReference reference = null;
        Set<BlockPos> positions = new LinkedHashSet<>();
        if (tag.contains("Repair")) {
            CompoundTag repair = tag.getCompoundOrEmpty("Repair");
            for (long pos : repair.getLongArray("Positions").orElse(new long[0])) {
                positions.add(BlockPos.of(pos));
            }
            reference = VillageReference.load(BuiltInRegistries.BLOCK, repair).orElse(null);
            if (reference == null || positions.isEmpty()) {
                return Optional.empty();
            }
        }
        BuilderSite site = new BuilderSite(tag.getIntOr("Id", 0), template, BlockPos.of(tag.getLongOr("Origin", 0L)),
                rotation.get(), mirror.get(), BlockPos.of(tag.getLongOr("Heart", 0L)), operator, reference, positions);
        site.phase = phase.get();
        site.replacement = tag.getBooleanOr("Replacement", false);
        site.clearAbove = Math.max(0, tag.getIntOr("ClearAbove", 0));
        site.stopping = tag.getBooleanOr("Stopping", false);
        // With no flag in the data, the site clears its trees only before its fences.
        site.treesCleared = tag.getBooleanOr("TreesCleared", site.phase != Phase.FENCES);
        site.pendingSteps = Math.clamp(tag.getDoubleOr("PendingSteps", 0.0), 0.0, MAX_PENDING_STEPS);
        for (long pos : tag.getLongArray("Fences").orElse(new long[0])) {
            site.fences.add(BlockPos.of(pos));
        }
        for (long pos : tag.getLongArray("Scaffolding").orElse(new long[0])) {
            site.scaffolding.add(BlockPos.of(pos));
        }
        site.planBlocks = Arrays.stream(tag.getLongArray("PlanBlocks").orElse(new long[0])).mapToObj(BlockPos::of)
                .collect(Collectors.toUnmodifiableSet());
        site.materials.load(tag.getCompoundOrEmpty("Materials"));
        return Optional.of(site);
    }

    private static <E extends Enum<E>> Optional<E> enumValue(Class<E> type, String name) {
        try {
            return Optional.of(Enum.valueOf(type, name));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
