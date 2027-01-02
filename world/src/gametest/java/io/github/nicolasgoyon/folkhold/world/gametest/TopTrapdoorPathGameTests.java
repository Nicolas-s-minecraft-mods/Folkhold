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
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * In-game test of the walks of the villagers of a faction village near closed trapdoors on the top half of a block
 * (see {@link FolkNavigation}). Such a trapdoor at the level of the feet is at the height of the head of a villager.
 * The villager cannot walk under it.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class TopTrapdoorPathGameTests {
    /** The row of the front of the house: a wall with a door at the middle. */
    private static final int FRONT_Z = 8;
    /** The door, in the middle of the front. */
    private static final int DOOR_X = 8;
    /** The row of the counter in front of the house: top trapdoors on the 2 sides of the door. */
    private static final int COUNTER_Z = FRONT_Z - 1;
    /** The start of the villager, in the house. */
    private static final BlockPos START = new BlockPos(DOOR_X, 1, 11);
    /** The target, in front of the house, beside the counter. */
    private static final BlockPos TARGET = new BlockPos(3, 1, COUNTER_Z);
    /** The time of the walk to the target, in ticks. */
    private static final int WALK_TICKS = 300;
    /** The speed of the walk, as a multiple of the speed of the villager. */
    private static final double SPEED = 0.6;
    /** The villager is at the target at this distance or nearer, in blocks. */
    private static final double AT_TARGET = 1.5;

    /** The free opening of the front in the test of the open trapdoors, 4 blocks beside the shutter. */
    private static final int OPENING_X = DOOR_X - 4;
    /** The target in the test of the open trapdoors: in front of the house, on the line of the shutter. */
    private static final BlockPos SHUTTER_TARGET = new BlockPos(DOOR_X, 1, FRONT_Z - 3);

    private TopTrapdoorPathGameTests() {
    }

    /**
     * A house front of stone bricks crosses the arena, with a shutter in the middle: 2 open trapdoors, one on the
     * other, with their plates across the way out. A free opening is 4 blocks beside the shutter. The target of a
     * villager of a faction village in the house is behind the shutter. The path of the villager must not go through
     * the plates: it goes out by the opening, and the villager walks to the target.
     */
    @GameTest(template = "arena", timeoutTicks = WALK_TICKS, batch = "open_trapdoor_path")
    public static void villagerDoesNotWalkThroughAnOpenTrapdoor(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        for (int x = 0; x < TestSupport.ARENA_SIZE; x++) {
            for (int y = 1; y <= 3; y++) {
                helper.setBlock(new BlockPos(x, y, FRONT_Z), Blocks.STONE_BRICKS);
            }
        }
        BlockState shutter = Blocks.DARK_OAK_TRAPDOOR.defaultBlockState()
                .setValue(TrapDoorBlock.FACING, helper.testInfo.getRotation().rotate(Direction.SOUTH))
                .setValue(TrapDoorBlock.OPEN, true);
        for (int y = 1; y <= 2; y++) {
            helper.setBlock(new BlockPos(DOOR_X, y, FRONT_Z), shutter);
            helper.setBlock(new BlockPos(OPENING_X, y, FRONT_Z), Blocks.AIR);
        }
        Villager villager = helper.spawn(EntityType.VILLAGER, START);
        long added = helper.getLevel().getGameTime();
        TestSupport.atTestEnd(helper, villager::discard);
        villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, helper.absolutePos(BlockPos.ZERO).asLong());
        villager.getBrain().removeAllBehaviors();
        FolkNavigation.equip(villager);
        BlockPos target = helper.absolutePos(SHUTTER_TARGET);
        BlockPos plate = helper.absolutePos(new BlockPos(DOOR_X, 1, FRONT_Z));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(villager.onGround(), "The villager must stand on the floor"))
                .thenExecute(() -> {
                    Path path = villager.getNavigation().createPath(target, 0);
                    helper.assertTrue(path != null && path.canReach(), "The villager must find a path to the "
                            + "target: " + describe(path));
                    for (int i = 0; i < path.getNodeCount(); i++) {
                        helper.assertFalse(path.getNode(i).asBlockPos().equals(plate),
                                "The path must not go through the open trapdoor: " + describe(path));
                    }
                    villager.getNavigation().moveTo(path, SPEED);
                })
                .thenWaitUntil(() -> {
                    TestSupport.assertTicks(helper, villager, added);
                    helper.assertTrue(villager.position().closerThan(Vec3.atBottomCenterOf(target), AT_TARGET),
                            "The villager must walk by the opening to the target: " + villager.position());
                })
                .thenSucceed();
    }

    /**
     * A house front of stone bricks crosses the arena, with a door in the middle. In front of the house, a counter of
     * 4 closed top trapdoors stands on the 2 sides of the door, at the level of the feet. The target of a villager of
     * a faction village in the house is beside the counter. The short path goes along the front, under the
     * trapdoors. The path of the villager must not go under a top trapdoor: it goes out from the door first. The
     * villager walks to the target.
     */
    @GameTest(template = "arena", timeoutTicks = WALK_TICKS, batch = "top_trapdoor_path")
    public static void villagerDoesNotWalkUnderATopTrapdoor(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        int last = TestSupport.ARENA_SIZE - 1;
        for (int x = 0; x <= last; x++) {
            for (int y = 1; y <= 3; y++) {
                helper.setBlock(new BlockPos(x, y, FRONT_Z), Blocks.STONE_BRICKS);
            }
        }
        helper.setBlock(new BlockPos(DOOR_X, 1, FRONT_Z), Blocks.AIR);
        helper.setBlock(new BlockPos(DOOR_X, 2, FRONT_Z), Blocks.AIR);
        BlockState trapdoor = Blocks.SPRUCE_TRAPDOOR.defaultBlockState()
                .setValue(TrapDoorBlock.FACING, helper.testInfo.getRotation().rotate(Direction.NORTH))
                .setValue(TrapDoorBlock.HALF, Half.TOP);
        List<BlockPos> counter = List.of(new BlockPos(DOOR_X - 2, 1, COUNTER_Z),
                new BlockPos(DOOR_X - 1, 1, COUNTER_Z), new BlockPos(DOOR_X + 1, 1, COUNTER_Z),
                new BlockPos(DOOR_X + 2, 1, COUNTER_Z));
        for (BlockPos pos : counter) {
            helper.setBlock(pos, trapdoor);
        }
        Villager villager = helper.spawn(EntityType.VILLAGER, START);
        long added = helper.getLevel().getGameTime();
        TestSupport.atTestEnd(helper, villager::discard);
        villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, helper.absolutePos(BlockPos.ZERO).asLong());
        villager.getBrain().removeAllBehaviors();
        FolkNavigation.equip(villager);
        BlockPos target = helper.absolutePos(TARGET);
        List<BlockPos> under = counter.stream().map(helper::absolutePos).toList();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(villager.onGround(), "The villager must stand on the floor"))
                .thenExecute(() -> {
                    Path path = villager.getNavigation().createPath(target, 0);
                    helper.assertTrue(path != null && path.canReach(), "The villager must find a path to the "
                            + "target: " + describe(path));
                    for (int i = 0; i < path.getNodeCount(); i++) {
                        BlockPos node = path.getNode(i).asBlockPos();
                        helper.assertFalse(under.contains(node), "The path must not go under a top trapdoor at "
                                + node.toShortString() + ": " + describe(path));
                    }
                    villager.getNavigation().moveTo(path, SPEED);
                })
                .thenWaitUntil(() -> {
                    TestSupport.assertTicks(helper, villager, added);
                    helper.assertTrue(villager.position().closerThan(Vec3.atBottomCenterOf(target), AT_TARGET),
                            "The villager must walk around the counter to the target: " + villager.position());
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
