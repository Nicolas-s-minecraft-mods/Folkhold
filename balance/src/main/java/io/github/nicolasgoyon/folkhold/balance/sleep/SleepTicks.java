package io.github.nicolasgoyon.folkhold.balance.sleep;

import io.github.nicolasgoyon.folkhold.balance.FolkholdBalance;
import io.github.nicolasgoyon.folkhold.balance.config.BalanceConfig;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.clock.ClockTimeMarkers;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * The limit of the extra ticks of Slumber and the limit of the real time of a night, with the values of the section
 * {@code sleep} of the configuration. The mixin {@code SlumberSimulatorMixin} calls these methods on the server thread.
 * With no Slumber, nothing calls them.
 *
 * <p>Rule: each advance of the day time during a fast night is a full tick of all the levels. The mod does not jump
 * the day time, except with the action {@link NightLimitAction#SKIP}.
 *
 * <ul>
 *   <li>The extra ticks of a server tick fit in the budget {@code extraTickBudget} (see {@link SleepTickLimiter}).</li>
 *   <li>When the sleep reaches {@code maxNightSeconds}, the action {@code nightLimitAction} occurs (see
 *       {@link NightLimit}). Then the server tick has no extra tick.</li>
 * </ul>
 */
public final class SleepTicks {
    private static final long NANOS_PER_MILLI = 1_000_000L;
    private static final long NANOS_PER_SECOND = 1_000_000_000L;
    private static final int DAY_TICKS = 24000;
    private static final SleepTickLimiter LIMITER = new SleepTickLimiter();
    private static final NightLimit NIGHT_LIMIT = new NightLimit();

    private static int limitCalls;
    private static int checkedCalls;
    private static long lastGameTime = Long.MIN_VALUE;
    private static boolean warned;

    /**
     * The number of extra ticks to run in the current server tick.
     *
     * @param requested the number of extra ticks that Slumber asks for
     * @return the number of extra ticks to run
     */
    public static int limit(int requested) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        limitCalls++;
        int serverTick = server == null ? 0 : server.getTickCount();
        long now = System.nanoTime();
        long maxNanos = BalanceConfig.SLEEP_MAX_NIGHT_SECONDS.get() * NANOS_PER_SECOND;
        if (requested > 0 && NIGHT_LIMIT.reached(serverTick, now, maxNanos) && server != null) {
            endNight(server, BalanceConfig.SLEEP_NIGHT_LIMIT_ACTION.get(), NIGHT_LIMIT.elapsedNanos(now));
            return 0;
        }
        return LIMITER.allowed(requested, serverTick, BalanceConfig.SLEEP_MAX_EXTRA_TICKS.get(),
                BalanceConfig.SLEEP_EXTRA_TICK_BUDGET.get() * NANOS_PER_MILLI);
    }

    /**
     * Ends a fast night that reached its limit: all the players wake. With {@link NightLimitAction#SKIP} and the game
     * rule {@code advance_time}, the day time of the overworld first jumps to the morning, with no simulation.
     */
    private static void endNight(MinecraftServer server, NightLimitAction action, long elapsedNanos) {
        ServerLevel overworld = server.overworld();
        long dayTime = overworld.getOverworldClockTime() % DAY_TICKS;
        Optional<Holder<WorldClock>> clock = overworld.dimensionType().defaultClock();
        boolean skip = action == NightLimitAction.SKIP && dayTime != 0L && clock.isPresent()
                && overworld.getGameRules().get(GameRules.ADVANCE_TIME);
        if (skip) {
            overworld.clockManager().moveToTimeMarker(clock.get(), ClockTimeMarkers.WAKE_UP_FROM_SLEEP);
        }
        FolkholdBalance.LOGGER.info("The fast night reached its limit after {} s: {}.", elapsedNanos / NANOS_PER_SECOND,
                skip ? "the day time jumps to the morning with no simulation, and the players wake"
                        : "the players wake, and the night continues at the normal speed");
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.isSleeping()) {
                player.stopSleepInBed(false, true);
            }
        }
    }

    /**
     * Adds the time of an extra tick of one level to the measure of the current server tick.
     *
     * @param nanos the time of the tick, in nanoseconds
     */
    public static void record(long nanos) {
        LIMITER.record(nanos);
    }

    /**
     * Examines the mixin when the game has Slumber. The game time of the overworld advances by more than 1 tick in one
     * server tick only with extra ticks. When this occurs and the limit got no call, the mixin found no target in
     * this version of Slumber: the method writes a warning to the log, one time.
     *
     * @param event the end of a server tick
     */
    public static void onServerTick(ServerTickEvent.Post event) {
        long gameTime = event.getServer().overworld().getGameTime();
        boolean extraTicks = lastGameTime != Long.MIN_VALUE && gameTime - lastGameTime > 1;
        if (extraTicks && limitCalls == checkedCalls && !warned) {
            warned = true;
            FolkholdBalance.LOGGER.warn("This version of Slumber is not supported: the limit of the extra ticks during "
                    + "a sleep (section sleep of the server configuration of {}) does not apply.",
                    FolkholdBalance.MOD_ID);
        }
        lastGameTime = gameTime;
        checkedCalls = limitCalls;
    }

    private SleepTicks() {
    }
}
