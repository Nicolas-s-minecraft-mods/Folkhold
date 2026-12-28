package io.github.nicolasgoyon.folkhold.world.entity.ai;

import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/**
 * Ground navigation of the faction units.
 *
 * <ul>
 *   <li>A closed fence gate is a closed wooden door for the path finder: the path can go through it, and
 *       {@link UsePassageGoal} opens it. The same goal opens and closes the wooden doors.</li>
 *   <li>The path finder searches in a radius of at least {@link #MIN_PATH_RANGE} blocks, with
 *       {@link #NODES_MULTIPLIER} times more nodes than a vanilla mob. A unit can go around a wall or through a
 *       gate of the village to reach a target behind the wall.</li>
 *   <li>A search to a target at {@link #LONG_DISTANCE} blocks or more uses the radius {@link #LONG_PATH_RANGE}, with
 *       more nodes: a unit goes from wall to wall of a large village. After a long search with no complete path, the
 *       next searches are short for {@link #FAILED_SEARCH_TICKS} ticks.</li>
 *   <li>A search to a target of an attack that is nearer also becomes long when the short search has no complete path:
 *       the target can be behind a wall of a large village, with the gate far from the unit.</li>
 *   <li>The navigation counts its path searches ({@link #searches()}): a search is costly, and the goals of the
 *       units wait between two searches when a path fails.</li>
 * </ul>
 */
public class UnitNavigation extends GroundPathNavigation {
    /** Minimum search radius of the path finder, in blocks. */
    public static final float MIN_PATH_RANGE = 64.0F;
    /** Multiplier of the maximum number of nodes that the path finder visits. */
    public static final float NODES_MULTIPLIER = 4.0F;

    /** A search to a target at this distance or farther is long, in blocks. */
    public static final int LONG_DISTANCE = 32;
    /** Search radius of a long search, in blocks: from wall to wall of a large village, around its houses. */
    public static final float LONG_PATH_RANGE = 160.0F;
    /** The searches are short for this time after a long search with no complete path, in ticks. */
    public static final int FAILED_SEARCH_TICKS = 100;
    /** The path length of a vanilla mob. */
    private static final float VANILLA_PATH_LENGTH = 16.0F;

    private long searches;
    private long shortUntil;

    public UnitNavigation(Mob mob, Level level) {
        super(mob, level);
        setCanOpenDoors(true);
        setMaxVisitedNodesMultiplier(NODES_MULTIPLIER);
    }

    /** The number of path searches of this navigation. */
    public long searches() {
        return searches;
    }

    @Override
    @Nullable
    protected Path createPath(Set<BlockPos> targets, int regionOffset, boolean offsetUpward, int accuracy,
            float followRange) {
        searches++;
        boolean canBeLong = level.getGameTime() >= shortUntil;
        boolean isNear = targets.stream().anyMatch(target -> target.closerThan(mob.blockPosition(), LONG_DISTANCE));
        if (isNear || !canBeLong) {
            Path near = super.createPath(targets, regionOffset, offsetUpward, accuracy,
                    Math.max(followRange, MIN_PATH_RANGE));
            if (!canBeLong || mob.getTarget() == null || near == null || near.canReach()) {
                return near;
            }
        }
        // The path length gives the maximum number of nodes of the path finder.
        setRequiredPathLength(LONG_PATH_RANGE);
        Path path = super.createPath(targets, regionOffset, offsetUpward, accuracy, LONG_PATH_RANGE);
        setRequiredPathLength(VANILLA_PATH_LENGTH);
        if (path == null || !path.canReach()) {
            shortUntil = level.getGameTime() + FAILED_SEARCH_TICKS;
        }
        return path;
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        nodeEvaluator = new GateNodeEvaluator();
        nodeEvaluator.setCanPassDoors(true);
        return new PathFinder(nodeEvaluator, maxVisitedNodes);
    }

    /**
     * A new node evaluator of the units: a closed fence gate is a closed wooden door. Other searches of a path for a
     * unit use it, for example the search of a way of a blocked unit.
     *
     * @return the node evaluator
     */
    public static WalkNodeEvaluator newEvaluator() {
        WalkNodeEvaluator evaluator = new GateNodeEvaluator();
        evaluator.setCanPassDoors(true);
        evaluator.setCanOpenDoors(true);
        return evaluator;
    }

    /** True if the block at the position is a closed fence gate. */
    public static boolean isClosedGate(BlockState state) {
        return state.getBlock() instanceof FenceGateBlock && !state.getValue(FenceGateBlock.OPEN);
    }

    /** Node evaluator that gives the path type of a closed wooden door to a closed fence gate. */
    private static final class GateNodeEvaluator extends WalkNodeEvaluator {
        @Override
        public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            if (isClosedGate(context.getBlockState(new BlockPos(x, y, z)))) {
                return PathType.DOOR_WOOD_CLOSED;
            }
            return super.getPathType(context, x, y, z);
        }
    }
}
