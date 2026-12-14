package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.GroundTraps;
import io.github.nicolasgoyon.folkhold.world.village.WallZones;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the check of the ground traps of a village (see {@link GroundTraps}). The scene is a ground of
 * stone, {@value #DEPTH} blocks above the floor of the arena, with holes, a cave and ponds in it.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GroundTrapGameTests {
    private static final int ARENA = 32;
    private static final int DEPTH = 4;
    /** The feet of a villager on the ground: on the top of the stone. */
    private static final int GROUND = DEPTH + 1;
    /** The heart, on the plaza of the check. */
    private static final BlockPos HEART = new BlockPos(3, GROUND, 3);
    /** The cut: 2 blocks wide, {@value #DEPTH} blocks deep, closed at the 2 ends. */
    private static final int CUT_X = 10;
    private static final int CUT_MIN_Z = 6;
    private static final int CUT_MAX_Z = 20;
    /** The hollow with steps of 1 block out of it, at its south side. */
    private static final int HOLLOW_X = 16;
    private static final int HOLLOW_MIN_Z = 6;
    private static final int HOLLOW_MAX_Z = 10;
    /** The cave: a room of 2 blocks high under the ground, with a mouth in its roof. */
    private static final BlockPos CAVE = new BlockPos(22, 1, 16);
    private static final int CAVE_SIZE_X = 6;
    private static final int CAVE_SIZE_Z = 7;
    private static final BlockPos CAVE_MOUTH = new BlockPos(24, 3, 16);
    /** The ponds: 3 x 3 blocks, 1 block deep. A bank of 1 block is around each pond. */
    private static final int POND = 3;
    /** The pond of shallow flowing water. */
    private static final BlockPos SHALLOW = new BlockPos(4, DEPTH, 22);
    /** The pond of water sources. */
    private static final BlockPos DEEP = new BlockPos(12, DEPTH, 24);
    /** The pond of shallow flowing water with a bottom slab at its east side. */
    private static final BlockPos SLAB_POND = new BlockPos(18, DEPTH, 26);
    /** The level of the shallow flowing water: a fluid height of 5 / 9 block. */
    private static final int FLOW_LEVEL = 3;

    private GroundTrapGameTests() {
    }

    /**
     * The check finds the bottom of the cut, the floor of the cave under its mouth, and the pond of shallow flowing
     * water with a bank of 1 block. The hollow with steps out of it, the pond of sources and the pond with a slab at
     * its side are not traps: a walk goes out of them.
     */
    @GameTest(template = "arena_large", timeoutTicks = 20, batch = "ground_traps_check", skyAccess = true)
    public static void checkFindsTheCutTheCaveAndTheShallowPond(GameTestHelper helper) {
        scene(helper);
        BlockPos corner = helper.absolutePos(BlockPos.ZERO);
        GroundTraps.Result result = GroundTraps.find(helper.getLevel(), helper.absolutePos(HEART),
                (x, z) -> x >= corner.getX() && x < corner.getX() + ARENA && z >= corner.getZ()
                        && z < corner.getZ() + ARENA, WallZones.NONE, pos -> false);
        helper.assertTrue(result.plaza() > 0, "The plaza must have cells");
        for (int z = CUT_MIN_Z; z <= CUT_MAX_Z; z++) {
            for (int x = CUT_X; x <= CUT_X + 1; x++) {
                assertTrap(helper, result, new BlockPos(x, 1, z), "the bottom of the cut (" + result.reached()
                        + " cells reached, " + result.traps() + ")");
            }
        }
        for (int x = 0; x < CAVE_SIZE_X; x++) {
            for (int z = 0; z < CAVE_SIZE_Z; z++) {
                assertTrap(helper, result, CAVE.offset(x, 0, z), "the floor of the cave");
            }
        }
        for (int x = 0; x < POND; x++) {
            for (int z = 0; z < POND; z++) {
                assertTrap(helper, result, SHALLOW.offset(x, 0, z), "the pond of shallow flowing water");
                assertNoTrap(helper, result, DEEP.offset(x, 0, z), "the pond of water sources");
                assertNoTrap(helper, result, SLAB_POND.offset(x, 0, z), "the pond with a slab");
            }
        }
        for (int z = HOLLOW_MIN_Z; z <= HOLLOW_MAX_Z; z++) {
            assertNoTrap(helper, result, new BlockPos(HOLLOW_X + 1, 1, z), "the hollow with steps");
        }
        int expected = 2 * (CUT_MAX_Z - CUT_MIN_Z + 1) + CAVE_SIZE_X * CAVE_SIZE_Z + POND * POND;
        helper.assertTrue(result.trapCells() == expected, "The check must find " + expected + " trap cells, not "
                + result.trapCells() + ": " + result.traps());
        helper.assertTrue(result.traps().size() == 3, "The check must find 3 groups: " + result.traps());
        helper.succeed();
    }

    private static void assertTrap(GameTestHelper helper, GroundTraps.Result result, BlockPos pos, String what) {
        helper.assertTrue(result.isTrap(helper.absolutePos(pos)),
                "The cell " + pos.toShortString() + " in " + what + " must be a trap");
    }

    private static void assertNoTrap(GameTestHelper helper, GroundTraps.Result result, BlockPos pos, String what) {
        helper.assertFalse(result.isTrap(helper.absolutePos(pos)),
                "The cell " + pos.toShortString() + " in " + what + " must not be a trap");
    }

    /** Builds the ground with the cut, the hollow, the cave and the ponds. The blocks go away at the end of the test. */
    private static void scene(GameTestHelper helper) {
        TestSupport.buildFloor(helper, ARENA);
        for (int x = 0; x < ARENA; x++) {
            for (int z = 0; z < ARENA; z++) {
                for (int y = 1; y <= DEPTH; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                }
            }
        }
        for (int z = CUT_MIN_Z; z <= CUT_MAX_Z; z++) {
            for (int y = 1; y <= DEPTH; y++) {
                helper.setBlock(new BlockPos(CUT_X, y, z), Blocks.AIR);
                helper.setBlock(new BlockPos(CUT_X + 1, y, z), Blocks.AIR);
            }
        }
        // The hollow, and steps of 1 block from its floor to the ground at its south side.
        for (int x = HOLLOW_X; x < HOLLOW_X + 3; x++) {
            for (int z = HOLLOW_MIN_Z; z <= HOLLOW_MAX_Z + DEPTH; z++) {
                int floor = Math.max(0, z - HOLLOW_MAX_Z);
                for (int y = floor + 1; y <= DEPTH; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
        for (int x = 0; x < CAVE_SIZE_X; x++) {
            for (int z = 0; z < CAVE_SIZE_Z; z++) {
                helper.setBlock(CAVE.offset(x, 0, z), Blocks.AIR);
                helper.setBlock(CAVE.offset(x, 1, z), Blocks.AIR);
            }
        }
        helper.setBlock(CAVE_MOUTH, Blocks.AIR);
        helper.setBlock(CAVE_MOUTH.above(), Blocks.AIR);
        BlockState flowing = Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, FLOW_LEVEL);
        for (int x = 0; x < POND; x++) {
            for (int z = 0; z < POND; z++) {
                setQuietly(helper, SHALLOW.offset(x, 0, z), flowing);
                setQuietly(helper, DEEP.offset(x, 0, z), Blocks.WATER.defaultBlockState());
                setQuietly(helper, SLAB_POND.offset(x, 0, z), flowing);
            }
        }
        setQuietly(helper, SLAB_POND.offset(POND, 0, 1), Blocks.STONE_SLAB.defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.BOTTOM));
        TestSupport.atTestEnd(helper, () -> {
            BlockPos first = helper.absolutePos(new BlockPos(0, 1, 0));
            BlockPos last = helper.absolutePos(new BlockPos(ARENA - 1, GROUND + 1, ARENA - 1));
            BlockPos.betweenClosedStream(first, last).forEach(pos -> helper.getLevel().setBlock(pos,
                    Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
        });
    }

    /** Sets a block with no update of the blocks next to it: the flowing water does not spread before the check. */
    private static void setQuietly(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.getLevel().setBlock(helper.absolutePos(pos), state, Block.UPDATE_CLIENTS);
    }
}
