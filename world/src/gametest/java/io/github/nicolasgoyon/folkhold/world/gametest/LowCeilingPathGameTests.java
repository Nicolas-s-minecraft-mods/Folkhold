package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.village.FolkNavigation;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the walks of the villagers of a faction village under a low ceiling (see {@link FolkNavigation}).
 *
 * <ul>
 *   <li>A bench, as the bench of the Sunreach weaver house of issue #1506. The bench is a top slab with a carpet on
 *       it. The ceiling is {@value #CEILING_Y} blocks above the floor: on the bench, the free height above the feet is
 *       1.94 blocks, and a villager is 1.95 blocks high.</li>
 *   <li>A jump onto a water cauldron next to a corner under an eave, as in the town of issue #1311.</li>
 * </ul>
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LowCeilingPathGameTests {
    /** The Y of the ceiling: a layer of stone over the arena. The feet of a villager on the floor are at Y 1. */
    private static final int CEILING_Y = 4;
    /** The walls of the corridor: the west wall and the east wall. */
    private static final int WEST_WALL_X = 5;
    private static final int EAST_WALL_X = 10;
    /** The corridor goes from this Z to {@link #CORRIDOR_MAX_Z}. */
    private static final int CORRIDOR_MIN_Z = 3;
    private static final int CORRIDOR_MAX_Z = 13;
    /** The row of the bench. The bench fills the corridor from the west wall, except the east column. */
    private static final int BENCH_Z = 8;
    private static final int BENCH_MIN_X = WEST_WALL_X + 1;
    private static final int BENCH_MAX_X = EAST_WALL_X - 2;
    /** The start of the villager, on one side of the bench. */
    private static final BlockPos START = new BlockPos(BENCH_MIN_X, 1, BENCH_Z - 2);
    /** The target, on the other side of the bench. */
    private static final BlockPos TARGET = new BlockPos(BENCH_MIN_X, 1, BENCH_Z + 2);
    /** The time of the walk to the target, in ticks. */
    private static final int WALK_TICKS = 300;
    /** The speed of the walk, as a multiple of the speed of the villager. */
    private static final double SPEED = 0.6;
    /** The villager is at the target at this distance or nearer, in blocks. */
    private static final double AT_TARGET = 1.5;

    /** The corner under the eave: the start of the villager in the test of the cauldron. */
    private static final BlockPos CORNER = new BlockPos(5, 1, 5);
    /** The water cauldron, east of the corner. */
    private static final BlockPos CAULDRON = CORNER.east();
    /** The position south of the corner: a diagonal jump from it onto the cauldron goes past the corner. */
    private static final BlockPos SOUTH_OF_CORNER = CORNER.south();
    /** The target of the test of the cauldron, north-east of the cauldron. */
    private static final BlockPos CAULDRON_TARGET = new BlockPos(9, 1, 2);

    private LowCeilingPathGameTests() {
    }

    /**
     * A corner of 1 block, as the corner of a garden of the town of issue #1311: a fence on the west, a wall on the
     * north, a water cauldron on the east. An eave (a top slab) is above the corner, 2.5 blocks above the floor. The
     * target of a villager of a faction village is north-east of the cauldron. The short path goes from the position
     * south of the corner diagonally onto the cauldron. On this jump, the villager slides into the corner along the
     * cauldron, and the eave stops the jump. The path must not have this jump, and the villager walks from the corner
     * to the target.
     */
    @GameTest(template = "arena", timeoutTicks = WALK_TICKS, batch = "low_ceiling_path_cauldron")
    public static void villagerDoesNotJumpOntoACauldronUnderAnEave(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        helper.setBlock(CORNER.west(), Blocks.OAK_FENCE);
        helper.setBlock(CORNER.west().above(), Blocks.OAK_FENCE);
        helper.setBlock(CORNER.north(), Blocks.STONE_BRICKS);
        helper.setBlock(CORNER.north().above(), Blocks.STONE_BRICKS);
        helper.setBlock(CAULDRON, Blocks.WATER_CAULDRON);
        helper.setBlock(CORNER.above(2), Blocks.DARK_OAK_SLAB.defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.TOP));
        Villager villager = helper.spawn(EntityType.VILLAGER, CORNER);
        long added = helper.getLevel().getGameTime();
        TestSupport.atTestEnd(helper, villager::discard);
        villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, helper.absolutePos(BlockPos.ZERO).asLong());
        villager.getBrain().removeAllBehaviors();
        FolkNavigation.equip(villager);
        BlockPos target = helper.absolutePos(CAULDRON_TARGET);
        BlockPos south = helper.absolutePos(SOUTH_OF_CORNER);
        BlockPos onCauldron = helper.absolutePos(CAULDRON.above());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(villager.onGround(), "The villager must stand on the floor"))
                .thenExecute(() -> {
                    Path path = villager.getNavigation().createPath(target, 0);
                    helper.assertTrue(path != null && path.canReach(), "The villager must find a path to the "
                            + "target: " + describe(path));
                    for (int i = 1; i < path.getNodeCount(); i++) {
                        boolean jump = path.getNode(i - 1).asBlockPos().equals(south)
                                && path.getNode(i).asBlockPos().equals(onCauldron);
                        helper.assertFalse(jump, "The path must not jump diagonally onto the cauldron past the "
                                + "corner under the eave: " + describe(path));
                    }
                    villager.getNavigation().moveTo(path, SPEED);
                })
                .thenWaitUntil(() -> {
                    TestSupport.assertTicks(helper, villager, added);
                    helper.assertTrue(villager.position().closerThan(Vec3.atBottomCenterOf(target), AT_TARGET),
                            "The villager must walk from the corner to the target: " + villager.position());
                })
                .thenSucceed();
    }

    /**
     * A corridor crosses the arena under a ceiling. A bench fills the corridor, except a free column at its east side.
     * The target of a villager of a faction village is on the other side of the bench. The short path goes over the
     * bench, where the villager does not fit. The path of the villager must not have a node on the bench: it goes
     * around the bench by the free column. The villager walks to the target.
     */
    @GameTest(template = "arena", timeoutTicks = WALK_TICKS, batch = "low_ceiling_path")
    public static void villagerDoesNotWalkOverABenchUnderALowCeiling(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        int last = TestSupport.ARENA_SIZE - 1;
        for (int x = 0; x <= last; x++) {
            for (int z = 0; z <= last; z++) {
                helper.setBlock(new BlockPos(x, CEILING_Y, z), Blocks.STONE);
            }
        }
        for (int z = CORRIDOR_MIN_Z; z <= CORRIDOR_MAX_Z; z++) {
            for (int y = 1; y < CEILING_Y; y++) {
                helper.setBlock(new BlockPos(WEST_WALL_X, y, z), Blocks.STONE_BRICKS);
                helper.setBlock(new BlockPos(EAST_WALL_X, y, z), Blocks.STONE_BRICKS);
            }
        }
        List<BlockPos> bench = new ArrayList<>();
        for (int x = BENCH_MIN_X; x <= BENCH_MAX_X; x++) {
            helper.setBlock(new BlockPos(x, 1, BENCH_Z), Blocks.ACACIA_SLAB.defaultBlockState()
                    .setValue(SlabBlock.TYPE, SlabType.TOP));
            helper.setBlock(new BlockPos(x, 2, BENCH_Z), Blocks.WHITE_CARPET);
            bench.add(helper.absolutePos(new BlockPos(x, 2, BENCH_Z)));
        }
        Villager villager = helper.spawn(EntityType.VILLAGER, START);
        long added = helper.getLevel().getGameTime();
        TestSupport.atTestEnd(helper, villager::discard);
        villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, helper.absolutePos(BlockPos.ZERO).asLong());
        villager.getBrain().removeAllBehaviors();
        FolkNavigation.equip(villager);
        BlockPos target = helper.absolutePos(TARGET);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(villager.onGround(), "The villager must stand on the floor"))
                .thenExecute(() -> {
                    Path path = villager.getNavigation().createPath(target, 0);
                    helper.assertTrue(path != null && path.canReach(), "The villager must find a path to the "
                            + "target: " + describe(path));
                    for (int i = 0; i < path.getNodeCount(); i++) {
                        BlockPos node = path.getNode(i).asBlockPos();
                        helper.assertFalse(bench.contains(node), "The path must not go over the bench at "
                                + node.toShortString() + ": " + describe(path));
                    }
                    villager.getNavigation().moveTo(path, SPEED);
                })
                .thenWaitUntil(() -> {
                    TestSupport.assertTicks(helper, villager, added);
                    helper.assertTrue(villager.position().closerThan(Vec3.atBottomCenterOf(target), AT_TARGET),
                            "The villager must walk around the bench to the target: " + villager.position());
                })
                .thenSucceed();
    }

    private static String describe(@Nullable Path path) {
        if (path == null) {
            return "no path";
        }
        List<String> nodes = new ArrayList<>();
        for (int i = 0; i < path.getNodeCount(); i++) {
            nodes.add(path.getNode(i).asBlockPos().toShortString() + " " + path.getNode(i).type);
        }
        return "reach " + path.canReach() + ", nodes " + nodes;
    }
}
