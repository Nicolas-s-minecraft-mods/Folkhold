package io.github.nicolasgoyon.folkhold.world.village.schedule;

import io.github.nicolasgoyon.folkhold.core.sim.schedule.DayPhase;
import io.github.nicolasgoyon.folkhold.core.sim.schedule.DaySchedule;
import io.github.nicolasgoyon.folkhold.world.registry.ModPoiTypes;
import io.github.nicolasgoyon.folkhold.world.registry.ModProfessions;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;

/**
 * The brain of a worker of a faction village. The vanilla villager brain does the walks, the work, the meeting and
 * the sleep. Folkhold gives the brain a schedule and two memories (see {@link VillageWorkers}).
 *
 * <ul>
 *   <li>A worker is an adult villager of a faction village with the profession of a job. The inhabitants with no job,
 *       the builders and the handymen keep the vanilla schedule.</li>
 *   <li>The schedule of a worker comes from {@link VillageSchedule#schedule()}: {@link DayPhase#WORK} is the activity
 *       {@code WORK}, {@link DayPhase#MARKET} is {@code MEET}, {@link DayPhase#HOME} is {@code IDLE} and
 *       {@link DayPhase#SLEEP} is {@code REST}. The UUID of the worker gives its delay step, so the workers of a
 *       village share at most {@link DaySchedule#WORKER_STEPS} schedules.</li>
 *   <li>On a market day of the village, the schedule of a worker has no {@code WORK}: {@code MEET} replaces it, so
 *       the worker stays at the market from the start of the work to the time at home. Each check of the heart gives
 *       the schedule of the day to the loaded workers (see {@link VillageWorkers}). The build of the brain goals gives
 *       the schedule of a day that is not a market day, and the next check of the heart corrects it.</li>
 *   <li>The vanilla villager sets its default schedule each time that it builds its brain goals: at the creation, at
 *       the load and at each refresh of the brain (for example after a change of profession). A mixin calls
 *       {@link #onBrainGoals} after each build, so the worker keeps its schedule.</li>
 *   <li>The vanilla activities with a higher priority stop the schedule: a panic, a raid and the sound of a bell
 *       ({@code HIDE}). The heart rings the bells of the village in an alert, and the workers hear them (see
 *       {@link VillageWorkers#hearAlarm}).</li>
 *   <li>A villager that is not a worker has no job sign as its job site, and a worker has only the job sign of its
 *       home. The build of the brain goals and each check of the heart erase an other job sign (see
 *       {@link #forgetJobSign}). Thus a villager that loses its job or its post does not walk to the old sign.</li>
 *   <li>A villager of a faction village does not claim a vanilla workstation, for example a composter (see
 *       {@link #withoutWorkstation}). Thus a worker with no job sign (a worker of a legacy job slot) keeps its job and
 *       its profession. The vanilla behavior {@code YieldJobSite} can give the potential job site of a vanilla
 *       villager with no job to a worker near it. Each check of the heart releases a vanilla workstation that a
 *       villager of the village holds (see {@link #releaseWorkstation}): the worker releases this workstation within
 *       about 2 seconds and keeps its profession. The villagers outside the faction villages keep the vanilla
 *       rules.</li>
 *   <li>A worker keeps its job sign and its meeting point while its brain ticks, also when no player is near the
 *       heart (see {@link #keepPlace}). The vanilla behavior that walks to the place erases the place after a long
 *       time with no path to it. A worker cannot stand on a sign, so a walk to a sign often has no path to it.</li>
 *   <li>A villager of a faction village keeps its profession with no job site (see {@link #keepProfession}). The
 *       village gives the professions to its villagers (see {@link VillageFolk#assign}).</li>
 * </ul>
 */
public final class WorkerBrains {
    /** The vanilla activities that have priority over the schedule. */
    private static final List<Activity> PRIORITY_ACTIVITIES = List.of(Activity.HIDE, Activity.PANIC, Activity.RAID,
            Activity.PRE_RAID);
    private static volatile Schedules schedules;

    private WorkerBrains() {
    }

