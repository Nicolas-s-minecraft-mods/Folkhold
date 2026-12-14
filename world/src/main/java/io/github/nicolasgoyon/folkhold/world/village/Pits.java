package io.github.nicolasgoyon.folkhold.world.village;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * The pits and the drops for the path finder of the villagers (see {@link FolkNavigation}).
 *
 * <ul>
 *   <li>A pit is a closed space: a walk from a position in it, with steps of 1 block up at most and of
 *       {@value #MAX_DOWN} blocks down at most, does not go {@value #RADIUS} blocks away from the position, and does
 *       not go {@value #ESCAPE_HEIGHT} blocks higher than the position. A villager in a pit cannot walk out of it with
 *       no help (see {@link BlockedVillagers}).</li>
 *   <li>The walk goes through the doors, the fence gates and the trapdoors: a room with a door is not a pit.</li>
 *   <li>The walk does not stand on the top of a wall, a fence or a closed fence gate, as the path finder of the
 *       villagers (see {@link FolkNavigation}). Thus a low place with its only way out over a garden wall is a
 *       trap.</li>
 *   <li>The walk goes through the climbable blocks (block tag {@code minecraft:climbable}), for example the ladders,
 *       but it does not climb them. The path finder of the villagers does not climb a ladder. Thus a pit with a
 *       ladder, for example the column of a rescue (see
 *       {@link io.github.nicolasgoyon.folkhold.world.construction.VillageRescues}), stays a pit.</li>
 *   <li>A trap is a low space next to a drop: a walk from a position in it, with the same steps, does not get back
 *       up to the level of the top of the drop in {@value #TRAP_RADIUS} blocks from the position. A pit is a small
 *       trap. A trap can be much larger than a pit, for example a long trench along a wall. A path with no complete
 *       way to its target does not fall into a trap (see {@link FolkNavigation}).</li>
 *   <li>An enclosed place is a space with no walk {@value #ENCLOSED_RADIUS} blocks away from a position in it, at any
 *       height. A villager in an enclosed place can step over the top of a wall (see {@link FolkNavigation}).</li>
 *   <li>A high place with no walk out, for example the eave of a low roof or the top of a palisade column, can have
 *       a landing: walkable ground in a free column next to it, lower than a step down of the walk (see
 *       {@link #landing}). A villager can drop to it when it has no path from its place.</li>
 *   <li>A position is at the edge of a drop when a position next to it has no floor in the {@value #EDGE_DROP} blocks
 *       below the floor of the position. It is at the edge of a pit when the floor below this position is in a
 *       pit.</li>
 * </ul>
 */
public final class Pits {
    /** The walk out of a pit goes this number of blocks away from the start, on the horizontal plane. */
    public static final int RADIUS = 5;
    /** The walk out of a pit goes this number of blocks higher than the start. */
    public static final int ESCAPE_HEIGHT = 2;
    /** The walk goes down this number of blocks at most in one step, as the path finder of the villagers. */
    public static final int MAX_DOWN = 3;
    /** The walk out of a trap goes this number of blocks away from the start at most, on the horizontal plane. */
    public static final int TRAP_RADIUS = 16;
    /** A drop of this number of blocks or more makes an edge. */
    public static final int EDGE_DROP = 2;
    /** The walk out of an enclosed place goes this number of blocks away from the start, on the horizontal plane. */
    public static final int ENCLOSED_RADIUS = 32;
    /** A landing (see {@link #landing}) is next to a position of the walk at this distance or less, in blocks. */
    public static final int LANDING_REACH = 4;
    /** A landing is this number of blocks lower than the position of the walk next to it, at most. */
    public static final int MAX_DROP = 8;
    /** The feet of an entity (see {@link #feet}) are at the bottom of its box plus this margin, in blocks. */
    private static final double FEET_MARGIN = 1.0E-3;

    private Pits() {
    }

    /**
     * True if a position is in a pit.
     *
     * @param level the level
     * @param feet  the position of the feet
     * @return true in a pit, false out of a pit or with no floor at the position
     */
    public static boolean isPit(BlockGetter level, BlockPos feet) {
        return isClosed(level, feet, RADIUS, feet.getY() + ESCAPE_HEIGHT, true, Integer.MIN_VALUE);
    }

    /**
     * True if a position is in a trap: a walk from the position does not get back up to the level of the top of the
     * drop in {@value #TRAP_RADIUS} blocks from the position. The top must be on open ground: a walk from the top, with
     * no step down of {@value #EDGE_DROP} blocks or more below it, gets {@value #TRAP_RADIUS} blocks away. A drop from
     * another position does not make a trap: the villager must get down from such a position. Examples: the top of a
     * wall, or the top of the walls of a small pit.
     *
     * @param level the level
     * @param feet  the position of the feet
     * @param top   the position of the feet at the top of the drop
     * @return true in a trap, false with a way up, with no floor at the position or at the top
     */
    public static boolean isTrap(BlockGetter level, BlockPos feet, BlockPos top) {
        return isStand(level, top)
                && !isClosed(level, top, TRAP_RADIUS, Integer.MAX_VALUE, true, top.getY() - EDGE_DROP + 1)
                && isClosed(level, feet, TRAP_RADIUS, top.getY(), false, Integer.MIN_VALUE);
    }

    /**
     * True if a position is in an enclosed place: a walk from the position, with the same steps as the walk out of a
     * pit, does not get {@value #ENCLOSED_RADIUS} blocks away from the position. The height does not count. The walk
     * does not stand on the top of a wall, a fence or a closed fence gate: the path finder of the villagers can then
     * step over such a top (see {@link FolkNavigation}).
     *
     * @param level the level
     * @param feet  the position of the feet
     * @return true in an enclosed place, false with a way out or with no floor at the position
     */
    public static boolean isEnclosed(BlockGetter level, BlockPos feet) {
        return isClosed(level, feet, ENCLOSED_RADIUS, Integer.MAX_VALUE, true, Integer.MIN_VALUE);
    }

    /**
     * True if a walk from a position does not get to a level. The walk stays in a radius around the position.
     *
     * @param level        the level
     * @param feet         the position of the feet
     * @param radius       the walk stays less than this number of blocks from the position, on each axis
     * @param escape       a position of the walk at this level or higher is a way out
     * @param radiusEscape true if a position of the walk at the radius is a way out
     * @param lowest       the walk does not go to a position lower than this level
     * @return true with no way out, false with a way out or with no floor at the position
     */
    private static boolean isClosed(BlockGetter level, BlockPos feet, int radius, int escape,
            boolean radiusEscape, int lowest) {
        if (!isStand(level, feet)) {
            return false;
        }
        LongSet visited = new LongOpenHashSet();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        visited.add(feet.asLong());
        queue.enqueue(feet.asLong());
        BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        while (!queue.isEmpty()) {
            BlockPos pos = BlockPos.of(queue.dequeueLong());
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                int x = pos.getX() + direction.getStepX();
                int z = pos.getZ() + direction.getStepZ();
                for (int dy = 1; dy >= -MAX_DOWN; dy--) {
                    next.set(x, pos.getY() + dy, z);
                    if (dy > 0 && !isFree(level, pos.above(2))) {
                        continue;
                    }
                    if (dy < 0 && !isFree(level, next.above(-dy))) {
                        break;
                    }
                    if (!isStand(level, next)) {
                        continue;
                    }
                    if (next.getY() < lowest) {
                        break;
                    }
                    if (next.getY() >= escape) {
                        return false;
                    }
                    boolean out = Math.abs(x - feet.getX()) >= radius || Math.abs(z - feet.getZ()) >= radius;
                    if (out && radiusEscape) {
                        return false;
                    }
                    if (!out && visited.add(next.asLong())) {
                        queue.enqueue(next.asLong());
                    }
                    break;
                }
            }
        }
        return true;
    }

    /**
     * The landing of a villager on a high place with no walk out, or empty. Examples: the eave of a low roof, or the top
     * of a palisade column between 2 points.
     *
     * <ul>
     *   <li>The walk from the position, with the steps of the walk out of a pit, does not get
     *       {@value #ENCLOSED_RADIUS} blocks away from the position.</li>
     *   <li>A position of this walk at {@value #LANDING_REACH} blocks or less from the start has a free column next to
     *       it: the position next to it and the position above are free. The landing is the first position in this
     *       column with a floor, {@value #MAX_DOWN} to {@value #MAX_DROP} blocks lower than the position of the walk.
     *       No fluid is in the column.</li>
     *   <li>The landing is not in a pit, and the walk from the landing gets to more positions than the walk from the
     *       start. Thus a ledge in a deep hole has no landing at the bottom of the hole.</li>
     *   <li>The landing nearest to the start comes first. With the same distance, the landing nearest to a target
     *       comes first: for example the bed of the villager, or the heart of its village.</li>
     * </ul>
     *
     * @param level  the level
     * @param feet   the position of the feet
     * @param toward the target that sorts the landings at the same distance
     * @return the position of the feet at the landing, or empty
     */
    public static Optional<BlockPos> landing(BlockGetter level, BlockPos feet, BlockPos toward) {
        LongSet walk = walk(level, feet, ENCLOSED_RADIUS);
        if (walk == null) {
            return Optional.empty();
        }
        List<BlockPos> landings = new ArrayList<>();
        for (long packed : walk) {
            BlockPos pos = BlockPos.of(packed);
            if (horizontalDistance(pos, feet) > LANDING_REACH) {
                continue;
            }
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos side = pos.relative(direction);
                if (!isFree(level, side) || !isFree(level, side.above())) {
                    continue;
                }
                BlockPos down = drop(level, side, pos.getY());
                if (down != null && !walk.contains(down.asLong())) {
                    landings.add(down);
                }
            }
        }
        landings.sort(Comparator.comparingInt((BlockPos pos) -> horizontalDistance(pos, feet))
                .thenComparingDouble(pos -> pos.distSqr(toward)));
        for (BlockPos landing : landings) {
            if (!isPit(level, landing) && isLarger(level, landing, walk.size())) {
                return Optional.of(landing);
            }
        }
        return Optional.empty();
    }

    /**
     * The position of the feet of an entity on the ground: the position of its block when a villager can stand there,
     * else the first position under its box where a villager can stand. An entity at the side of a block stands on
     * the block next to the block of its position.
     *
     * @param level the level
     * @param box   the box of the entity
     * @return the position, or empty with no such position
     */
    public static Optional<BlockPos> feet(BlockGetter level, AABB box) {
        int y = Mth.floor(box.minY + FEET_MARGIN);
        BlockPos center = BlockPos.containing((box.minX + box.maxX) / 2.0, y, (box.minZ + box.maxZ) / 2.0);
        if (isStand(level, center)) {
            return Optional.of(center);
        }
        for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
            for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
                BlockPos pos = new BlockPos(x, y, z);
                if (isStand(level, pos)) {
                    return Optional.of(pos);
                }
            }
        }
        return Optional.empty();
    }

    /** The first position with a floor in a free column, {@value #MAX_DOWN} to {@value #MAX_DROP} blocks lower. */
    @Nullable
    private static BlockPos drop(BlockGetter level, BlockPos side, int top) {
        BlockPos.MutableBlockPos pos = side.mutable();
        for (int y = side.getY(); y >= top - MAX_DROP; y--) {
            pos.setY(y);
            if (!level.getFluidState(pos).isEmpty() || !isFree(level, pos)) {
                return null;
            }
            if (isStand(level, pos)) {
                return top - y >= MAX_DOWN ? pos.immutable() : null;
            }
        }
        return null;
    }

    /**
     * True if the walk from a position gets to more positions than a number, or gets {@value #ENCLOSED_RADIUS} blocks
     * away.
     */
    private static boolean isLarger(BlockGetter level, BlockPos feet, int size) {
        LongSet visited = new LongOpenHashSet();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        visited.add(feet.asLong());
        queue.enqueue(feet.asLong());
        while (!queue.isEmpty() && visited.size() <= size) {
            if (expand(level, BlockPos.of(queue.dequeueLong()), feet, ENCLOSED_RADIUS, visited, queue)) {
                return true;
            }
        }
        return visited.size() > size;
    }

    /** The walk from a position in a radius, or null when the walk gets to the radius. */
    @Nullable
    private static LongSet walk(BlockGetter level, BlockPos feet, int radius) {
        if (!isStand(level, feet)) {
            return null;
        }
        LongSet visited = new LongOpenHashSet();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        visited.add(feet.asLong());
        queue.enqueue(feet.asLong());
        while (!queue.isEmpty()) {
            if (expand(level, BlockPos.of(queue.dequeueLong()), feet, radius, visited, queue)) {
                return null;
            }
        }
        return visited;
    }

    /**
     * Adds the next positions of a walk from a position: steps of 1 block up at most and of {@value #MAX_DOWN} blocks
     * down at most.
     *
     * @return true if a next position is at the radius
     */
    private static boolean expand(BlockGetter level, BlockPos pos, BlockPos start, int radius, LongSet visited,
            LongArrayFIFOQueue queue) {
        BlockPos.MutableBlockPos next = new BlockPos.MutableBlockPos();
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            int x = pos.getX() + direction.getStepX();
            int z = pos.getZ() + direction.getStepZ();
            for (int dy = 1; dy >= -MAX_DOWN; dy--) {
                next.set(x, pos.getY() + dy, z);
                if (dy > 0 && !isFree(level, pos.above(2))) {
                    continue;
                }
                if (dy < 0 && !isFree(level, next.above(-dy))) {
                    break;
                }
                if (!isStand(level, next)) {
                    continue;
                }
                if (Math.abs(x - start.getX()) >= radius || Math.abs(z - start.getZ()) >= radius) {
                    return true;
                }
                if (visited.add(next.asLong())) {
                    queue.enqueue(next.asLong());
                }
                break;
            }
        }
        return false;
    }

    private static int horizontalDistance(BlockPos a, BlockPos b) {
        return Math.max(Math.abs(a.getX() - b.getX()), Math.abs(a.getZ() - b.getZ()));
    }

    /**
     * True if a position is at the edge of a drop of {@value #EDGE_DROP} blocks or more.
     *
     * @param level the level
     * @param feet  the position of the feet
     * @return true at an edge
     */
    public static boolean isEdge(BlockGetter level, BlockPos feet) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = feet.relative(direction);
            boolean drop = true;
            for (int y = 0; y <= EDGE_DROP && drop; y++) {
                drop = isFree(level, side.below(y));
            }
            if (drop) {
                return true;
            }
        }
        return false;
    }

    /**
     * True if a position is at the edge of a pit: a position next to it has a drop of {@value #EDGE_DROP} blocks or
     * more into a pit.
     *
     * @param level the level
     * @param feet  the position of the feet
     * @return true at the edge of a pit
     */
    public static boolean isPitEdge(BlockGetter level, BlockPos feet) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = feet.relative(direction);
            int y = 0;
            while (y <= EDGE_DROP + MAX_DOWN && isFree(level, side.below(y))) {
                y++;
            }
            if (y > EDGE_DROP && y <= EDGE_DROP + MAX_DOWN && isPit(level, side.below(y - 1))) {
                return true;
            }
        }
        return false;
    }

    /**
     * True if a villager stands at a position: 2 free blocks on a block with a collision shape. The top of a wall, a
     * fence or a fence gate is not a floor.
     */
    private static boolean isStand(BlockGetter level, BlockPos feet) {
        BlockPos below = feet.below();
        BlockState floor = level.getBlockState(below);
        return isFree(level, feet) && isFree(level, feet.above()) && !floor.getCollisionShape(level, below).isEmpty()
                && !isPassage(floor) && !floor.is(BlockTags.WALLS) && !floor.is(BlockTags.FENCES);
    }

    /**
     * True if a villager walks through a position: no collision, a door, a fence gate, a trapdoor or a climbable
     * block.
     */
    private static boolean isFree(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return isPassage(state) || state.is(BlockTags.CLIMBABLE) || state.getCollisionShape(level, pos).isEmpty();
    }

    private static boolean isPassage(BlockState state) {
        return state.getBlock() instanceof DoorBlock || state.getBlock() instanceof FenceGateBlock
                || state.getBlock() instanceof TrapDoorBlock;
    }
}
