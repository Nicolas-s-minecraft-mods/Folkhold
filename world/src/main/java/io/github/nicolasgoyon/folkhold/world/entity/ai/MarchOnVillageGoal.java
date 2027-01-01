package io.github.nicolasgoyon.folkhold.world.entity.ai;

import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.village.RaidMarch;
import io.github.nicolasgoyon.folkhold.world.village.VillageExits;
import io.github.nicolasgoyon.folkhold.world.village.VillageRaids;
import io.github.nicolasgoyon.folkhold.world.village.VillageWalls;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.entity.raid.Raids;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

/**
 * The march of a raider on a faction village (see {@link VillageRaids}). Near a faction village, it replaces the
 * vanilla march of the raid, which goes to random positions toward the center of the raid and stops at a river.
 *
 * <ul>
 *   <li>The route comes from {@link RaidMarch}: the raider walks to the approach of the nearest gate, then through
 *       the gate to the heart.</li>
 *   <li>A raider in front of a closed gate forces it: it hits the gate, and after
 *       {@link WorldConfig#RAID_GATE_FORCE_SECONDS} seconds all the fence gates of the gate open. A gate that closes
 *       again is forced again. A knockback does not lose the time when the raider comes back in
 *       {@link WorldConfig#RAID_GATE_FORCE_MEMORY_SECONDS} seconds.</li>
 *   <li>A raider that forced a gate open and is still in front of the same closed gate
 *       {@link WorldConfig#RAID_GATE_BREAK_AFTER_SECONDS} seconds after its first hit breaks the gate column by
 *       column, as a zombie breaks a door, until the opening is as wide and as high as the raider (see
 *       {@link #breakGate}). When the gate is too narrow or too low for the raider with all its fence gates open, the
 *       raider also breaks the palisade next to the gate. The break follows the game rule {@code mob_griefing}.</li>
 *   <li>A gate is open for a raider only when its open columns side by side are as wide as the raider, or as its
 *       vehicle, and as high (see {@link VillageExits.Approach#isOpen(net.minecraft.world.level.Level, double,
 *       double)}). The raider goes to the nearest gate that fits it with all its fence gates open (see
 *       {@link RaidMarch}).</li>
 *   <li>At {@link #ARRIVAL} blocks from the heart, the raider arrives and the goal stops: the vanilla goals of the
 *       raid move the raider in the village. After the arrival, the goal starts again only when a wall is
 *       between the raider and the heart (see {@link VillageWalls#isLockedOut}).</li>
 *   <li>A raider refuses a gate that it has no path to, or no path through, and goes to another gate. A raider out of
 *       the walls that refused all the gates {@link #MAX_ROUNDS} times leaves the raid, as a vanilla raider that stays
 *       out of the village. Thus it does not keep the raid open.</li>
 *   <li>The navigation crosses the water: the raider swims across a river.</li>
 *   <li>When the raider has a target, the goal stops and the raider attacks. When it loses the target, the goal
 *       starts again. A raider outside the palisade with a target inside the palisade marches: the path to the
 *       target goes through a gate, and the raider forces a closed gate.</li>
 *   <li>As the vanilla march, the goal recruits the raiders near the raider into the raid.</li>
 * </ul>
 */
