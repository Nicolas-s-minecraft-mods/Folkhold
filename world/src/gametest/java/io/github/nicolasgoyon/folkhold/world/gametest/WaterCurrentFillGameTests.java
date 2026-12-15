package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.GroundTrapFill;
import io.github.nicolasgoyon.folkhold.world.village.GroundTraps;
import io.github.nicolasgoyon.folkhold.world.village.WallZones;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the water rule of the fill of a new village (see {@link GroundTrapFill}). Each scene is a ground of
 * stone with a lake out of the area of the village. The lake touches a cut in its bank. The cut goes into a channel
 * and the channel goes into a hollow 1 block below the ground. The far end of the hollow is dry: the hollow has a walk
 * out, so it is not a trap. After the fill and after the water moves, no flowing water must stay in the area.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WaterCurrentFillGameTests {
    private static final int ARENA = 32;
    private static final int DEPTH = 4;
    /** The feet of a villager on the ground: on the top of the stone. */
    private static final int GROUND = DEPTH + 1;
    /** The heart, on the plaza of the check. */
    private static final BlockPos HEART = new BlockPos(3, GROUND, 3);
    /** The columns of the area of the village have an X below this value. The lake is out of the area. */
    private static final int AREA_MAX_X = 26;
    /** The lake: water sources from X 26 to 30 and Z 8 to 22, from Y {@value #DEPTH} to {@value #GROUND}. */
    private static final int LAKE_MIN_X = 26;
    private static final int LAKE_MAX_X = 30;
    private static final int LAKE_MIN_Z = 8;
    private static final int LAKE_MAX_Z = 22;
    /** The bank of the lake, in the area, with the cut at {@value #CUT_Z}. */
    private static final int BANK_X = 25;
    private static final int CUT_Z = 15;
    /** The channel from the cut to the hollow, between 2 walls of stone. */
    private static final int CHANNEL_MIN_X = 20;
    /** The hollow: 1 block below the ground. */
    private static final int HOLLOW_MIN_X = 6;
    private static final int HOLLOW_MAX_X = 19;
    private static final int HOLLOW_MIN_Z = 13;
    private static final int HOLLOW_MAX_Z = 17;
    /** The ticks for the water to move: 5 ticks for each block, with a margin. */
    private static final int FLOW_TICKS = 160;

    private WaterCurrentFillGameTests() {
    }

    /**
     * The lake flows through the cut into the hollow before the fill: the hollow has shallow flowing water, and the
     * current can pin a villager against a bank. The fill gives the cut a bank, and the water of the hollow becomes
     * still water or dry ground.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2 * FLOW_TICKS + 40, batch = "water_current_fill_flow",
            skyAccess = true)
    public static void flowingWaterInTheVillageBecomesStillOrDry(GameTestHelper helper) {
        scene(helper);
        startLake(helper);
        helper.startSequence().thenExecuteAfter(FLOW_TICKS, () -> {
            GroundTraps.Result before = check(helper);
            helper.assertTrue(!before.currents().isEmpty(), "The scene must have flowing water that a villager gets "
                    + "to");
            helper.assertTrue(before.trapCells() == 0, "The hollow must have a walk out: " + before.traps());
            fillAndMove(helper);
        }).thenExecuteAfter(FLOW_TICKS, () -> assertNoFlowingWater(helper)).thenSucceed();
    }

    /**
     * The lake touches the cut, and the water has not moved yet: the fill of a new village can occur before the water
     * flows. The fill gives the cut a bank before the water flows.
     */
    @GameTest(template = "arena_large", timeoutTicks = FLOW_TICKS + 40, batch = "water_current_fill_leak",
            skyAccess = true)
    public static void lakeAtACutGetsABankBeforeItFlows(GameTestHelper helper) {
        scene(helper);
        GroundTraps.Result before = check(helper);
        helper.assertTrue(!before.leaks().isEmpty(), "The scene must have a leak of water at the cut");
        fillAndMove(helper);
        helper.startSequence().thenExecuteAfter(FLOW_TICKS, () -> assertNoFlowingWater(helper)).thenSucceed();
    }

    private static GroundTraps.Result check(GameTestHelper helper) {
        return GroundTraps.find(helper.getLevel(), helper.absolutePos(HEART), area(helper), WallZones.NONE,
                pos -> false);
    }

    private static GroundTraps.Area area(GameTestHelper helper) {
        BlockPos corner = helper.absolutePos(BlockPos.ZERO);
        return (x, z) -> x >= corner.getX() && x < corner.getX() + AREA_MAX_X && z >= corner.getZ()
                && z < corner.getZ() + ARENA;
    }

    /** Fills the scene with the water rule, and lets each block of water of the scene move again. */
    private static void fillAndMove(GameTestHelper helper) {
        GroundTrapFill.Report report = GroundTrapFill.fill(helper.getLevel(), helper.absolutePos(HEART),
                area(helper), WallZones.NONE, pos -> false, List.of(), true);
        FolkholdWorld.LOGGER.info("Water current fill of the test scene: {}", report);
        helper.assertTrue(report.after() == 0 && report.wet() == 0, "The fill must leave no trap, no current and no "
                + "leak: " + report);
        forEachBlock((pos, state) -> {
            if (state.getFluidState().is(FluidTags.WATER)) {
                helper.getLevel().scheduleTick(helper.absolutePos(pos), state.getFluidState().getType(), 1);
            }
        }, helper);
    }

    /** Checks that no flowing water is in the area and that the lake keeps its water. */
    private static void assertNoFlowingWater(GameTestHelper helper) {
        List<BlockPos> flowing = new ArrayList<>();
        int lake = 0;
        for (int x = 0; x < ARENA; x++) {
            for (int z = 0; z < ARENA; z++) {
                for (int y = 1; y <= GROUND + 2; y++) {
                    FluidState fluid = helper.getBlockState(new BlockPos(x, y, z)).getFluidState();
                    if (!fluid.is(FluidTags.WATER)) {
                        continue;
                    }
                    if (x < AREA_MAX_X && !fluid.isSource()) {
                        flowing.add(new BlockPos(x, y, z));
                    }
                    if (x >= LAKE_MIN_X && fluid.isSource()) {
                        lake++;
                    }
                }
            }
        }
        helper.assertTrue(flowing.isEmpty(), "No flowing water must stay in the area of the village after the "
                + "fill: " + flowing.size() + " blocks, for example " + flowing.subList(0, Math.min(6,
                        flowing.size())));
        int lakeSize = (LAKE_MAX_X - LAKE_MIN_X + 1) * (LAKE_MAX_Z - LAKE_MIN_Z + 1) * 2;
        helper.assertTrue(lake == lakeSize, "The lake must keep its water: " + lake + " sources of " + lakeSize);
        GroundTraps.Result after = check(helper);
        helper.assertTrue(after.trapCells() == 0 && after.currents().isEmpty() && after.leaks().isEmpty(),
                "The area must have no trap, no current and no leak: " + after.traps() + ", " + after.currents()
                        + ", " + after.leaks());
    }

    /** Lets the water of the lake flow: a tick for each source of the side of the lake at the bank. */
    private static void startLake(GameTestHelper helper) {
        for (int z = LAKE_MIN_Z; z <= LAKE_MAX_Z; z++) {
            for (int y = DEPTH; y <= GROUND; y++) {
                helper.getLevel().scheduleTick(helper.absolutePos(new BlockPos(LAKE_MIN_X, y, z)), Fluids.WATER, 1);
            }
        }
    }

    /**
     * Builds the scene with no update of the blocks next to the changes: the water does not move before a tick of
     * the test asks for it. The blocks go away at the end of the test.
     */
    private static void scene(GameTestHelper helper) {
        TestSupport.buildFloor(helper, ARENA);
        BlockState stone = Blocks.STONE.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState water = Blocks.WATER.defaultBlockState();
        for (int x = 0; x < ARENA; x++) {
            for (int z = 0; z < ARENA; z++) {
                for (int y = 1; y <= DEPTH; y++) {
                    setQuietly(helper, new BlockPos(x, y, z), stone);
                }
            }
        }
        // The walls of the lake at the level of the ground, and the bank with the cut.
        for (int x = BANK_X; x < ARENA; x++) {
            for (int z = LAKE_MIN_Z - 1; z <= LAKE_MAX_Z + 1; z++) {
                boolean inLake = x >= LAKE_MIN_X && x <= LAKE_MAX_X && z >= LAKE_MIN_Z && z <= LAKE_MAX_Z;
                if (inLake) {
                    setQuietly(helper, new BlockPos(x, DEPTH, z), water);
                    setQuietly(helper, new BlockPos(x, GROUND, z), water);
                } else if (!(x == BANK_X && z == CUT_Z)) {
                    setQuietly(helper, new BlockPos(x, GROUND, z), stone);
                }
            }
        }
        // The channel from the cut to the hollow, between 2 walls of stone.
        for (int x = CHANNEL_MIN_X; x < BANK_X; x++) {
            setQuietly(helper, new BlockPos(x, GROUND, CUT_Z - 1), stone);
            setQuietly(helper, new BlockPos(x, GROUND, CUT_Z + 1), stone);
        }
        // The hollow, 1 block below the ground.
        for (int x = HOLLOW_MIN_X; x <= HOLLOW_MAX_X; x++) {
            for (int z = HOLLOW_MIN_Z; z <= HOLLOW_MAX_Z; z++) {
                setQuietly(helper, new BlockPos(x, DEPTH, z), air);
            }
        }
        TestSupport.atTestEnd(helper, () -> {
            BlockPos first = helper.absolutePos(new BlockPos(0, 1, 0));
            BlockPos last = helper.absolutePos(new BlockPos(ARENA - 1, GROUND + 4, ARENA - 1));
            BlockPos.betweenClosedStream(first, last).forEach(pos -> helper.getLevel().setBlock(pos,
                    Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
        });
    }

    /** Calls an action for each block of the scene. */
    private static void forEachBlock(java.util.function.BiConsumer<BlockPos, BlockState> action,
            GameTestHelper helper) {
        for (int x = 0; x < ARENA; x++) {
            for (int z = 0; z < ARENA; z++) {
                for (int y = 1; y <= GROUND + 2; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    action.accept(pos, helper.getBlockState(pos));
                }
            }
        }
    }

    /** Sets a block with no update of the blocks next to it. */
    private static void setQuietly(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.getLevel().setBlock(helper.absolutePos(pos), state, Block.UPDATE_CLIENTS);
    }
}
