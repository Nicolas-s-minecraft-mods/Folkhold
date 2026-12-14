package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.structure.HoleFillPiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillagePlanVersion;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests for a low building next to a slope at the height of its roof, as the low cottage of the village of the
 * sleep survey (issue #1496). The building stands on the floor of the arena. Its eave is a row of stairs
 * {@value #EAVE_Y} blocks above the floor, on the east side of its box. The slope east of the building has its top at
 * the height of the eave, with a gap of 1 block between them. At the south-east corner, the slope is 1 block higher
 * and touches the corner of the eave on a diagonal.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HighGroundGameTests {
    /** The Y of the eave: a row of stairs on the walls of the building. */
    private static final int EAVE_Y = 5;
    /** The feet of a villager on the eave. */
    private static final int EAVE_FEET = EAVE_Y + 1;
    /** The X of the walls of the building, from the west side. */
    private static final int WALL_MIN_X = 2;
    private static final int WALL_MAX_X = 5;
    /** The X of the eave: the east side of the box of the building. */
    private static final int EAVE_X = 6;
    private static final int BUILDING_MIN_Z = 3;
    private static final int BUILDING_MAX_Z = 10;
    /** The X of the gap of 1 block between the eave and the slope. */
    private static final int GAP_X = 7;
    /** The X of the slope, from its west side. */
    private static final int SLOPE_MIN_X = 8;
    private static final int SLOPE_MAX_X = 13;
    private static final int SLOPE_MAX_Z = 14;

    private HighGroundGameTests() {
    }

    /**
     * The hole fill piece of the building cuts the high terrain next to it (see {@link HoleFillPiece}).
     *
     * <ul>
     *   <li>With the piece of the plan version before {@link PlanVersion#HIGH_GROUND}, the slope stays at the height
     *       of the eave, 2 blocks from the box or nearer: the test checks this. Thus the test fails with no cut.</li>
     *   <li>With the piece of the last plan version, no terrain 2 blocks from the box or nearer is 1 block lower than
     *       the feet on the eave, or higher. The terrain 3 blocks from the box does not change: the cut is the
     *       smallest that keeps a slope of 1 block for each block. The new top of a cut column of grass is grass.</li>
     * </ul>
     */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "high_ground_cut")
    public static void slopeNextToALowRoofIsCut(GameTestHelper helper) {
        scene(helper);
        BoundingBox box = buildingBox(helper);
        int version = VillagePlanVersion.current();
        try {
            VillagePlanVersion.set(PlanVersion.HIGH_GROUND - 1);
            place(helper, new HoleFillPiece(box, box.minY(), List.of()));
        } finally {
            VillagePlanVersion.set(version);
        }
        List<BlockPos> high = highGround(helper);
        helper.assertFalse(high.isEmpty(), "With the earlier plan version, the slope must stay at the height of the "
                + "eave");

        HoleFillPiece piece = new HoleFillPiece(box, box.minY(), List.of());
        helper.assertTrue(piece.cuts(), "The piece of a building with a roof must cut the high terrain");
        place(helper, piece);
        high = highGround(helper);
        helper.assertTrue(high.isEmpty(), "No terrain near the box must be at the height of the eave: " + high);
        for (int z = 0; z <= SLOPE_MAX_Z; z++) {
            helper.assertBlockPresent(Blocks.GRASS_BLOCK, new BlockPos(SLOPE_MIN_X + 1, EAVE_Y, z));
        }
        helper.assertBlockPresent(Blocks.GRASS_BLOCK, new BlockPos(GAP_X, 1, BUILDING_MAX_Z + 1));
        helper.assertBlockPresent(Blocks.AIR, new BlockPos(GAP_X, 2, BUILDING_MAX_Z + 1));
        helper.assertBlockPresent(Blocks.GRASS_BLOCK, new BlockPos(SLOPE_MIN_X, 2, BUILDING_MAX_Z));
        helper.assertBlockPresent(Blocks.AIR, new BlockPos(SLOPE_MIN_X, 3, BUILDING_MAX_Z));
        helper.succeed();
    }

    /**
     * Builds the building, its eave and the slope on the floor of the arena. The building has walls of stone bricks
     * and a flat roof at the height of the eave. The space under the eave is free.
     */
    private static void scene(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        for (int x = 0; x < TestSupport.ARENA_SIZE; x++) {
            for (int z = 0; z < TestSupport.ARENA_SIZE; z++) {
                for (int y = 1; y <= EAVE_Y + 3; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
        for (int x = WALL_MIN_X; x <= WALL_MAX_X; x++) {
            for (int z = BUILDING_MIN_Z; z <= BUILDING_MAX_Z; z++) {
                for (int y = 1; y <= EAVE_Y; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.STONE_BRICKS);
                }
            }
        }
        for (int z = BUILDING_MIN_Z; z <= BUILDING_MAX_Z; z++) {
            helper.setBlock(new BlockPos(EAVE_X, EAVE_Y, z), Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(StairBlock.FACING, Direction.WEST));
        }
        for (int x = SLOPE_MIN_X; x <= SLOPE_MAX_X; x++) {
            for (int z = 0; z <= SLOPE_MAX_Z; z++) {
                column(helper, x, z, EAVE_Y);
            }
        }
        column(helper, GAP_X, BUILDING_MAX_Z + 1, EAVE_Y + 1);
    }

    /** A column of dirt from the floor up to a top of grass. */
    private static void column(GameTestHelper helper, int x, int z, int top) {
        for (int y = 1; y <= top; y++) {
            helper.setBlock(new BlockPos(x, y, z), y == top ? Blocks.GRASS_BLOCK : Blocks.DIRT);
        }
    }

    /** The box of the building: its walls and its eave, from the floor (its ground) up to 1 block above the eave. */
    private static BoundingBox buildingBox(GameTestHelper helper) {
        return BoundingBox.fromCorners(helper.absolutePos(new BlockPos(WALL_MIN_X, 0, BUILDING_MIN_Z)),
                helper.absolutePos(new BlockPos(EAVE_X, EAVE_Y + 1, BUILDING_MAX_Z)));
    }

    /**
     * The columns 2 blocks from the box of the building or nearer with a top of terrain 1 block lower than the feet on
     * the eave, or higher. A villager on such a column can step or fall onto the eave.
     */
    private static List<BlockPos> highGround(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<BlockPos> high = new ArrayList<>();
        for (int x = WALL_MIN_X - 2; x <= EAVE_X + 2; x++) {
            for (int z = BUILDING_MIN_Z - 2; z <= BUILDING_MAX_Z + 2; z++) {
                boolean inBox = x >= WALL_MIN_X && x <= EAVE_X && z >= BUILDING_MIN_Z && z <= BUILDING_MAX_Z;
                if (inBox) {
                    continue;
                }
                int top = EAVE_Y + 3;
                while (top > 0 && level.getBlockState(helper.absolutePos(new BlockPos(x, top, z))).isAir()) {
                    top--;
                }
                if (top + 1 >= EAVE_FEET - 1) {
                    high.add(new BlockPos(x, top, z));
                }
            }
        }
        return high;
    }





    /** Places the blocks of a piece in the level, in all its box. */
    private static void place(GameTestHelper helper, StructurePiece piece) {
        ServerLevel level = helper.getLevel();
        BlockPos pivot = piece.getBoundingBox().getCenter();
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(),
                piece.getBoundingBox(), new ChunkPos(pivot), pivot);
    }
}