public class MarchOnVillageGoal extends Goal {
    /** The raider arrives at this distance from the heart, in blocks. */
    public static final double ARRIVAL = 12.0;
    /** The raider recruits the raiders near it at this interval, in ticks. */
    private static final int RECRUIT_INTERVAL = 20;
    /** The radius of the recruitment, in blocks, as in the vanilla march. */
    private static final double RECRUIT_RADIUS = 16.0;
    /** The raider calculates a new path at this interval, in ticks. */
    private static final int PATH_INTERVAL = 40;
    /** A raider with no way to the heart looks for a way again after this time, or when it opens a gate, in ticks. */
    private static final int WAY_INTERVAL = 200;
    private static final double SPEED = 1.0;
    /** A raider refuses a gate after this time with no complete path to its approach, in ticks. */
    private static final int FAR_GATE_TICKS = 400;
    /** A raider out of the walls leaves the raid when it refused all the gates this number of times. */
    private static final int MAX_ROUNDS = 2;
    /** The raider is behind a gate at this distance or nearer, in blocks. */
    private static final double BEHIND_REACH = 1.5;
    /**
     * The length of the path search of the march, in blocks. The way from a gate to the heart goes around the buildings
     * and the inner walls. With the search of the follow range (12 blocks for a vindicator), a raider stays behind an
     * obstacle.
     */
    private static final float PATH_LENGTH = 128.0F;
    /** The path finder visits this number of times the nodes of a vanilla mob: a village has many buildings. */
    private static final float NODES_MULTIPLIER = 2.0F;
    /** The length of the path search of a mob, in blocks: the value of the vanilla navigation. */
    private static final float VANILLA_PATH_LENGTH = 16.0F;
    /** A raider forces a gate at this horizontal distance from the front of the gate, in blocks. */
    private static final double FORCE_REACH = 2.0;
    /**
     * A raider breaks no block with this hardness or more: obsidian (50), crying obsidian and reinforced deepslate
     * stay.
     */
    private static final float MAX_HARDNESS = 50.0F;
    /** The raider hits the gate at this interval, in ticks. */
    private static final int HIT_INTERVAL = 20;

    private final Raider raider;
    private BlockPos heart = BlockPos.ZERO;
    /** The approach of the open gate that the raider goes through, or null (see {@link RaidMarch.Leg}). */
    @Nullable
    private BlockPos entering;
    /** The closed gate that the raider forces, or null (see {@link RaidMarch.Leg}). */
    @Nullable
    private VillageExits.Approach forcing;
    /** The time that the raider forced its gate, in ticks. */
    private int forceTicks;
    /** The approach of the gate of {@link #forceTicks}, or null. */
    @Nullable
    private BlockPos forceGate;
    /** The game time of the last tick that the raider forced its gate. */
    private long lastForce;
    /** The approach of the gate where the raider is blocked, or null. */
    @Nullable
    private BlockPos blockedGate;
    /** The game time of the first hit of the raider on {@link #blockedGate}. */
    private long blockedSince;
    /** True when {@link #blockedGate} was open while the raider was in front of it. */
    private boolean blockedOpened;
    /** The fence gates that the raider breaks, or null. */
    @Nullable
    private List<BlockPos> breaking;
    /** The time that the raider broke {@link #breaking}, in ticks. */
    private int breakTicks;
    /** The last break progress sent to the clients (0 to 9), or -1. */
    private int breakProgress = -1;
    /** The game time before that the raider does not look for a column to break again, after no column could break. */
    private long noBreakUntil;
    /** The time in front of the closed gate, in ticks: the raider hits the gate at {@link #HIT_INTERVAL}. */
    private int hitTicks;
    /** True after the arrival of the raider at the heart. */
    private boolean arrived;
    private int nextRecruit;
    private int nextPath;
    private int nextWay;
    /** The approaches of the gates with no path for the raider. */
    private final Set<BlockPos> refused = new HashSet<>();
    /** The age of the raider at the next check of the way to its target, in ticks. */
    private int nextTargetCheck;
    /** The result of the last check: a closed inner gate can be on the way to the target. */
    private boolean targetBehindWall;
    /** The number of times that the raider refused all the gates. */
    private int rounds;
    /** The time that the raider walks to each approach with no complete path, in ticks. */
    private final Map<BlockPos, Integer> farGates = new HashMap<>();
    /** The age of the raider at the last incomplete path to an approach, in ticks. */
    private int farGateCheck;

    public MarchOnVillageGoal(Raider raider) {
        this.raider = raider;
        setFlags(EnumSet.of(Goal.Flag.MOVE));
    }

    @Override
    public boolean canUse() {
        Optional<BlockPos> found = heart();
        if (raider.hasControllingPassenger() || found.isEmpty() || !(raider.level() instanceof ServerLevel level)) {
            return false;
        }
        if (!found.get().equals(heart)) {
            heart = found.get();
            arrived = false;
        }
        if (!marchesWithTarget(level)) {
            return false;
        }
        if (arrived && !VillageRaids.walls(level, heart).isLockedOut(raider.blockPosition())) {
            return false;
        }
        arrived = isAtHeart();
        return !arrived;
    }

