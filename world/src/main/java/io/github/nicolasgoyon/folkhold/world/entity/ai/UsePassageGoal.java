package io.github.nicolasgoyon.folkhold.world.entity.ai;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;

/**
 * Opens a closed passage on the path of the unit, and closes the passage again after the unit. A passage is a
 * fence gate or a wooden door. See {@link UnitNavigation}.
 *
 * <ul>
 *   <li>The goal starts for a passage in front of the unit on its path, open or closed. The unit opens a closed
 *       passage. A unit that goes through an open passage closes it after itself.</li>
 *   <li>When the unit is on the other side, the goal waits until no entity is in the passage or next to it, and no
 *       mob near the passage has a path through it. Then it closes the passage. Thus a unit does not close the
 *       passage on the unit behind it, and does not close it in front of a unit that follows.</li>
 *   <li>A gate of the village has several fence gates side by side, and can have fence gates stacked on them. The
 *       unit opens and closes all the fence gates of the gate together, so a wide mob (for example a mule) can go
 *       through. An entity in one of these fence gates, or a mob with a path through one of them, keeps them all
 *       open.</li>
 *   <li>A unit can have followers, for example the mules of a caravan merchant. The passage also stays open while a
 *       follower near the passage is still on the side where the unit started.</li>
 *   <li>After {@link #MAX_TICKS}, the goal stops. If an entity is still near, the passage stays open.</li>
 *   <li>The goal does not start again for the passage that the unit just left behind.</li>
 *   <li>The goal of a villager (see {@link #UsePassageGoal(Mob, Predicate, BooleanSupplier)}) uses only some
 *       passages: the gates of its village. The villager closes a passage after it only when a condition is true:
 *       the gates of the village are closed at night. Thus a gate that is open by day stays open. At night, the last
 *       villager through a gate closes it, also when an other villager opened it. The villager closes the passage
 *       when its own path does not go through it, on any side: a villager that turns back also closes it. An entity
 *       next to the passage does not keep it open: only an entity in the passage and a mob with a path through it
 *       keep it open. Thus a guard or a golem at its post near a gate does not keep the gate open all night. At
 *       night, the goal of a villager goes on after {@link #MAX_TICKS} until the passage is clear.</li>
 * </ul>
 *
 * <p>The goal has no flags: it does not stop the movement goals of the unit.
 */
public class UsePassageGoal extends Goal {
    /** The unit opens a passage at this horizontal distance (squared), in blocks. */
    private static final double REACH_SQR = 4.0;
    /** The goal stops after this time, in ticks, also if the unit did not pass. */
    private static final int MAX_TICKS = 160;
    /** An entity at this horizontal distance from the passage, in blocks, keeps it open. */
    private static final double CLEAR_DISTANCE = 1.5;
    /** A mob at this horizontal distance from the passage, in blocks, with a path through it, keeps it open. */
    private static final double FOLLOW_DISTANCE = 8.0;
    /** A follower at this distance from the passage or nearer, in blocks, that did not pass, keeps it open. */
    private static final double FOLLOWER_DISTANCE = 16.0;
    /** The largest number of fence gates on each side of a fence gate in one gate. */
    private static final int MAX_GATE_SIDE = 2;

    private final Mob mob;
    private final Supplier<List<? extends Entity>> followers;
    private final Predicate<BlockPos> allowed;
    /** True if the mob closes the passage after it now. */
    private final BooleanSupplier closeAfter;
    /** True for the goal of a villager (see {@link #UsePassageGoal(Mob, Predicate, BooleanSupplier)}). */
    private final boolean villager;
    @Nullable
    private BlockPos passagePos;
    private float startDirX;
    private float startDirZ;
    private boolean passed;
    private boolean closed;
    private int ticks;

    public UsePassageGoal(Mob mob) {
        this(mob, List::of, pos -> true, () -> true, false);
    }

    /**
     * Makes the goal for a unit with followers.
     *
     * @param mob       the unit
     * @param followers the entities that follow the unit through the passages
     */
    public UsePassageGoal(Mob mob, Supplier<List<? extends Entity>> followers) {
        this(mob, followers, pos -> true, () -> true, false);
    }

    /**
     * Makes the goal of a villager (see the rules of the class).
     *
     * @param mob        the villager
     * @param allowed    true for a position of a passage that the villager opens
     * @param closeAfter true if the villager closes the passage after it
     */
    public UsePassageGoal(Mob mob, Predicate<BlockPos> allowed, BooleanSupplier closeAfter) {
        this(mob, List::of, allowed, closeAfter, true);
    }

    private UsePassageGoal(Mob mob, Supplier<List<? extends Entity>> followers, Predicate<BlockPos> allowed,
            BooleanSupplier closeAfter, boolean villager) {
        this.mob = mob;
        this.followers = followers;
        this.allowed = allowed;
        this.closeAfter = closeAfter;
        this.villager = villager;
    }