    /**
     * True if a villager follows the worker schedule: an adult villager of a faction village with the profession of a
     * job.
     *
     * @param villager the villager
     * @return true for a worker
     */
    public static boolean isWorker(Villager villager) {
        if (villager.isBaby() || !VillageFolk.isVillageFolk(villager)) {
            return false;
        }
        VillagerProfession profession = villager.getVillagerData().profession().value();
        return !villager.getVillagerData().profession().is(VillagerProfession.NONE)
                && !villager.getVillagerData().profession().is(VillagerProfession.NITWIT)
                && profession != ModProfessions.INHABITANT.get() && profession != ModProfessions.MERCHANT.get()
                && profession != ModProfessions.BUILDER.get() && profession != ModProfessions.HANDYMAN.get();
    }

    /**
     * The brain schedule of a worker on a day that is not a market day: the schedule of the delay step of the worker.
     *
     * @param villager the worker
     * @return the schedule
     */
    public static ActivitySchedule scheduleOf(Villager villager) {
        return scheduleOf(villager, false);
    }

    /**
     * The brain schedule of a worker on a day: the schedule of the delay step of the worker for this day.
     *
     * @param villager  the worker
     * @param marketDay true on a market day of the village of the worker
     * @return the schedule
     */
    public static ActivitySchedule scheduleOf(Villager villager, boolean marketDay) {
        DaySchedule schedule = VillageSchedule.schedule();
        Schedules current = schedules;
        if (current == null || !current.source().equals(schedule)) {
            current = Schedules.of(schedule);
            schedules = current;
        }
        UUID id = villager.getUUID();
        List<ActivitySchedule> steps = marketDay ? current.marketSteps() : current.steps();
        return steps.get(schedule.workerStep(id.getMostSignificantBits() ^ id.getLeastSignificantBits()));
    }

    /**
     * Makes a brain schedule from the phase changes of a delay step on a day (see
     * {@link DaySchedule#transitions(int, boolean)}).
     *
     * @param schedule  the daily schedule
     * @param step      the delay step
     * @param marketDay true for the schedule of a market day
     * @return the brain schedule
     */
    public static ActivitySchedule toActivities(DaySchedule schedule, int step, boolean marketDay) {
        List<ActivitySchedule.Change> changes = new ArrayList<>();
        for (DaySchedule.Transition change : schedule.transitions(step, marketDay)) {
            changes.add(new ActivitySchedule.Change(change.time(), activity(change.phase())));
        }
        return new ActivitySchedule(changes);
    }

    /**
     * The vanilla activity of a phase.
     *
     * @param phase the phase
     * @return the activity
     */
    public static Activity activity(DayPhase phase) {
        return switch (phase) {
            case WORK -> Activity.WORK;
            case MARKET -> Activity.MEET;
            case HOME -> Activity.IDLE;
            case SLEEP -> Activity.REST;
        };
    }

    /**
     * Called by a mixin at the end of the build of the brain goals of a villager. A worker gets the worker schedule
     * and the activity of this schedule at once. An other villager loses a job sign as its job site (see
     * {@link #forgetJobSign}).
     *
     * <p>A villager that the game loads is not in the level. The first build of its brain goals comes before the read
     * of its profession, so a worker looks like a villager with no job. Thus a villager that is not in the level
     * keeps its job site, and the check of the heart erases a wrong job sign.
     *
     * @param villager the villager
     * @param brain    the new brain of the villager
     */
    public static void onBrainGoals(Villager villager, Brain<Villager> brain) {
        if (isWorker(villager)) {
            setSchedule(villager, brain, scheduleOf(villager));
        } else if (villager.isAddedToLevel()) {
            forgetJobSign(villager, brain, null);
        }
    }

    /**
     * Gives a schedule to a brain, and sets the activity of the schedule at the time of the level. The brain reads its
     * schedule at most once each second (see {@link ScheduledBrain}), so this method does not wait for the next read.
     * A null schedule gives the vanilla schedule back to the brain. An activity with priority over the schedule
     * ({@code HIDE}, {@code PANIC}, {@code RAID}, {@code PRE_RAID}) stays active.
     */
    static void setSchedule(Villager villager, Brain<Villager> brain, @Nullable ActivitySchedule schedule) {
        ((ScheduledBrain) brain).folkhold_world$setSchedule(schedule);
        if (schedule == null || PRIORITY_ACTIVITIES.stream().anyMatch(brain::isActive)) {
            return;
        }
        Activity activity = schedule.activityAt(DaySchedule.timeOfDay(villager.level().getOverworldClockTime()));
        if (!brain.isActive(activity)) {
            brain.setActiveActivityIfPossible(activity);
        }
    }

