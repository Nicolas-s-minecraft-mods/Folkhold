package io.github.nicolasgoyon.folkhold.world.mixin;

import io.github.nicolasgoyon.folkhold.core.sim.schedule.DaySchedule;
import io.github.nicolasgoyon.folkhold.world.village.schedule.ActivitySchedule;
import io.github.nicolasgoyon.folkhold.world.village.schedule.ScheduledBrain;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The vanilla brain. A brain with a Folkhold schedule reads its scheduled activity from this schedule, at the day
 * time of the overworld, at most once each second (as the vanilla schedule). See {@link ScheduledBrain}.
 */
@Mixin(Brain.class)
// Mixin calls the injected method, and gives the arguments that the method does not use.
@SuppressWarnings({"UnusedMethod", "UnusedVariable"})
abstract class BrainMixin implements ScheduledBrain {
    /** The minimum time between two reads of the schedule, in ticks (as the vanilla brain). */
    @Unique
    private static final long FOLKHOLD_WORLD$READ_INTERVAL = 20L;

    @Shadow
    private long lastScheduleUpdate;

    @Shadow
    @Final
    private Set<Activity> activeActivities;

    @Unique
    @Nullable
    private ActivitySchedule folkhold_world$schedule;

    @Shadow
    public abstract void setActiveActivityIfPossible(Activity activity);

    @Override
    @Nullable
    public ActivitySchedule folkhold_world$schedule() {
        return folkhold_world$schedule;
    }

    @Override
    public void folkhold_world$setSchedule(@Nullable ActivitySchedule schedule) {
        folkhold_world$schedule = schedule;
    }

    @Inject(method = "updateActivityFromSchedule", at = @At("HEAD"), cancellable = true)
    private void folkhold_world$readSchedule(EnvironmentAttributeSystem environmentAttributes, long gameTime, Vec3 pos,
            CallbackInfo info) {
        ActivitySchedule schedule = folkhold_world$schedule;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (schedule == null || server == null) {
            return;
        }
        info.cancel();
        if (gameTime - lastScheduleUpdate <= FOLKHOLD_WORLD$READ_INTERVAL) {
            return;
        }
        lastScheduleUpdate = gameTime;
        Activity activity = schedule.activityAt(DaySchedule.timeOfDay(server.overworld().getOverworldClockTime()));
        if (!activeActivities.contains(activity)) {
            setActiveActivityIfPossible(activity);
        }
    }
}
