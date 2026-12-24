package io.github.nicolasgoyon.folkhold.world.village.schedule;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.nicolasgoyon.folkhold.core.sim.schedule.DaySchedule;
import net.minecraft.world.entity.schedule.Activity;
import org.junit.jupiter.api.Test;

class WorkerBrainsTest {
    @Test
    void defaultScheduleGivesTheActivities() {
        ActivitySchedule schedule = WorkerBrains.toActivities(DaySchedule.DEFAULT, 0, false);
        assertEquals(Activity.IDLE, schedule.activityAt(1000));
        assertEquals(Activity.WORK, schedule.activityAt(3000));
        assertEquals(Activity.MEET, schedule.activityAt(6500));
        assertEquals(Activity.WORK, schedule.activityAt(9000));
        assertEquals(Activity.IDLE, schedule.activityAt(11500));
        assertEquals(Activity.REST, schedule.activityAt(13000));
    }

    @Test
    void marketDayScheduleHasNoWork() {
        ActivitySchedule schedule = WorkerBrains.toActivities(DaySchedule.DEFAULT, 0, true);
        assertEquals(Activity.IDLE, schedule.activityAt(1000));
        assertEquals(Activity.MEET, schedule.activityAt(3000));
        assertEquals(Activity.MEET, schedule.activityAt(6500));
        assertEquals(Activity.MEET, schedule.activityAt(9000));
        assertEquals(Activity.IDLE, schedule.activityAt(11500));
        assertEquals(Activity.REST, schedule.activityAt(13000));
    }

    @Test
    void activityScheduleMatchesThePhasesOfEachStep() {
        assertMatches(DaySchedule.DEFAULT);
        // An empty morning at home, and the sleep of the last step after the end of the day.
        assertMatches(new DaySchedule(0, 5000, 8000, 11000, 23900, 7, 2, 300));
        // Empty work phases and an empty evening at home.
        assertMatches(new DaySchedule(2000, 2000, 3000, 3000, 22500, 7, 2, 1999));
    }

    /**
     * For each step, each tick of the day and each kind of day, the activity schedule gives the activity of the phase
     * of the worker.
     */
    private static void assertMatches(DaySchedule schedule) {
        for (boolean marketDay : new boolean[] {false, true}) {
            for (int step = 0; step < DaySchedule.WORKER_STEPS; step++) {
                ActivitySchedule activities = WorkerBrains.toActivities(schedule, step, marketDay);
                int delay = schedule.stepDelay(step);
                for (int time = 0; time < DaySchedule.DAY_TICKS; time++) {
                    assertEquals(WorkerBrains.activity(schedule.phaseAt(time - delay, marketDay)),
                            activities.activityAt(time), "step " + step + " at " + time + ", market day " + marketDay);
                }
            }
        }
    }
}