    /**
     * Erases the job site of a villager when it is a job sign other than its assigned sign. The memory points to a
     * job sign when the place has a point of interest of the type {@code folkhold_world:job_sign}. A place in a chunk
     * that is not loaded stays.
     *
     * @param villager the villager
     * @param brain    the brain of the villager
     * @param assigned the job sign of the villager, or null for no job sign
     * @return true if the memory was erased
     */
    static boolean forgetJobSign(Villager villager, Brain<Villager> brain, @Nullable GlobalPos assigned) {
        Optional<GlobalPos> site = brain.getMemory(MemoryModuleType.JOB_SITE);
        if (site.isEmpty() || site.get().equals(assigned) || villager.level().getServer() == null) {
            return false;
        }
        ServerLevel level = villager.level().getServer().getLevel(site.get().dimension());
        BlockPos pos = site.get().pos();
        if (level == null || !level.isLoaded(pos)
                || level.getPoiManager().getType(pos).filter(type -> type.is(ModPoiTypes.JOB_SIGN_KEY)).isEmpty()) {
            return false;
        }
        brain.eraseMemory(MemoryModuleType.JOB_SITE);
        return true;
    }

    /**
     * Erases the job site and the potential job site of a villager of a faction village when the memory points to a
     * vanilla workstation (a point of interest of the tag {@code minecraft:acquirable_job_site}), and releases the
     * ticket of the workstation. A place in a chunk that is not loaded stays.
     *
     * @param villager the villager of a faction village
     * @param brain    the brain of the villager
     * @return true if a memory was erased
     */
    static boolean releaseWorkstation(Villager villager, Brain<Villager> brain) {
        if (villager.level().getServer() == null) {
            return false;
        }
        boolean erased = false;
        for (MemoryModuleType<GlobalPos> memory : List.of(MemoryModuleType.JOB_SITE,
                MemoryModuleType.POTENTIAL_JOB_SITE)) {
            Optional<GlobalPos> site = brain.getMemory(memory);
            if (site.isEmpty()) {
                continue;
            }
            ServerLevel level = villager.level().getServer().getLevel(site.get().dimension());
            BlockPos pos = site.get().pos();
            if (level == null || !level.isLoaded(pos)) {
                continue;
            }
            PoiManager poi = level.getPoiManager();
            if (poi.getType(pos).filter(type -> type.is(PoiTypeTags.ACQUIRABLE_JOB_SITE)).isPresent()) {
                brain.eraseMemory(memory);
                // Releases the ticket as the vanilla Villager.releasePoi does.
                poi.release(pos);
                erased = true;
            }
        }
        return erased;
    }

    /**
     * The behavior of the core package that claims a vanilla workstation (memory {@code POTENTIAL_JOB_SITE}). This
     * behavior does not start for a villager of a faction village. The other villagers keep the vanilla behavior.
     *
     * @param acquire the vanilla behavior
     * @return the behavior
     */
    public static BehaviorControl<PathfinderMob> withoutWorkstation(BehaviorControl<PathfinderMob> acquire) {
        return new VanillaOnly<>(acquire);
    }

    /**
     * The behavior of the rest package that walks a villager with no bed to the nearest bed, also to the bed of an
     * other villager. This behavior does not start for a villager of a faction village: each villager of the village
     * has its own bed, and a villager with no bed rests at its job site (see
     * {@link io.github.nicolasgoyon.folkhold.world.village.VillageHomes#restWithNoBed}). Thus it does not walk from
     * bed to bed through the gates at night. The other villagers keep the vanilla behavior.
     *
     * @param walk the vanilla behavior
     * @return the behavior
     */
    public static BehaviorControl<PathfinderMob> withoutWalkToABed(BehaviorControl<PathfinderMob> walk) {
        return new VanillaOnly<>(walk);
    }

    /**
     * The behavior of the core package that removes the profession of a villager with no job site, no experience and
     * the level 1. This behavior does not start for a villager of a faction village. The other villagers keep the
     * vanilla behavior.
     *
     * @param reset the vanilla behavior
     * @return the behavior
     */
    public static BehaviorControl<Villager> keepProfession(BehaviorControl<Villager> reset) {
        return new VanillaOnly<>(reset);
    }

