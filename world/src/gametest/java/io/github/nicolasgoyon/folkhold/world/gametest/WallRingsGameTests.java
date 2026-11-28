package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.WallRings;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Tests of the regions of the rings of a village (see {@link WallRings}). The walls are cells of a plan around a heart
 * at the origin: the tests place no block.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WallRingsGameTests {
    /** The half side of the square of the first wall, in blocks. */
    private static final int INNER = 10;
    /** The half side of the square of the wall of the ring, in blocks. */
    private static final int OUTER = 20;
    /** The sum of the distances on the 2 axes of the diamond wall, in blocks. */
    private static final int DIAMOND = 12;

    private WallRingsGameTests() {
    }

    /**
     * A town with 2 square walls around its heart. The first wall has a gate on the east side, and the wall of the
     * ring has a gate on the south side. The region of a position is the number of walls between the heart and the
     * position, also on a line through a gate. The wall of a gate is the number of its wall.
     */
    @GameTest(template = "empty", batch = "wall_rings")
    public static void regionCountsTheWallsBetweenTheHeartAndAPosition(GameTestHelper helper) {
        BlockPos innerGate = new BlockPos(INNER, 0, 0);
        BlockPos outerGate = new BlockPos(0, 0, OUTER);
        LongSet gates = new LongOpenHashSet();
        gates.add(innerGate.asLong());
        gates.add(outerGate.asLong());
        WallRings rings = new WallRings((x, z) -> !(x == innerGate.getX() && z == innerGate.getZ())
                && !(x == outerGate.getX() && z == outerGate.getZ())
                && (isSquare(x, z, INNER) || isSquare(x, z, OUTER)), gates, BlockPos.ZERO);
        helper.assertTrue(rings.region(new BlockPos(3, 0, -4)) == 0, "A position of the core must be in the region 0");
        helper.assertTrue(rings.region(new BlockPos(15, 0, 0)) == 1,
                "A position behind the gate of the first wall must be in the region 1");
        helper.assertTrue(rings.region(new BlockPos(0, 0, -15)) == 1,
                "A position behind the first wall must be in the region 1");
        helper.assertTrue(rings.region(new BlockPos(25, 0, 3)) == 2,
                "A position behind the wall of the ring must be in the region 2");
        helper.assertTrue(rings.region(new BlockPos(0, 0, 25)) == 2,
                "A position behind the gate of the ring must be in the region 2");
        helper.assertTrue(rings.region(new BlockPos(INNER, 0, 5)) == 0,
                "A position on the first wall must be in the region on the side of the heart");
        helper.assertTrue(rings.wallOf(innerGate) == 1, "The gate of the first wall must be on the wall 1");
        helper.assertTrue(rings.wallOf(outerGate) == 2, "The gate of the ring must be on the wall 2");
        helper.succeed();
    }

    /**
     * A wall of diagonal segments: 2 columns of a segment touch only at a corner. A line from the heart that goes
     * between these 2 columns still crosses the wall.
     */
    @GameTest(template = "empty", batch = "wall_rings")
    public static void lineThroughTheCornerOfADiagonalWallCrossesTheWall(GameTestHelper helper) {
        WallRings rings = new WallRings((x, z) -> Math.abs(x) + Math.abs(z) == DIAMOND, new LongOpenHashSet(),
                BlockPos.ZERO);
        helper.assertTrue(rings.region(new BlockPos(3, 0, 3)) == 0, "A position inside the diamond must be in the core");
        for (BlockPos pos : new BlockPos[] {new BlockPos(9, 0, 8), new BlockPos(8, 0, 9), new BlockPos(-9, 0, 8),
                new BlockPos(10, 0, -7), new BlockPos(9, 0, 9)}) {
            helper.assertTrue(rings.region(pos) == 1, "A position outside the diamond must be in the region 1: "
                    + pos.toShortString() + " gives " + rings.region(pos));
        }
        helper.succeed();
    }

    /** True if a position is on the square with this half side around the origin. */
    private static boolean isSquare(int x, int z, int half) {
        return Math.max(Math.abs(x), Math.abs(z)) == half;
    }
}