    /** True if the block is a fence gate or the lower half of a wooden door. */
    public static boolean isPassage(BlockState state) {
        return state.getBlock() instanceof FenceGateBlock || DoorBlock.isWoodenDoor(state);
    }

    /** True if the block is a closed fence gate or the lower half of a closed wooden door. */
    public static boolean isClosedPassage(BlockState state) {
        if (UnitNavigation.isClosedGate(state)) {
            return true;
        }
        return DoorBlock.isWoodenDoor(state) && !state.getValue(DoorBlock.OPEN);
    }

    /**
     * True if a path goes through a position: the position is one of the nodes that the mob did not reach yet.
     *
     * @param path the path, or null
     * @param pos  the position
     * @return true if the path goes through the position
     */
    public static boolean pathGoesThrough(@Nullable Path path, BlockPos pos) {
        if (path == null || path.isDone()) {
            return false;
        }
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
            Node node = path.getNode(i);
            if (node.x == pos.getX() && node.y == pos.getY() && node.z == pos.getZ()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean canUse() {
        Path path = mob.getNavigation().getPath();
        if (path == null || path.isDone()) {
            return false;
        }
        int next = path.getNextNodeIndex();
        int last = Math.min(next + 2, path.getNodeCount());
        for (int i = Math.max(0, next - 1); i < last; i++) {
            Node node = path.getNode(i);
            BlockPos pos = new BlockPos(node.x, node.y, node.z);
            if (!isPassage(mob.level().getBlockState(pos)) || !allowed.test(pos)
                    || mob.distanceToSqr(pos.getX() + 0.5, mob.getY(), pos.getZ() + 0.5) > REACH_SQR) {
                continue;
            }
            // The node behind the unit is a passage that the unit left, except when the unit is still in it.
            if (i < next && !mob.getBoundingBox().intersects(passageBox(pos, 0.0))) {
                continue;
            }
            passagePos = pos;
            return true;
        }
        return false;
    }

    @Override
    public boolean canContinueToUse() {
        if (closed) {
            return false;
        }
        return ticks < MAX_TICKS || (villager && closes());
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        passed = false;
        closed = false;
        ticks = 0;
        startDirX = (float) (passagePos.getX() + 0.5 - mob.getX());
        startDirZ = (float) (passagePos.getZ() + 0.5 - mob.getZ());
        setOpen(true);
    }

    @Override
    public void tick() {
        ticks++;
        if (!passed) {
            float dirX = (float) (passagePos.getX() + 0.5 - mob.getX());
            float dirZ = (float) (passagePos.getZ() + 0.5 - mob.getZ());
            // The direction to the passage turns around when the unit is on the other side.
            boolean otherSide = startDirX * dirX + startDirZ * dirZ < 0.0F;
            boolean outOfPassage = !mob.getBoundingBox().intersects(passageBox(passagePos, 0.0));
            passed = otherSide && outOfPassage;
        }
        if (villager) {
            // A villager can turn back, or stop near the passage: it closes the passage when its path does not go
            // through it, on any side.
            if (!goesThrough(mob.getNavigation().getPath(), passageBlocks()) && isClear()) {
                if (closes()) {
                    setOpen(false);
                }
                closed = true;
            }
            return;
        }
        if (passed && isClear()) {
            setOpen(false);
            closed = true;
        }
    }

    @Override
    public void stop() {
        if (!closed && (!villager || closes()) && isClear()) {
            setOpen(false);
        }
        passagePos = null;
    }

    /** True if the mob closes the passage after it. */
    private boolean closes() {
        return closeAfter.getAsBoolean();
    }

    /**
     * True if no entity is in the passage or next to it, no mob near the passage has a path through it, and no
     * follower near the passage is on the side where the unit started. The unit counts only when it is in the
     * passage. The passage is all the blocks that the goal opens and closes together (see {@link #passageBlocks}): an
     * entity in a fence gate next to the fence gate of the path keeps the gate open.
     */
    private boolean isClear() {
        double reachSqr = FOLLOWER_DISTANCE * FOLLOWER_DISTANCE;
        for (Entity follower : followers.get()) {
            float dirX = (float) (passagePos.getX() + 0.5 - follower.getX());
            float dirZ = (float) (passagePos.getZ() + 0.5 - follower.getZ());
            boolean before = startDirX * dirX + startDirZ * dirZ > 0.0F;
            if (follower.isAlive() && before && follower.distanceToSqr(passagePos.getCenter()) <= reachSqr) {
                return false;
            }
        }
        List<BlockPos> blocks = passageBlocks();
        List<AABB> passage = blocks.stream().map(pos -> passageBox(pos, 0.0)).toList();
        List<AABB> near = villager ? passage : blocks.stream().map(pos -> passageBox(pos, CLEAR_DISTANCE)).toList();
        for (LivingEntity entity : mob.level().getEntitiesOfClass(LivingEntity.class,
                passageBox(passagePos, FOLLOW_DISTANCE), entity -> entity != mob)) {
            if (near.stream().anyMatch(entity.getBoundingBox()::intersects)) {
                return false;
            }
            if (entity instanceof Mob other && goesThrough(other.getNavigation().getPath(), blocks)) {
                return false;
            }
        }
        return passage.stream().noneMatch(mob.getBoundingBox()::intersects);
    }

    /**
     * The blocks that the goal opens and closes together: the fence gates of the gate of a fence gate (see
     * {@link #gateBlocks}), or the passage alone.
     */
    private List<BlockPos> passageBlocks() {
        BlockState state = mob.level().getBlockState(passagePos);
        return state.getBlock() instanceof FenceGateBlock ? gateBlocks(mob.level(), passagePos, state)
                : List.of(passagePos);
    }

    /** True if a path goes through one of the positions (see {@link #pathGoesThrough}). */
    private static boolean goesThrough(@Nullable Path path, List<BlockPos> positions) {
        return positions.stream().anyMatch(pos -> pathGoesThrough(path, pos));
    }

    /**
     * True if no living entity is in a passage, and no mob near the passage has a path through it. The heart of a
     * village uses this check to close its gates at night.
     *
     * @param level the level
     * @param pos   the position of the passage
     * @return true if the passage is clear
     */
    public static boolean isFree(Level level, BlockPos pos) {
        AABB passage = passageBox(pos, 0.0);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, passageBox(pos, FOLLOW_DISTANCE))) {
            if (entity.getBoundingBox().intersects(passage)
                    || (entity instanceof Mob other && pathGoesThrough(other.getNavigation().getPath(), pos))) {
                return false;
            }
        }
        return true;
    }

