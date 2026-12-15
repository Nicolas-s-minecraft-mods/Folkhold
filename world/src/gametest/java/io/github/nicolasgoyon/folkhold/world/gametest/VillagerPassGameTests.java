package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.village.FolkNavigation;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game test of 2 villagers of a faction village that meet head-on (see {@link FolkNavigation}), as in the town of
 * issue #1549.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class VillagerPassGameTests {
    /** The start of the first villager, and the target of the second villager. */
    private static final BlockPos NORTH = new BlockPos(8, 1, 2);
    /** The start of the second villager, and the target of the first villager. */
    private static final BlockPos SOUTH = new BlockPos(8, 1, 13);
    /** The time of the walks, in ticks. */
    private static final int WALK_TICKS = 300;
    /** The speed of the walks, as a multiple of the speed of the villagers. */
    private static final double SPEED = 0.6;
    /** A villager is at its target at this distance or nearer, in blocks. */
    private static final double AT_TARGET = 1.5;

    private VillagerPassGameTests() {
    }

    /**
     * Two villagers of a faction village stand on one line on open ground. The target of each villager is the start
     * of the other villager. Their paths go along the same line, in opposite directions. Each villager must get past
     * the other and walk to its target.
     */
    @GameTest(template = "arena", timeoutTicks = WALK_TICKS, batch = "villager_pass")
    public static void villagersThatMeetHeadOnPassEachOther(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        for (int z = 0; z < TestSupport.ARENA_SIZE; z++) {
            helper.setBlock(new BlockPos(NORTH.getX() + 1, 1, z), net.minecraft.world.level.block.Blocks.OAK_FENCE);
        }
        Villager first = villager(helper, NORTH);
        Villager second = villager(helper, SOUTH);
        long added = helper.getLevel().getGameTime();
        BlockPos firstTarget = helper.absolutePos(SOUTH);
        BlockPos secondTarget = helper.absolutePos(NORTH);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(first.onGround() && second.onGround(),
                        "The villagers must stand on the floor"))
                .thenExecute(() -> {
                    walk(helper, first, firstTarget);
                    walk(helper, second, secondTarget);
                    helper.onEachTick(() -> FolkholdWorld.LOGGER.info(String.format(java.util.Locale.ROOT,
                            "UTDBG pass t%d A %.3f %.3f yrot %.1f B %.3f %.3f yrot %.1f", helper.getTick(),
                            first.getX() - helper.absolutePos(BlockPos.ZERO).getX(),
                            first.getZ() - helper.absolutePos(BlockPos.ZERO).getZ(), first.getYRot(),
                            second.getX() - helper.absolutePos(BlockPos.ZERO).getX(),
                            second.getZ() - helper.absolutePos(BlockPos.ZERO).getZ(), second.getYRot())));
                })
                .thenWaitUntil(() -> {
                    TestSupport.assertTicks(helper, first, added);
                    TestSupport.assertTicks(helper, second, added);
                    helper.assertTrue(first.position().closerThan(Vec3.atBottomCenterOf(firstTarget), AT_TARGET)
                            && second.position().closerThan(Vec3.atBottomCenterOf(secondTarget), AT_TARGET),
                            "Each villager must get past the other to its target: " + first.position() + " and "
                                    + second.position());
                })
                .thenSucceed();
    }

    /** A villager of a faction village with no behaviors, with the navigation of the villagers of a village. */
    private static Villager villager(GameTestHelper helper, BlockPos pos) {
        Villager villager = helper.spawn(EntityType.VILLAGER, pos);
        TestSupport.atTestEnd(helper, villager::discard);
        villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, helper.absolutePos(BlockPos.ZERO).asLong());
        villager.getBrain().removeAllBehaviors();
        FolkNavigation.equip(villager);
        return villager;
    }

    /** Starts the walk of a villager on its path to a target. */
    private static void walk(GameTestHelper helper, Villager villager, BlockPos target) {
        Path path = villager.getNavigation().createPath(target, 0);
        helper.assertTrue(path != null && path.canReach(), "The villager must find a path to " + target);
        villager.getNavigation().moveTo(path, SPEED);
    }
}
