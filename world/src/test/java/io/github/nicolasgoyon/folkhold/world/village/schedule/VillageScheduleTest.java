package io.github.nicolasgoyon.folkhold.world.village.schedule;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.nicolasgoyon.folkhold.core.sim.schedule.DaySchedule;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.SettlementState;
import io.github.nicolasgoyon.folkhold.world.config.TestConfig;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import java.util.Optional;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class VillageScheduleTest {
    @BeforeAll
    static void loadConfig() {
        TestConfig.loadWorldConfig();
    }

    @Test
    void defaultConfigGivesTheDefaultSchedule() {
        assertEquals(DaySchedule.DEFAULT, VillageSchedule.schedule());
    }

    @Test
    void configChangeGivesANewSchedule() {
        WorldConfig.SCHEDULE_MARKET_END.set(9000);
        try {
            assertEquals(9000, VillageSchedule.schedule().marketEnd());
        } finally {
            WorldConfig.SCHEDULE_MARKET_END.set(DaySchedule.DEFAULT.marketEnd());
        }
        assertEquals(DaySchedule.DEFAULT, VillageSchedule.schedule());
    }

    @Test
    void invalidConfigGivesTheDefaultSchedule() {
        WorldConfig.SCHEDULE_MARKET_START.set(10000);
        try {
            assertEquals(DaySchedule.DEFAULT, VillageSchedule.schedule());
        } finally {
            WorldConfig.SCHEDULE_MARKET_START.set(DaySchedule.DEFAULT.marketStart());
        }
    }

    @Test
    void oneMarketDayForTheWorldHasNoShift() {
        Settlement settlement = new Settlement("schedule-test", 12, -40, "faction", "Test", 200, -640);
        int shift = VillageSchedule.shift(DaySchedule.DEFAULT, settlement);
        assertEquals(DaySchedule.DEFAULT.marketDayShift((12L << 32) ^ (-40 & 0xffffffffL)), shift);
        WorldConfig.SCHEDULE_VILLAGE_MARKET_DAYS.set(false);
        try {
            assertEquals(0, VillageSchedule.shift(DaySchedule.DEFAULT, settlement));
        } finally {
            WorldConfig.SCHEDULE_VILLAGE_MARKET_DAYS.set(true);
        }
    }

    @Test
    void nextMarketDaysCountsDownOverTheCycle() {
        Settlement settlement = new Settlement("market-days-test", 12, -40, "faction", "Test", 200, -640);
        Optional<Settlement> village = Optional.of(settlement);
        int period = DaySchedule.DEFAULT.marketDayPeriod();
        int shift = VillageSchedule.shift(DaySchedule.DEFAULT, settlement);
        long marketDay = 10L * period + shift;
        long ticks = DaySchedule.DAY_TICKS;

        assertEquals(0, VillageSchedule.nextMarketDays(marketDay * ticks, village), "Market day: today");
        assertEquals(0, VillageSchedule.nextMarketDays(marketDay * ticks + ticks - 1, village),
                "The last tick of the market day is still today");
        assertEquals(1, VillageSchedule.nextMarketDays((marketDay - 1) * ticks, village), "The day before: tomorrow");
        assertEquals(1, VillageSchedule.nextMarketDays(marketDay * ticks - 1, village),
                "The last tick of the day before is still tomorrow");
        assertEquals(3, VillageSchedule.nextMarketDays((marketDay - 3) * ticks + 6000, village), "3 days before");
        assertEquals(period - 1, VillageSchedule.nextMarketDays((marketDay + 1) * ticks, village),
                "The day after a market day starts a new cycle");
        for (long day = marketDay + 1; day <= marketDay + period; day++) {
            assertEquals(marketDay + period - day, VillageSchedule.nextMarketDays(day * ticks, village),
                    "Day " + day + " of the next cycle");
        }
    }

    @Test
    void villageWithNoActiveSettlementHasNoMarketDay() {
        assertEquals(VillageSchedule.NO_MARKET_DAY, VillageSchedule.nextMarketDays(0, Optional.empty()));
        Settlement ruins = new Settlement("market-ruins-test", 3, 4, "faction", "Ruins", 48, 64);
        ruins.setState(SettlementState.RUINS);
        assertEquals(VillageSchedule.NO_MARKET_DAY, VillageSchedule.nextMarketDays(0, Optional.of(ruins)));
    }
}