    /** The box of a passage, two blocks high, with a horizontal margin. */
    private static AABB passageBox(BlockPos pos, double margin) {
        return new AABB(pos).expandTowards(0.0, 1.0, 0.0).inflate(margin, 0.0, margin);
    }

    private void setOpen(boolean open) {
        Level level = mob.level();
        BlockState state = level.getBlockState(passagePos);
        if (state.getBlock() instanceof DoorBlock door) {
            if (DoorBlock.isWoodenDoor(state) && door.isOpen(state) != open) {
                door.setOpen(mob, level, state, passagePos, open);
            }
            return;
        }
        if (!(state.getBlock() instanceof FenceGateBlock)) {
            return;
        }
        boolean changed = false;
        for (BlockPos pos : gateBlocks(level, passagePos, state)) {
            BlockState gate = level.getBlockState(pos);
            if (gate.getValue(FenceGateBlock.OPEN) != open) {
                level.setBlock(pos, gate.setValue(FenceGateBlock.OPEN, open), Block.UPDATE_ALL);
                level.gameEvent(mob, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
                changed = true;
            }
        }
        if (changed) {
            level.playSound(null, passagePos, open ? SoundEvents.FENCE_GATE_OPEN : SoundEvents.FENCE_GATE_CLOSE,
                    SoundSource.BLOCKS, 1.0F, 1.0F);
        }
    }

    /**
     * The fence gates of one gate: the fence gate at the position, and the fence gates next to it in the same line
     * with the same axis, up to {@link #MAX_GATE_SIDE} on each side. Each of these fence gates adds the fence gates
     * stacked on it with the same axis: the full column, as in {@code VillageExits}.
     *
     * @param level the level
     * @param pos   the position of a fence gate
     * @param state the block state of this fence gate
     * @return the positions of the fence gates
     */
    public static List<BlockPos> gateBlocks(Level level, BlockPos pos, BlockState state) {
        Direction facing = state.getValue(FenceGateBlock.FACING);
        List<BlockPos> blocks = new ArrayList<>();
        blocks.add(pos);
        for (Direction side : List.of(facing.getClockWise(), facing.getCounterClockWise())) {
            BlockPos next = pos.relative(side);
            for (int i = 0; i < MAX_GATE_SIDE && isGate(level, next, facing); i++) {
                blocks.add(next);
                next = next.relative(side);
            }
        }
        List<BlockPos> row = List.copyOf(blocks);
        for (BlockPos column : row) {
            BlockPos above = column.above();
            while (isGate(level, above, facing)) {
                blocks.add(above);
                above = above.above();
            }
        }
        return blocks;
    }

    /** True if the block at the position is a fence gate on the axis of the facing. */
    private static boolean isGate(Level level, BlockPos pos, Direction facing) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof FenceGateBlock
                && state.getValue(FenceGateBlock.FACING).getAxis() == facing.getAxis();
    }
}
