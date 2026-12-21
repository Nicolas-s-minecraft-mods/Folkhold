package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.entity.ai.UsePassageGoal;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The goal of a villager that opens and closes the gates of its village (see {@link UsePassageGoal}). */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class VillagerGateGameTests {
    /** The ticks after the walk of the villager through the gate. The goal closes a clear gate at once. */
    private static final int AFTER_WALK_TICKS = 40;
    /** The walking villager is behind the gate at this Z or more. */
    private static final int BEHIND_Z = 12;

    private VillagerGateGameTests() {
    }

    /**
     * A villager walks through the middle fence gate of a gate of 3 fence gates, at night. Its goal closes the 3
     * fence gates together. An other villager stands in a fence gate at the side, so the gate stays open. When this
     * villager is not there, the goal closes the gate. A gate that closes on a villager traps it all night.
     */
    @GameTest(template = "arena", timeoutTicks = 400, batch = "villager_gate_side")
    public static void villagerInASideFenceGateKeepsTheGateOpen(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        List<BlockPos> gates = List.of(new BlockPos(7, 1, 8), new BlockPos(8, 1, 8), new BlockPos(9, 1, 8));
        for (int x = 0; x < TestSupport.ARENA_SIZE; x++) {
            helper.setBlock(new BlockPos(x, 1, 8), Blocks.COBBLESTONE);
            helper.setBlock(new BlockPos(x, 2, 8), Blocks.COBBLESTONE);
        }
        for (BlockPos gate : gates) {
            helper.setBlock(gate, Blocks.SPRUCE_FENCE_GATE.defaultBlockState()
                    .setValue(FenceGateBlock.FACING, Direction.NORTH).setValue(FenceGateBlock.OPEN, true));
            helper.setBlock(gate.above(), Blocks.AIR);
        }
        Villager stander = helper.spawn(EntityType.VILLAGER, gates.get(0));
        stander.setNoAi(true);
        Villager walker = helper.spawn(EntityType.VILLAGER, new BlockPos(8, 1, 3));
        long added = helper.getLevel().getGameTime();
        TestSupport.atTestEnd(helper, () -> {
            stander.discard();
            walker.discard();
        });
        // The walker has no behaviors of its brain: the test gives its walk. Its goal closes the gates after it.
        walker.getBrain().removeAllBehaviors();
        walker.goalSelector.addGoal(0, new UsePassageGoal(walker, pos -> true, () -> true));
        BlockPos goal = helper.absolutePos(new BlockPos(8, 1, 14));
        helper.startSequence()
                .thenWaitUntil(() -> {
                    if (walker.getNavigation().isDone() && walker.blockPosition().getZ() < goal.getZ() - 2) {
                        walker.getNavigation().moveTo(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5, 0.6);
                    }
                    helper.assertTrue(walker.blockPosition().getZ() >= helper.absolutePos(new BlockPos(0, 0,
                            BEHIND_Z)).getZ(), "The villager must walk through the gate: " + walker.blockPosition());
                })
                .thenIdle(AFTER_WALK_TICKS)
                .thenExecute(() -> {
                    TestSupport.assertTicks(helper, walker, added);
                    for (BlockPos gate : gates) {
                        helper.assertBlockProperty(gate, FenceGateBlock.OPEN, true);
                    }
                    stander.discard();
                })
                .thenWaitUntil(() -> {
                    for (BlockPos gate : gates) {
                        helper.assertBlockProperty(gate, FenceGateBlock.OPEN, false);
                    }
                })
                .thenSucceed();
    }
}
