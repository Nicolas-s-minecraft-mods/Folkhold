package io.github.nicolasgoyon.folkhold.world.village.schedule;

import io.github.nicolasgoyon.folkhold.core.sim.schedule.DaySchedule;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.world.entity.schedule.Activity;

/**
 * A daily schedule of brain activities: each change sets the activity from its time of the day to the next change.
 * Before the first change of the day, the activity of the last change applies (the activity of the day before).
 *
 * <p>A brain with this schedule uses it in place of its vanilla schedule (see {@link ScheduledBrain}).
 *
 * @param changes the changes, sorted by time. One change at the minimum.
 */
public record ActivitySchedule(List<Change> changes) {
    /**
     * A change of activity.
     *
     * @param time     the time of the day, from 0 to {@link DaySchedule#DAY_TICKS} - 1
     * @param activity the activity from this time
     */
    public record Change(int time, Activity activity) {
    }

    public ActivitySchedule {
        if (changes.isEmpty()) {
            throw new IllegalArgumentException("A schedule needs one change at the minimum");
        }
        List<Change> sorted = new ArrayList<>(changes);
        sorted.sort(Comparator.comparingInt(Change::time));
        changes = List.copyOf(sorted);
    }

    /**
     * The activity at a time of the day.
     *
     * @param time the time of the day (see {@link DaySchedule#timeOfDay})
     * @return the activity
     */
    public Activity activityAt(int time) {
        Activity activity = changes.getLast().activity();
        for (Change change : changes) {
            if (change.time() > time) {
                break;
            }
            activity = change.activity();
        }
        return activity;
    }
}
