package io.github.nicolasgoyon.folkhold.balance.sleep;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NightLimitTest {
    private static final long MS = 1_000_000L;
    private static final long SECOND = 1000L * MS;
    private static final int NIGHT = 11_000;
    private static final long SERVER_TICK = 50 * MS;

    /**
     * The result of a modelled night.
     *
     * @param sleepNanos   the real time of the sleep, to the morning or to the limit
     * @param realNanos    the real time to the morning
     * @param sleepTicks   the game ticks of the sleep
     * @param simulated    the simulated game ticks to the morning
     * @param dayTimeTicks the advance of the day time to the morning
     */
    private record Night(long sleepNanos, long realNanos, int sleepTicks, int simulated, int dayTimeTicks) {
    }

    /**
     * Models a night with the defaults of the configuration: each server tick runs the normal tick and the extra ticks
     * of the limiter, until the limit of the night. After the limit, each server tick runs only the normal tick. A level
     * tick takes {@code levelNanos}. A server tick takes 50 ms at least, as on a real server. Each simulated tick
     * advances the day time by 1 tick.
     */
    private static Night night(long levelNanos, long maxNanos) {
        SleepTickLimiter limiter = new SleepTickLimiter();
        NightLimit limit = new NightLimit();
        long now = 0L;
        int toMorning = NIGHT;
        int serverTick = 0;
        int simulated = 0;
        int dayTime = 0;
        boolean sleeping = true;
        long sleepNanos = 0L;
        int sleepTicks = 0;
        while (toMorning > 0) {
            long start = now;
            // The normal tick.
            now += levelNanos;
            toMorning--;
            simulated++;
            dayTime++;
            if (sleeping && toMorning > 0) {
                if (limit.reached(serverTick, now, maxNanos)) {
                    sleeping = false;
                    sleepNanos = now;
                    sleepTicks = simulated;
                } else {
                    int requested = Math.max(19, (int) Math.ceil(toMorning / 40.0));
                    int extra = limiter.allowed(Math.min(requested, toMorning), serverTick, 20, SERVER_TICK);
                    for (int i = 0; i < extra; i++) {
                        limiter.record(levelNanos);
                        now += levelNanos;
                    }
                    toMorning -= extra;
                    simulated += extra;
                    dayTime += extra;
                }
            }
            now = Math.max(now, start + SERVER_TICK);
            serverTick++;
        }
        if (sleeping) {
            sleepNanos = now;
            sleepTicks = simulated;
        }
        return new Night(sleepNanos, now, sleepTicks, simulated, dayTime);
    }

    @Test
    void firstServerTickOfASleepIsNotTheLimit() {
        NightLimit limit = new NightLimit();
        assertFalse(limit.reached(10, 5 * SECOND, SECOND));
        assertEquals(0L, limit.elapsedNanos(5 * SECOND));
    }

    @Test
    void limitIsReachedAfterTheMaximumTime() {
        NightLimit limit = new NightLimit();
        assertFalse(limit.reached(0, 0L, SECOND));
        assertFalse(limit.reached(1, SECOND - 1, SECOND));
        assertTrue(limit.reached(2, SECOND, SECOND));
        assertEquals(SECOND, limit.elapsedNanos(SECOND));
    }

    @Test
    void zeroGivesNoLimit() {
        NightLimit limit = new NightLimit();
        for (int tick = 0; tick < 100; tick++) {
            assertFalse(limit.reached(tick, tick * 10 * SECOND, 0L));
        }
    }

    @Test
    void aGapInTheServerTicksStartsANewSleep() {
        NightLimit limit = new NightLimit();
        limit.reached(0, 0L, 10 * SECOND);
        assertTrue(limit.reached(1, 10 * SECOND, 10 * SECOND));
        assertFalse(limit.reached(5, 20 * SECOND, 10 * SECOND), "A gap starts a new sleep");
        assertEquals(0L, limit.elapsedNanos(20 * SECOND));
    }

    @Test
    void lightWorldSimulatesTheWholeNightInAboutHalfAMinute() {
        Night night = night(MS, 180 * SECOND);
        assertEquals(NIGHT, night.simulated(), "All the ticks are simulated: " + night);
        assertEquals(night.simulated(), night.dayTimeTicks(), "The day time advances by the simulated ticks");
        assertEquals(NIGHT, night.sleepTicks(), "The limit does not occur: " + night);
        assertTrue(night.realNanos() >= 25 * SECOND && night.realNanos() <= 28 * SECOND,
                "21 ticks in each server tick of 50 ms: " + night);
    }

    @Test
    void capitalWithNoLimitTakesTheTimeOfAllTheTicks() {
        // The profile of #909: about 29 ms for one level tick.
        Night night = night(29 * MS, 0L);
        assertEquals(NIGHT, night.simulated(), "All the ticks are simulated: " + night);
        assertEquals(night.simulated(), night.dayTimeTicks(), "The day time advances by the simulated ticks");
        // 2 level ticks of 29 ms in each server tick: 5,500 server ticks of 58 ms.
        assertTrue(night.realNanos() >= 315 * SECOND && night.realNanos() <= 325 * SECOND,
                "The night takes about 5.3 minutes: " + night);
    }

    @Test
    void capitalWithTheDefaultLimitWakesThePlayersAndSimulatesTheWholeNight() {
        Night night = night(29 * MS, 180 * SECOND);
        assertEquals(NIGHT, night.simulated(), "All the ticks are simulated: " + night);
        assertEquals(night.simulated(), night.dayTimeTicks(), "The day time advances by the simulated ticks");
        assertTrue(night.sleepNanos() >= 180 * SECOND && night.sleepNanos() <= 181 * SECOND,
                "The players wake after 180 s: " + night);
        assertTrue(night.sleepTicks() > 6000 && night.sleepTicks() < 6300,
                "The sleep simulates about 56 % of the night: " + night);
        // The rest of the night at the normal speed: about 4,800 server ticks of 50 ms.
        assertTrue(night.realNanos() > 410 * SECOND && night.realNanos() < 430 * SECOND,
                "The night takes about 7 minutes: " + night);
    }
}
