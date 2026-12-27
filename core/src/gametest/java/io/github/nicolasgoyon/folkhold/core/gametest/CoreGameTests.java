package io.github.nicolasgoyon.folkhold.core.gametest;

import io.github.nicolasgoyon.folkhold.core.FolkholdCore;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.ModList;

/**
 * In-game tests for the core mod.
 *
 * <p>The game loads these tests only when GameTest is enabled (dev runs and CI).
 * The template {@code folkhold_core:empty} is a structure of 1 air block.
 */
@GameTestHolder(FolkholdCore.MOD_ID)
public final class CoreGameTests {

    private CoreGameTests() {
    }

    /** The server starts with the core mod loaded. */
    @GameTest(template = "empty")
    public static void coreModIsLoaded(GameTestHelper helper) {
        if (!ModList.get().isLoaded(FolkholdCore.MOD_ID)) {
            helper.fail("Mod " + FolkholdCore.MOD_ID + " is not loaded");
        }
        helper.succeed();
    }

    /**
     * A batch starts at noon, and its first tick is in the day: the batches before it do not change its time. The clock
     * advances by 1 for each tick between the setup of the batch and the first tick of the test.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "batch_start_time")
    public static void batchStartsAtNoon(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        long time = level.dimensionType().defaultClock().map(level.clockManager()::getTotalTicks).orElseThrow();
        helper.assertValueEqual(time, GameTestRegistrar.NOON + GameTestRegistrar.ticksSinceSetup(level),
                "time of the day");
        helper.assertFalse(level.isDarkOutside(), "It must be the day at the first tick of the batch");
        helper.succeed();
    }
}
