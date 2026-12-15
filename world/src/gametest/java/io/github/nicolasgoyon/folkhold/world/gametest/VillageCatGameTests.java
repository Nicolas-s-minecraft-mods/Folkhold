package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.entity.VillageCat;
import io.github.nicolasgoyon.folkhold.world.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** In-game tests of the cats of a faction village (see {@link VillageCat}). */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class VillageCatGameTests {
    /** The open fence gate in the wall across the arena. */
    private static final BlockPos GATE = new BlockPos(8, 1, 6);
    /** The anchor of the cat: 2 blocks from the gate, as the watch position of a gate of a village. */
    private static final BlockPos ANCHOR = GATE.north(2);
    /**
     * The start of the cat, on the other side of the gate, more than {@link VillageCat#ANCHOR_RADIUS} blocks from the
     * anchor.
     */
    private static final BlockPos START = new BlockPos(8, 1, 15);
    /** The cat is back at its anchor at this distance or nearer, in blocks. */
    private static final double BACK = 2.5;

    private VillageCatGameTests() {
    }

    /**
     * A wall with an open fence gate crosses the arena. The anchor of a village cat is 2 blocks from the gate, as the
     * anchor of a gate cat of a village. The cat starts on the other side of the gate, farther than
     * {@link VillageCat#ANCHOR_RADIUS} from its anchor, so it walks back through the gate. When it stops near its
     * anchor, the cat must not be in the gate: a cat in a fence gate of a village keeps the gate open at night.
     */
    @GameTest(template = "arena", timeoutTicks = 300, batch = "village_cat_gate")
    public static void catThatComesBackToItsAnchorDoesNotStopInTheGate(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        for (int x = 0; x < TestSupport.ARENA_SIZE; x++) {
            helper.setBlock(new BlockPos(x, 1, GATE.getZ()), Blocks.COBBLESTONE);
            helper.setBlock(new BlockPos(x, 2, GATE.getZ()), Blocks.COBBLESTONE);
        }
        helper.setBlock(GATE, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.NORTH)
                .setValue(FenceGateBlock.OPEN, true));
        helper.setBlock(GATE.above(), Blocks.AIR);
        VillageCat cat = ModEntities.VILLAGE_CAT.get().create(helper.getLevel());
        Vec3 start = Vec3.atBottomCenterOf(helper.absolutePos(START));
        cat.moveTo(start.x, start.y, start.z, 0.0F, 0.0F);
        cat.setAnchorPos(helper.absolutePos(ANCHOR));
        helper.getLevel().addFreshEntity(cat);
        TestSupport.atTestEnd(helper, cat::discard);
        Vec3 anchor = Vec3.atBottomCenterOf(helper.absolutePos(ANCHOR));
        AABB gate = new AABB(helper.absolutePos(GATE)).expandTowards(0.0, 1.0, 0.0);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(cat.position().closerThan(anchor, BACK)
                        && cat.getNavigation().isDone(), "The cat must walk back to its anchor: " + cat.position()))
                .thenExecute(() -> helper.assertFalse(cat.getBoundingBox().intersects(gate),
                        "The cat must not stop in the gate: " + cat.position()))
                .thenSucceed();
    }
}