    /**
     * The vanilla behavior that sets a walk target to the place of a memory ({@code JOB_SITE} in the work package,
     * {@code MEETING_POINT} in the meeting package). For a worker (see {@link #isWorker}), the place of the memory
     * stays:
     *
     * <ul>
     *   <li>When the memory {@code CANT_REACH_WALK_TARGET_SINCE} is older than the limit of the behavior, and the
     *       worker has no walk target, the memory gets the current time. Then the vanilla behavior sets a new walk
     *       target to the place, and does not erase the place.</li>
     *   <li>When the vanilla behavior erases the place for an other cause, the place comes back at once. The other
     *       causes are a place in an other dimension, and a place more than 100 blocks away (Manhattan distance) with
     *       no position toward it after 1000 tries. Then the worker does not try the walk to this place again before
     *       the limit of the behavior. A different place in the memory (for example a new sign from the heart) has no
     *       wait.</li>
     * </ul>
     *
     * <p>The other villagers keep the vanilla behavior. The vanilla brain creates the behaviors for each villager, so
     * each instance of the behavior serves one villager.
     *
     * @param walk             the vanilla behavior
     * @param place            the memory of the place
     * @param unreachableTicks the limit of the vanilla behavior: the time with no path to the place, in ticks
     * @return the behavior
     */
    public static OneShot<Villager> keepPlace(OneShot<Villager> walk, MemoryModuleType<GlobalPos> place,
            int unreachableTicks) {
        return new KeepPlace(walk, place, unreachableTicks);
    }

    /**
     * The walk of a villager to its bed. The vanilla walk has a limit of distance: above the limit, the villager walks
     * to a random position toward the bed. In a wide town, the way to the bed can go away from the bed first, for
     * example to a gate. Then the villager crosses the limit again and again, and it walks to and fro all night. Thus a
     * villager of a faction village walks to its bed from each distance.
     *
     * <p>The vanilla walk also has a limit of time. When the memory {@code CANT_REACH_WALK_TARGET_SINCE} is older than
     * this limit, the walk erases the memory {@code HOME} and releases the ticket of the bed, also for a villager that
     * sleeps in this bed. For a villager of a faction village, the memory gets the current time, and the villager keeps
     * its bed. {@link io.github.nicolasgoyon.folkhold.world.village.VillageHomes#reroute} gives an other bed to a
     * villager with no way to its bed.
     *
     * @param vanilla          the vanilla walk
     * @param noLimit          the vanilla walk with no limit of distance
     * @param unreachableTicks the limit of time of the vanilla walk, in ticks
     * @return the walk with no limit for a villager of a faction village, else the vanilla walk
     */
    public static OneShot<Villager> fromEachDistance(OneShot<Villager> vanilla, OneShot<Villager> noLimit,
            int unreachableTicks) {
        return new FromEachDistance(vanilla, noLimit, unreachableTicks);
    }

