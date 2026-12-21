package io.github.nicolasgoyon.folkhold.world.village.schedule;

import io.github.nicolasgoyon.folkhold.core.sim.schedule.DayPhase;
import io.github.nicolasgoyon.folkhold.core.sim.schedule.DaySchedule;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * The daily schedule of the faction villages in a world: the market hours, the phase of each worker and the market
 * day of each village. On a market day of a village, its market is open all the day and its workers do not work.
 * The values come from the section {@code schedule} of the server config. See {@link DaySchedule} for the time
 * logic.
 *
 * <p>The time is the day time of the level. Each command that changes the day time ({@code /time set},
 * {@code /time add}) also changes the phase and the day number at once: the schedule keeps no state.
 */
public final class VillageSchedule {
    /** The value of {@link #nextMarketDays(Level, Optional)} for a village with no market schedule. */
    public static final int NO_MARKET_DAY = -1;

    private static volatile Cache cache;

    private VillageSchedule() {
    }

    /**
     * The schedule from the server config. An invalid config gives {@link DaySchedule#DEFAULT} and a warning in the
     * log. A world with no loaded config also gives the default.
     *
     * @return the schedule
     */
    public static DaySchedule schedule() {
        if (!WorldConfig.SPEC.isLoaded()) {
            return DaySchedule.DEFAULT;
        }
        Values values = Values.fromConfig();
        Cache current = cache;
        if (current == null || !current.values().equals(values)) {
            current = new Cache(values, values.toSchedule());
            cache = current;
        }
        return current.schedule();
    }

    /**
     * The phase of the village of a settlement at the time of a level, with no delay of a worker.
     *
     * @param level      the level of the village
     * @param settlement the settlement
     * @return the phase
     */
    public static DayPhase phase(Level level, Settlement settlement) {
        return schedule().phaseAt(level.getOverworldClockTime(), isMarketDay(level, settlement));
    }

    /**
     * The phase of one worker of a settlement at the time of a level. The delay of the worker comes from its UUID.
     * The day of the worker is the day of the level.
     *
     * @param level      the level of the worker
     * @param settlement the settlement of the worker
     * @param worker     the worker
     * @return the phase of the worker
     */
    public static DayPhase phase(Level level, Settlement settlement, Entity worker) {
        DaySchedule schedule = schedule();
        UUID id = worker.getUUID();
        int delay = schedule.workerDelay(id.getMostSignificantBits() ^ id.getLeastSignificantBits());
        return schedule.phaseAt(level.getOverworldClockTime() - delay, isMarketDay(level, settlement));
    }

    /**
     * Tells if the market of a settlement is open: the time of the level is in the market phase of the village. On a
     * market day of the settlement, the market is open all the day (see {@link DaySchedule}).
     *
     * @param level      the level
     * @param settlement the settlement
     * @return true during the market hours of the settlement
     */
    public static boolean isMarketOpen(Level level, Settlement settlement) {
        return phase(level, settlement) == DayPhase.MARKET;
    }

    /**
     * The start of the market of a settlement on the day of a level.
     *
     * @param level      the level
     * @param settlement the settlement
     * @return the time of the day
     */
    public static int marketStart(Level level, Settlement settlement) {
        return schedule().marketStart(isMarketDay(level, settlement));
    }

    /**
     * The end of the market of a settlement on the day of a level.
     *
     * @param level      the level
     * @param settlement the settlement
     * @return the time of the day
     */
    public static int marketEnd(Level level, Settlement settlement) {
        return schedule().marketEnd(isMarketDay(level, settlement));
    }

    /**
     * Tells if the day of a level is a market day of a settlement.
     *
     * @param level      the level
     * @param settlement the settlement
     * @return true on a market day
     */
    public static boolean isMarketDay(Level level, Settlement settlement) {
        DaySchedule schedule = schedule();
        return schedule.isMarketDay(DaySchedule.day(level.getOverworldClockTime()), shift(schedule, settlement));
    }

