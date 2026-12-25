package io.github.nicolasgoyon.folkhold.world.village.schedule;

import javax.annotation.Nullable;

/**
 * A brain with an optional Folkhold schedule. A mixin adds this interface to the vanilla brain. With a schedule, the
 * brain reads its scheduled activity from this schedule and not from the vanilla environment attribute.
 */
public interface ScheduledBrain {
    /** The Folkhold schedule of the brain, or null for the vanilla schedule. */
    @Nullable
    ActivitySchedule folkhold_world$schedule();

    /**
     * Sets the Folkhold schedule of the brain.
     *
     * @param schedule the schedule, or null for the vanilla schedule
     */
    void folkhold_world$setSchedule(@Nullable ActivitySchedule schedule);
}
