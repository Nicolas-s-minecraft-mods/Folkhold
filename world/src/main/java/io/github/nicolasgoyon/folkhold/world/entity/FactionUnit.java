package io.github.nicolasgoyon.folkhold.world.entity;

import com.geckolib.animatable.GeoEntity;
import com.geckolib.animatable.instance.AnimatableInstanceCache;
import com.geckolib.animatable.manager.AnimatableManager;
import com.geckolib.animation.AnimationController;
import com.geckolib.animation.RawAnimation;
import com.geckolib.animation.object.PlayState;
import com.geckolib.constant.DefaultAnimations;
import com.geckolib.util.GeckoLibUtil;
import io.github.nicolasgoyon.folkhold.core.sim.faction.FactionSpec;
import io.github.nicolasgoyon.folkhold.core.sim.reputation.ReputationTier;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.UnitStats;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.entity.ai.AnchorStrollGoal;
import io.github.nicolasgoyon.folkhold.world.entity.ai.FiringPositions;
import io.github.nicolasgoyon.folkhold.world.entity.ai.LineOfFireTargetGoal;
import io.github.nicolasgoyon.folkhold.world.entity.ai.PlatformLookoutGoal;
import io.github.nicolasgoyon.folkhold.world.entity.ai.ReturnToAnchorGoal;
import io.github.nicolasgoyon.folkhold.world.entity.ai.UnitHurtByTargetGoal;
import io.github.nicolasgoyon.folkhold.world.entity.ai.UnitNavigation;
import io.github.nicolasgoyon.folkhold.world.entity.ai.UsePassageGoal;
import io.github.nicolasgoyon.folkhold.world.faction.Culture;
import io.github.nicolasgoyon.folkhold.world.faction.Cultures;
import io.github.nicolasgoyon.folkhold.world.faction.FactionVisuals;
import io.github.nicolasgoyon.folkhold.world.faction.ReputationData;
import io.github.nicolasgoyon.folkhold.world.faction.Reputations;
import io.github.nicolasgoyon.folkhold.world.level.ReadyChunks;
import io.github.nicolasgoyon.folkhold.world.registry.ModSounds;
import io.github.nicolasgoyon.folkhold.world.registry.ModSounds.UnitVoice;
import io.github.nicolasgoyon.folkhold.world.settlement.Territories;
import io.github.nicolasgoyon.folkhold.world.village.GarrisonEquipment;
import io.github.nicolasgoyon.folkhold.world.village.GarrisonRole;
import io.github.nicolasgoyon.folkhold.world.village.MonsterThreats;
import io.github.nicolasgoyon.folkhold.world.village.VillageHearts;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Base class of the faction units (guard, archer, captain, healer, faction golem, rider).
 *
 * <p>A unit has:
 * <ul>
 *   <li>a <b>home position</b>: center of the patrol.</li>
 *   <li>a <b>faction</b>: the faction of its village, or none.</li>
 *   <li>a <b>village</b>: the position of its village heart, or none. The unit reports threats to the heart,
 *       and the heart alerts all units of the village.</li>
 *   <li>a <b>post</b> (optional): a tower or wall position. A unit with a post stays at its post.</li>
 *   <li>a <b>night watch position</b> (optional, set by the heart): at night, the unit stays near it
 *       instead of its home.</li>
 * </ul>
 *
 * <p>A unit chases a target only in its chase area (see {@link #isInChaseArea}). The area has no deep water: a
 * target that swims away from an island or a coast is out of the area. When the unit or its target leaves the area,
 * the unit stops the chase, ignores all targets for {@link #GIVE_UP_TICKS} and goes back. The unit
 * also stops the chase after {@link #UNREACHABLE_TICKS} with no path to the target and no line of sight to it.
 * An attack stops this time when the unit and the attacker are both in the chase area (see
 * {@link #setLastHurtByMob}): the unit then answers the attacker.
 *
 * <p>The attributes come from the config of the unit type when the unit spawns.
 */
public abstract class FactionUnit extends PathfinderMob implements GeoEntity {
    /** The reach of the melee attack above the head of the unit, in blocks. */
    private static final double REACH_ABOVE = 1.0;
    private static final RawAnimation SWING = RawAnimation.begin().thenPlay("attack.swing");
    private static final RawAnimation BLOCK = RawAnimation.begin().thenPlay("attack.block");
    private static final RawAnimation DRAW_BOW = RawAnimation.begin().thenPlay("attack.charge");
    private static final RawAnimation CHARGE_CROSSBOW = RawAnimation.begin().thenPlay("attack.crossbow_charge");
    private static final RawAnimation AIM_CROSSBOW = RawAnimation.begin().thenPlay("attack.crossbow_aim");
    private static final RawAnimation SHOOT_CROSSBOW = RawAnimation.begin().thenPlay("attack.crossbow_shoot");
    /** The controller of the hold animations (shield, bow, crossbow). */
    public static final String HOLD_CONTROLLER = "hold";
    /** The animation of the shot of a crossbow, on {@link #HOLD_CONTROLLER}. The server triggers it. */
    public static final String CROSSBOW_SHOT = "crossbow_shot";
    private static final RawAnimation HURT = RawAnimation.begin().thenPlay("misc.hurt");

    private final AnimatableInstanceCache animationCache = GeckoLibUtil.createInstanceCache(this);
    /** The throw of the trident of the unit (see {@link TridentThrow}). */
    private final TridentThrow tridentThrow = new TridentThrow(this);
    /** A unit throws its spear only at a target farther than this distance, in blocks: out of melee reach. */
    static final double SPEAR_MIN_DISTANCE = 3.0;
    /** The largest distance of a throw of the spear, in blocks. */
    static final double SPEAR_RANGE = 14.0;
    /** The shortest time between two throws of the spear, in ticks. */
    static final int SPEAR_INTERVAL = 30;
    /** The value of {@code tickCount} at the last throw of the spear. Not saved. */
    private int lastSpearThrow = -SPEAR_INTERVAL;

    /** A unit gives an alert at most once in this time, in ticks: 5 seconds. */
    private static final int ALERT_INTERVAL = 100;
    /** Color of the tabard (dyed leather chestplate) of a unit without a faction. */
    public static final int DEFAULT_TABARD_COLOR = 0x3C5A9A;

    /** Patrol radius at night, in blocks. */
    private static final int NIGHT_RADIUS = 4;
    /** Patrol radius around the station by day, in blocks. */
    public static final int STATION_RADIUS = 6;
    private static final String HOME_TAG = "HomePos";
    private static final String VILLAGE_TAG = "VillagePos";
    private static final String POST_TAG = "PostPos";
    private static final String ROUTED_TAG = "RoutedUntil";
    /** A rallied unit attacks the raiders at this distance from the rally position or nearer, in blocks. */
    public static final double RALLY_RANGE = 32.0;
    /** A rallied unit attacks the raiders at this distance from it or nearer, in blocks. */
    private static final double RALLY_REACH = 10.0;
    private static final String NIGHT_TAG = "NightPos";
    private static final String STATION_TAG = "StationPos";
    private static final String FACTION_TAG = "Faction";
    private static final String EQUIPMENT_TAG = "Equipment";
    /**
     * After the end of a chase at the limit of the chase area, the unit ignores all targets for this time. An attack
     * from the chase area stops this time (see {@link #setLastHurtByMob}).
     */
    public static final int GIVE_UP_TICKS = 100;
    /**
     * The chase area goes this number of blocks out of the structure area of the village: the units of a large village
     * fight in front of its outer wall.
     */
    private static final double WALL_CHASE = 24.0;
    /** Water of this depth, in blocks, or more is deep: a unit does not chase a target in it. */
    public static final int DEEP_WATER = 3;
    /** A unit stops the chase after this time with no path to its target and no line of sight to it. */
    static final int UNREACHABLE_TICKS = 200;
    /** A path goes to the target when its end is nearer than this distance to the target, in blocks. */
    private static final double PATH_TARGET_DISTANCE = 3.0;
    /** A unit on the way to its post moves to it after this time with no path. */
    static final int NO_PATH_TICKS = 100;
    /** A unit on the way to its post moves to it after this time. */
    static final int POST_TRAVEL_MAX_TICKS = 1200;
    private static final double POST_ARRIVED_SQR = 4.0;
    /** Radius around the post while the village is not calm, in blocks. */
    private static final int POST_RADIUS = 2;

    @Nullable
    private BlockPos homePos;
    @Nullable
    private BlockPos villagePos;
    @Nullable
    private BlockPos postPos;
    /** The unit greets a friendly player at most once in this time, in ticks. */
    private static final int GREETING_COOLDOWN = 600;
    private static final double GREETING_DISTANCE = 5.0;
    private long lastGreetingTick = -GREETING_COOLDOWN;
    /** A cached reputation tier stays valid for this time, in ticks. */
    private static final int TIER_CACHE_TICKS = 20;
    @Nullable
    private UUID cachedTierPlayer;
    private ReputationTier cachedTier = ReputationTier.NEUTRAL;
    private long cachedTierVersion = -1;
    private long cachedTierTime;
    /** Id of the faction of the unit, or null. */
    @Nullable
    private String factionId;
    /** Id of the equipment set of the unit (see {@link GarrisonEquipment}). */
    private String equipmentSet = GarrisonEquipment.DEFAULT_SET;
    /** Position of the night watch (near a gate), or null. The village heart sets it. */
    @Nullable
    private BlockPos nightPos;
    /** Position of the day station (inside a gate or at the foot of a tower), or null. The village heart sets it. */
    @Nullable
    private BlockPos stationPos;
    /** Position where the garrison comes together during a raid, or null. The village heart sets it. Not saved. */
    @Nullable
    private BlockPos rallyPos;
    /** Game time until which the unit goes to {@link #rallyPos}. */
    private long ralliedUntil;
    /** Game time until which the unit is routed (runs away and does not fight). */
    private long routedUntil;
    /** Game time until which the unit ignores all targets, after the end of a chase. Not saved. */
    private long gaveUpUntil;
    /** The value of {@code tickCount} at the last alert of the unit (see {@link UnitVoice#ALERT}). Not saved. */
    private int lastAlert = -ALERT_INTERVAL;
    /** Time in ticks with no path to the target and no line of sight to it. Not saved. */
    private int unreachableTicks;
    /** Time in ticks on the way to the post. Not saved. */
    private int postTravelTicks;
    private int noPathTicks;
    /** True while the unit holds a lookout spot on its platform (see {@link PlatformLookoutGoal}). Not saved. */
    private boolean onLookout;

    protected FactionUnit(EntityType<? extends FactionUnit> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    /**
     * Tells if an entity of a type fits at a position: a block with a collision shape is below the position, and no
     * block is in the space of the entity.
     *
     * @param type  the entity type
     * @param level the level
     * @param pos   the position of the feet of the entity
     * @return true if the entity can stand at the position
     */
    public static boolean fitsAt(EntityType<?> type, Level level, BlockPos pos) {
        BlockPos below = pos.below();
        return !level.getBlockState(below).getCollisionShape(level, below).isEmpty()
                && level.noCollision(type.getSpawnAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
    }

    /** Ground navigation that goes through fence gates and wooden doors (see {@link UnitNavigation}). */
    @Override
    protected PathNavigation createNavigation(Level level) {
        return new UnitNavigation(this, level);
    }

    /** The configured values of this unit type. */
    protected abstract UnitStats stats();

    /** The role of this unit type in a garrison. The equipment sets use it (see {@link GarrisonEquipment}). */
    public abstract GarrisonRole role();

    /**
     * Adds the goals of all unit types and the attack goals of this unit type ({@link #registerAttackGoals}).
     * A unit swims, goes through the passages, goes back to its anchor, walks near its anchor and looks around.
     * Its targets are its attackers, the hostile players and the monsters (not the creepers) that it can attack
     * from its home.
     */
    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new UsePassageGoal(this));
        registerAttackGoals();
        goalSelector.addGoal(4, new ReturnToAnchorGoal(this, 1.0));
        goalSelector.addGoal(5, new AnchorStrollGoal(this, 0.6));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));

        targetSelector.addGoal(1, new UnitHurtByTargetGoal(this).setAlertOthers());
        targetSelector.addGoal(2, new LineOfFireTargetGoal<>(this, Player.class, 10,
                target -> target instanceof Player player && canTargetFromHome(player) && isHostileTo(player)));
        targetSelector.addGoal(3, new LineOfFireTargetGoal<>(this, Mob.class, 5,
                target -> target instanceof Enemy && !(target instanceof Creeper) && canTargetFromHome(target)));
    }

    /** Adds the attack goals of this unit type to the goal selector, at the priorities 2 and 3. */
    protected abstract void registerAttackGoals();

    /** The home position. The patrol and the chase limit use it. */
    public BlockPos getHomePos() {
        return homePos != null ? homePos : blockPosition();
    }

    public void setHomePos(BlockPos pos) {
        homePos = pos.immutable();
    }

    /** The position of the village heart, or null if the unit has no village. */
    @Nullable
    public BlockPos getVillagePos() {
        return villagePos;
    }

    public void setVillagePos(@Nullable BlockPos pos) {
        villagePos = pos == null ? null : pos.immutable();
    }

    /** The post of the unit (a tower or a wall position), or null. A unit with a post stays there. */
    @Nullable
    public BlockPos getPostPos() {
        return postPos;
    }

    /** Sets the post of the unit. A new post starts the travel to the post again (see {@link #updatePostTravel}). */
    public void setPostPos(@Nullable BlockPos pos) {
        BlockPos post = pos == null ? null : pos.immutable();
        if (!Objects.equals(post, postPos)) {
            postTravelTicks = 0;
            noPathTicks = 0;
        }
        postPos = post;
    }

    /**
     * The center of the area where the unit must stay now: the rally position during a raid (see {@link #rally}),
     * else the post, else the night watch position at night, else the day station, else the home position.
     *
     * <p>The unit does not use the vanilla home ({@code setHomeTo}): vanilla target goals ignore all
     * targets outside the home area, and a unit on a post must see the targets below its tower.
     */
    public BlockPos getAnchorPos() {
        if (isRallied()) {
            return rallyPos;
        }
        if (postPos != null) {
            return postPos;
        }
        if (nightPos != null && level().isDarkOutside()) {
            return nightPos;
        }
        if (stationPos != null) {
            return stationPos;
        }
        return getHomePos();
    }

    /** The radius of the area around {@link #getAnchorPos()}, in blocks. */
    public int getAnchorRadius() {
        if (isRallied()) {
            return STATION_RADIUS;
        }
        if (postPos != null) {
            return POST_RADIUS;
        }
        if (level().isDarkOutside()) {
            return NIGHT_RADIUS;
        }
        return stationPos != null ? STATION_RADIUS : WorldConfig.PATROL_RADIUS.get();
    }

    /**
     * Calls the unit to a position: with no target, the unit goes there and stays there, also when it has a post. The
     * unit accepts a raider as target only when the raider is at {@link #RALLY_RANGE} blocks or less from the position,
     * or at {@link #RALLY_REACH} blocks or less from the unit. Thus the units at the position fight together.
     *
     * @param pos   the position
     * @param ticks the duration of the call in game ticks
     */
    public void rally(BlockPos pos, int ticks) {
        rallyPos = pos.immutable();
        ralliedUntil = level().getGameTime() + ticks;
    }

    /** True while the unit goes to its rally position or stays there (see {@link #rally}). */
    public boolean isRallied() {
        return rallyPos != null && level().getGameTime() < ralliedUntil;
    }

    /** True for a target that the unit must leave to the others: a raider far from the rally position. */
    private boolean isOutOfRally(LivingEntity target) {
        return target instanceof Raider && isRallied()
                && target.distanceToSqr(rallyPos.getCenter()) > RALLY_RANGE * RALLY_RANGE
                && target.distanceToSqr(this) > RALLY_REACH * RALLY_REACH;
    }

    /** The night watch position (near a gate), or null. At night, the unit stays near it. */
    @Nullable
    public BlockPos getNightPos() {
        return nightPos;
    }

    public void setNightPos(@Nullable BlockPos pos) {
        nightPos = pos == null ? null : pos.immutable();
    }

    /**
     * The day station (inside a gate or at the foot of a tower), or null. By day, a unit with no post stays near its
     * station.
     */
    @Nullable
    public BlockPos getStationPos() {
        return stationPos;
    }

    public void setStationPos(@Nullable BlockPos pos) {
        stationPos = pos == null ? null : pos.immutable();
    }

    /**
     * True while the unit holds a lookout spot on the platform of its post (see {@link PlatformLookoutGoal}). At an
     * edge spot, the unit leans over the drop: a hit does not push it, so it does not fall from its tower.
     */
    public boolean isOnLookout() {
        return onLookout;
    }

    public void setOnLookout(boolean value) {
        onLookout = value;
    }

    /**
     * The firing positions of the unit on the platform of its post, or null for a unit that does not shoot from a
     * post. A ranged unit gives its firing positions (see {@link FiringPositions}).
     */
    @Nullable
    protected FiringPositions firingPositions() {
        return null;
    }

    /** True if the unit has a post and shoots from it: it has firing positions on the platform of its post. */
    public boolean shootsFromPost() {
        return postPos != null && firingPositions() != null;
    }

    /**
     * True if the unit can shoot or reach the target from where it stands. For most units, this is the line of sight
     * from the current position. A unit that shoots from its post ({@link #shootsFromPost()}) also has a line of fire
     * when a spot of the platform of its post has a line of fire to the target (see {@link FiringPositions}).
     *
     * @param target the target
     * @return true if the unit has a line of fire to the target
     */
    public boolean hasLineOfFire(LivingEntity target) {
        FiringPositions positions = firingPositions();
        if (postPos != null && positions != null) {
            return positions.hasLineOfFire(target);
        }
        return getSensing().hasLineOfSight(target);
    }

    /** A unit on a lookout spot does not move back after a hit (see {@link #isOnLookout()}). */
    @Override
    public void knockback(double strength, double x, double z) {
        if (!onLookout) {
            super.knockback(strength, x, z);
        }
    }

    /** True if the unit is routed: it runs back home and does not fight. */
    public boolean isRouted() {
        return level().getGameTime() < routedUntil;
    }

    /**
     * Routes the unit: it drops its target, runs back home and does not fight for the given time.
     *
     * @param ticks the duration in game ticks
     */
    public void rout(long ticks) {
        routedUntil = level().getGameTime() + ticks;
        super.setTarget(null);
    }

    /**
     * A routed unit, or a unit that stopped a chase, does not accept a target. A unit also does not accept a target
     * that it cannot attack ({@link #canAttack(LivingEntity)}): a player in creative or spectator mode, or a player
     * in the Peaceful difficulty. A unit that shoots from its post does not accept a new target with no line of fire
     * ({@link #hasLineOfFire}): a target in the dead zone of its tower, or out of its range. The guards on the ground
     * handle these targets. The other units and the village heart give targets with this method, so the rule
     * applies to all targets.
     */
    @Override
    public void setTarget(@Nullable LivingEntity target) {
        if (target != null && (isRouted() || level().getGameTime() < gaveUpUntil || !canAttack(target))) {
            return;
        }
        if (target != null && target != getTarget() && shootsFromPost() && !hasLineOfFire(target)) {
            return;
        }
        LivingEntity previous = getTarget();
        super.setTarget(target);
        if (previous == null && target != null && getTarget() == target && !level().isClientSide()
                && tickCount - lastAlert >= ALERT_INTERVAL) {
            lastAlert = tickCount;
            playVoice(UnitVoice.ALERT);
        }
    }

    /** A unit that hits its target makes the sound of an attack. */
    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit) {
            playVoice(UnitVoice.ATTACK);
        }
        return hit;
    }

    /** The id of the faction of the unit, or null if the unit has no faction. */
    @Nullable
    public String getFactionId() {
        return factionId;
    }

    public void setFactionId(@Nullable String id) {
        factionId = id;
    }

    /**
     * The reputation tier of a player for this unit: the effective tier in its village, else the tier with its
     * faction. {@link ReputationTier#NEUTRAL} for a unit without a faction.
     *
     * <p>The unit keeps the tier of the last player for {@link #TIER_CACHE_TICKS} ticks, or until the reputation
     * data changes (see {@link ReputationData#version()}): the AI asks for it on each tick.
     */
    public ReputationTier tierOf(Player player) {
        MinecraftServer server = level().getServer();
        if (server == null || factionId == null) {
            return ReputationTier.NEUTRAL;
        }
        long now = level().getGameTime();
        if (player.getUUID().equals(cachedTierPlayer) && cachedTierVersion == ReputationData.version()
                && now - cachedTierTime < TIER_CACHE_TICKS) {
            return cachedTier;
        }
        ReputationTier tier = getVillageHeart()
                .map(heart -> Reputations.tier(server, player, heart))
                .orElseGet(() -> Reputations.tier(server, player, factionId));
        cachedTierPlayer = player.getUUID();
        cachedTier = tier;
        cachedTierVersion = ReputationData.version();
        cachedTierTime = now;
        return tier;
    }

    /**
     * True if the unit attacks this player on sight: the reputation of the player is hostile, or the player
     * attacked the village of the unit (see {@link VillageHeartBlockEntity#isHostilePlayer}).
     */
    public boolean isHostileTo(Player player) {
        return tierOf(player).isHostile()
                || getVillageHeart().map(heart -> heart.isHostilePlayer(player)).orElse(false);
    }

    /** True if the unit never attacks this player. */
    public boolean isFriendlyTo(Player player) {
        return tierOf(player).isFriendly();
    }

    /**
     * The heart of the village of this unit, if the unit has a village and the chunk of the heart is ready (see
     * {@link ReadyChunks}).
     */
    public Optional<VillageHeartBlockEntity> getVillageHeart() {
        if (villagePos == null || !ReadyChunks.isReady(level(), villagePos)) {
            return Optional.empty();
        }
        return level().getBlockEntity(villagePos) instanceof VillageHeartBlockEntity heart
                ? Optional.of(heart)
                : Optional.empty();
    }

    /**
     * Tells if the target is in the chase area (see {@link #isInChaseArea}), and not far from the rally position during
     * a raid (see {@link #rally}).
     *
     * @param target the possible target
     * @return true if the unit can chase this target
     */
    public boolean canTargetFromHome(LivingEntity target) {
        return isInChaseArea(target.blockPosition()) && !isOutOfRally(target);
    }

    /**
     * Tells if a position is in the chase area of the unit:
     * <ul>
     *   <li>not farther than the chase radius ({@link #chaseRadius()}) from the center of the chase area
     *       ({@link #chaseCenter()}), or not farther than {@link #WALL_CHASE} blocks from the structure area of the
     *       village when this center is the heart.</li>
     *   <li>not in the territory of another faction, for a unit with a faction.</li>
     *   <li>not in deep water (see {@link #isDeepWater}).</li>
     * </ul>
     *
     * @param pos the position
     * @return true if the position is in the chase area
     */
    public boolean isInChaseArea(BlockPos pos) {
        return isInChaseRadius(pos) && isInTerritory(pos) && !isDeepWater(level(), pos);
    }

    /**
     * True if a position is in deep water: the block at the position and the {@link #DEEP_WATER} - 1 blocks under it
     * are water. A unit does not swim after a target in deep water.
     *
     * @param level the level
     * @param pos   the position
     * @return true for deep water
     */
    public static boolean isDeepWater(Level level, BlockPos pos) {
        for (int depth = 0; depth < DEEP_WATER; depth++) {
            if (!level.getFluidState(pos.below(depth)).is(FluidTags.WATER)) {
                return false;
            }
        }
        return true;
    }

    /**
     * True if the position is not farther than the chase radius from the center of the chase area, or if it is near the
     * structure area of the village (see {@link #isInChaseArea}).
     */
    private boolean isInChaseRadius(BlockPos pos) {
        double chase = chaseRadius();
        BlockPos center = chaseCenter();
        return pos.getCenter().distanceToSqr(center.getCenter()) <= chase * chase
                || (center.equals(villagePos) && VillageHearts.isNearStructure(level(), villagePos, pos, WALL_CHASE));
    }

    /** The center of the chase area: the village heart, or the home position for a unit without a village. */
    protected BlockPos chaseCenter() {
        return villagePos != null ? villagePos : getHomePos();
    }

    /** The radius of the chase area, in blocks ({@link WorldConfig#CHASE_RADIUS}). */
    protected double chaseRadius() {
        return WorldConfig.CHASE_RADIUS.get();
    }

    /** True if the unit talks to the players: it greets the friendly players and gives the warnings of its village. */
    public boolean canSpeak() {
        return true;
    }

    /**
     * True if the position is not in the territory of another faction: the territory of the faction of the unit, or
     * an unclaimed chunk. Also true if the unit has no faction.
     */
    private boolean isInTerritory(BlockPos pos) {
        MinecraftServer server = level().getServer();
        if (server == null || factionId == null) {
            return true;
        }
        return Territories.factionAt(server, pos).map(faction -> factionId.equals(faction.id())).orElse(true);
    }

    /**
     * A unit on the way to its post walks to it. The towers of the village have stairs, so the path finder can find
     * a path to the post. If the unit has no path for {@link #NO_PATH_TICKS} (for example a post with a ladder
     * only), or is on the way for {@link #POST_TRAVEL_MAX_TICKS}, it moves directly to the post. The ticks with
     * no path include the waits of {@link ReturnToAnchorGoal} between two path searches.
     */
    private void updatePostTravel(@Nullable LivingEntity target) {
        BlockPos post = getPostPos();
        if (post == null || target != null || isRallied()
                || distanceToSqr(Vec3.atBottomCenterOf(post)) <= POST_ARRIVED_SQR) {
            postTravelTicks = 0;
            noPathTicks = 0;
            return;
        }
        postTravelTicks++;
        if (getNavigation().getPath() == null) {
            noPathTicks++;
        } else {
            noPathTicks = 0;
        }
        if (noPathTicks > NO_PATH_TICKS || postTravelTicks > POST_TRAVEL_MAX_TICKS) {
            getNavigation().stop();
            snapTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, getYRot(), getXRot());
            postTravelTicks = 0;
            noPathTicks = 0;
        }
    }

    /**
     * True if the unit cannot reach its target: no line of fire ({@link #hasLineOfFire}), and no complete path to the
     * target. These count as "no complete path to the target": no path (the attack goal stops its path at the end of a
     * partial path), a partial path, and a path to another position (for example a stroll near the home). For an
     * archer on its tower, a spot of the platform with a line of fire to the target makes the target reachable.
     */
    private boolean isUnreachable(LivingEntity target) {
        if (hasLineOfFire(target)) {
            return false;
        }
        Path path = getNavigation().getPath();
        boolean toTarget = path != null && path.getTarget().closerThan(target.blockPosition(), PATH_TARGET_DISTANCE);
        return !toTarget || !path.canReach();
    }

    /**
     * Records the attacker of the unit. If the unit and the attacker are both in the chase area, the attack stops the
     * time in which the unit ignores all targets (see {@link #giveUpChase}). Then {@link UnitHurtByTargetGoal} can
     * give the attacker as target. An attacker outside the chase area does not stop this time: the unit stays near
     * its post. These attackers also do not stop this time, because {@link UnitHurtByTargetGoal} does not answer them:
     * a friendly player, another unit, and an attacker that the unit cannot attack ({@link #canAttack(LivingEntity)}).
     *
     * <p>{@code LivingEntity.hurt} calls this method, and {@link FactionHorseEntity} calls it for the rider of the
     * horse. So the rule applies to all units.
     */
    @Override
    public void setLastHurtByMob(@Nullable LivingEntity attacker) {
        super.setLastHurtByMob(attacker);
        if (attacker != null && !level().isClientSide() && isGivingUp()
                && !(attacker instanceof Player player && isFriendlyTo(player))
                && !(attacker instanceof FactionUnit) && canAttack(attacker)
                && isInChaseArea(blockPosition()) && isInChaseArea(attacker.blockPosition())) {
            gaveUpUntil = 0;
        }
    }

    /**
     * True while the unit ignores all targets after it gives up a chase (see {@link #giveUpChase}). The GameTests use
     * this method.
     */
    public boolean isGivingUp() {
        return level().getGameTime() < gaveUpUntil;
    }

    /** Stops the chase: the unit drops its target and ignores all targets for {@link #GIVE_UP_TICKS}. */
    private void giveUpChase() {
        super.setTarget(null);
        gaveUpUntil = level().getGameTime() + GIVE_UP_TICKS;
    }

    /**
     * Animation controllers (GeckoLib). The animations are in
     * {@code assets/folkhold_world/geckolib/animations/entity/faction_unit.animation.json}.
     * <ul>
     *   <li>movement: walk or idle (see {@link #movementController()}).</li>
     *   <li>attack: wind-up and swing of the weapon arm, when the unit swings.</li>
     *   <li>hold: shield up while the unit blocks, bow drawn while an archer has a target. With a crossbow: the
     *       charge, then the aim while the crossbow holds a bolt and the archer has a target. The shot is a triggered
     *       animation ({@link #CROSSBOW_SHOT}).</li>
     *   <li>hurt: short step back when the unit takes damage.</li>
     * </ul>
     */
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(movementController());
        controllers.add(new AnimationController<>("attack", 2, state -> {
            if (swinging) {
                return state.setAndContinue(SWING);
            }
            state.controller().reset();
            return PlayState.STOP;
        }));
        controllers.add(new AnimationController<>(HOLD_CONTROLLER, 3, state -> {
            if (isBlocking()) {
                return state.setAndContinue(BLOCK);
            }
            ItemStack weapon = getMainHandItem();
            if (isAggressive() && weapon.getItem() instanceof BowItem) {
                return state.setAndContinue(DRAW_BOW);
            }
            if (weapon.getItem() instanceof CrossbowItem) {
                if (isChargingCrossbow()) {
                    return state.setAndContinue(CHARGE_CROSSBOW);
                }
                if (isAggressive() && CrossbowItem.isCharged(weapon)) {
                    return state.setAndContinue(AIM_CROSSBOW);
                }
            }
            return PlayState.STOP;
        }).triggerableAnim(CROSSBOW_SHOT, SHOOT_CROSSBOW));
        controllers.add(new AnimationController<>("hurt", 0, state -> {
            if (hurtTime > 0) {
                return state.setAndContinue(HURT);
            }
            state.controller().reset();
            return PlayState.STOP;
        }));
    }

    /** The throw of the trident of the unit: a unit with a trident in its main hand can throw it. */
    public TridentThrow tridentThrow() {
        return tridentThrow;
    }

    /** True while the unit charges a crossbow. Only an archer charges a crossbow (see {@link ArcherEntity}). */
    public boolean isChargingCrossbow() {
        return false;
    }

    /** The controller of the movement animations: walk when the unit moves, else idle. */
    protected AnimationController<FactionUnit> movementController() {
        return DefaultAnimations.genericWalkIdleController();
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return animationCache;
    }

    /**
     * Advances the swing time of the arm. {@code Monster} does this in {@code aiStep}, {@code PathfinderMob}
     * does not. Without it, the attack swing does not play.
     */
    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        tridentThrow.tick();

        if (isRouted()) {
            if (getTarget() != null) {
                super.setTarget(null);
            }
            if (distanceToSqr(getHomePos().getCenter()) > 9.0 && getNavigation().isDone()) {
                BlockPos home = getHomePos();
                getNavigation().moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5,
                        WorldConfig.CAPTAIN_ROUT_SPEED.get());
            }
            unitServerAiStep(null);
            return;
        }

        LivingEntity target = getTarget();
        if (target instanceof Player player && isFriendlyTo(player)) {
            setTarget(null);
            target = null;
        }
        // A player who goes to creative or spectator mode stops to be a target.
        if (target != null && (!target.isAlive() || !canAttack(target))) {
            setTarget(null);
            target = null;
        }
        // The distance check is cheap: each tick. The territory and water checks only each 10 ticks.
        if (target != null && (!isInChaseRadius(target.blockPosition()) || !isInChaseRadius(blockPosition())
                || (tickCount % 10 == 0 && (!isInTerritory(target.blockPosition()) || !isInTerritory(blockPosition())
                        || isDeepWater(level(), target.blockPosition()) || isDeepWater(level(), blockPosition()))))) {
            giveUpChase();
            target = null;
        }
        if (target != null && isUnreachable(target)) {
            if (++unreachableTicks > UNREACHABLE_TICKS) {
                giveUpChase();
                target = null;
            }
        } else {
            unreachableTicks = 0;
        }
        updatePostTravel(target);
        if (target != null) {
            LivingEntity threat = target;
            getVillageHeart().ifPresent(heart -> {
                // A monster far from the villagers does not start the alert: the villagers stay in their beds.
                if (MonsterThreats.startsAlert(threat)) {
                    heart.reportThreat(null);
                }
                if (!(threat instanceof Player friend) || !isFriendlyTo(friend)) {
                    heart.shareTarget(threat);
                }
                if (threat instanceof Player player && heart.isHostilePlayer(player)) {
                    heart.markHostile(player);
                }
            });
        } else if (tickCount % 40 == 0 && canSpeak()) {
            greetFriendlyPlayer();
        }
        throwSpear(target);
        unitServerAiStep(target);
    }

    /**
     * True if the unit throws its spear: a trident with Loyalty in the main hand (see {@link #throwSpear}). The
     * archers return false: their attack goals throw the trident.
     */
    protected boolean throwsSpear() {
        return true;
    }

    /**
     * Throws the spear of the unit at its target: a unit with a trident with Loyalty (a spear of Sunreach) throws it
     * at a target farther than {@link #SPEAR_MIN_DISTANCE} and at {@link #SPEAR_RANGE} blocks or less, in sight, at
     * most once in {@link #SPEAR_INTERVAL} ticks. The trident comes back to the unit (see {@link TridentThrow}). In
     * melee reach, the unit attacks with the trident in its hand.
     *
     * @param target the target, or null
     */
    private void throwSpear(@Nullable LivingEntity target) {
        if (target == null || !throwsSpear() || tickCount - lastSpearThrow < SPEAR_INTERVAL
                || !tridentThrow.holdsLoyalTrident()) {
            return;
        }
        double distance = distanceTo(target);
        if (distance > SPEAR_MIN_DISTANCE && distance <= SPEAR_RANGE && getSensing().hasLineOfSight(target)) {
            lastSpearThrow = tickCount;
            tridentThrow.throwAt(target, 0.1);
        }
    }

    private void greetFriendlyPlayer() {
        if (level().getGameTime() - lastGreetingTick < GREETING_COOLDOWN) {
            return;
        }
        Player player = level().getNearestPlayer(this, GREETING_DISTANCE);
        if (player instanceof ServerPlayer serverPlayer && !player.isSpectator() && isFriendlyTo(player)) {
            lastGreetingTick = level().getGameTime();
            int variant = getRandom().nextInt(3);
            serverPlayer.sendOverlayMessage(Component.translatable(
                    "message.folkhold_world.greeting." + variant, getDisplayName()));
        }
    }

    /**
     * Called on each server AI step, after the common logic.
     *
     * @param target the current target, or null
     */
    protected void unitServerAiStep(@Nullable LivingEntity target) {
    }

    /** Override only: callers use {@link net.neoforged.neoforge.event.EventHooks#finalizeMobSpawn}. */
    @Deprecated
    @Override
    @Nullable
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
            EntitySpawnReason spawnType, @Nullable SpawnGroupData spawnGroupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, spawnType, spawnGroupData);
        if (homePos == null) {
            setHomePos(blockPosition());
        }
        if (villagePos == null) {
            VillageHearts.findAt(level.getLevel(), blockPosition())
                    .ifPresent(this::setVillagePos);
        }
        if (factionId == null) {
            getVillageHeart().ifPresent(heart -> {
                heart.ensureSettlement();
                setFactionId(heart.getFactionId());
            });
        }
        applyConfiguredAttributes(stats());
        // The animations use the right arm for the weapon.
        setLeftHanded(false);
        equip(getVillageHeart().map(heart -> heart.garrisonTraits().equipment())
                .orElse(GarrisonEquipment.DEFAULT_SET));
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            setDropChance(slot, 0.0F);
        }
        return data;
    }

    /**
     * Sets the base attributes from the config and fills the health.
     *
     * @param stats the configured values of this unit type
     */
    public void applyConfiguredAttributes(UnitStats stats) {
        setBase(Attributes.MAX_HEALTH, stats.health());
        setBase(Attributes.ATTACK_DAMAGE, stats.attackDamage());
        setBase(Attributes.ARMOR, stats.armor());
        setBase(Attributes.MOVEMENT_SPEED, stats.movementSpeed());
        setBase(Attributes.FOLLOW_RANGE, stats.followRange());
        setHealth(getMaxHealth());
    }

    private void setBase(Holder<Attribute> attribute, double value) {
        AttributeInstance instance = getAttribute(attribute);
        if (instance != null) {
            instance.setBaseValue(value);
        }
    }

    @Override
    public void die(DamageSource damageSource) {
        super.die(damageSource);
        if (!level().isClientSide()) {
            getVillageHeart().ifPresent(heart -> heart.onUnitDied(getUUID()));
        }
    }

    /** The color of the faction of the unit, or {@link #DEFAULT_TABARD_COLOR} without a faction. */
    protected int factionColor() {
        return faction().map(FactionSpec::color).orElse(DEFAULT_TABARD_COLOR);
    }

    /** The id of the equipment set of the unit (see {@link GarrisonEquipment}). */
    public String getEquipmentSet() {
        return equipmentSet;
    }

    /**
     * Puts the items of an equipment set in the equipment slots of the unit (see {@link GarrisonEquipment}).
     *
     * @param set the id of the set
     */
    public void equip(String set) {
        equipmentSet = set;
        GarrisonEquipment.equip(this, set);
    }

    /** A leather chestplate in the color of the faction of the unit. */
    public ItemStack factionTabard() {
        return tabard(factionColor());
    }

    /** The banner of the faction of the unit, or a blue banner for a unit with no faction. */
    public ItemStack factionBanner() {
        ItemStack banner = faction().map(f -> FactionVisuals.banner(level(), f)).orElse(ItemStack.EMPTY);
        return banner.isEmpty() ? new ItemStack(Items.BLUE_BANNER) : banner;
    }

    /** The faction of the unit, if it has one and the server knows it. */
    public Optional<FactionSpec> faction() {
        return FactionVisuals.faction(level().getServer(), factionId);
    }

    /** A leather chestplate in the given color. Units wear it as a tabard. */
    protected static ItemStack tabard(int color) {
        ItemStack stack = new ItemStack(Items.LEATHER_CHESTPLATE);
        stack.set(DataComponents.DYED_COLOR, new DyedItemColor(color));
        return stack;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    /** The ambient sound of a calm unit (see {@link UnitVoice#AMBIENT}). A unit with a target has no ambient sound. */
    @Override
    @Nullable
    protected SoundEvent getAmbientSound() {
        return getTarget() == null ? voice(UnitVoice.AMBIENT, SoundEvents.VILLAGER_AMBIENT) : null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource damageSource) {
        return voice(UnitVoice.HURT, SoundEvents.VILLAGER_HURT);
    }

    @Override
    protected SoundEvent getDeathSound() {
        return voice(UnitVoice.DEATH, SoundEvents.VILLAGER_DEATH);
    }

    /** The pitch of the voice of the unit: the culture of its faction changes it (see {@link Culture#voicePitch()}). */
    @Override
    public float getVoicePitch() {
        float culture = faction().flatMap(spec -> Cultures.byId(spec.cultureId())).map(Culture::voicePitch)
                .orElse(1.0F);
        return super.getVoicePitch() * culture;
    }

    /** The sound of a voice of the unit, or the fallback for a role with no voice. */
    private SoundEvent voice(UnitVoice voice, SoundEvent fallback) {
        return ModSounds.unitVoice(role(), voice).orElse(fallback);
    }

    /** Plays a voice of the unit, with the pitch of its voice. A role with no voice makes no sound. */
    protected void playVoice(UnitVoice voice) {
        ModSounds.unitVoice(role(), voice).ifPresent(sound -> playSound(sound, getSoundVolume(), getVoicePitch()));
    }

    /** Units do not pick up items. */
    @Override
    public boolean canPickUpLoot() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(ValueOutput tag) {
        super.addAdditionalSaveData(tag);
        if (homePos != null) {
            tag.store(HOME_TAG, BlockPos.CODEC, homePos);
        }
        if (villagePos != null) {
            tag.store(VILLAGE_TAG, BlockPos.CODEC, villagePos);
        }
        if (postPos != null) {
            tag.store(POST_TAG, BlockPos.CODEC, postPos);
        }
        tag.putLong(ROUTED_TAG, routedUntil);
        tridentThrow.save(tag);
        if (nightPos != null) {
            tag.store(NIGHT_TAG, BlockPos.CODEC, nightPos);
        }
        if (stationPos != null) {
            tag.store(STATION_TAG, BlockPos.CODEC, stationPos);
        }
        if (factionId != null) {
            tag.putString(FACTION_TAG, factionId);
        }
        tag.putString(EQUIPMENT_TAG, equipmentSet);
    }

    @Override
    public void readAdditionalSaveData(ValueInput tag) {
        super.readAdditionalSaveData(tag);
        tag.read(HOME_TAG, BlockPos.CODEC).ifPresent(this::setHomePos);
        tag.read(VILLAGE_TAG, BlockPos.CODEC).ifPresent(this::setVillagePos);
        tag.read(POST_TAG, BlockPos.CODEC).ifPresent(this::setPostPos);
        routedUntil = tag.getLongOr(ROUTED_TAG, 0L);
        tag.read(NIGHT_TAG, BlockPos.CODEC).ifPresent(this::setNightPos);
        tag.read(STATION_TAG, BlockPos.CODEC).ifPresent(this::setStationPos);
        factionId = tag.getString(FACTION_TAG).orElse(null);
        tag.getString(EQUIPMENT_TAG).ifPresent(equipment -> equipmentSet = equipment);
        tridentThrow.load(tag);
    }

    /**
     * The attack box of a melee unit also covers {@link #REACH_ABOVE} blocks above its head. Thus a unit hits a target
     * on a block that it cannot get to, for example a raider on a lamp post.
     */
    @Override
    protected AABB getAttackBoundingBox(double horizontalExpansion) {
        return super.getAttackBoundingBox(horizontalExpansion).expandTowards(0.0, REACH_ABOVE, 0.0);
    }
}