    @Override
    public boolean canContinueToUse() {
        if (raider.hasControllingPassenger() || heart().filter(heart::equals).isEmpty()
                || !(raider.level() instanceof ServerLevel level) || !marchesWithTarget(level)) {
            return false;
        }
        arrived = isAtHeart();
        return !arrived;
    }

    @Override
    public void start() {
        raider.getNavigation().setRequiredPathLength(PATH_LENGTH);
        raider.getNavigation().setMaxVisitedNodesMultiplier(NODES_MULTIPLIER);
        nextPath = 0;
        nextWay = 0;
        entering = null;
        forcing = null;
    }

    @Override
    public void stop() {
        raider.getNavigation().stop();
        raider.getNavigation().setRequiredPathLength(VANILLA_PATH_LENGTH);
        raider.getNavigation().resetMaxVisitedNodesMultiplier();
        if (raider.level() instanceof ServerLevel level) {
            clearBreak(level);
        }
        entering = null;
        forcing = null;
    }

    /**
     * True if the target of the raider lets it march: the raider has no target, or the raider is outside a wall and its
     * target is inside this wall. An inner wall that closes no ground counts when the raider does not see its target
     * and has no complete path to it. The raider then marches to a gate, and forces it when it is closed. In the other
     * cases, the vanilla goals attack the target.
     */
    private boolean marchesWithTarget(ServerLevel level) {
        LivingEntity target = raider.getTarget();
        if (target == null) {
            return true;
        }
        VillageWalls walls = VillageRaids.walls(level, heart);
        return walls.isGateBetween(raider.blockPosition(), target.blockPosition())
                || isBehindInnerWall(level, walls, target);
    }

    /**
     * True if a closed gate of an inner wall can be on the way to a target. The check runs each {@link #WAY_INTERVAL}.
     */
    private boolean isBehindInnerWall(ServerLevel level, VillageWalls walls, LivingEntity target) {
        if (raider.getSensing().hasLineOfSight(target)) {
            nextTargetCheck = 0;
            targetBehindWall = false;
            return false;
        }
        if (raider.tickCount >= nextTargetCheck) {
            nextTargetCheck = raider.tickCount + WAY_INTERVAL;
            targetBehindWall = walls.innerGates(raider.blockPosition()).stream()
                    .anyMatch(approach -> !approach.isOpen(level, width(), height())) && !hasWayTo(target);
        }
        return targetBehindWall;
    }

    private boolean hasWayTo(LivingEntity target) {
        Path way = raider.getNavigation().createPath(target, 1);
        return way != null && way.canReach();
    }

