package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.village.FolkNavigation;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * In-game test of the walks of the villagers of a faction village near a low wall (see {@link FolkNavigation}). A
 * cobblestone wall is 1.5 blocks high. A villager on a block of 1 block, for example a cauldron, can step up onto the
 * top of the wall.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class WallTopPathGameTests {
    /** The row of the cobblestone wall across the arena. */
    private static final int WALL_Z = 8;
    /** The gap in the wall: the walk around the wall goes through it. */
    private static final int GAP_X = 14;
    /** The cauldron next to the wall, on the side of the start. */
    private static final BlockPos CAULDRON = new BlockPos(5, 1, WALL_Z - 1);
    /** The start of the villager. */
    private static final BlockPos START = new BlockPos(5, 1, 4);
    /** The target on the other side of the wall. */
    private static final BlockPos TARGET = new BlockPos(5, 1, 12);
    /** The lowest X and the lowest Z of the stone walls of the closed yard. */
    private static final int YARD_MIN = 1;
    /** The highest X of the stone walls of the closed yard. */
    private static final int YARD_MAX = 10;
    /** The height of the top of a cobblestone wall above the bottom of its block, in blocks. */
    private static final double WALL_TOP = 1.5;
    /** The flower pot at the front of a dye works. */
    private static final BlockPos POT = new BlockPos(5, 1, 6);
    private static final Identifier BRAZIER = Identifier.fromNamespaceAndPath("folkhold_blocks", "brazier");
    /** The height of the top of a flower pot above the floor, in blocks. */
    private static final double POT_TOP = 0.375;
    /** The time of the walk to the target, in ticks. */
    private static final int WALK_TICKS = 400;
    /** The speed of the walk, as a multiple of the speed of the villager. */
    private static final double SPEED = 0.6;
    /** The villager is at the target at this distance or nearer, in blocks. */
    private static final double AT_TARGET = 1.5;

    private WallTopPathGameTests() {
    }

    /**
     * A cobblestone wall goes across the arena, with a gap at one end. A water cauldron stands next to the wall. The
     * target of a villager of a faction village is on the other side of the wall. The path over the cauldron and the
     * top of the wall is short. The walk through the gap is about 25 blocks. The path of the villager must not stand
     * on the top of the wall: it goes through the gap. The villager walks to the target.
     */
    @GameTest(template = "arena", timeoutTicks = WALK_TICKS, batch = "wall_top_path")
    public static void villagerDoesNotWalkOnTheTopOfALowWall(GameTestHelper helper) {
        scene(helper);
        Villager villager = villager(helper, START);
        long added = helper.getLevel().getGameTime();
        BlockPos target = helper.absolutePos(TARGET);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(villager.onGround(), "The villager must stand on the floor"))
                .thenExecute(() -> {
                    Path path = villager.getNavigation().createPath(target, 0);
                    helper.assertTrue(path != null && path.canReach(), "The villager must find a path to the "
                            + "target: " + describe(path));
                    List<BlockPos> onWall = onWallTop(helper, path);
                    helper.assertTrue(onWall.isEmpty(), "No node of the path must stand on the top of the wall: "
                            + onWall + " in " + describe(path));
                    villager.getNavigation().moveTo(path, SPEED);
                })
                .thenWaitUntil(() -> {
                    TestSupport.assertTicks(helper, villager, added);
                    helper.assertTrue(villager.position().closerThan(Vec3.atBottomCenterOf(target), AT_TARGET),
                            "The villager must walk through the gap to the target: " + villager.position());
                })
                .thenSucceed();
    }

    /**
     * A villager of a faction village stands on the top of the wall, next to the cauldron. It walks down and to the
     * target on the other side of the wall. Its path does not go along the top of the wall.
     */
    @GameTest(template = "arena", timeoutTicks = WALK_TICKS, batch = "wall_top_path")
    public static void villagerOnTheTopOfALowWallWalksDown(GameTestHelper helper) {
        scene(helper);
        // The villager appears on the top of the wall: 1.5 blocks above the block of the wall.
        Villager villager = villager(helper, Vec3.atBottomCenterOf(CAULDRON.south()).add(0.0, WALL_TOP, 0.0));
        long added = helper.getLevel().getGameTime();
        BlockPos target = helper.absolutePos(TARGET);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(villager.onGround(), "The villager must land on the wall"))
                .thenExecute(() -> {
                    Path path = villager.getNavigation().createPath(target, 0);
                    helper.assertTrue(path != null && path.canReach(), "The villager on the wall must find a path "
                            + "to the target: " + describe(path));
                    List<BlockPos> onWall = onWallTop(helper, path);
                    onWall.remove(villager.blockPosition());
                    helper.assertTrue(onWall.isEmpty(), "No node of the path after the start must stand on the top "
                            + "of the wall: " + onWall + " in " + describe(path));
                    villager.getNavigation().moveTo(path, SPEED);
                })
                .thenWaitUntil(() -> {
                    TestSupport.assertTicks(helper, villager, added);
                    helper.assertTrue(villager.position().closerThan(Vec3.atBottomCenterOf(target), AT_TARGET),
                            "The villager must walk down from the wall to the target: " + villager.position());
                })
                .thenSucceed();
    }

    /**
     * A villager of a faction village is in a closed yard: stone walls on 3 sides, and a cobblestone wall with no gap
     * on the fourth side. A water cauldron stands next to the cobblestone wall, in the yard. The only way out is over
     * the cauldron and the top of the wall. The target is on the other side of the wall. The search with no step on a
     * top gives no complete path. Thus the path steps over the top of the wall, and does not end on it. The villager
     * walks to the target.
     */
    @GameTest(template = "arena", timeoutTicks = WALK_TICKS, batch = "wall_top_path")
    public static void villagerInAClosedYardStepsOverTheTopOfALowWall(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        for (int y = 1; y <= 3; y++) {
            for (int z = YARD_MIN; z <= WALL_Z; z++) {
                helper.setBlock(new BlockPos(YARD_MIN, y, z), Blocks.STONE_BRICKS);
                helper.setBlock(new BlockPos(YARD_MAX, y, z), Blocks.STONE_BRICKS);
            }
            for (int x = YARD_MIN; x <= YARD_MAX; x++) {
                helper.setBlock(new BlockPos(x, y, YARD_MIN), Blocks.STONE_BRICKS);
            }
        }
        for (int x = YARD_MIN + 1; x < YARD_MAX; x++) {
            helper.setBlock(new BlockPos(x, 1, WALL_Z), Blocks.COBBLESTONE_WALL);
        }
        helper.setBlock(CAULDRON, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        Villager villager = villager(helper, START);
        long added = helper.getLevel().getGameTime();
        BlockPos target = helper.absolutePos(TARGET);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(villager.onGround(), "The villager must stand on the floor"))
                .thenExecute(() -> {
                    Path path = villager.getNavigation().createPath(target, 0);
                    helper.assertTrue(path != null && path.canReach(), "The villager in the closed yard must find a "
                            + "path to the target over the wall: " + describe(path));
                    List<BlockPos> onWall = onWallTop(helper, path);
                    helper.assertFalse(onWall.contains(path.getEndNode().asBlockPos()), "The path must not end on "
                            + "the top of the wall: " + describe(path));
                    villager.getNavigation().moveTo(path, SPEED);
                })
                .thenWaitUntil(() -> {
                    TestSupport.assertTicks(helper, villager, added);
                    helper.assertTrue(villager.position().closerThan(Vec3.atBottomCenterOf(target), AT_TARGET),
                            "The villager must walk out of the yard over the wall to the target: "
                                    + villager.position());
                })
                .thenSucceed();
    }

    /**
     * A villager of a faction village stands on a flower pot, as at the front of a dye works. A second pot, a water
     * cauldron and a log are next to the pot. The fourth side is free, but a cloth hangs 2 blocks above the floor
     * there: the head of the villager on the pot touches the cloth. The villager goes off the pot over the second pot
     * and walks to the target.
     */
    @GameTest(template = "arena", timeoutTicks = WALK_TICKS, batch = "wall_top_path")
    public static void villagerOnAFlowerPotNextToAClothWalksOff(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        helper.setBlock(POT, Blocks.POTTED_DANDELION);
        helper.setBlock(POT.north(), Blocks.POTTED_CORNFLOWER);
        helper.setBlock(POT.east(), Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
        helper.setBlock(POT.west(), Blocks.STRIPPED_DARK_OAK_LOG);
        helper.setBlock(POT.west().above(), Blocks.STRIPPED_DARK_OAK_LOG);
        helper.setBlock(POT.south().above(2), Blocks.BLUE_WOOL);
        // The side of the box of the villager is at the side of the cell with the cloth.
        Villager villager = villager(helper, Vec3.atBottomCenterOf(POT).add(0.0, POT_TOP, 0.2));
        long added = helper.getLevel().getGameTime();
        BlockPos target = helper.absolutePos(TARGET);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(villager.onGround(), "The villager must stand on the pot"))
                .thenWaitUntil(() -> {
                    TestSupport.assertTicks(helper, villager, added);
                    if (villager.getNavigation().isDone()) {
                        villager.getNavigation().moveTo(villager.getNavigation().createPath(target, 0), SPEED);
                    }
                    helper.assertTrue(villager.position().closerThan(Vec3.atBottomCenterOf(target), AT_TARGET),
                            "The villager must walk off the pot to the target: " + villager.position() + ", "
                                    + describe(villager.getNavigation().getPath()));
                })
                .thenSucceed();
    }

    /**
     * A villager of a faction village stands on the top of a brazier on free ground, as on the plaza of a village. The
     * top is 1.5 blocks above the ground. The villager goes down and walks to the target.
     */
    @GameTest(template = "arena", timeoutTicks = WALK_TICKS, batch = "wall_top_path")
    public static void villagerOnABrazierWalksDown(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        helper.setBlock(POT, BuiltInRegistries.BLOCK.getValue(BRAZIER));
        helper.assertTrue(!helper.getBlockState(POT).isAir(), "The test needs the block " + BRAZIER);
        Villager villager = villager(helper, Vec3.atBottomCenterOf(POT).add(0.0, WALL_TOP, 0.0));
        long added = helper.getLevel().getGameTime();
        BlockPos target = helper.absolutePos(TARGET);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(villager.onGround(), "The villager must stand on the brazier"))
                .thenExecute(() -> {
                    Path path = villager.getNavigation().createPath(target, 0);
                    helper.assertTrue(path != null && path.canReach(), "The villager on the brazier must find a path "
                            + "to the target: " + describe(path));
                    villager.getNavigation().moveTo(path, SPEED);
                })
                .thenWaitUntil(() -> {
                    TestSupport.assertTicks(helper, villager, added);
                    helper.assertTrue(villager.position().closerThan(Vec3.atBottomCenterOf(target), AT_TARGET),
                            "The villager must walk from the brazier to the target: " + villager.position());
                })
                .thenSucceed();
    }

    /** The floor, the outer walls of stone, the cobblestone wall with its gap, and the cauldron. */
    private static void scene(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        int last = TestSupport.ARENA_SIZE - 1;
        for (int i = 0; i <= last; i++) {
            for (int y = 1; y <= 3; y++) {
                for (BlockPos pos : List.of(new BlockPos(i, y, 0), new BlockPos(i, y, last), new BlockPos(0, y, i),
                        new BlockPos(last, y, i))) {
                    helper.setBlock(pos, Blocks.STONE_BRICKS);
                }
            }
        }
        for (int x = 1; x < last; x++) {
            if (x != GAP_X) {
                helper.setBlock(new BlockPos(x, 1, WALL_Z), Blocks.COBBLESTONE_WALL);
            }
        }
        helper.setBlock(CAULDRON, Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, 3));
    }

    /** A villager of a faction village with no behaviors of its brain: the test gives its walk. */
    private static Villager villager(GameTestHelper helper, BlockPos pos) {
        return villager(helper, Vec3.atBottomCenterOf(pos));
    }

    /** A villager of a faction village at a position relative to the test, with no behaviors of its brain. */
    private static Villager villager(GameTestHelper helper, Vec3 pos) {
        Villager villager = helper.spawn(EntityType.VILLAGER, pos);
        TestSupport.atTestEnd(helper, villager::discard);
        villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, helper.absolutePos(BlockPos.ZERO).asLong());
        villager.getBrain().removeAllBehaviors();
        FolkNavigation.equip(villager);
        return villager;
    }

    /** The nodes of a path that stand on the top of a wall or a fence. */
    private static List<BlockPos> onWallTop(GameTestHelper helper, Path path) {
        List<BlockPos> nodes = new ArrayList<>();
        for (int i = 0; i < path.getNodeCount(); i++) {
            BlockPos node = path.getNode(i).asBlockPos();
            if (helper.getLevel().getBlockState(node.below()).is(BlockTags.WALLS)
                    || helper.getLevel().getBlockState(node.below()).is(BlockTags.FENCES)) {
                nodes.add(node);
            }
        }
        return nodes;
    }

    private static String describe(@Nullable Path path) {
        if (path == null) {
            return "no path";
        }
        List<String> nodes = new ArrayList<>();
        for (int i = 0; i < path.getNodeCount(); i++) {
            nodes.add(path.getNode(i).asBlockPos().toShortString());
        }
        return "reach " + path.canReach() + ", nodes " + nodes;
    }
}