    /**
     * Gives the current time to the memory {@code CANT_REACH_WALK_TARGET_SINCE} when it is older than the limit of a
     * walk that can start now. The vanilla walk then sets a walk target, and does not erase the place.
     */
    private static void renewUnreachableTime(Villager villager, long gameTime, int unreachableTicks) {
        Brain<Villager> brain = villager.getBrain();
        if (!brain.hasMemoryValue(MemoryModuleType.WALK_TARGET)
                && brain.getMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE)
                        .filter(since -> gameTime - since > unreachableTicks).isPresent()) {
            brain.setMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE, gameTime);
        }
    }

    /**
     * The validator of the memory {@code JOB_SITE} of the core package of a villager: the job site of the profession,
     * or a job sign. A job sign does not match the job site of the profession, so the vanilla rules that share or
     * release a job site ignore it.
     *
     * @param held the job site of the profession
     * @return the validator
     */
    public static Predicate<Holder<PoiType>> withJobSign(Predicate<Holder<PoiType>> held) {
        return held.or(holder -> holder.is(ModPoiTypes.JOB_SIGN_KEY));
    }

    /**
     * The validator of the memory {@code MEETING_POINT} of the meeting package of a villager: a bell, or a market
     * sign.
     *
     * @param meeting the vanilla validator
     * @return the validator
     */
    public static Predicate<Holder<PoiType>> withMarketSign(Predicate<Holder<PoiType>> meeting) {
        return meeting.or(holder -> holder.is(ModPoiTypes.MARKET_SIGN_KEY));
    }

    /** A vanilla behavior that does not start for a villager of a faction village. */
    private record VanillaOnly<E extends LivingEntity>(BehaviorControl<E> behavior) implements BehaviorControl<E> {
        @Override
        public Behavior.Status getStatus() {
            return behavior.getStatus();
        }

        @Override
        public Set<MemoryModuleType<?>> getRequiredMemories() {
            return behavior.getRequiredMemories();
        }

        @Override
        public boolean tryStart(ServerLevel level, E entity, long gameTime) {
            if (entity instanceof Villager villager && VillageFolk.isVillageFolk(villager)) {
                return false;
            }
            return behavior.tryStart(level, entity, gameTime);
        }

        @Override
        public void tickOrStop(ServerLevel level, E entity, long gameTime) {
            behavior.tickOrStop(level, entity, gameTime);
        }

        @Override
        public void doStop(ServerLevel level, E entity, long gameTime) {
            behavior.doStop(level, entity, gameTime);
        }

        @Override
        public String debugString() {
            return behavior.debugString();
        }
    }

    /** The walk to the bed (see {@link #fromEachDistance}). */
    private static final class FromEachDistance extends OneShot<Villager> {
        private final OneShot<Villager> vanilla;
        private final OneShot<Villager> noLimit;
        private final int unreachableTicks;

        FromEachDistance(OneShot<Villager> vanilla, OneShot<Villager> noLimit, int unreachableTicks) {
            this.vanilla = vanilla;
            this.noLimit = noLimit;
            this.unreachableTicks = unreachableTicks;
        }

        @Override
        public Set<MemoryModuleType<?>> getRequiredMemories() {
            return vanilla.getRequiredMemories();
        }

        @Override
        public boolean trigger(ServerLevel level, Villager villager, long gameTime) {
            if (!VillageFolk.isVillageFolk(villager)) {
                return vanilla.trigger(level, villager, gameTime);
            }
            if (villager.getBrain().hasMemoryValue(MemoryModuleType.HOME)) {
                renewUnreachableTime(villager, gameTime, unreachableTicks);
            }
            return noLimit.trigger(level, villager, gameTime);
        }

        @Override
        public String debugString() {
            return vanilla.debugString();
        }
    }

    /** The walk to the place of a memory, with no erase of the place for a worker (see {@link #keepPlace}). */
    private static final class KeepPlace extends OneShot<Villager> {
        private final OneShot<Villager> walk;
        private final MemoryModuleType<GlobalPos> place;
        private final int unreachableTicks;
        /** The place that this wrapper gave back, or null. */
        @Nullable
        private GlobalPos restored;
        /** The worker does not try the walk to {@link #restored} before this game time. */
        private long nextTry;

        KeepPlace(OneShot<Villager> walk, MemoryModuleType<GlobalPos> place, int unreachableTicks) {
            this.walk = walk;
            this.place = place;
            this.unreachableTicks = unreachableTicks;
        }

        @Override
        public Set<MemoryModuleType<?>> getRequiredMemories() {
            return walk.getRequiredMemories();
        }

        @Override
        public boolean trigger(ServerLevel level, Villager villager, long gameTime) {
            Brain<Villager> brain = villager.getBrain();
            Optional<GlobalPos> kept = brain.getMemory(place);
            if (kept.isEmpty() || !isWorker(villager)) {
                return walk.trigger(level, villager, gameTime);
            }
            if (kept.get().equals(restored) && gameTime < nextTry) {
                return false;
            }
            renewUnreachableTime(villager, gameTime, unreachableTicks);
            boolean started = walk.trigger(level, villager, gameTime);
            if (!brain.hasMemoryValue(place)) {
                brain.setMemory(place, kept.get());
                restored = kept.get();
                nextTry = gameTime + unreachableTicks;
            }
            return started;
        }

        @Override
        public String debugString() {
            return walk.debugString();
        }
    }

    /** The brain schedules of the delay steps of one daily schedule, for the other days and for a market day. */
    private record Schedules(DaySchedule source, List<ActivitySchedule> steps, List<ActivitySchedule> marketSteps) {
        static Schedules of(DaySchedule schedule) {
            List<ActivitySchedule> steps = new ArrayList<>(DaySchedule.WORKER_STEPS);
            List<ActivitySchedule> marketSteps = new ArrayList<>(DaySchedule.WORKER_STEPS);
            for (int step = 0; step < DaySchedule.WORKER_STEPS; step++) {
                steps.add(toActivities(schedule, step, false));
                marketSteps.add(toActivities(schedule, step, true));
            }
            return new Schedules(schedule, List.copyOf(steps), List.copyOf(marketSteps));
        }
    }
}
