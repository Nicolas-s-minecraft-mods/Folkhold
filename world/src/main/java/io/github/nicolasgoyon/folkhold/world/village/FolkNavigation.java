package io.github.nicolasgoyon.folkhold.world.village;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.entity.ai.UnitNavigation;
import io.github.nicolasgoyon.folkhold.world.entity.ai.UsePassageGoal;
import it.unimi.dsi.fastutil.longs.Long2BooleanMap;
import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * The navigation of a villager: the path finder of a vanilla villager, with the zones of the wall of its village (see
 * {@link WallZones}).
 *
 * <ul>
 *   <li>Each villager gets this navigation when it joins a level (see {@link #onEntityJoin}). A villager that is not
 *       a villager of a faction village keeps the vanilla path finder.</li>
 *   <li>A villager of a faction village does not walk into a zone of the wall of its village: the stairs and the
 *       platforms of the towers, and the tops of the palisade columns. The navigation gives no path to a target in a
 *       zone, and the path finder gives no path through a zone. Thus the vanilla behaviors do not walk to a wander
 *       target or a work target on the wall, and the villagers do not stop in a group at the foot of a stair. The
 *       units of the garrison are not villagers: they walk on the towers.</li>
 *   <li>A villager in a zone walks out of it. In a zone, the path finder gives a step to a position of a zone only
 *       on the same level or down: the villager walks down the stair of a tower, and does not go up. A path does not
 *       start with a node of a zone above the feet of the villager (see {@link #skipStepsUp}). A step to the top
 *       of a palisade column starts only on the top of a column: a path from a tower does not end on a column. The
 *       check of the villagers by the heart gives a walk to the heart to a villager in a zone (see
 *       {@link #leaveWall}). A villager does not jump into a zone (see {@link #allowsJump}), and does not step up
 *       into a zone (see {@link #allowsStepUp}). A blocked villager on the top of a palisade column jumps down to
 *       the side of the heart (see {@link #jumpOffWall}).</li>
 *   <li>A blocked villager on a high place with no walk out drops to the walkable ground next to it (see
 *       {@link #stepDown} and {@link Pits#landing}): for example the eave of a low roof next to a slope, or the top
 *       of a palisade column between 2 points.</li>
 *   <li>A villager of a faction village keeps away from the drops (see {@link Pits}). The navigation gives no path to
 *       a target in a pit or at the edge of a pit, except for a villager in a pit. The path finder gives no fall of
 *       {@value #FALL} blocks or more into a pit, and a position at the edge of a drop of 2 blocks or more costs
 *       {@value #EDGE_COST} blocks of walk more. Thus the wander targets and the paths of the villagers do not go into
 *       a pit.</li>
 *   <li>A path of a villager of a faction village stops before its first fall of {@value #FALL} blocks or more
 *       into a trap (see {@link Pits#isTrap} and {@link #beforeTrap}). A trap can be too large for a pit, for
 *       example a long trench along the wall of the village. The last node of a failed search can be at the bottom
 *       of such a trench, at the point nearest to the target. A wander target can also be in the trench. With no
 *       stop, the villager falls into the trench and stays there: the searches from the trench find no way
 *       out.</li>
 *   <li>A closed trapdoor on the top half of a block is at the height of the head of a villager of a faction village,
 *       at the level of its feet and one level higher. The vanilla path finder walks under it: a trapdoor has no cost
 *       for a path. The villager then stops against it, for example at a counter of trapdoors next to a door. For
 *       this path finder, such a trapdoor is a fence (see {@link Evaluator#getPathType}). A trapdoor under the
 *       feet keeps the vanilla rule.</li>
 *   <li>A villager of a faction village in shallow flowing water does not step up out of it onto a bank of 1 block
 *       (see {@link Evaluator#isClimbOutOfShallowWater}). With a fluid height between {@value #SHALLOW_MIN} and
 *       {@value #SHALLOW_MAX} blocks, the villager stands on the bottom: the water is too deep for a jump, and too low
 *       to float over the bank. The current of flowing water is also stronger than the swim of a villager: it takes
 *       the villager along the bank. With the vanilla rule, the path goes over the bank, and the villager stays in the
 *       water with its path. With this rule, the path goes out on dry ground at the level of the bottom, or through
 *       the water to shallower water, where the villager jumps.</li>
 *   <li>A villager of a faction village fits at each walkable node of its path: the free height above its feet is
 *       its height or more (see {@code Evaluator.fits}). The feet stand on a carpet at the node. The vanilla path
 *       finder checks the free height only at the start of a jump, and does not count a carpet. Thus it gives a node
 *       on a bench (a top slab with a carpet) under a ceiling 2 blocks above the floor, and the villager stays in
 *       front of the bench.</li>
 *   <li>A villager of a faction village has room for each jump of its path (see {@code Evaluator.hasJumpRoom}). At
 *       the top of the jump, its box is at the floor of the next node, over the box of the 2 nodes. The vanilla path
 *       finder checks the free height of a jump over one cell only, for a diagonal jump a cell next to the start.
 *       The move control does not follow a diagonal line: the villager slides along the block of the step. Thus a
 *       diagonal jump onto a water cauldron next to a corner under an eave stops under the eave, and the villager
 *       jumps there all night.</li>
 *   <li>A villager of a faction village has room for its head on each step between 2 floors of different heights (see
 *       {@code Evaluator.hasStepRoom}). A path from a low block, for example a flower pot, starts on the top of the
 *       block. A flower pot is next to a cloth that is 2 blocks above the floor at the front of a dye works: a
 *       villager on the pot goes off it on another side.</li>
 *   <li>A villager of a faction village does not walk on the top of a wall, a fence or a fence gate. Such a top is
 *       1.5 blocks high. The vanilla path finder steps up to it from a block of 1 block, for example a cauldron or a
 *       barrel next to a garden wall. The path finder gives no node on such a top, except the start of a path (see
 *       {@link Evaluator#isOnWallTop}). A villager can be in an enclosed place with its only way out over such a
 *       top (see {@link Pits#isEnclosed}): a walk on the ground from it does not get {@value Pits#ENCLOSED_RADIUS}
 *       blocks away. Thus, after a long search from such a place with no complete path and no route through a gate,
 *       the search and the route occur again with steps over the tops (see {@link #overWallTops}). Such a step
 *       costs {@value #WALL_TOP_COST} blocks of walk more, and a path does not end on a top (see
 *       {@link #offWallTop}). A villager with a walk out of its place does not step over a top: a step from a
 *       cauldron onto a wall top next to a fence can fail, and the villager then stands still with its path.</li>
 *   <li>The zones come from the heart of the village of the villager (see
 *       {@link VillageHeartBlockEntity#wallZones}). With the chunk of the heart not loaded, the villager has no
 *       zone.</li>
 *   <li>The path finder of a villager of a faction village walks {@value #PATH_RANGE} blocks at most, and visits
 *       the vanilla number of nodes for each block of this range. The vanilla limit is the follow range of the
 *       villager (48 blocks). A bed behind the back wall of a deep house can be 3 blocks away in a straight line and
 *       more than 48 blocks away on foot, through the door. With the vanilla limit, the path stops behind the wall,
 *       and the villager does not get to its bed.</li>
 *   <li>A long search with no complete path costs about 2 times a vanilla search. The vanilla behaviors search again
 *       at each tick for a walk target that the villager cannot reach. Thus, after a long search with no complete
 *       path, the searches of the villager to the same targets do no search for {@value #FAILED_SEARCH_TICKS}
 *       ticks: they give a copy of the path of the failed search again (or of its route through a gate). A move of
 *       more than {@value #FAILED_SEARCH_MOVE} blocks from the start of the failed search stops this rule. The path
 *       finder does not search for a villager that is not on the ground (see {@link #canSearch}). This null path is
 *       not a failed search: the next search on the ground searches again.</li>
 *   <li>The gates of the village (see {@link VillageHeartBlockEntity#gateSet}): with the village calm, a closed fence
 *       gate of a gate is a closed wooden door for the path finder of a villager of the village. The villager opens
 *       the gate on its path. At night, the villager closes the gate after it (see {@link UsePassageGoal}). An other
 *       fence gate, for example the gate of a pen, stays closed for the villagers. During an alert, the villagers do
 *       not open the gates.</li>
 *   <li>A block with a new collision shape asks for a new search of the paths near it (vanilla
 *       {@code ServerLevel.sendBlockUpdated}). A wooden door and a gate of the calm village are open for this path
 *       finder in both states. Thus a door or a gate that opens or closes asks for no new search of the path of a
 *       villager of the village (see {@link #shouldRecomputePath}).</li>
 *   <li>Routes through a gate (see {@link #routeThroughGate}): a long search with no complete path can have a wall of
 *       the village between the villager and its target. For example, the inner wall of a town stands between the
 *       core and the homes of the ring band. The path along the wall to a gate and back is long, and the search
 *       visits all its nodes near the wall before it finds the gate. Thus, after such a search, the villager walks
 *       to a gate first: a gate of the next wall on its way to the region of the target (see {@link WallRings}). On
 *       a mountain, the nearest gate can lead to a part of the band with no way to the target. Then the villager
 *       comes back and tries the next gate. A gate with no path and no stage that gets the villager nearer to it is
 *       also a tried gate: for example a gate with its street under a fill of dirt. A search that does not start,
 *       for example for a villager that is not on the ground, does not make a tried gate. The path ends
 *       {@value #ROUTE_STEP} blocks behind the gate. At the end of this path, the vanilla behaviors search the path to
 *       the target again.</li>
 *   <li>Stages of a route (see {@link #bandPath}): the walk along a band to a target or to a gate can be longer than
 *       {@value #PATH_RANGE} blocks, for example from the east gate to a home on the west side of the band. Then the
 *       villager walks along the band in stages. The aim of a stage is a point of the band at
 *       {@value #STAGE_ARC} blocks around the heart in the direction of the target (see {@link #waypoint}), or the
 *       target when it is nearer. The search of a stage is a long search with the gates of the village closed, so
 *       its path stays in the band and does not go back into the core. The path to its aim, or to the node of the
 *       search that is nearest to its aim, is the stage. The villager walks the stage, then searches again from its
 *       end. A stage must get the villager {@value #STAGE_PROGRESS} blocks nearer to its target at least, around the
 *       heart (see {@link #ringDistance}). With no such stage in the 2 directions, the villager comes back through
 *       a gate and tries the next gate. In the core, a gate that is farther than {@value #PATH_RANGE} blocks gives
 *       a stage to it in a straight line (see {@link #coreStage}).</li>
 *   <li>A builder at work gets the navigation of a builder (see
 *       {@link io.github.nicolasgoyon.folkhold.world.construction.BuilderNavigation}). This navigation has no zone: a
 *       builder repairs the towers and the palisade. After the work, the builder gets this navigation again.</li>
 * </ul>
 */
public final class FolkNavigation extends GroundPathNavigation {
    /** The speed of a villager that walks out of a zone of the wall, as a multiple of its speed. */
    public static final float LEAVE_SPEED = 0.6F;
    /** The horizontal speed of a jump off the wall (see {@link #jumpOffWall}), in blocks for each tick. */
    static final double JUMP_OFF_SPEED = 0.4;
    /** The vertical speed of a jump off the wall (see {@link #jumpOffWall}), in blocks for each tick. */
    static final double JUMP_OFF_LIFT = 0.3;
    /** A villager that walks out of a zone of the wall stops at this distance from the heart, in blocks. */
    public static final int LEAVE_CLOSE_ENOUGH = 3;
    /** A villager does not fall this number of blocks or more into a pit (see {@link Pits}). */
    public static final int FALL = 2;
    /** A position at the edge of a drop costs this number of blocks of walk more (see {@link Pits#isEdge}). */
    public static final float EDGE_COST = 4.0F;
    /**
     * A step on the top of a wall, a fence or a closed fence gate costs this number of blocks of walk more (see
     * {@link Evaluator#wallTopSteps}).
     */
    public static final float WALL_TOP_COST = 8.0F;
    /**
     * Water with a fluid height above this value, in blocks, is too deep for a jump from the bottom: the villager
     * swims (see {@link Evaluator#isClimbOutOfShallowWater}). It is the vanilla fluid jump threshold of a villager.
     */
    public static final float SHALLOW_MIN = 0.4F;
    /**
     * Water with a fluid height below this value, in blocks, is too low to float over a bank of 1 block. A source
     * block and a falling column are higher.
     */
    public static final float SHALLOW_MAX = 0.8F;
    /** A path of a villager of a faction village walks this number of blocks at most. */
    public static final float PATH_RANGE = 96.0F;
    /**
     * The required path length of the vanilla navigation of a villager, in blocks. A navigation that replaces it keeps
     * this length: the follow range of a villager is shorter.
     */
    public static final float VILLAGER_PATH_LENGTH = 48.0F;
    /** The search of a way (see {@link #hasWay}) goes this number of blocks farther than the target. */
    static final int WAY_MARGIN = 16;
    /** The search of a way goes this number of blocks from the villager at least. */
    static final int MIN_WAY_RANGE = 48;
    /** A villager that the current pins moves to a dry position this number of blocks away at most. */
    public static final int CURRENT_EXIT_RADIUS = 4;
    /** The number of dry positions that the move out of a current tries at most. */
    private static final int CURRENT_EXIT_TRIES = 3;
    /** The place of the walk of a villager is this number of blocks from its walk target or nearer. */
    public static final int PLACE_RADIUS = 3;
    /** The search of a way goes this number of blocks from the villager at most. */
    static final int MAX_WAY_RANGE = 160;
    /** The search of a way visits this number of nodes at most for each block of its range. */
    static final int WAY_NODES_PER_BLOCK = 32;
    /**
     * The check of a step up (see {@link #allowsStepUp}) and the start of a path (see {@link Evaluator#getStart}) make
     * the box of the villager smaller by this margin.
     */
    private static final double BOX_MARGIN = 1.0E-7;
    /**
     * The box of the free height check of a node (see {@code Evaluator.fits}) is this number of blocks smaller at the
     * feet and at the head, as in the vanilla check of a jump: a box that only touches a block has no collision.
     */
    private static final double COLLISION_MARGIN = 0.001;
    /** The feet of a villager on a low block are at the top of the block, with this margin in blocks. */
    private static final double LOW_BLOCK_MARGIN = 0.01;

    /**
     * After a long search with no complete path, the searches to the same targets give the failed path again for this
     * time, in ticks.
     */
    public static final int FAILED_SEARCH_TICKS = 100;
    /** A search at this distance or less from the start of the failed search gives the failed path, in blocks. */
    public static final int FAILED_SEARCH_MOVE = 2;
    /** The targets of the last long search with no complete path, or null. */
    @Nullable
    private Set<BlockPos> failedTargets;
    /** The block of the villager at the start of the last long search with no complete path. */
    private BlockPos failedFrom = BlockPos.ZERO;
    /** The game time at the end of the repeat of the failed long search. */
    private long failedUntil;
    /** The path of the last long search with no complete path (or its route through a gate), or null. */
    @Nullable
    private Path failedPath;
    /** The number of the path searches of this navigation. */
    private long searches;
    /** A route through a gate ends this number of blocks behind the gate, on the side of the target. */
    public static final int ROUTE_STEP = 2;
    /**
     * The score of a gate of a route is the walk to the gate times this factor, plus the walk from the gate to the
     * target. Thus with 2 gates on one line (the gate of the inner wall and the gate of a ring), the villager goes
     * to the nearer gate first.
     */
    private static final double ROUTE_NEAR_FACTOR = 1.5;
    /**
     * A gate of the rings that is not between the villager and the target (see {@link #isBetween}) gets this score
     * more. Thus a gate on the way to the target wins over a gate that sends the villager around the ring.
     */
    private static final double NOT_BETWEEN_COST = 1000.0;
    /**
     * A stage of a route (see {@link #bandPath}) gets the villager this number of blocks nearer to its target at
     * least.
     */
    public static final int STAGE_PROGRESS = 8;
    /** The aim of a stage of a route is this number of blocks around the heart from the villager, at most. */
    public static final int STAGE_ARC = 48;
    /** The target of the last route through a gate of the rings, or null. */
    @Nullable
    private BlockPos routeTarget;
    /** The gates of the rings that a route to {@link #routeTarget} went out through, with no way to the target. */
    private final Set<BlockPos> triedGates = new HashSet<>();
    /** The gate of the last route out to {@link #routeTarget}, or null. */
    @Nullable
    private BlockPos lastGate;
    /** Opens and closes the gates of the village on the path of the villager, or null before the first use. */
    @Nullable
    private UsePassageGoal passage;
    /** True while {@link #passage} runs. */
    private boolean passageRunning;

    private FolkNavigation(Villager villager, PathNavigation original) {
        super(villager, villager.level());
        setCanOpenDoors(true);
        setCanFloat(original.canFloat());
        setRequiredPathLength(VILLAGER_PATH_LENGTH);
    }

    @Override
    @Nullable
    protected Path createPath(Set<BlockPos> targets, int regionOffset, boolean offsetUpward, int accuracy,
            float followRange) {
        WallZones zones = mob instanceof Villager villager ? zonesOf(villager) : WallZones.NONE;
        boolean folk = mob instanceof Villager villager && VillageFolk.isVillageFolk(villager);
        Set<BlockPos> allowed = targets;
        if (!zones.isEmpty()) {
            allowed = allowed.stream().filter(target -> !zones.contains(target))
                    .collect(Collectors.toUnmodifiableSet());
        }
        if (folk && !allowed.isEmpty() && allowed.stream().anyMatch(target -> isNearPit(target))
                && !Pits.isPit(level, mob.blockPosition())) {
            allowed = allowed.stream().filter(target -> !isNearPit(target)).collect(Collectors.toUnmodifiableSet());
        }
        if (allowed.isEmpty() || !canUpdatePath()) {
            // The path finder does not search for a villager that is not on the ground, for example in a jump or in a
            // fall. This null path does not show that the villager has no way: it is not a failed search.
            return null;
        }
        Path path;
        boolean failed = folk && failedLongSearch(allowed);
        if (failed && reusesPath(allowed)) {
            path = searchPath(allowed, regionOffset, offsetUpward, accuracy, followRange);
        } else if (failed) {
            path = failedPath == null ? null : failedPath.copy();
        } else if (folk && followRange < PATH_RANGE) {
            searches++;
            setMaxVisitedNodesMultiplier(PATH_RANGE / followRange);
            try {
                path = searchAroundTraps(allowed, regionOffset, offsetUpward, accuracy);
            } finally {
                resetMaxVisitedNodesMultiplier();
            }
            if (path == null || !path.canReach()) {
                path = failedSearch(allowed, path, regionOffset, offsetUpward, accuracy, followRange);
            } else {
                failedTargets = null;
                failedPath = null;
            }
        } else {
            if (!reusesPath(allowed)) {
                searches++;
            }
            path = searchPath(allowed, regionOffset, offsetUpward, accuracy, followRange);
        }
        if (folk) {
            path = offWallTop(beforeTrap(level, path));
        }
        if (path != null && !zones.isEmpty()) {
            skipStepsUp(path, zones, mob.blockPosition().getY());
        }
        return path;
    }

    /**
     * The result of a long search with no complete path: the route through a gate when there is one (see
     * {@link #routeThroughGate}). With no route from an enclosed place (see {@link Pits#isEnclosed}), the searches
     * again with steps over the tops of the walls (see {@link #overWallTops}). Else the failed path. The searches to
     * the same targets give this result again for {@value #FAILED_SEARCH_TICKS} ticks.
     *
     * @return the route, the path over a top, or the failed path, or null
     */
    @Nullable
    private Path failedSearch(Set<BlockPos> targets, @Nullable Path path, int regionOffset, boolean offsetUpward,
            int accuracy, float followRange) {
        failedTargets = targets;
        failedFrom = mob.blockPosition();
        failedUntil = level.getGameTime() + FAILED_SEARCH_TICKS;
        Path result = routeThroughGate(targets, path, regionOffset, offsetUpward, accuracy, followRange);
        if (result == null && Pits.isEnclosed(level, mob.blockPosition())) {
            result = overWallTops(targets, regionOffset, offsetUpward, accuracy, followRange);
        }
        if (result == null) {
            result = path;
        }
        failedPath = result == null ? null : result.copy();
        return result;
    }

    /**
     * The search to the targets and the route through a gate, with steps over the tops of the walls, the fences and
     * the closed fence gates (see {@link Evaluator#wallTopSteps}). A villager can be in an enclosed place with its only
     * way out over such a top, for example a low yard between a building and the wall of the village.
     *
     * @return a complete path, a route, or null
     */
    @Nullable
    private Path overWallTops(Set<BlockPos> targets, int regionOffset, boolean offsetUpward, int accuracy,
            float followRange) {
        Evaluator evaluator = (Evaluator) nodeEvaluator;
        evaluator.wallTopSteps = true;
        try {
            // These searches are a part of the failed search: they do not count as a new search.
            Path path = longPath(targets, regionOffset, offsetUpward, accuracy, followRange, false);
            if (path != null && path.canReach()) {
                return path;
            }
            return routeThroughGate(targets, path, regionOffset, offsetUpward, accuracy, followRange);
        } finally {
            evaluator.wallTopSteps = false;
        }
    }

    /**
     * A path with no last nodes on the top of a wall, a fence or a closed fence gate (see
     * {@link Evaluator#isOnWallTop}). A path can step over such a top only in a search over the tops (see
     * {@link #overWallTops}), and it does not end on it. The part does not reach the target.
     *
     * @param path the path, or null
     * @return the path, its part before the top, or null for a null path or a path with only nodes on a top
     */
    @Nullable
    private Path offWallTop(@Nullable Path path) {
        if (path == null) {
            return null;
        }
        int count = path.getNodeCount();
        while (count > 0 && isWallTop(path.getNode(count - 1).asBlockPos())) {
            count--;
        }
        if (count == path.getNodeCount()) {
            return path;
        }
        if (count == 0) {
            return null;
        }
        List<Node> nodes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            nodes.add(path.getNode(i));
        }
        Path cut = new Path(nodes, path.getTarget(), false);
        for (int i = 0; i < Math.min(path.getNextNodeIndex(), count - 1); i++) {
            cut.advance();
        }
        return cut;
    }

    /** True if a position stands on the top of a wall, a fence or a closed fence gate. */
    private boolean isWallTop(BlockPos feet) {
        return isWallTop(level.getBlockState(feet.below()));
    }

    /** True for a wall, a fence or a closed fence gate: its top is 1.5 blocks high. */
    static boolean isWallTop(BlockState below) {
        return below.is(BlockTags.WALLS) || below.is(BlockTags.FENCES)
                || (below.getBlock() instanceof FenceGateBlock && !below.getValue(FenceGateBlock.OPEN));
    }

    /**
     * The path to a gate of the village on the way from the villager to the nearest target (see the rules of the
     * class). With rings (see {@link WallRings}), the gate is a gate of the wall between the region of the villager
     * and the next region on the way to the region of the target (see {@link #ringGate}). With no palisade, a gate is
     * between them when the villager and the target are on 2 sides of the line of the fence gate across its axis. The
     * path ends {@value #ROUTE_STEP} blocks behind the gate, on the side of the target. With the target in the band of
     * the villager, a stage along the band comes first (see {@link #bandPath}). In a band, a gate with no complete path
     * to the end of its route also gives a stage along the band. With the village not calm, or with no such gate, or
     * with no complete path and no stage, there is no route. On the way out, a gate with no complete path and no stage
     * becomes a tried gate for the target: the next route goes to the next gate. A search that does not start gives no
     * path (for example for a villager that is not on the ground): it does not make a tried gate. With no gate to try,
     * the villager at night gets a free bed that it can reach (see {@link VillageHomes#reroute}).
     *
     * @param targets      the targets of the failed search
     * @param failed       the path of the failed search, or null
     * @param regionOffset the region offset of the failed search
     * @param offsetUpward the upward offset of the failed search
     * @param accuracy     the accuracy of the failed search
     * @param followRange  the follow range of the villager
     * @return the path, or null with no route
     */
    @Nullable
    private Path routeThroughGate(Set<BlockPos> targets, @Nullable Path failed, int regionOffset,
            boolean offsetUpward, int accuracy, float followRange) {
        if (!(mob instanceof Villager villager) || !(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        VillageHeartBlockEntity heart = heartOf(villager);
        if (heart == null || heart.getAlertState() != AlertState.CALM) {
            return null;
        }
        BlockPos from = mob.blockPosition();
        BlockPos target = targets.stream().min((a, b) -> Double.compare(a.distSqr(from), b.distSqr(from)))
                .orElseThrow();
        WallZones zones = heart.wallZones(serverLevel);
        if (zones.hasNoColumn()) {
            BlockPos end = lineGate(serverLevel, heart, from, target);
            return end == null ? null : longPath(Set.of(end), regionOffset, offsetUpward, 1, followRange, false);
        }
        WallRings rings = zones.rings(heart.gateSet(), heart.getBlockPos());
        int region = rings.region(from);
        if (region > 0 && rings.region(target) == region && failed != null) {
            Path band = bandPath(targets, rings, heart.getBlockPos(), region, from, target, regionOffset,
                    offsetUpward, accuracy, followRange);
            if (band != null) {
                return band;
            }
        }
        BlockPos end = ringGate(serverLevel, heart, rings, from, target);
        if (end == null) {
            return null;
        }
        Path path = longPath(Set.of(end), regionOffset, offsetUpward, 1, followRange, false);
        if (path != null && path.canReach()) {
            return path;
        }
        Path stage = region == 0 ? coreStage(beforeTrap(level, path), from, end)
                : bandPath(Set.of(end), rings, heart.getBlockPos(), region, from, end, regionOffset, offsetUpward, 1,
                        followRange);
        if (stage == null && lastGate != null && path != null) {
            // The way out goes to this gate, but no path and no stage gets the villager nearer to it: the gate is a
            // tried gate. The next route goes to the next gate. With no path, the search did not start (for example
            // the villager is not on the ground): the gate stays a gate to try.
            triedGates.add(lastGate);
            lastGate = null;
        }
        return stage;
    }

    /**
     * A stage along the band of the villager to a goal: a target in the band, or the end of a route through a gate.
     * The aim of the stage is a point of the band in the direction of the goal around the heart (see
     * {@link #waypoint}), or the goal when it is {@value #STAGE_ARC} blocks away or nearer. The search of the stage is
     * a long search with the gates of the village closed: its path stays in the band. A complete path to the goal
     * reaches it. Else the path to the aim, or to the node of the search that is nearest to the aim, is the stage when
     * it gets the villager {@value #STAGE_PROGRESS} blocks nearer to the goal at least (see {@link #ringDistance}).
     * The other direction around the heart comes next when the first direction gives no stage, for example with a
     * cliff across the band.
     *
     * @param goals the goals of the stage, with the goal nearest to the villager first or alone
     * @return the complete path or the stage, or null
     */
    @Nullable
    private Path bandPath(Set<BlockPos> goals, WallRings rings, BlockPos heart, int region, BlockPos from,
            BlockPos goal, int regionOffset, boolean offsetUpward, int accuracy, float followRange) {
        for (int direction : new int[] {1, -1}) {
            BlockPos aim = waypoint(heart, from, goal, direction);
            boolean toGoal = aim.equals(goal);
            searches++;
            Path path = longPath(toGoal ? goals : Set.of(aim), regionOffset, offsetUpward, accuracy, followRange,
                    true);
            if (toGoal && path != null && path.canReach()) {
                return path;
            }
            Path stage = stage(beforeTrap(level, path), rings, region, heart, from, goal);
            if (stage != null || toGoal) {
                return stage;
            }
        }
        return null;
    }

    /**
     * The aim of a stage along the band: the point at the distance of the villager from the heart, {@value #STAGE_ARC}
     * blocks around the heart from the villager. The point is on the shorter way around the heart to the goal, or on
     * the longer way for the direction -1. A goal that is {@value #STAGE_ARC} blocks away around the heart or nearer is
     * the aim. The point can be in a wall or in a building: the search then ends at the nearest node.
     *
     * @param heart     the position of the heart
     * @param from      the position of the villager
     * @param goal      the goal
     * @param direction 1 for the shorter way, -1 for the longer way
     * @return the aim
     */
    static BlockPos waypoint(BlockPos heart, BlockPos from, BlockPos goal, int direction) {
        double fromX = from.getX() - heart.getX();
        double fromZ = from.getZ() - heart.getZ();
        double radius = Math.max(1.0, Math.sqrt(fromX * fromX + fromZ * fromZ));
        double angle = Math.atan2(fromZ, fromX);
        double turn = Mth.wrapDegrees(Math.toDegrees(Math.atan2(goal.getZ() - heart.getZ(),
                goal.getX() - heart.getX()) - angle));
        if (direction > 0 && Math.abs(Math.toRadians(turn)) * radius <= STAGE_ARC) {
            return goal;
        }
        double sign = turn >= 0.0 ? direction : -direction;
        double step = angle + sign * STAGE_ARC / radius;
        return new BlockPos(heart.getX() + (int) Math.round(radius * Math.cos(step)), from.getY(),
                heart.getZ() + (int) Math.round(radius * Math.sin(step)));
    }

    /**
     * The distance from a position to a goal around the heart: the arc at the distance of the goal from the heart,
     * plus the difference of the distances from the heart. A walk along a band around the heart makes this distance
     * smaller at each step, also when the straight distance gets larger, for example at a corner of the band.
     *
     * @param heart the position of the heart
     * @param pos   the position
     * @param goal  the goal
     * @return the distance, in blocks
     */
    static double ringDistance(BlockPos heart, BlockPos pos, BlockPos goal) {
        double posX = pos.getX() - heart.getX();
        double posZ = pos.getZ() - heart.getZ();
        double goalX = goal.getX() - heart.getX();
        double goalZ = goal.getZ() - heart.getZ();
        double goalRadius = Math.sqrt(goalX * goalX + goalZ * goalZ);
        double turn = Math.abs(Mth.wrapDegrees(Math.toDegrees(Math.atan2(goalZ, goalX) - Math.atan2(posZ, posX))));
        return goalRadius * Math.toRadians(turn) + Math.abs(Math.sqrt(posX * posX + posZ * posZ) - goalRadius);
    }

    /**
     * A long search with the range {@value #PATH_RANGE}.
     *
     * @param closedGates true to close the gates of the village for the path finder
     */
    @Nullable
    private Path longPath(Set<BlockPos> targets, int regionOffset, boolean offsetUpward, int accuracy,
            float followRange, boolean closedGates) {
        Evaluator evaluator = (Evaluator) nodeEvaluator;
        setMaxVisitedNodesMultiplier(PATH_RANGE / followRange);
        evaluator.closedGates = closedGates;
        try {
            return searchAroundTraps(targets, regionOffset, offsetUpward, accuracy);
        } finally {
            evaluator.closedGates = false;
            resetMaxVisitedNodesMultiplier();
        }
    }

    /**
     * A search with the range {@value #PATH_RANGE}. The villager stops before a fall into a trap (see
     * {@link #beforeTrap}). Thus a complete path with such a fall does not get the villager to its target. The search
     * then occurs again with no fall of {@value #FALL} blocks or more: a longer walk can go around the drop. A search
     * over the tops of the walls (see {@link #overWallTops}) does not occur again: a step down from the top of a wall
     * can also go into the trap, with no way back.
     *
     * @return the path, the path around the drop, or the part of the path before the fall, or null
     */
    @Nullable
    private Path searchAroundTraps(Set<BlockPos> targets, int regionOffset, boolean offsetUpward, int accuracy) {
        Path found = searchPath(targets, regionOffset, offsetUpward, accuracy, PATH_RANGE);
        Path cut = beforeTrap(level, found);
        Evaluator evaluator = (Evaluator) nodeEvaluator;
        if (cut == found || !found.canReach() || evaluator.wallTopSteps) {
            return cut;
        }
        // The vanilla search gives the current path again for the targets of the last search.
        Path current = path;
        path = null;
        evaluator.noFalls = true;
        try {
            Path around = searchPath(targets, regionOffset, offsetUpward, accuracy, PATH_RANGE);
            return around != null && around.canReach() ? around : cut;
        } finally {
            evaluator.noFalls = false;
            path = current;
        }
    }

    /**
     * A stage in the core to the end of a route through a gate that is more than {@value #PATH_RANGE} blocks away: the
     * path of the search to the end of the route, when its last node is {@value #STAGE_PROGRESS} blocks nearer to the
     * end in a straight line at least. The core has no wall between the villager and a gate of the first wall.
     *
     * @return the stage, or null
     */
    @Nullable
    private static Path coreStage(@Nullable Path path, BlockPos from, BlockPos end) {
        if (path == null || path.getNodeCount() < 2) {
            return null;
        }
        BlockPos last = path.getEndNode().asBlockPos();
        return Math.sqrt(last.distSqr(end)) > Math.sqrt(from.distSqr(end)) - STAGE_PROGRESS ? null
                : reached(path, last);
    }

    /**
     * The part of a path before its first fall into a trap: a step down of {@value #FALL} blocks or more to a node in
     * a trap (see {@link Pits#isTrap}). The node before the step is the top of the drop. The part does
     * not reach the target. The search of a trap occurs only at a fall, so most paths cost no more.
     *
     * @param level the level
     * @param path  the path, or null
     * @return the path, its part before the fall, or null for a null path
     */
    @Nullable
    private static Path beforeTrap(Level level, @Nullable Path path) {
        if (path == null) {
            return null;
        }
        for (int i = Math.max(1, path.getNextNodeIndex()); i < path.getNodeCount(); i++) {
            Node above = path.getNode(i - 1);
            Node below = path.getNode(i);
            if (above.y - below.y >= FALL && Pits.isTrap(level, below.asBlockPos(), above.asBlockPos())) {
                List<Node> nodes = new ArrayList<>(i);
                for (int j = 0; j < i; j++) {
                    nodes.add(path.getNode(j));
                }
                Path cut = new Path(nodes, path.getTarget(), false);
                for (int j = 0; j < path.getNextNodeIndex(); j++) {
                    cut.advance();
                }
                return cut;
            }
        }
        return path;
    }

    /** A copy of a path that reaches its last node, at the same next node. */
    private static Path reached(Path path, BlockPos last) {
        List<Node> nodes = new ArrayList<>(path.getNodeCount());
        for (int i = 0; i < path.getNodeCount(); i++) {
            nodes.add(path.getNode(i));
        }
        Path stage = new Path(nodes, last, true);
        for (int i = 0; i < path.getNextNodeIndex(); i++) {
            stage.advance();
        }
        return stage;
    }

    /**
     * A stage of a route: the path of a search, as a path that reaches its last node. The last node must be in the
     * region of the villager, and {@value #STAGE_PROGRESS} blocks nearer to the goal than the villager at least,
     * around the heart (see {@link #ringDistance}). The villager walks to the last node, then the vanilla behaviors
     * search the path to the target again.
     *
     * @param path   the path of the search, or null
     * @param rings  the rings of the village
     * @param region the region of the villager
     * @param heart  the position of the heart
     * @param from   the position of the villager
     * @param goal   the goal of the route
     * @return the stage, or null
     */
    @Nullable
    static Path stage(@Nullable Path path, WallRings rings, int region, BlockPos heart, BlockPos from,
            BlockPos goal) {
        if (path == null || path.getNodeCount() < 2) {
            return null;
        }
        BlockPos end = path.getEndNode().asBlockPos();
        if (ringDistance(heart, end, goal) > ringDistance(heart, from, goal) - STAGE_PROGRESS
                || rings.region(end) != region) {
            return null;
        }
        return reached(path, end);
    }

    /**
     * The end of a route through a gate of the rings of the village: {@value #ROUTE_STEP} blocks behind a gate, in the
     * next region on the way to the region of the target.
     *
     * <ul>
     *   <li>The target is in a region farther from the heart: the gate is a gate of the next wall out. The gates
     *       that the villager tried for this target do not count: a gate can lead to a part of the band that has no
     *       way to the target, for example on the other side of a cliff.</li>
     *   <li>The target is in a region nearer to the heart: the gate is a gate of the wall of the region of the
     *       villager.</li>
     *   <li>The target is in the region of the villager, and the villager came through a gate of this region: this
     *       gate is a tried gate, and the villager goes back through a gate of its wall. Then the next route goes out
     *       through another gate.</li>
     * </ul>
     *
     * <p>Among the gates of the wall, the gate with the lowest score wins. On the way out, the score is
     * {@value #ROUTE_NEAR_FACTOR} times the walk to the gate, plus the walk from the gate to the target. On the way in,
     * the score is the walk to the gate. A gate that is not between the villager and the target (see
     * {@link #isBetween}) gets {@value #NOT_BETWEEN_COST} more.
     */
    @Nullable
    private BlockPos ringGate(ServerLevel serverLevel, VillageHeartBlockEntity heart, WallRings rings, BlockPos from,
            BlockPos target) {
        if (!target.equals(routeTarget)) {
            routeTarget = target;
            triedGates.clear();
            lastGate = null;
        }
        int region = rings.region(from);
        int targetRegion = rings.region(target);
        int wall;
        boolean out;
        if (targetRegion > region) {
            wall = region + 1;
            out = true;
        } else if (targetRegion < region || (lastGate != null && region > 0 && rings.wallOf(lastGate) == region)) {
            if (targetRegion == region) {
                triedGates.add(lastGate);
            }
            wall = region;
            out = false;
        } else {
            return null;
        }
        BlockPos end = null;
        BlockPos chosen = null;
        double best = Double.MAX_VALUE;
        for (BlockPos gate : heart.getLayout().gates()) {
            BlockState state = serverLevel.getBlockState(gate);
            if (!(state.getBlock() instanceof FenceGateBlock) || rings.wallOf(gate) != wall
                    || (out && triedGates.contains(gate))) {
                continue;
            }
            Direction facing = state.getValue(FenceGateBlock.FACING);
            BlockPos behind = null;
            for (Direction side : List.of(facing, facing.getOpposite())) {
                BlockPos cell = gate.relative(side, ROUTE_STEP);
                if (out ? rings.region(cell) >= wall : rings.region(cell) < wall) {
                    behind = cell;
                    break;
                }
            }
            if (behind == null) {
                continue;
            }
            double score = out ? ROUTE_NEAR_FACTOR * Math.sqrt(from.distSqr(gate)) + Math.sqrt(gate.distSqr(target))
                    : Math.sqrt(from.distSqr(gate));
            if (!isBetween(facing.getAxis(), gate, from, target)) {
                score += NOT_BETWEEN_COST;
            }
            if (score < best) {
                best = score;
                end = behind;
                chosen = gate;
            }
        }
        lastGate = out ? chosen : null;
        return end;
    }

    /** True if a position and a target are on 2 sides of the line of a fence gate across its axis. */
    private static boolean isBetween(Direction.Axis axis, BlockPos gate, BlockPos from, BlockPos target) {
        int side = Integer.signum(target.get(axis) - gate.get(axis));
        return side != 0 && Integer.signum(from.get(axis) - gate.get(axis)) == -side;
    }

    /**
     * The end of a route through a gate between the villager and the target, for a village with no palisade: the
     * villager and the target are on 2 sides of the line of the fence gate across its axis.
     */
    @Nullable
    private static BlockPos lineGate(ServerLevel serverLevel, VillageHeartBlockEntity heart, BlockPos from,
            BlockPos target) {
        BlockPos end = null;
        double best = Double.MAX_VALUE;
        for (BlockPos gate : heart.getLayout().gates()) {
            BlockState state = serverLevel.getBlockState(gate);
            if (!(state.getBlock() instanceof FenceGateBlock)) {
                continue;
            }
            Direction.Axis axis = state.getValue(FenceGateBlock.FACING).getAxis();
            if (!isBetween(axis, gate, from, target)) {
                continue;
            }
            double score = ROUTE_NEAR_FACTOR * Math.sqrt(from.distSqr(gate)) + Math.sqrt(gate.distSqr(target));
            if (score < best) {
                best = score;
                end = gate.relative(Direction.fromAxisAndDirection(axis, target.get(axis) > gate.get(axis)
                        ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE), ROUTE_STEP);
            }
        }
        return end;
    }

    /**
     * Ticks the navigation, then opens and closes the gates of the village on the path of a villager of the village
     * (see {@link UsePassageGoal}).
     */
    @Override
    public void tick() {
        super.tick();
        if (!(mob instanceof Villager villager) || !VillageFolk.isVillageFolk(villager)) {
            return;
        }
        if (passage == null) {
            passage = new UsePassageGoal(villager, pos -> isOpenableGate(villager, pos), () -> isNight(villager));
        }
        if (passageRunning) {
            if (passage.canContinueToUse()) {
                passage.tick();
            } else {
                passage.stop();
                passageRunning = false;
            }
        } else if (passage.canUse()) {
            passage.start();
            passageRunning = true;
        }
    }

    /** True if the heart of the village of the villager applied the night: the gates of the village are closed. */
    private static boolean isNight(Villager villager) {
        VillageHeartBlockEntity heart = heartOf(villager);
        return heart != null && heart.isNightMode();
    }

    /** True if the position is a fence gate of a gate of the village of the villager, with the village calm. */
    private static boolean isOpenableGate(Villager villager, BlockPos pos) {
        return gatesOf(villager).contains(pos.asLong());
    }

    /**
     * The fence gates of the gates of the village of a villager that the villager can open: the gates of a calm
     * village (see {@link VillageHeartBlockEntity#gateSet}).
     *
     * @param villager the villager
     * @return the positions as {@link BlockPos#asLong} values, empty with the village not calm or with no heart
     */
    public static LongSet gatesOf(Villager villager) {
        VillageHeartBlockEntity heart = heartOf(villager);
        return heart == null || heart.getAlertState() != AlertState.CALM ? LongSets.EMPTY_SET : heart.gateSet();
    }

    /** The number of the path searches of this navigation: a repeat of a failed search is not a search. */
    public long searches() {
        return searches;
    }

    /**
     * A new block at a position asks for a new search of the path of the villager near it. A wooden door and a gate
     * of the village are open for the path finder of a villager of the village in both states (see the rules of the
     * class). Thus a door or a gate of the village that opens or closes does not ask for a new search.
     *
     * @param pos the position of the new block
     * @return true for a new search of the path
     */
    @Override
    public boolean shouldRecomputePath(BlockPos pos) {
        if (mob instanceof Villager villager && VillageFolk.isVillageFolk(villager)
                && isOpenBothWays(villager, pos)) {
            return false;
        }
        return super.shouldRecomputePath(pos);
    }

    /** True if the block at the position is a wooden door, or a fence gate of a gate of the calm village. */
    private boolean isOpenBothWays(Villager villager, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return DoorBlock.isWoodenDoor(state)
                || (state.getBlock() instanceof FenceGateBlock && isOpenableGate(villager, pos));
    }

    /**
     * True if the navigation gives the current path again with no search (see {@link #searchPath}): the path is not
     * done, and its target is one of the targets.
     */
    private boolean reusesPath(Set<BlockPos> targets) {
        BlockPos current = getTargetPos();
        return path != null && !path.isDone() && current != null && targets.contains(current)
                && targets.contains(path.getTarget());
    }

    /**
     * The vanilla search of a path. The vanilla navigation gives the current path again when the target of the last
     * search is one of the targets. The last search can have another target than the current path: for example, one
     * request makes 2 searches, and the villager is on a random walk. The current path then goes to another place.
     * Thus the search uses the current path only when this path goes to one of the targets.
     */
    @Nullable
    private Path searchPath(Set<BlockPos> targets, int regionOffset, boolean offsetUpward, int accuracy,
            float followRange) {
        Path current = path;
        if (current != null && !targets.contains(current.getTarget())) {
            path = null;
        }
        try {
            return super.createPath(targets, regionOffset, offsetUpward, accuracy, followRange);
        } finally {
            path = current;
        }
    }

    /**
     * True if the navigation of a villager can search a path now. The vanilla path finder does not search for a
     * villager that is not on the ground, in a liquid or on a mount, for example a villager in a jump or in a fall.
     * Then a search gives no path, and this result does not show that the villager has no way.
     *
     * @param villager the villager
     * @return true if a search can start, true for a villager with an other navigation
     */
    public static boolean canSearch(Villager villager) {
        return !(villager.getNavigation() instanceof FolkNavigation navigation) || navigation.canUpdatePath();
    }

    /**
     * True if a search of the villager to the targets uses the range {@value #PATH_RANGE}: the villager is a villager
     * of a faction village, and no recent long search to the same targets failed near its position. The GameTests use
     * this method.
     *
     * @param targets the targets of the search
     * @return true for a long search
     */
    public boolean usesLongSearch(Set<BlockPos> targets) {
        return mob instanceof Villager villager && VillageFolk.isVillageFolk(villager)
                && mob.getAttributeValue(Attributes.FOLLOW_RANGE) < PATH_RANGE && !failedLongSearch(targets);
    }

    /**
     * True if a search to the targets follows a long search with no complete path to the same targets: the search
     * starts near the start of the failed search, less than {@value #FAILED_SEARCH_TICKS} ticks after it.
     */
    private boolean failedLongSearch(Set<BlockPos> targets) {
        return failedTargets != null && level.getGameTime() < failedUntil && failedTargets.equals(targets)
                && mob.blockPosition().distManhattan(failedFrom) <= FAILED_SEARCH_MOVE;
    }

    /**
     * Skips the first nodes of a path that are in a zone and above the block of the feet of the villager. The path
     * finder starts a path at the node above the block of the feet when the villager stands on the low half of a
     * stair. On a stair of a tower, this node is in a zone and above the villager: the villager walks up to it, and
     * the vanilla move control jumps on a stair. The path then starts at the next node, on the same level or down
     * (see {@link Evaluator}). The last node stays.
     *
     * @param path  the path
     * @param zones the zones of the wall of the village of the villager
     * @param feetY the Y of the block of the feet of the villager
     */
    static void skipStepsUp(Path path, WallZones zones, int feetY) {
        while (path.getNextNodeIndex() < path.getNodeCount() - 1) {
            Node node = path.getNextNode();
            if (node.y <= feetY || !zones.contains(node.asBlockPos())) {
                return;
            }
            path.advance();
        }
    }

    /** True if a target is in a pit or at the edge of a pit (see {@link Pits}). */
    private boolean isNearPit(BlockPos target) {
        return Pits.isPit(level, target) || Pits.isPitEdge(level, target);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        this.nodeEvaluator = new Evaluator();
        this.nodeEvaluator.setCanPassDoors(true);
        return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
    }

    /**
     * Gives this navigation to a villager that joins a server level.
     *
     * @param event the event
     */
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof Villager villager) {
            equip(villager);
        }
    }

    /**
     * True if a villager walks through an other villager with no push. Two villagers of a faction village that both
     * have a walk target do not push each other. A stair or a lane of 1 block of width has no space at the
     * sides: two villagers that walk in opposite directions push each other back and stop there. A villager with no
     * walk target keeps the vanilla push, thus a group of still villagers spreads out.
     *
     * @param villager the villager that pushes
     * @param other    the villager that gets the push
     * @return true if the push does not occur
     */
    public static boolean passesThrough(Villager villager, Villager other) {
        return VillageFolk.isVillageFolk(villager) && VillageFolk.isVillageFolk(other)
                && villager.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET)
                && other.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET);
    }

    /**
     * Gives this navigation to a villager, if it does not have it.
     *
     * @param villager the villager
     */
    public static void equip(Villager villager) {
        PathNavigation current = villager.navigation;
        if (!(current instanceof FolkNavigation)) {
            current.stop();
            villager.navigation = new FolkNavigation(villager, current);
        }
    }

    /**
     * The zones of the wall of the village of a villager.
     *
     * @param villager the villager
     * @return the zones, or {@link WallZones#NONE} for a villager that is not a villager of a faction village, or with
     *         the chunk of its heart not loaded
     */
    public static WallZones zonesOf(Villager villager) {
        VillageHeartBlockEntity heart = heartOf(villager);
        return heart == null ? WallZones.NONE : heart.wallZones((ServerLevel) villager.level());
    }

    /** The heart of the village of a villager of a faction village, or null with its chunk not loaded. */
    @Nullable
    private static VillageHeartBlockEntity heartOf(Villager villager) {
        if (!(villager.level() instanceof ServerLevel level) || !VillageFolk.isVillageFolk(villager)) {
            return null;
        }
        BlockPos heart = BlockPos.of(villager.getPersistentData().getLongOr(Merchants.VILLAGE_TAG, 0L));
        if (!level.isLoaded(heart) || !(level.getBlockEntity(heart) instanceof VillageHeartBlockEntity entity)) {
            return null;
        }
        return entity;
    }

    /**
     * True if the path of the navigation of a villager of a faction village reaches a target. The search uses the
     * rules of the navigation, also the range {@value #PATH_RANGE} and the repeat of a failed search. A route through
     * a gate (see {@link #routeThroughGate}) does not count: it reaches only the end of its gate, and a gate can lead
     * to a part of the village with no way to the target. For a villager that cannot search now (see
     * {@link #canSearch}), the result is false, but it does not show that the villager has no way.
     *
     * @param villager the villager
     * @param target   the target
     * @return true if the path reaches the target, false for a villager with an other navigation
     */
    public static boolean pathReaches(Villager villager, BlockPos target) {
        if (!(villager.getNavigation() instanceof FolkNavigation navigation)) {
            return false;
        }
        Path path = navigation.createPath(target, 1);
        // The ground navigation moves a target in a solid block up, for example a bed: the target of the path is
        // then the position above it.
        return path != null && path.canReach() && path.getTarget().distManhattan(target) <= 1;
    }

    /**
     * True if a route through a gate can still get a villager of a faction village to a target in an other region of
     * the rings of its village (see {@link WallRings}). The target is in an other region than the villager, and a
     * gate of the next wall on the way is not a tried gate of the routes to this target (see {@link #ringGate}). A
     * walk through a gate can be much longer than the range of a search. Thus a search with no complete path to such
     * a target does not show that the villager has no way: the routes and their stages can still get it there. This
     * check does no path search.
     *
     * @param villager the villager
     * @param target   the target
     * @return true with a gate to try, false for a target in the region of the villager or with no such gate
     */
    public static boolean hasUntriedGate(Villager villager, BlockPos target) {
        if (!(villager.getNavigation() instanceof FolkNavigation navigation)
                || !(villager.level() instanceof ServerLevel level)) {
            return false;
        }
        VillageHeartBlockEntity heart = heartOf(villager);
        if (heart == null || heart.getAlertState() != AlertState.CALM) {
            return false;
        }
        WallZones zones = heart.wallZones(level);
        if (zones.hasNoColumn()) {
            return false;
        }
        WallRings rings = zones.rings(heart.gateSet(), heart.getBlockPos());
        int region = rings.region(villager.blockPosition());
        int targetRegion = rings.region(target);
        if (targetRegion == region) {
            return false;
        }
        int wall = targetRegion > region ? region + 1 : region;
        boolean sameTarget = navigation.routeTarget != null && navigation.routeTarget.distManhattan(target) <= 1;
        for (BlockPos gate : heart.getLayout().gates()) {
            if (level.getBlockState(gate).getBlock() instanceof FenceGateBlock && rings.wallOf(gate) == wall
                    && !(sameTarget && navigation.triedGates.contains(gate))) {
                return true;
            }
        }
        return false;
    }

    /**
     * True if a mob has a way to a target: the path finder of the mob finds a path that reaches the target. A villager
     * uses the path finder of the villagers, with the zones of the wall of its village. A unit of a garrison uses the
     * path finder of the units (see {@link UnitNavigation#newEvaluator}). The search does not change the path of the
     * mob. Its range is the distance to the target and {@value #WAY_MARGIN} blocks, from {@value #MIN_WAY_RANGE} to
     * {@value #MAX_WAY_RANGE} blocks.
     *
     * @param mob         the mob
     * @param target      the target
     * @param closeEnough the path reaches the target at this distance or nearer, in blocks
     * @return true with a way
     */
    public static boolean hasWay(PathfinderMob mob, BlockPos target, int closeEnough) {
        BlockPos from = mob.blockPosition();
        int distance = (int) Math.ceil(Math.sqrt(from.distSqr(target)));
        return hasWay(mob, target, closeEnough, Mth.clamp(distance + WAY_MARGIN, MIN_WAY_RANGE, MAX_WAY_RANGE));
    }

    /**
     * True if a mob has a way to a target in a search with a range (see {@link #hasWay(PathfinderMob, BlockPos, int)}).
     *
     * @param mob         the mob
     * @param target      the target
     * @param closeEnough the path reaches the target at this distance or nearer, in blocks
     * @param range       the walk of the path is shorter than this range, in blocks
     * @return true with a way
     */
    public static boolean hasWay(PathfinderMob mob, BlockPos target, int closeEnough, int range) {
        return hasWay(mob, target, closeEnough, range, range * WAY_NODES_PER_BLOCK);
    }

    /**
     * True if a mob has a way to a target with a long walk: the walk of the path is shorter than
     * {@value #MAX_WAY_RANGE} blocks. The search visits the number of nodes of {@link #hasWay(PathfinderMob,
     * BlockPos, int)}, so it costs the same time. A wall can make the walk much longer than the distance: the walk
     * along the wall to a gate visits few nodes.
     *
     * @param mob         the mob
     * @param target      the target
     * @param closeEnough the path reaches the target at this distance or nearer, in blocks
     * @return true with a way
     */
    public static boolean hasLongWay(PathfinderMob mob, BlockPos target, int closeEnough) {
        int distance = (int) Math.ceil(Math.sqrt(mob.blockPosition().distSqr(target)));
        int nodes = Mth.clamp(distance + WAY_MARGIN, MIN_WAY_RANGE, MAX_WAY_RANGE) * WAY_NODES_PER_BLOCK;
        return hasWay(mob, target, closeEnough, MAX_WAY_RANGE, nodes);
    }

    private static boolean hasWay(PathfinderMob mob, BlockPos target, int closeEnough, int range, int nodes) {
        BlockPos from = mob.blockPosition();
        PathNavigationRegion region = new PathNavigationRegion(mob.level(), from.offset(-range, -range, -range),
                from.offset(range, range, range));
        if (mob.getNavigation() instanceof UnitNavigation) {
            Path path = findWay(UnitNavigation.newEvaluator(), region, mob, target, closeEnough, range, nodes);
            return path != null && path.canReach();
        }
        Evaluator evaluator = new Evaluator();
        evaluator.setCanPassDoors(true);
        evaluator.setCanOpenDoors(true);
        Path path = findWay(evaluator, region, mob, target, closeEnough, range, nodes);
        if (path == null || !path.canReach()) {
            return false;
        }
        if (!(mob.getNavigation() instanceof FolkNavigation) || beforeTrap(mob.level(), path) == path) {
            return true;
        }
        // The villager stops before a fall into a trap: only a way around the drop counts.
        evaluator.noFalls = true;
        Path around = findWay(evaluator, region, mob, target, closeEnough, range, nodes);
        return around != null && around.canReach();
    }

    @Nullable
    private static Path findWay(WalkNodeEvaluator evaluator, PathNavigationRegion region, PathfinderMob mob,
            BlockPos target, int closeEnough, int range, int nodes) {
        evaluator.setCanFloat(mob.getNavigation().canFloat());
        return new PathFinder(evaluator, nodes).findPath(region, mob, Set.of(target), range, closeEnough, 1.0F);
    }

    /**
     * True if the move control of a mob can jump. A villager of a faction village does not jump when its feet or the
     * block above its feet are in a zone of the wall of its village. On the low half of a stair, the vanilla move
     * control jumps at each step. On the first stair of a tower, this jump lifts the villager onto the next stairs.
     * The villager still steps up a stair with no jump, and a path in a zone goes only on the same level or down.
     *
     * @param mob the mob
     * @return false for a villager that jumps into a zone of the wall
     */
    public static boolean allowsJump(Mob mob) {
        if (!(mob instanceof Villager villager) || !(villager.navigation instanceof FolkNavigation)) {
            return true;
        }
        WallZones zones = zonesOf(villager);
        BlockPos feet = villager.blockPosition();
        return zones.isEmpty() || (!zones.contains(feet) && !zones.contains(feet.above()));
    }

    /**
     * True if an entity can step up in a move. A villager of a faction village does not step up when its feet after the
     * step can be in a zone of the wall of its village. The check uses the level of the feet with the full step
     * height, at each block under the box of the villager after the horizontal move. Thus a villager at the side of
     * the stair of a tower does not walk up the stairs, with its feet out of the stair row. The villager still steps
     * onto the low half of the first stair, under the zone of the tower.
     *
     * @param entity   the entity
     * @param movement the move of the entity in this tick
     * @param step     the step height of the entity, more than 0
     * @return false for a villager that can step up into a zone of the wall
     */
    public static boolean allowsStepUp(Entity entity, Vec3 movement, float step) {
        if (!(entity instanceof Villager villager) || !(villager.navigation instanceof FolkNavigation)
                || movement.horizontalDistanceSqr() == 0.0) {
            return true;
        }
        WallZones zones = zonesOf(villager);
        if (zones.isEmpty()) {
            return true;
        }
        int feet = Mth.floor(villager.getY() + step);
        AABB box = villager.getBoundingBox().move(movement.x, 0.0, movement.z).deflate(BOX_MARGIN, 0.0, BOX_MARGIN);
        for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
            for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
                if (zones.contains(x, feet, z)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Gives a walk to the heart to each villager of a village that stands in a zone of the wall. A builder at work and
     * a villager in a bed keep their walk.
     *
     * @param heart       the heart of the village
     * @param zones       the zones of the wall of the village
     * @param inhabitants the loaded villagers of the village
     * @return the number of villagers that get a walk to the heart
     */
    public static int leaveWall(BlockPos heart, WallZones zones, List<Villager> inhabitants) {
        if (zones.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (Villager villager : inhabitants) {
            if (!(villager.navigation instanceof FolkNavigation) || villager.isSleeping()
                    || !zones.contains(villager.blockPosition())) {
                continue;
            }
            Brain<Villager> brain = villager.getBrain();
            Optional<WalkTarget> target = brain.getMemory(MemoryModuleType.WALK_TARGET);
            if (target.isPresent() && target.get().getTarget().currentBlockPosition().equals(heart)) {
                continue;
            }
            brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(heart, LEAVE_SPEED, LEAVE_CLOSE_ENOUGH));
            count++;
        }
        return count;
    }

    /**
     * Pushes each blocked villager on the top of a palisade column off the wall, to the side of the heart. A palisade
     * can cross a ravine: its top is then lower than the ground at its 2 ends, and a drop is on its 2 sides. The
     * points on the tops of the columns stop a walk along the wall. A villager that falls on such a top has no path
     * out: a path in a zone does not go up, and the drops are too deep for a path. The rescue of the builders goes
     * only up (see {@link io.github.nicolasgoyon.folkhold.world.construction.RescuePlan}). Thus the villager jumps
     * down from the wall, to the side of the heart, as a player does. The fall can hurt the villager.
     *
     * @param heart   the heart of the village
     * @param zones   the zones of the wall of the village
     * @param blocked the blocked villagers of the village (see {@link BlockedVillagers})
     * @return the number of villagers that jump down
     */
    public static int jumpOffWall(BlockPos heart, WallZones zones, List<Villager> blocked) {
        if (zones.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (Villager villager : blocked) {
            BlockPos feet = villager.blockPosition();
            if (villager.isSleeping() || !villager.onGround() || !zones.onColumn(feet.getX(), feet.getY(), feet.getZ())
                    || zones.inTower(feet.getX(), feet.getY(), feet.getZ())) {
                continue;
            }
            Vec3 toHeart = new Vec3(heart.getX() + 0.5 - villager.getX(), 0.0, heart.getZ() + 0.5 - villager.getZ());
            if (toHeart.lengthSqr() < 1.0E-4) {
                continue;
            }
            Vec3 push = toHeart.normalize().scale(JUMP_OFF_SPEED);
            villager.getNavigation().stop();
            villager.setDeltaMovement(push.x, JUMP_OFF_LIFT, push.z);
            villager.needsSync = true;
            count++;
        }
        return count;
    }

    /**
     * Moves each blocked villager or unit on a high place with no walk out down to its landing (see
     * {@link Pits#landing}). Examples: the eave of a low roof next to a slope, or the top of a palisade column between
     * 2 points. The path finder gives no path off such a place: the drops are too deep for a path. The rescue of the
     * builders goes only up (see {@link io.github.nicolasgoyon.folkhold.world.construction.RescuePlan}).
     *
     * @param level   the level
     * @param toward  the heart of the village: the landings on its side come first
     * @param blocked the blocked villagers and units of the village (see {@link BlockedVillagers})
     * @return the number of villagers and units that drop
     */
    public static int stepDown(ServerLevel level, BlockPos toward, List<? extends PathfinderMob> blocked) {
        int count = 0;
        for (PathfinderMob mob : blocked) {
            if (stepDown(level, mob, toward)) {
                count++;
            }
        }
        return count;
    }

    /**
     * Moves each villager or unit that the current of flowing water pins (see {@link BlockedVillagers#pinned}) to a
     * dry position near it. The current of shallow flowing water is stronger than the swim of a villager: it can pin
     * the villager against a bank, also when its path goes out of the water.
     *
     * @param level  the level
     * @param toward the heart of the village
     * @param pinned the villagers and units that the current pins
     * @return the number of villagers and units that move
     */
    public static int leaveCurrent(ServerLevel level, BlockPos toward, List<? extends PathfinderMob> pinned) {
        int count = 0;
        for (PathfinderMob mob : pinned) {
            if (leaveCurrent(level, mob, toward)) {
                count++;
            }
        }
        return count;
    }

    /**
     * Moves a villager or a unit in flowing water to the nearest dry position, {@value #CURRENT_EXIT_RADIUS} blocks
     * away at most, 2 blocks below or 1 block above its feet at most. A dry position has 2 free blocks with no fluid
     * on a floor with no fluid, and it is not in a pit (see {@link Pits#isPit}). With the same distance, the position
     * nearest to the target comes first. The villager must have a way from the position to the target (see
     * {@link #hasWay}): the move tries {@value #CURRENT_EXIT_TRIES} positions at most. With no such position, the
     * villager stays. A villager in a bed or on a mount does not move.
     *
     * @param level  the level
     * @param mob    the villager or the unit
     * @param toward the target: the heart
     * @return true if the villager moves to a dry position
     */
    public static boolean leaveCurrent(ServerLevel level, PathfinderMob mob, BlockPos toward) {
        if (mob.isSleeping() || mob.isPassenger()) {
            return false;
        }
        BlockPos feet = mob.blockPosition();
        List<BlockPos> dry = new ArrayList<>();
        for (int dx = -CURRENT_EXIT_RADIUS; dx <= CURRENT_EXIT_RADIUS; dx++) {
            for (int dz = -CURRENT_EXIT_RADIUS; dz <= CURRENT_EXIT_RADIUS; dz++) {
                for (int dy = -2; dy <= 1; dy++) {
                    BlockPos pos = feet.offset(dx, dy, dz);
                    if (isDry(level, pos)) {
                        dry.add(pos);
                    }
                }
            }
        }
        dry.sort(java.util.Comparator.comparingDouble((BlockPos pos) -> pos.distSqr(feet))
                .thenComparingDouble(pos -> pos.distSqr(toward)));
        Vec3 start = mob.position();
        for (BlockPos pos : dry.subList(0, Math.min(CURRENT_EXIT_TRIES, dry.size()))) {
            if (Pits.isPit(level, pos)) {
                continue;
            }
            mob.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            if (hasWay(mob, toward, BlockedVillagers.HEART_DISTANCE)) {
                FolkholdWorld.LOGGER.debug("{} {} at {} stays in the current of flowing water: it moves to {}",
                        mob.getType().getDescription().getString(), mob.getUUID(), feet.toShortString(),
                        pos.toShortString());
                mob.getNavigation().stop();
                mob.resetFallDistance();
                mob.setDeltaMovement(Vec3.ZERO);
                return true;
            }
        }
        mob.teleportTo(start.x, start.y, start.z);
        return false;
    }

    /**
     * Moves each villager that the current of flowing water pins again near its last pin (see
     * {@link BlockedVillagers#pinnedAgain}) to the place of its walk (see
     * {@link #leaveCurrentToPlace(ServerLevel, PathfinderMob, BlockPos)}).
     *
     * @param level   the level
     * @param blocked the blocked villagers of the village, with the last pins
     * @param mobs    the villagers and units that the current pins again
     * @return the number of villagers that move
     */
    public static int leaveCurrentToPlace(ServerLevel level, BlockedVillagers blocked,
            List<? extends PathfinderMob> mobs) {
        int count = 0;
        for (PathfinderMob mob : mobs) {
            Optional<BlockPos> last = blocked.lastPin(mob.getUUID());
            if (last.isPresent() && leaveCurrentToPlace(level, mob, last.get())) {
                count++;
            }
        }
        return count;
    }

    /**
     * Moves a villager in flowing water near its last pin to the place of its walk. Its walk goes again through the
     * same water, for example across a flooded plaza to its bed: a move near the water does not stop the loop. The
     * place of the walk is the bed, the job site or the meeting point of the villager {@value #PLACE_RADIUS} blocks
     * from its walk target or nearer. Else it is the place of its activity: the bed for the rest, the job site for
     * the work, the meeting point for the meeting. The villager moves to the nearest dry position (see
     * {@link #leaveCurrent(ServerLevel, PathfinderMob, BlockPos)}), {@value #CURRENT_EXIT_RADIUS} blocks from the
     * place at most, with a way to the place. The move tries {@value #CURRENT_EXIT_TRIES} positions at most. A place
     * {@value BlockedVillagers#PIN_DISTANCE} blocks from the last pin or nearer gives no move: the place is in the
     * same water, and a move gives a loop. A villager with no place, in a bed or on a mount, and a unit, do not move.
     *
     * @param level   the level
     * @param mob     the villager
     * @param lastPin the position of the last pin of the villager
     * @return true if the villager moves to its place
     */
    public static boolean leaveCurrentToPlace(ServerLevel level, PathfinderMob mob, BlockPos lastPin) {
        if (mob.isSleeping() || mob.isPassenger() || !(mob instanceof Villager villager)) {
            return false;
        }
        Optional<BlockPos> found = placeOfWalk(villager);
        if (found.isEmpty() || !BlockedVillagers.isFar(found.get(), lastPin)) {
            return false;
        }
        BlockPos place = found.get();
        BlockPos start = mob.blockPosition();
        Optional<BlockPos> moved = moveNear(level, mob, place, PLACE_RADIUS, pos -> false);
        moved.ifPresent(pos -> FolkholdWorld.LOGGER.debug("{} {} at {} stays again in the current of flowing water: it"
                + " moves to {} near its place {}", mob.getType().getDescription().getString(), mob.getUUID(),
                start.toShortString(), pos.toShortString(), place.toShortString()));
        return moved.isPresent();
    }

    /**
     * Moves a villager or a unit to the nearest dry position near a place, with a way to the place. A dry position has
     * 2 free blocks with no fluid on a floor with no fluid (see {@link #leaveCurrent(ServerLevel, PathfinderMob,
     * BlockPos)}). It is {@value #CURRENT_EXIT_RADIUS} blocks from the place at most, 2 blocks below or 1 block above
     * it at most, and not in a pit (see {@link Pits#isPit}). The move tries {@value #CURRENT_EXIT_TRIES} positions at
     * most. With no such position, the mob stays where it is.
     *
     * @param level       the level
     * @param mob         the villager or the unit
     * @param place       the place, for example a bed
     * @param closeEnough the way reaches the place at this distance or nearer, in blocks
     * @param refused     the positions that the move must not use, for example a position near a player
     * @return the new position of the feet, or empty with no move
     */
    public static Optional<BlockPos> moveNear(ServerLevel level, PathfinderMob mob, BlockPos place, int closeEnough,
            Predicate<BlockPos> refused) {
        List<BlockPos> dry = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(place.offset(-CURRENT_EXIT_RADIUS, -2, -CURRENT_EXIT_RADIUS),
                place.offset(CURRENT_EXIT_RADIUS, 1, CURRENT_EXIT_RADIUS))) {
            if (isDry(level, pos)) {
                dry.add(pos.immutable());
            }
        }
        dry.sort(java.util.Comparator.comparingDouble((BlockPos pos) -> pos.distSqr(place)));
        Vec3 start = mob.position();
        int tries = 0;
        for (BlockPos pos : dry) {
            if (tries >= CURRENT_EXIT_TRIES) {
                break;
            }
            if (refused.test(pos) || Pits.isPit(level, pos)) {
                continue;
            }
            tries++;
            mob.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            if (hasWay(mob, place, closeEnough)) {
                mob.getNavigation().stop();
                mob.resetFallDistance();
                mob.setDeltaMovement(Vec3.ZERO);
                return Optional.of(pos);
            }
        }
        mob.teleportTo(start.x, start.y, start.z);
        return Optional.empty();
    }

    /**
     * The place of the walk of a villager (see {@link #leaveCurrentToPlace(ServerLevel, PathfinderMob, BlockPos)}).
     *
     * @param villager the villager
     * @return the position of the bed, of the job site or of the meeting point, or empty
     */
    static Optional<BlockPos> placeOfWalk(Villager villager) {
        Brain<Villager> brain = villager.getBrain();
        List<MemoryModuleType<GlobalPos>> places = List.of(MemoryModuleType.HOME, MemoryModuleType.JOB_SITE,
                MemoryModuleType.MEETING_POINT);
        Optional<BlockPos> target = brain.getMemory(MemoryModuleType.WALK_TARGET)
                .map(walk -> walk.getTarget().currentBlockPosition());
        if (target.isPresent()) {
            for (MemoryModuleType<GlobalPos> type : places) {
                Optional<BlockPos> place = placeOf(villager, type);
                if (place.isPresent() && place.get().closerThan(target.get(), PLACE_RADIUS + 0.5)) {
                    return place;
                }
            }
        }
        if (brain.isActive(Activity.REST)) {
            return placeOf(villager, MemoryModuleType.HOME);
        }
        if (brain.isActive(Activity.WORK)) {
            return placeOf(villager, MemoryModuleType.JOB_SITE);
        }
        if (brain.isActive(Activity.MEET)) {
            return placeOf(villager, MemoryModuleType.MEETING_POINT);
        }
        return Optional.empty();
    }

    /** The position of a place memory of a villager in its level, or empty. */
    private static Optional<BlockPos> placeOf(Villager villager, MemoryModuleType<GlobalPos> type) {
        return villager.getBrain().getMemory(type).filter(pos -> pos.dimension() == villager.level().dimension())
                .map(GlobalPos::pos);
    }

    /** True for 2 free blocks with no fluid on a floor with no fluid. */
    private static boolean isDry(ServerLevel level, BlockPos feet) {
        BlockPos floor = feet.below();
        BlockState below = level.getBlockState(floor);
        return below.getFluidState().isEmpty() && !below.getCollisionShape(level, floor).isEmpty()
                && isFreeAndDry(level, feet) && isFreeAndDry(level, feet.above());
    }

    private static boolean isFreeAndDry(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
    }

    /**
     * Moves a villager or a unit on a high place with no walk out down to its landing (see {@link Pits#landing}). The
     * landing is in a free column next to a position of the walk of the villager, a few blocks from it: the move goes
     * through no block. The villager takes no fall damage, and it stops at the landing. A villager in a bed, in the
     * air or on a mount does not move.
     *
     * @param level  the level
     * @param mob    the villager or the unit
     * @param toward the target that sorts the landings at the same distance: the bed or the heart
     * @return true if the villager moves to a landing
     */
    public static boolean stepDown(ServerLevel level, PathfinderMob mob, BlockPos toward) {
        if (mob.isSleeping() || !mob.onGround() || mob.isPassenger()) {
            return false;
        }
        Optional<BlockPos> landing = Pits.feet(level, mob.getBoundingBox())
                .flatMap(feet -> Pits.landing(level, feet, toward));
        if (landing.isEmpty()) {
            return false;
        }
        BlockPos to = landing.get();
        FolkholdWorld.LOGGER.debug("{} {} at {} has no walk out of its place: it drops to {}",
                mob.getType().getDescription().getString(), mob.getUUID(), mob.blockPosition().toShortString(),
                to.toShortString());
        mob.getNavigation().stop();
        mob.teleportTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5);
        mob.resetFallDistance();
        mob.setDeltaMovement(Vec3.ZERO);
        return true;
    }

    /**
     * The path types of a vanilla villager. A closed fence gate of a gate of the village is a closed wooden door. In a
     * search of a stage along the band, a fence gate of a gate of the village is a wall. A position in a zone of the
     * wall is a neighbor only of a position in a zone on the same level or above it. A position on a palisade column
     * is a neighbor only of a position on a column.
     */
    private static final class Evaluator extends WalkNodeEvaluator {
        private WallZones zones = WallZones.NONE;
        /** The fence gates that the villager can open (see {@link #gatesOf}). */
        private LongSet gates = LongSets.EMPTY_SET;
        /** True for a villager of a faction village: the rules of the pits and of the edges apply. */
        private boolean folk;
        /** True in a search of the band (see {@link #bandPath}): the gates of the village are closed walls. */
        private boolean closedGates;
        /**
         * True in the searches over the tops from an enclosed place (see {@link #overWallTops}): a path can step over
         * the top of a wall, a fence or a closed fence gate.
         */
        private boolean wallTopSteps;
        /**
         * True in the search around a drop (see {@link #searchAroundTraps}): no fall of {@value #FALL} blocks or more.
         */
        private boolean noFalls;
        /** The pits of this search (see {@link Pits#isPit}), by position. */
        private final Long2BooleanMap pits = new Long2BooleanOpenHashMap();
        /** The node of the search that gets its neighbors, or null. */
        @Nullable
        private Node expanded;

        @Override
        public void prepare(PathNavigationRegion region, Mob mob) {
            super.prepare(region, mob);
            zones = mob instanceof Villager villager ? zonesOf(villager) : WallZones.NONE;
            folk = mob instanceof Villager villager && VillageFolk.isVillageFolk(villager);
            gates = mob instanceof Villager villager ? gatesOf(villager) : LongSets.EMPTY_SET;
        }

        @Override
        public void done() {
            super.done();
            zones = WallZones.NONE;
            folk = false;
            gates = LongSets.EMPTY_SET;
            pits.clear();
            expanded = null;
        }

        /**
         * The start node of a path is a cell under the box of the mob. When the cell of the mob is not a start, the
         * vanilla start is the first corner of the box that is a start. A side of the box can touch a block, for
         * example a barrel. Then the corner on this side is in the cell of the block next to the box. This cell can
         * be across a corner of 2 blocks, for example a fence post and a barrel. The mob cannot walk to it, and it
         * stays in the corner. This rule makes the box smaller by a very small margin, and takes the first corner of
         * this box that is a start. A villager of a faction village on a low block, for example a flower pot, starts
         * on the top of this block (see {@link #isOnLowBlock}).
         */
        @Override
        public Node getStart() {
            BlockPos above = mob.blockPosition().above();
            if (folk && isOnLowBlock() && canStartAt(above)) {
                return getStartNode(above);
            }
            Node start = super.getStart();
            AABB box = mob.getBoundingBox().deflate(BOX_MARGIN, 0.0, BOX_MARGIN);
            if (isUnder(box, start.x, start.z)) {
                return start;
            }
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (double x : new double[] {box.minX, box.maxX}) {
                for (double z : new double[] {box.minZ, box.maxZ}) {
                    pos.set(Mth.floor(x), start.y, Mth.floor(z));
                    if (canStartAt(pos)) {
                        return getStartNode(pos);
                    }
                }
            }
            return start;
        }

        /**
         * True if the mob stands on a block in its own cell that is not a start, for example a flower pot or a bed.
         * The paths of other mobs onto this block end at the cell above it. With a vanilla start in a cell next to the
         * block, the first step has no check of the room for the head of the villager.
         */
        private boolean isOnLowBlock() {
            BlockPos feet = mob.blockPosition();
            CollisionGetter level = currentContext.level();
            VoxelShape shape = level.getBlockState(feet).getCollisionShape(level, feet);
            return mob.onGround() && !shape.isEmpty()
                    && Math.abs(feet.getY() + shape.max(Direction.Axis.Y) - mob.getY()) < LOW_BLOCK_MARGIN
                    && !canStartAt(feet);
        }

        private static boolean isUnder(AABB box, int x, int z) {
            return x >= Mth.floor(box.minX) && x <= Mth.floor(box.maxX) && z >= Mth.floor(box.minZ)
                    && z <= Mth.floor(box.maxZ);
        }

        /**
         * The path type of a block in the box of the villager. A closed fence gate of a gate of the village is a
         * closed wooden door. For a villager of a faction village, a closed trapdoor on the top half of a block is a
         * fence: the villager does not walk under it, and does not jump onto it. The type of the block under the feet
         * comes from the vanilla rules (see {@link WalkNodeEvaluator#getPathTypeStatic}), so a trapdoor floor keeps
         * the vanilla rule.
         */
        @Override
        public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            if (folk) {
                BlockState state = context.getBlockState(new BlockPos(x, y, z));
                if (state.getBlock() instanceof TrapDoorBlock && !state.getValue(TrapDoorBlock.OPEN)
                        && state.getValue(TrapDoorBlock.HALF) == Half.TOP) {
                    return PathType.FENCE;
                }
            }
            if (!gates.isEmpty() && gates.contains(BlockPos.asLong(x, y, z))) {
                if (closedGates) {
                    return PathType.BLOCKED;
                }
                BlockState state = context.getBlockState(new BlockPos(x, y, z));
                if (UnitNavigation.isClosedGate(state)) {
                    return PathType.DOOR_WOOD_CLOSED;
                }
            }
            return super.getPathType(context, x, y, z);
        }

        @Override
        public int getNeighbors(Node[] outputArray, Node node) {
            expanded = node;
            try {
                return super.getNeighbors(outputArray, node);
            } finally {
                expanded = null;
            }
        }

        @Override
        @Nullable
        protected Node findAcceptedNode(int x, int y, int z, int verticalDeltaLimit, double nodeFloorLevel,
                Direction direction, PathType pathType) {
            Node node = super.findAcceptedNode(x, y, z, verticalDeltaLimit, nodeFloorLevel, direction, pathType);
            if (node != null && folk && node.type == PathType.WALKABLE && (!fits(node) || !hasJumpRoom(node)
                    || !hasStepRoom(node))) {
                return null;
            }
            if (node != null && folk && crossesOpenTrapdoor(node)) {
                return null;
            }
            if (node != null && folk && entersLowWater(node)) {
                return null;
            }
            if (node != null && folk) {
                node = isOnWallTop(node) ? wallTopStep(node) : withDrops(node);
            }
            if (node != null && folk && isClimbOutOfShallowWater(node)) {
                return null;
            }
            if (node == null || zones.isEmpty()) {
                return node;
            }
            boolean column = zones.onColumn(node.x, node.y, node.z);
            if (!column && !zones.inTower(node.x, node.y, node.z)) {
                return node;
            }
            Node from = expanded;
            if (from == null || node.y > from.y) {
                return null;
            }
            boolean fromColumn = zones.onColumn(from.x, from.y, from.z);
            return fromColumn || (!column && zones.inTower(from.x, from.y, from.z)) ? node : null;
        }

        /**
         * True if a node is a step up out of shallow water that the villager cannot do (see {@link #SHALLOW_MIN} and
         * {@link #SHALLOW_MAX}): from a node in such water to a node with a floor above the bottom of the water. A
         * villager that floats in such water does not touch the bottom, so it does not step up. The climb out of water
         * needs the box of the villager out of the water, and it does not float so high. A walk on the same level, to
         * dry ground or to shallower water, stays possible.
         */
        private boolean isClimbOutOfShallowWater(Node node) {
            Node from = expanded;
            if (from == null || node.y <= from.y) {
                return false;
            }
            BlockPos pos = new BlockPos(from.x, from.y, from.z);
            FluidState fluid = currentContext.getBlockState(pos).getFluidState();
            if (!fluid.is(FluidTags.WATER)) {
                return false;
            }
            float height = fluid.getHeight(currentContext.level(), pos);
            return height > SHALLOW_MIN && height < SHALLOW_MAX
                    && getFloorLevel(new BlockPos(node.x, node.y, node.z)) > from.y;
        }

        /**
         * True if the villager fits at a walkable node: its box, on its feet in the middle of the node, touches no
         * block. The feet stand on the top of the block below, or on the top of a thin block at the node (a carpet).
         * The vanilla rules check the free height only at the start of a jump, and the floor level does not count a
         * carpet. Thus the vanilla path finder gives a node on a carpet under a ceiling 2 blocks above the floor, and
         * the villager stays in front of it: a villager is 1.95 blocks high, and the free height is 1.94 blocks.
         */
        private boolean fits(Node node) {
            CollisionGetter level = currentContext.level();
            BlockPos pos = new BlockPos(node.x, node.y, node.z);
            double feet = getFloorLevel(pos);
            VoxelShape own = level.getBlockState(pos).getCollisionShape(level, pos);
            if (!own.isEmpty() && own.max(Direction.Axis.Y) <= 1.0) {
                feet = Math.max(feet, pos.getY() + own.max(Direction.Axis.Y));
            }
            double half = mob.getBbWidth() / 2.0;
            return level.noCollision(new AABB(node.x + 0.5 - half, feet + COLLISION_MARGIN, node.z + 0.5 - half,
                    node.x + 0.5 + half, feet + mob.getBbHeight() - COLLISION_MARGIN, node.z + 0.5 + half));
        }

        /**
         * True if the villager has room for the jump to a node. A step up of more than the step height of the villager
         * is a jump. At the top of the jump, the box of the villager is at the floor of the node. The vanilla move
         * control does not follow a diagonal line: the villager can slide along the block of the step into a cell next
         * to its start. Thus the check uses one box at the floor of the node over the start node and the node. For a
         * diagonal jump, this box also covers the 2 cells next to them. The box must touch no block. The vanilla rules
         * check the free height of a jump over one cell only: for a diagonal jump, one of the 2 cells next to the
         * start.
         */
        private boolean hasJumpRoom(Node node) {
            Node from = expanded;
            if (from == null || node.y <= from.y) {
                return true;
            }
            double floor = getFloorLevel(new BlockPos(node.x, node.y, node.z));
            if (floor - getFloorLevel(new BlockPos(from.x, from.y, from.z)) <= mob.maxUpStep()) {
                return true;
            }
            double half = mob.getBbWidth() / 2.0;
            return currentContext.level().noCollision(new AABB(Math.min(from.x, node.x) + 0.5 - half,
                    floor + COLLISION_MARGIN, Math.min(from.z, node.z) + 0.5 - half,
                    Math.max(from.x, node.x) + 0.5 + half, floor + mob.getBbHeight() - COLLISION_MARGIN,
                    Math.max(from.z, node.z) + 0.5 + half));
        }

        /**
         * True if the villager has room for a step between 2 floors of different heights. The villager goes over the
         * side between the 2 nodes at the height of the higher floor. Thus its box at this height, over the 2 nodes,
         * must touch no block. For example, a villager on a flower pot is 0.375 blocks higher than the floor: its head
         * touches a block that is 2 blocks above the floor next to the pot, and the villager stays on the pot. A stair
         * has 2 heights in its cell: this rule does not apply to it. A jump has its own rule (see
         * {@link #hasJumpRoom}). The first step starts at the feet of the villager: on a block of 1.5 blocks, for
         * example a brazier, the floor of the start node is lower than the top of the block.
         */
        private boolean hasStepRoom(Node node) {
            Node from = expanded;
            if (from == null || isOnStair(from) || isOnStair(node)) {
                return true;
            }
            double start = from.cameFrom == null && mob.onGround() ? mob.getY()
                    : getFloorLevel(new BlockPos(from.x, from.y, from.z));
            double end = getFloorLevel(new BlockPos(node.x, node.y, node.z));
            if (start == end || end - start > mob.maxUpStep()) {
                return true;
            }
            double floor = Math.max(start, end);
            double half = mob.getBbWidth() / 2.0;
            return currentContext.level().noCollision(new AABB(Math.min(from.x, node.x) + 0.5 - half,
                    floor + COLLISION_MARGIN, Math.min(from.z, node.z) + 0.5 - half,
                    Math.max(from.x, node.x) + 0.5 + half, floor + mob.getBbHeight() - COLLISION_MARGIN,
                    Math.max(from.z, node.z) + 0.5 + half));
        }

        /** True if a node is in the cell of a stair or on a stair. */
        private boolean isOnStair(Node node) {
            BlockPos pos = new BlockPos(node.x, node.y, node.z);
            return currentContext.getBlockState(pos).getBlock() instanceof StairBlock
                    || currentContext.getBlockState(pos.below()).getBlock() instanceof StairBlock;
        }

        /**
         * True if the plate of an open trapdoor is between the start node and a node. An open trapdoor stands on one
         * side of its block, for example a shutter in the front of a stall. For the vanilla path finder, a trapdoor is
         * always free: the path goes through the plate, and the villager stays in front of it. The check reads the
         * blocks at the feet and at the head of the villager, at the higher of the 2 nodes.
         */
        private boolean crossesOpenTrapdoor(Node node) {
            Node from = expanded;
            if (from == null) {
                return false;
            }
            int dx = node.x - from.x;
            int dz = node.z - from.z;
            int feet = Math.max(from.y, node.y);
            for (int y = feet; y <= feet + 1; y++) {
                if (hasPlateToward(new BlockPos(from.x, y, from.z), dx, dz)
                        || hasPlateToward(new BlockPos(node.x, y, node.z), -dx, -dz)) {
                    return true;
                }
            }
            return false;
        }

        /**
         * True if a node is a step into low water (see {@link #isLowWater}) from a place that is not in low water. A
         * villager that floats is higher than a villager that stands: its head touches the side of the ceiling, and it
         * stays in front of it. A step in low water from low water, and a step out of low water, stay possible.
         */
        private boolean entersLowWater(Node node) {
            Node from = expanded;
            return from != null && isLowWater(node) && !isLowWater(from);
        }

        /**
         * True if a node is in water with a ceiling 2 blocks above the node, for example the steps of a pier. A
         * villager in such water floats, and it has no room for its head.
         */
        private boolean isLowWater(Node node) {
            CollisionGetter level = currentContext.level();
            BlockPos pos = new BlockPos(node.x, node.y, node.z);
            FluidState fluid = currentContext.getBlockState(pos).getFluidState();
            if (!fluid.is(FluidTags.WATER) || fluid.getHeight(level, pos) < mob.getFluidJumpThreshold()) {
                return false;
            }
            double half = mob.getBbWidth() / 2.0;
            return !level.noCollision(new AABB(node.x + 0.5 - half, node.y + 2.0 + COLLISION_MARGIN,
                    node.z + 0.5 - half, node.x + 0.5 + half, node.y + mob.getFluidJumpThreshold() + mob.getBbHeight(),
                    node.z + 0.5 + half));
        }

        /** True if a block is an open trapdoor with its plate on the side of a horizontal move out of the block. */
        private boolean hasPlateToward(BlockPos pos, int dx, int dz) {
            BlockState state = currentContext.getBlockState(pos);
            if (!(state.getBlock() instanceof TrapDoorBlock) || !state.getValue(TrapDoorBlock.OPEN)) {
                return false;
            }
            Direction plate = state.getValue(TrapDoorBlock.FACING).getOpposite();
            return plate.getStepX() * dx + plate.getStepZ() * dz > 0;
        }

        /**
         * True if a node stands on the top of a wall, a fence or a closed fence gate: the top is 1.5 blocks high. A
         * villager on such a top can stand still: the vanilla move control does not get it off the narrow top.
         */
        private boolean isOnWallTop(Node node) {
            return isWallTop(currentContext.getBlockState(new BlockPos(node.x, node.y - 1, node.z)));
        }

        /**
         * A node on the top of a wall, a fence or a closed fence gate: no node, or in a search over the tops (see
         * {@link #wallTopSteps}) a node that costs {@value #WALL_TOP_COST} blocks of walk more. The path does
         * not end on such a node (see {@link #offWallTop}).
         */
        @Nullable
        private Node wallTopStep(Node node) {
            if (!wallTopSteps) {
                return null;
            }
            node.costMalus = Math.max(node.costMalus, WALL_TOP_COST);
            return node;
        }

        /**
         * The rules of the drops for a node of a villager of a faction village: a fall of {@value #FALL} blocks or
         * more into a pit gives no node, and a node at the edge of a drop costs {@value #EDGE_COST} blocks of walk
         * more. A fall in a pit where the search starts stays possible. The search around a drop has no fall (see
         * {@link #searchAroundTraps}).
         */
        @Nullable
        private Node withDrops(Node node) {
            Node from = expanded;
            if (from != null && from.y - node.y >= FALL
                    && (noFalls || (isPit(node.x, node.y, node.z) && !isPit(from.x, from.y, from.z)))) {
                return null;
            }
            if (node.costMalus >= 0.0F && Pits.isEdge(currentContext.level(), new BlockPos(node.x, node.y, node.z))) {
                node.costMalus = Math.max(node.costMalus, EDGE_COST);
            }
            return node;
        }

        private boolean isPit(int x, int y, int z) {
            BlockPos pos = new BlockPos(x, y, z);
            return pits.computeIfAbsent(pos.asLong(), key -> Pits.isPit(currentContext.level(), pos));
        }
    }
}