    @Override
    public void tick() {
        Raid raid = raider.getCurrentRaid();
        if (raid == null || !(raider.level() instanceof ServerLevel level)) {
            return;
        }
        if (raider.tickCount >= nextRecruit) {
            nextRecruit = raider.tickCount + RECRUIT_INTERVAL;
            recruitNearby(raid);
        }
        if (getsOff(level)) {
            raider.stopRiding();
            nextPath = 0;
            return;
        }
        if (force(level)) {
            raider.getNavigation().stop();
            return;
        }
        if (raider.tickCount < nextPath && !raider.getNavigation().isDone()) {
            return;
        }
        nextPath = raider.tickCount + PATH_INTERVAL;
        VillageWalls walls = VillageRaids.walls(level, heart);
        Predicate<VillageExits.Approach> isOpen = approach -> approach.isOpen(level, width(), height());
        Predicate<VillageExits.Approach> fits = approach -> !refused.contains(approach.point())
                && approach.fits(level, width(), height());
        if (!refused.isEmpty() && gatesAhead(walls).stream().noneMatch(fits)) {
            refused.clear();
            if (++rounds >= MAX_ROUNDS && !walls.isInside(raider.blockPosition())) {
                // A raider that can join a raid joins the raid at its position again.
                raider.setCanJoinRaid(false);
                raid.removeFromRaid(level, raider, true);
                return;
            }
        }
        RaidMarch.Leg leg = RaidMarch.next(walls, isOpen, fits, raider.blockPosition(), entering);
        if (leg.entering() == null && leg.target().equals(heart)) {
            // A search for the heart replaces the target of the navigation: a raider on its way to a gate would start a
            // new path each time.
            Path way = raider.tickCount < nextWay ? null : raider.getNavigation().createPath(heart, 1);
            if (way != null && way.canReach()) {
                entering = null;
                forcing = null;
                raider.getNavigation().moveTo(way, SPEED);
                return;
            }
            if (raider.tickCount >= nextWay) {
                nextWay = raider.tickCount + WAY_INTERVAL;
            }
            leg = RaidMarch.nextInner(walls, isOpen, fits, raider.blockPosition(), entering);
        }
        entering = leg.entering();
        forcing = leg.forcing();
        if (entering != null && forcing == null) {
            goThrough(walls.approachAt(entering));
            return;
        }
        BlockPos pos = leg.target();
        if (!pos.equals(heart) && refusesFarGate(pos, forcing != null ? forcing.point() : pos)) {
            return;
        }
        if (!raider.getNavigation().moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, SPEED)) {
            // No path at all: a step toward the target, as the vanilla march does.
            Vec3 step = DefaultRandomPos.getPosTowards(raider, 15, 4, Vec3.atBottomCenterOf(pos), Math.PI / 2.0);
            if (step != null) {
                raider.getNavigation().moveTo(step.x, step.y, step.z, SPEED);
            }
        }
    }

    /**
     * The approaches of the next closed wall, or of the inner walls with openings when the raider is in all the others.
     */
    private List<VillageExits.Approach> gatesAhead(VillageWalls walls) {
        List<VillageExits.Approach> next = walls.nextGates(raider.blockPosition());
        return next.isEmpty() ? walls.innerGates(raider.blockPosition()) : next;
    }

    /**
     * Refuses a gate that the raider has no complete path to for {@link #FAR_GATE_TICKS} ticks. An incomplete path can
     * end at the wall, on the other side of the village.
     *
     * @param target   the target of the raider: the approach, or the front of the closed gate
     * @param approach the approach of the gate
     * @return true when the raider refuses the gate
     */
    private boolean refusesFarGate(BlockPos target, BlockPos approach) {
        Path way = raider.getNavigation().createPath(target, 1);
        if (way != null && way.canReach()) {
            farGates.remove(approach);
            return false;
        }
        int elapsed = Math.min(raider.tickCount - farGateCheck, PATH_INTERVAL);
        farGateCheck = raider.tickCount;
        if (farGates.merge(approach, elapsed, Integer::sum) < FAR_GATE_TICKS) {
            return false;
        }
        farGates.remove(approach);
        refused.add(approach);
        entering = null;
        forcing = null;
        nextPath = 0;
        return true;
    }

    /**
     * Walks through an open gate: to the heart, or to the position behind the gate when the raider has no complete path
     * to the heart. An incomplete path to the heart can end out of the wall, far from the gate. When the raider has no
     * path through the gate, it refuses the gate and goes to another one.
     */
    private void goThrough(Optional<VillageExits.Approach> gate) {
        Path way = raider.getNavigation().createPath(heart, 1);
        if ((way == null || !way.canReach()) && gate.isPresent()) {
            BlockPos behind = RaidMarch.behind(gate.get());
            if (horizontalDistanceSqr(behind) > BEHIND_REACH * BEHIND_REACH) {
                way = raider.getNavigation().createPath(behind, 1);
                if (way == null || !way.canReach()) {
                    refused.add(gate.get().point());
                    entering = null;
                    nextPath = 0;
                    return;
                }
            }
        }
        raider.getNavigation().moveTo(way, SPEED);
    }

    /**
     * Forces the closed gate in front of the raider: the raider hits the gate, and after
     * {@link WorldConfig#RAID_GATE_FORCE_SECONDS} seconds in front of it, all the fence gates of the gate open, also
     * the stacked fence gates. A raider that comes back to the same gate in
     * {@link WorldConfig#RAID_GATE_FORCE_MEMORY_SECONDS} seconds continues from its time. Else it starts again from
     * zero. A raider forces a gate also when the game rule {@code mob_griefing} is false: the gate opens, and no block
     * breaks.
     *
     * <p>The raider is blocked at a gate from its first hit. When the gate was open while the raider was in front of
     * it, and the raider is in front of the same closed gate {@link WorldConfig#RAID_GATE_BREAK_AFTER_SECONDS} seconds
     * after its first hit, it breaks the gate (see {@link #breakGate}). A raider that is away from the gate for this
     * time is not blocked any more.
     *
     * @return true while the raider stays in front of the closed gate and forces or breaks it
     */
    private boolean force(ServerLevel level) {
        long now = level.getGameTime();
        long breakAfter = WorldConfig.RAID_GATE_BREAK_AFTER_SECONDS.get() * 20L;
        boolean inReach = forcing != null
                && horizontalDistanceSqr(RaidMarch.front(forcing)) <= FORCE_REACH * FORCE_REACH;
        if (!inReach || forcing.isOpen(level, width(), height())) {
            if (inReach && forcing.point().equals(blockedGate)) {
                blockedOpened = true;
            }
            if (now - lastForce > WorldConfig.RAID_GATE_FORCE_MEMORY_SECONDS.get() * 20L) {
                forceTicks = 0;
                clearBreak(level);
            }
            return false;
        }
        if (!forcing.point().equals(forceGate)) {
            forceGate = forcing.point();
            forceTicks = 0;
        }
        if (!forcing.point().equals(blockedGate) || now - lastForce > breakAfter) {
            blockedGate = forcing.point();
            blockedSince = now;
            blockedOpened = false;
            clearBreak(level);
        }
        lastForce = now;
        BlockPos middle = forcing.gates().get(forcing.gates().size() / 2);
        raider.getLookControl().setLookAt(Vec3.atCenterOf(middle));
        if (hitTicks++ % HIT_INTERVAL == 0) {
            raider.swing(InteractionHand.MAIN_HAND);
            level.playSound(null, middle, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, SoundSource.HOSTILE, 1.0F, 1.0F);
        }
        if (blockedOpened && now - blockedSince >= breakAfter && EventHooks.canEntityGrief(level, raider)) {
            return breakGate(level);
        }
        if (++forceTicks < WorldConfig.RAID_GATE_FORCE_SECONDS.get() * 20) {
            return true;
        }
        for (BlockPos gate : forcing.blocks()) {
            BlockState state = level.getBlockState(gate);
            if (state.getBlock() instanceof FenceGateBlock && !state.getValue(FenceGateBlock.OPEN)) {
                level.setBlock(gate, state.setValue(FenceGateBlock.OPEN, true), Block.UPDATE_ALL);
                level.gameEvent(raider, GameEvent.BLOCK_OPEN, gate);
            }
        }
        level.playSound(null, middle, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 1.0F, 1.0F);
        forceTicks = 0;
        forceGate = null;
        blockedOpened = true;
        nextPath = 0;
        nextWay = 0;
        return false;
    }

    /**
     * True if the raider gets off its vehicle: the raider rides a vehicle, it is in front of the gate that it forces,
     * and the group does not go through this gate with all its fence gates open (see {@link #width()} and
     * {@link #height()}). The raider and its vehicle then go on separately. Thus a pillager on a ravager does not go
     * under the lintel of a gate with its head in a block.
     */
    private boolean getsOff(ServerLevel level) {
        return raider.isPassenger() && forcing != null
                && horizontalDistanceSqr(RaidMarch.front(forcing)) <= FORCE_REACH * FORCE_REACH
                && !forcing.fits(level, width(), height());
    }

    /**
     * Breaks the gate that the raider forces, one column after the other: the middle column first, then the nearest
     * columns to the middle (see {@link #nextBreak}). The blocks of a column show the break progress (the cracks)
     * during {@link WorldConfig#RAID_GATE_BREAK_SECONDS} seconds, then they break with the sound of a door that a
     * zombie breaks. As for a door that a zombie breaks, the broken blocks drop no item. The raider stays blocked after
     * a column breaks: when the gate is not open for its width and its height (see {@link #width()} and
     * {@link #height()}), it breaks the next column. The broken columns are open columns of the exit (see
     * {@link VillageExits#isBroken}).
     *
     * @return true while the break continues
     */
    private boolean breakGate(ServerLevel level) {
        if (breaking == null) {
            if (level.getGameTime() < noBreakUntil) {
                return false;
            }
            breaking = nextBreak(level);
            if (breaking == null) {
                noBreakUntil = level.getGameTime() + PATH_INTERVAL;
                return false;
            }
            breakTicks = 0;
        }
        int total = WorldConfig.RAID_GATE_BREAK_SECONDS.get() * 20;
        int progress = Math.min(9, ++breakTicks * 10 / total);
        if (progress != breakProgress) {
            breakProgress = progress;
            for (int i = 0; i < breaking.size(); i++) {
                level.destroyBlockProgress(breakerId(i), breaking.get(i), progress);
            }
        }
        if (breakTicks < total) {
            return true;
        }
        List<BlockPos> broken = breaking;
        clearBreak(level);
        if (!canBreak(level, broken)) {
            return false;
        }
        for (BlockPos pos : broken) {
            if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                level.destroyBlock(pos, false, raider);
            }
        }
        level.levelEvent(LevelEvent.SOUND_ZOMBIE_DOOR_CRASH, broken.get(0), 0);
        forceTicks = 0;
        forceGate = null;
        nextPath = 0;
        nextWay = 0;
        return false;
    }

    /**
     * The blocks of the next column to break, or null when no column can break. The columns are the floor positions on
     * the line of the gate (see {@link VillageExits.Approach#line}): the columns of the gate, and the positions of the
     * palisade next to the gate, as many as the width of the raider less one on each side. The nearest column to the
     * middle of the gate comes first. A column that is open for the raider does not break (see
     * {@link VillageExits.Approach#isOpenColumn(net.minecraft.world.level.Level, BlockPos, int)}).
     *
     * <p>The blocks of a column are its closed fence gates and the blocks with a collision from the floor to the height
     * of the raider. Thus a raider that does not fit through a gate with all its fence gates open (a gate of one
     * column for a ravager, or a low gate) breaks the palisade next to the gate, or the block above the gate, until
     * the opening fits it. A column with a block that is not a wall block (see {@link #isWall}) does not break.
     */
    @Nullable
    private List<BlockPos> nextBreak(ServerLevel level) {
        if (!(level.getBlockEntity(heart) instanceof VillageHeartBlockEntity entity)) {
            return null;
        }
        BoundingBox area = entity.scanArea(level);
        int wide = VillageExits.Approach.blocks(width());
        int high = VillageExits.Approach.blocks(height());
        List<BlockPos> line = forcing.line(wide - 1);
        int middle = wide - 1 + forcing.gates().size() / 2;
        return IntStream.range(0, line.size()).boxed()
                .sorted(Comparator.comparingInt(index -> Math.abs(index - middle)))
                .map(line::get)
                .filter(floor -> !forcing.isOpenColumn(level, floor, high))
                .map(floor -> columnBlocks(level, floor, high, area))
                .filter(blocks -> blocks != null && !blocks.isEmpty())
                .findFirst()
                .orElse(null);
    }

    /**
     * True if all the blocks of a column can break at the end of the break: each block is a fence gate of the gate,
     * a wall block (see {@link #isWall}), or a block with no collision. A block that changed during the break, for
     * example a chest that a player put there, stops the break: the raider then looks for a column again.
     */
    private boolean canBreak(ServerLevel level, List<BlockPos> blocks) {
        if (!(level.getBlockEntity(heart) instanceof VillageHeartBlockEntity entity)) {
            return false;
        }
        BoundingBox area = entity.scanArea(level);
        for (BlockPos pos : blocks) {
            BlockState state = level.getBlockState(pos);
            boolean gate = forcing.blocks().contains(pos) && state.getBlock() instanceof FenceGateBlock;
            if (!gate && !state.getCollisionShape(level, pos).isEmpty() && !isWall(level, pos, state, area)) {
                return false;
            }
        }
        return true;
    }

    /**
     * The blocks to break in a column on the line of the gate, or null when a block of the column is not a wall block.
     */
    @Nullable
    private List<BlockPos> columnBlocks(ServerLevel level, BlockPos floor, int high, BoundingBox area) {
        List<BlockPos> blocks = new ArrayList<>();
        if (forcing.gates().contains(floor)) {
            for (BlockPos block : forcing.column(floor)) {
                BlockState state = level.getBlockState(block);
                if (state.getBlock() instanceof FenceGateBlock && !state.getValue(FenceGateBlock.OPEN)) {
                    blocks.add(block);
                }
            }
        }
        for (int dy = 0; dy < high; dy++) {
            BlockPos pos = floor.above(dy);
            BlockState state = level.getBlockState(pos);
            if (blocks.contains(pos) || state.getCollisionShape(level, pos).isEmpty()) {
                continue;
            }
            if (!isWall(level, pos, state, area)) {
                return null;
            }
            blocks.add(pos);
        }
        return blocks;
    }

    /**
     * True if the raider can break a block of the palisade at the gate: a block in the scan area of the heart, with no
     * block entity, with a hardness from 0 to less than {@link #MAX_HARDNESS}, and that is not a fence gate out of the
     * gate. The block and the NeoForge event {@code LivingDestroyBlockEvent} let the raider break it.
     */
    private boolean isWall(ServerLevel level, BlockPos pos, BlockState state, BoundingBox area) {
        float hardness = state.getDestroySpeed(level, pos);
        return area.isInside(pos) && !(state.getBlock() instanceof FenceGateBlock) && !state.hasBlockEntity()
                && hardness >= 0 && hardness < MAX_HARDNESS && state.canEntityDestroy(level, pos, raider)
                && EventHooks.onEntityDestroyBlock(raider, pos, state);
    }

    /**
     * The width that the raider needs to go through a gate: the width of the raider, or of its vehicle when it rides
     * one (for example a pillager on a ravager).
     */
    private double width() {
        return Math.max(raider.getBbWidth(), raider.getRootVehicle().getBbWidth());
    }

    /**
     * The height that the raider needs to go through a gate: from the feet of the raider, or of its vehicle when it
     * rides one, to the top of the highest entity of the group (the raider, its vehicle and all the passengers). A
     * ravager with a pillager on it is thus higher than a ravager alone.
     */
    private double height() {
        Entity root = raider.getRootVehicle();
        double top = root.getBoundingBox().maxY;
        for (Entity passenger : root.getIndirectPassengers()) {
            top = Math.max(top, passenger.getBoundingBox().maxY);
        }
        return top - root.getBoundingBox().minY;
    }

    /**
     * Stops the break: the cracks go away from the blocks, and the break time starts again from zero. A raider that
     * dies or unloads during a break does not stop it: the clients remove the cracks after some seconds with no
     * update, as for a zombie that breaks a door.
     */
    private void clearBreak(ServerLevel level) {
        if (breaking != null) {
            for (int i = 0; i < breaking.size(); i++) {
                level.destroyBlockProgress(breakerId(i), breaking.get(i), -1);
            }
        }
        breaking = null;
        breakTicks = 0;
        breakProgress = -1;
    }

    /**
     * The identifier of the break progress of one block of the column. Each block needs its own identifier: a client
     * keeps one break progress for each identifier. The identifiers are negative, so they are not the identifiers of
     * the players.
     */
    private int breakerId(int index) {
        return -1 - raider.getId() * 16 - index;
    }

    private double horizontalDistanceSqr(BlockPos pos) {
        double dx = raider.getX() - (pos.getX() + 0.5);
        double dz = raider.getZ() - (pos.getZ() + 0.5);
        return dx * dx + dz * dz;
    }

    /** True if the raider is {@link #ARRIVAL} blocks or less from the heart. */
    private boolean isAtHeart() {
        double dx = raider.blockPosition().getX() - heart.getX();
        double dz = raider.blockPosition().getZ() - heart.getZ();
        return dx * dx + dz * dz <= ARRIVAL * ARRIVAL;
    }

    private Optional<BlockPos> heart() {
        Raid raid = raider.getCurrentRaid();
        if (!raider.hasActiveRaid() || raid == null || raid.isOver()) {
            return Optional.empty();
        }
        return VillageRaids.heartOf(raid, (ServerLevel) raider.level());
    }

    /** The raiders near the raider with no raid join the raid, as in the vanilla march. */
    private void recruitNearby(Raid raid) {
        if (!raid.isActive() || !(raider.level() instanceof ServerLevel level)) {
            return;
        }
        for (Raider other : level.getEntitiesOfClass(Raider.class, raider.getBoundingBox().inflate(RECRUIT_RADIUS),
                other -> !other.hasActiveRaid() && Raids.canJoinRaid(other))) {
            raid.joinRaid(level, raid.getGroupsSpawned(), other, null, true);
        }
    }
}
