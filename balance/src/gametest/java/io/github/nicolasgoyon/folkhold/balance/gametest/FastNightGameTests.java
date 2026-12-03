package io.github.nicolasgoyon.folkhold.balance.gametest;

import io.github.nicolasgoyon.folkhold.balance.FolkholdBalance;
import io.github.nicolasgoyon.folkhold.balance.sleep.SleepTicks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the fast night (see {@link SleepTicks}).
 *
 * <p>The GameTest server has no Slumber. The tests run the loop of the simulator of Slumber 1.0.0: at the end of a
 * server tick, {@link SleepTicks#limit} gives the number of extra ticks, and each extra tick is a tick of all the
 * levels. The extra ticks change the full level: each test goes in its own batch.
 */
@GameTestHolder(FolkholdBalance.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FastNightGameTests {
    /** The game ticks of each part of the test. */
    private static final int GAME_TICKS = 600;
    /** The real time of a cooking of a furnace, in game ticks. */
    private static final int COOKING_TICKS = 200;
    private static final BlockPos NORMAL_FURNACE = new BlockPos(0, 1, 0);
    private static final BlockPos FAST_FURNACE = new BlockPos(2, 1, 0);
    private static final int INPUT_SLOT = 0;
    private static final int FUEL_SLOT = 1;
    private static final int RESULT_SLOT = 2;

    private FastNightGameTests() {
    }

    /**
     * A furnace cooks during {@value #GAME_TICKS} normal game ticks. A second furnace then cooks during a fast night
     * of {@value #GAME_TICKS} game ticks. The 2 furnaces cook the same number of items. During the fast night, the day
     * time and the game time advance by the number of simulated level ticks: the normal ticks and the extra ticks.
     */
    @GameTest(template = "furnaces", timeoutTicks = 3 * GAME_TICKS, batch = "fast_night_furnace")
    public static void fastNightCooksAsANormalNightOfTheSameGameTime(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        GameRules.BooleanValue daylight = level.getGameRules().getRule(GameRules.RULE_DAYLIGHT);
        boolean oldDaylight = daylight.get();
        long oldDayTime = level.getDayTime();
        atTestEnd(helper, () -> {
            daylight.set(oldDaylight, server);
            level.setDayTime(oldDayTime);
        });
        daylight.set(true, server);

        AbstractFurnaceBlockEntity normal = furnace(helper, NORMAL_FURNACE);
        FastNight state = new FastNight(level.getGameTime());
        helper.onEachTick(() -> {
            // The extra ticks advance the tick count of the test: run one step for each server tick only.
            if (state.done || server.getTickCount() == state.lastServerTick) {
                return;
            }
            state.lastServerTick = server.getTickCount();
            if (state.fast == null) {
                if (level.getGameTime() - state.normalStart < GAME_TICKS) {
                    return;
                }
                helper.assertTrue(level.getGameTime() - state.normalStart == GAME_TICKS,
                        "The normal part must have " + GAME_TICKS + " game ticks");
                state.normalCooked = normal.getItem(RESULT_SLOT).getCount();
                state.fast = furnace(helper, FAST_FURNACE);
                state.fastStart = level.getGameTime();
                state.dayTimeStart = level.getDayTime();
                return;
            }
            // The normal tick of this server tick.
            state.simulated++;
            state.serverTicks++;
            int left = (int) (GAME_TICKS - (level.getGameTime() - state.fastStart));
            if (left > 0) {
                // The request of Slumber: max(slumberTickMultiplier - 1, ceil(ticks to the morning / 40)).
                int requested = Math.min(left, Math.max(19, (left + 39) / 40));
                int extra = SleepTicks.limit(requested);
                for (int i = 0; i < extra; i++) {
                    for (ServerLevel each : server.getAllLevels()) {
                        long start = System.nanoTime();
                        each.tick(() -> true);
                        SleepTicks.record(System.nanoTime() - start);
                    }
                }
                state.simulated += extra;
            }
            long gameTicks = level.getGameTime() - state.fastStart;
            if (gameTicks < GAME_TICKS) {
                return;
            }
            state.done = true;
            long dayTicks = level.getDayTime() - state.dayTimeStart;
            int fastCooked = state.fast.getItem(RESULT_SLOT).getCount();
            helper.assertTrue(gameTicks == GAME_TICKS, "The fast night must have " + GAME_TICKS
                    + " game ticks, not " + gameTicks);
            helper.assertTrue(gameTicks == state.simulated, "The game time must advance by the " + state.simulated
                    + " simulated ticks, not by " + gameTicks);
            helper.assertTrue(dayTicks == state.simulated, "The day time must advance by the " + state.simulated
                    + " simulated ticks, not by " + dayTicks);
            helper.assertTrue(state.serverTicks < GAME_TICKS / 2, "The night must be fast: " + state.serverTicks
                    + " server ticks for " + GAME_TICKS + " game ticks");
            helper.assertTrue(state.normalCooked >= GAME_TICKS / COOKING_TICKS - 1,
                    "The normal furnace must cook, but it cooked " + state.normalCooked + " items");
            helper.assertTrue(fastCooked == state.normalCooked, "The furnace of the fast night must cook "
                    + state.normalCooked + " items as in a normal night, not " + fastCooked);
            helper.succeed();
        });
    }

    /** Places a lit furnace with 64 raw iron and 8 coal: enough for all the game ticks of the test. */
    private static AbstractFurnaceBlockEntity furnace(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, Blocks.FURNACE);
        AbstractFurnaceBlockEntity furnace = (AbstractFurnaceBlockEntity) helper.getBlockEntity(pos);
        furnace.setItem(INPUT_SLOT, new ItemStack(Items.RAW_IRON, 64));
        furnace.setItem(FUEL_SLOT, new ItemStack(Items.COAL, 8));
        return furnace;
    }

    /** Runs an action when the test ends: pass, failure or timeout. */
    private static void atTestEnd(GameTestHelper helper, Runnable action) {
        helper.testInfo.addListener(new GameTestListener() {
            @Override
            public void testStructureLoaded(GameTestInfo info) {
            }

            @Override
            public void testPassed(GameTestInfo info, GameTestRunner runner) {
                action.run();
            }

            @Override
            public void testFailed(GameTestInfo info, GameTestRunner runner) {
                action.run();
            }

            @Override
            public void testAddedForRerun(GameTestInfo info, GameTestInfo rerun, GameTestRunner runner) {
            }
        });
    }

    /** The state of the test between the server ticks. */
    private static final class FastNight {
        private final long normalStart;
        private int lastServerTick = -1;
        private int normalCooked;
        private AbstractFurnaceBlockEntity fast;
        private long fastStart;
        private long dayTimeStart;
        private int simulated;
        private int serverTicks;
        private boolean done;

        private FastNight(long normalStart) {
            this.normalStart = normalStart;
        }
    }
}
