package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Plaza;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.VillageOutline;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.GroundTraps;
import io.github.nicolasgoyon.folkhold.world.village.VillageGround;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.WallRings;
import io.github.nicolasgoyon.folkhold.world.village.WallZones;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.BitSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Tests of the regions of the rings of a village (see {@link WallRings}). The walls are cells of a plan around a heart
 * at the origin: the tests place no block.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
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
        helper.assertTrue(rings.region(new BlockPos(3, 0, 3)) == 0,
                "A position inside the diamond must be in the core");
        for (BlockPos pos : new BlockPos[] {new BlockPos(9, 0, 8), new BlockPos(8, 0, 9), new BlockPos(-9, 0, 8),
                new BlockPos(10, 0, -7), new BlockPos(9, 0, 9)}) {
            helper.assertTrue(rings.region(pos) == 1, "A position outside the diamond must be in the region 1: "
                    + pos.toShortString() + " gives " + rings.region(pos));
        }
        helper.succeed();
    }

    /**
     * A village with a free outline: its outer wall has no column along a cliff on its west side, and its inner wall
     * has openings. The grounds give the regions: a position over the cliff is out of the village, and the inner wall
     * makes no region. The next wall adds a region. The area of the ground traps stops at the cliff.
     */
    @GameTest(template = "empty", batch = "wall_rings")
    public static void groundsGiveTheRegionsOfAFreeOutline(GameTestHelper helper) {
        BlockPos innerGate = new BlockPos(0, 0, -INNER);
        BlockPos outerGate = new BlockPos(OUTER, 0, 0);
        BlockPos nextGate = new BlockPos(0, 0, 2 * OUTER);
        LongSet gates = new LongOpenHashSet(new long[] {innerGate.asLong(), outerGate.asLong(), nextGate.asLong()});
        WallRings.Walls walls = (x, z) -> isSquare(x, z, INNER) || (x > -OUTER && isSquare(x, z, OUTER));
        WallRings rings = new WallRings(walls, gates, BlockPos.ZERO, List.of(ground(OUTER)));
        helper.assertTrue(rings.region(new BlockPos(-OUTER, 0, 5)) == 0,
                "The edge of the cliff must be in the village");
        helper.assertTrue(rings.region(new BlockPos(-OUTER - 1, 0, 5)) == 1, "The foot of the cliff must be outside");
        helper.assertTrue(rings.region(new BlockPos(0, 0, 15)) == 0, "A wall with openings must make no region");
        helper.assertTrue(rings.wallOf(innerGate) == 0, "The gate of a wall with openings must have the wall 0");
        helper.assertTrue(rings.wallOf(outerGate) == 1, "The gate of the outer wall must be on the wall 1");
        WallRings grown = new WallRings(walls, gates, BlockPos.ZERO, List.of(ground(OUTER), ground(2 * OUTER)));
        helper.assertTrue(grown.region(new BlockPos(-OUTER - 1, 0, 5)) == 1
                && grown.region(new BlockPos(0, 0, 50)) == 2,
                "The next wall must add a region");
        helper.assertTrue(grown.wallOf(outerGate) == 1 && grown.wallOf(nextGate) == 2,
                "The gate of the next wall must be on the wall 2");
        WallZones zones = WallZones.of(helper.getLevel().getStructureManager(), new VillageReference(List.of(
                new VillageReference.Piece(Identifier.withDefaultNamespace("empty"), BlockPos.ZERO, Rotation.NONE)))
                        .withGrounds(List.of(ground(OUTER))));
        GroundTraps.Area area = GroundTraps.insideOuterWall(zones, gates, BlockPos.ZERO,
                new BoundingBox(-50, 0, -50, 50, 0, 50));
        helper.assertTrue(area.contains(-OUTER, 0) && !area.contains(-OUTER - 1, 0) && !area.contains(OUTER + 1, 0),
                "The area of the ground traps must be the ground in the outer wall");
        helper.succeed();
    }

    /** The ground of a square village with this half side around the origin. */
    private static VillageGround ground(int half) {
        int size = 2 * half + 1;
        BitSet cells = new BitSet();
        cells.set(0, size * size);
        return new VillageGround(-half, -half, new VillageOutline(size, cells, new Plaza(half - 3, half - 3, 0),
                List.of()));
    }

    /** True if a position is on the square with this half side around the origin. */
    private static boolean isSquare(int x, int z, int half) {
        return Math.max(Math.abs(x), Math.abs(z)) == half;
    }
}