    /**
     * The number of days from the day of a level to the next market day of a settlement.
     *
     * @param level      the level
     * @param settlement the settlement
     * @return 0 on a market day, else the number of days
     */
    public static int daysToMarketDay(Level level, Settlement settlement) {
        DaySchedule schedule = schedule();
        return schedule.daysToMarketDay(DaySchedule.day(level.getOverworldClockTime()), shift(schedule, settlement));
    }

    /**
     * The number of days to the next market day of a village, for the texts of the players. A village has a market
     * schedule only if it has an active settlement.
     *
     * @param level      the level of the village
     * @param settlement the settlement of the village, or empty
     * @return 0 on a market day, 1 on the day before a market day, else the number of days. {@link #NO_MARKET_DAY}
     *         for no settlement or for a settlement in ruins.
     */
    public static int nextMarketDays(Level level, Optional<Settlement> settlement) {
        return nextMarketDays(level.getOverworldClockTime(), settlement);
    }

    /**
     * The number of days to the next market day of a village at a day time. See
     * {@link #nextMarketDays(Level, Optional)}.
     *
     * @param dayTime    the day time of the level
     * @param settlement the settlement of the village, or empty
     * @return the number of days, or {@link #NO_MARKET_DAY}
     */
    static int nextMarketDays(long dayTime, Optional<Settlement> settlement) {
        if (settlement.isEmpty() || !settlement.get().isActive()) {
            return NO_MARKET_DAY;
        }
        DaySchedule schedule = schedule();
        return schedule.daysToMarketDay(DaySchedule.day(dayTime), shift(schedule, settlement.get()));
    }

    /**
     * The number of offers that each worker of a settlement adds on the day of a level.
     *
     * @param level      the level
     * @param settlement the settlement
     * @return the extra offers on a market day, else 0
     */
    public static int extraOffers(Level level, Settlement settlement) {
        DaySchedule schedule = schedule();
        return schedule.extraOffers(DaySchedule.day(level.getOverworldClockTime()), shift(schedule, settlement));
    }

    /**
     * The shift of the market days of a settlement. It comes from the chunk of its structure start, which does not
     * change. With {@code marketDayForEachVillage} false, the shift is 0 for all the settlements.
     */
    static int shift(DaySchedule schedule, Settlement settlement) {
        if (WorldConfig.SPEC.isLoaded() && !WorldConfig.SCHEDULE_VILLAGE_MARKET_DAYS.get()) {
            return 0;
        }
        long seed = ((long) settlement.startChunkX() << 32) ^ (settlement.startChunkZ() & 0xffffffffL);
        return schedule.marketDayShift(seed);
    }

    /** The raw values of the config. A change of one value makes a new schedule. */
    private record Values(int workStart, int marketStart, int marketEnd, int homeStart, int sleepStart, int period,
            int offers, int spread) {
        static Values fromConfig() {
            return new Values(WorldConfig.SCHEDULE_WORK_START.get(), WorldConfig.SCHEDULE_MARKET_START.get(),
                    WorldConfig.SCHEDULE_MARKET_END.get(), WorldConfig.SCHEDULE_HOME_START.get(),
                    WorldConfig.SCHEDULE_SLEEP_START.get(), WorldConfig.SCHEDULE_MARKET_DAY_PERIOD.get(),
                    WorldConfig.SCHEDULE_MARKET_DAY_OFFERS.get(), WorldConfig.SCHEDULE_WORKER_SPREAD_TICKS.get());
        }

        DaySchedule toSchedule() {
            try {
                return new DaySchedule(workStart, marketStart, marketEnd, homeStart, sleepStart, period, offers,
                        spread);
            } catch (IllegalArgumentException e) {
                FolkholdWorld.LOGGER.warn("Invalid section 'schedule' of the server config: {}. The villages use the "
                        + "default schedule.", e.getMessage());
                return DaySchedule.DEFAULT;
            }
        }
    }

    private record Cache(Values values, DaySchedule schedule) {
    }
}
