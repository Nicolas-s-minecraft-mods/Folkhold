package io.github.nicolasgoyon.folkhold.world.village;

import io.github.nicolasgoyon.folkhold.core.sim.economy.JobPosts;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.registry.ModProfessions;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The beds of the inhabitants: the household of a home sleeps in the home. The vanilla memory {@code HOME} of a
 * villager is the bed where it sleeps, and the bed is a point of interest with 1 ticket.
 *
 * <ul>
 *   <li>Each villager of a village has its own bed: a village has an inhabitant only if it has a bed for it (see
 *       {@link io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlaces}). Each place of an inhabitant (see
 *       {@link VillageFolk#seats}) gets a home bed (see {@link #beds}). A place of a post gets a bed of the home of the
 *       post. A place with no post gets a bed of the other homes: the homes with no post, the homes of the posts that
 *       are not valid, and the beds that are not in a building. The builders, the handymen and the inhabitants of a
 *       village with no list of posts get the beds that the other places do not use.</li>
 *   <li>The heart creates a villager only for a place with a bed, and gives the bed to the villager at once. A bed
 *       of a place belongs to its villager: it is not free for an other villager, also when its villager is away.</li>
 *   <li>A village of an old world can have more villagers than beds. A villager with no place keeps its work. It
 *       takes the nearest free bed with no place, if one exists. A villager with no place that holds the bed of a
 *       place, and is not in a bed, moves to such a bed. At night, a villager with no bed rests at its job site, or
 *       at the heart with no job site (see {@link #restWithNoBed}). It does not walk from bed to bed: the vanilla
 *       walk to the nearest bed does not start for a villager of a faction village (see
 *       {@link io.github.nicolasgoyon.folkhold.world.village.schedule.WorkerBrains#withoutWalkToABed}).</li>
 *   <li>The villagers keep the beds of their places when they can: a villager with a bed of a place of its profession
 *       keeps this bed. The other places go to the other villagers of their profession: first the beds with a free
 *       ticket, then the beds that a villager holds (for example a villager that is not loaded).</li>
 *   <li>A villager that holds the bed of an other villager (a villager with no place, a vanilla villager that
 *       claims a free bed) loses this bed.</li>
 *   <li>The memory {@code HOME} stays in the save of the villager: it is the persistent home of the villager.</li>
 *   <li>At night, a villager near its free bed lies down in it (see {@link #lieDown}).</li>
 *   <li>A villager in its bed is not pushable (see {@link #staysInBed}).</li>
 *   <li>A villager in the bed of an other villager wakes up when it loses this bed.</li>
 *   <li>At night, a still villager with no way to its bed takes a free bed that it can reach (see
 *       {@link #reroute}). Its bed has no place for a day. A villager on a high place with no walk out drops to the
 *       ground next to it and keeps its bed.</li>
 * </ul>
 */
public final class VillageHomes {
    /** A villager at this horizontal distance or less from the head of its bed lies down, in blocks. */
    public static final double LIE_DOWN_DISTANCE = 3.0;
    /** A villager that woke up this number of ticks ago or less does not lie down, as in {@code SleepInBed}. */
    private static final long WOKEN_TICKS = 100L;
    /** A still villager at night stays in a cube with this half size around its position, in blocks. */
    public static final int STILL_RADIUS = 3;
    /** A villager at night is still after this time in its cube (see {@link #reroute}), in ticks. */
    public static final long STILL_TICKS = 600L;
    /** The number of the searches of a way to a bed at most in each call of {@link #reroute}. */
    private static final int SEARCHES = 2;
    /** A bed with no way stays out of the places for this time (see {@link #reroute}), in ticks. */
    public static final long NO_WAY_BED_TICKS = 24000L;
    /** The search of a free bed tries this number of beds at most for each villager, the nearest first. */
    private static final int FREE_BED_TRIES = 3;
    /** A villager with no bed rests at this distance from its place of rest or nearer (see {@link #restWithNoBed}). */
    public static final int REST_RADIUS = 4;
    /** The walk of a villager with no bed to its place of rest stops at this distance from the place, in blocks. */
    private static final int REST_CLOSE_ENOUGH = 2;
    /** The speed of the walk of a villager with no bed to its place of rest. */
    private static final float REST_SPEED = 0.5F;
    /** The line from a villager to its bed (see {@link #clearLine}) is at this height above the bottom of the bed. */
    private static final double LINE_HEIGHT = 0.75;

    private VillageHomes() {
    }

    /**
     * The bed of each place. Each place gets its own bed while the village has a free bed (see the rules of the class).
     *
     * <ul>
     *   <li>A place of a post gets a bed of the home of the post. A place with no post ({@link JobPosts#NO_POST}) gets
     *       the first free bed of the other homes.</li>
     *   <li>Then a place with no home of its own ({@link VillageFolk#ANY_BED}) gets the last free bed of the other
     *       homes, else a free bed of the home of a post. Thus the bed of a builder or a handyman does not change when
     *       the population grows: a new inhabitant takes a bed from the other end of the list.</li>
     * </ul>
     *
     * @param seats the places of the inhabitants
     * @param posts the posts of the settlement
     * @param homes the homes of the village
     * @return the bed of each place, or null for a place with no bed
     */
    public static List<BlockPos> beds(List<VillageFolk.Seat> seats, List<JobPosts.Post> posts,
            VillageBeds.Homes homes) {
        Map<Integer, Deque<BlockPos>> postBeds = new LinkedHashMap<>();
        Set<BlockPos> taken = new HashSet<>();
        for (VillageFolk.Seat seat : seats) {
            if (seat.post() >= 0 && seat.post() < posts.size() && !postBeds.containsKey(seat.post())) {
                List<BlockPos> beds = homes.bedsOf(posts.get(seat.post()));
                postBeds.put(seat.post(), new ArrayDeque<>(beds));
                taken.addAll(beds);
            }
        }
        Deque<BlockPos> otherBeds = new ArrayDeque<>(homes.beds().stream().filter(bed -> !taken.contains(bed))
                .toList());
        List<BlockPos> result = new ArrayList<>(seats.size());
        for (VillageFolk.Seat seat : seats) {
            Deque<BlockPos> free = seat.post() == JobPosts.NO_POST ? otherBeds : postBeds.get(seat.post());
            result.add(seat.post() == VillageFolk.ANY_BED || free == null ? null : free.poll());
        }
        // The spare beds: the free beds of the homes of the posts, then the free beds of the other homes. A place with
        // no home of its own takes the last one.
        Deque<BlockPos> spare = new ArrayDeque<>();
        postBeds.values().forEach(spare::addAll);
        spare.addAll(otherBeds);
        for (int i = 0; i < seats.size(); i++) {
            if (seats.get(i).post() == VillageFolk.ANY_BED) {
                result.set(i, spare.pollLast());
            }
        }
        return result;
    }

    /**
     * Gives the beds of the places to the inhabitants (see the rules of the class).
     *
     * @param level       the level
     * @param heart       the position of the village heart
     * @param inhabitants the loaded inhabitants of the village, with their professions
     * @param seats       the places of the inhabitants
     * @param beds        the bed of each place (see {@link #beds})
     * @return the number of villagers with a new bed
     */
    public static int claim(ServerLevel level, BlockPos heart, List<Villager> inhabitants,
            List<VillageFolk.Seat> seats, List<BlockPos> beds) {
        return claim(level, heart, inhabitants, seats, beds, Set.of());
    }

    /**
     * Gives the beds of the places to the inhabitants (see the rules of the class). A bed with no way (see
     * {@link #reroute}) has no place: it stays with its holder.
     *
     * @param level       the level
     * @param heart       the position of the village heart
     * @param inhabitants the loaded inhabitants of the village, with their professions
     * @param seats       the places of the inhabitants
     * @param beds        the bed of each place (see {@link #beds})
     * @param noWay       the beds with no way
     * @return the number of villagers with a new bed
     */
    public static int claim(ServerLevel level, BlockPos heart, List<Villager> inhabitants,
            List<VillageFolk.Seat> seats, List<BlockPos> beds, Set<BlockPos> noWay) {
        return claim(level, heart, inhabitants, seats, beds, noWay, List.of());
    }

    /**
     * Gives the beds of the places to the inhabitants (see the rules of the class). A bed with no way (see
     * {@link #reroute}) has no place: it stays with its holder. A villager with no place gets a free home bed with no
     * place, if one exists.
     *
     * @param level       the level
     * @param heart       the position of the village heart
     * @param inhabitants the loaded inhabitants of the village, with their professions
     * @param seats       the places of the inhabitants
     * @param beds        the bed of each place (see {@link #beds})
     * @param noWay       the beds with no way
     * @param homeBeds    the beds of the homes of the village (see {@link VillageBeds.Homes#beds})
     * @return the number of villagers with a new bed
     */
    public static int claim(ServerLevel level, BlockPos heart, List<Villager> inhabitants,
            List<VillageFolk.Seat> seats, List<BlockPos> beds, Set<BlockPos> noWay, List<BlockPos> homeBeds) {
        Map<BlockPos, VillagerProfession> bedProfessions = new LinkedHashMap<>();
        for (int i = 0; i < seats.size() && i < beds.size(); i++) {
            if (beds.get(i) != null && !noWay.contains(beds.get(i))) {
                bedProfessions.put(beds.get(i), seats.get(i).profession());
            }
        }
        if (bedProfessions.isEmpty()) {
            return 0;
        }
        List<Villager> sorted = new ArrayList<>(inhabitants);
        sorted.sort(Comparator.comparing(Villager::getUUID));
        Map<BlockPos, Villager> owners = new LinkedHashMap<>();
        for (Villager villager : sorted) {
            home(level, villager)
                    .filter(bed -> bedProfessions.get(bed) == villager.getVillagerData().profession().value())
                    .filter(bed -> !owners.containsKey(bed)).ifPresent(bed -> owners.put(bed, villager));
        }
        List<BlockPos> freeFirst = new ArrayList<>(bedProfessions.keySet());
        freeFirst.sort(Comparator.comparing(bed -> !hasFreeTicket(level, bed)));
        for (BlockPos bed : freeFirst) {
            if (!owners.containsKey(bed)) {
                VillagerProfession profession = bedProfessions.get(bed);
                sorted.stream().filter(villager -> villager.getVillagerData().profession().value() == profession)
                        .filter(villager -> !owners.containsValue(villager)).findFirst()
                        .ifPresent(villager -> owners.put(bed, villager));
            }
        }
        List<Villager> noPlace = sorted.stream().filter(villager -> !owners.containsValue(villager)).toList();
        int moved = moveFromPlaceBeds(level, noPlace, bedProfessions.keySet(), noWay, homeBeds);
        // The holder of the bed of an other villager loses its memory HOME. The claim of the owner releases the ticket
        // of the bed before it takes it. A holder in the bed wakes up first: the owner then finds a free bed, and the
        // holder does not sleep with no home.
        for (Villager villager : level.getEntitiesOfClass(Villager.class, VillageHearts.area(level, heart))) {
            home(level, villager).filter(owners::containsKey).filter(bed -> owners.get(bed) != villager)
                    .ifPresent(bed -> {
                        if (villager.isSleeping()) {
                            villager.stopSleeping();
                        }
                        villager.getBrain().eraseMemory(MemoryModuleType.HOME);
                    });
        }
        int claimed = moved;
        for (Map.Entry<BlockPos, Villager> entry : owners.entrySet()) {
            if (home(level, entry.getValue()).filter(entry.getKey()::equals).isEmpty()
                    && claim(level, entry.getValue(), entry.getKey())) {
                claimed++;
            }
        }
        for (Villager villager : noPlace) {
            if (home(level, villager).isEmpty() && freeBed(level, villager, bedProfessions.keySet(), noWay, homeBeds)
                    .filter(bed -> claim(level, villager, bed)).isPresent()) {
                claimed++;
            }
        }
        return claimed;
    }

    /**
     * Moves each villager with no place that holds the bed of a place, and is not in a bed, to the nearest free home
     * bed with no place (see the rules of the class). The vanilla rules let a villager with no bed take any free bed,
     * also the bed of a villager that is away. Thus the villager of the place finds its bed free when it comes.
     *
     * @return the number of moved villagers
     */
    private static int moveFromPlaceBeds(ServerLevel level, List<Villager> noPlace, Set<BlockPos> placeBeds,
            Set<BlockPos> noWay, List<BlockPos> homeBeds) {
        int moved = 0;
        for (Villager villager : noPlace) {
            Optional<BlockPos> held = home(level, villager);
            if (villager.isSleeping() || held.isEmpty() || !placeBeds.contains(held.get())) {
                continue;
            }
            Optional<BlockPos> free = freeBed(level, villager, placeBeds, noWay, homeBeds);
            if (free.isPresent() && claim(level, villager, free.get())) {
                moved++;
            }
        }
        return moved;
    }

    /** The nearest free home bed with no place and with no rule of no way, if one exists. */
    private static Optional<BlockPos> freeBed(ServerLevel level, Villager villager, Set<BlockPos> placeBeds,
            Set<BlockPos> noWay, List<BlockPos> homeBeds) {
        return homeBeds.stream().filter(bed -> !placeBeds.contains(bed) && !noWay.contains(bed) && isFree(level, bed))
                .min(Comparator.comparingDouble(bed -> bed.distToCenterSqr(villager.position())));
    }

    /**
     * Frees each home bed that the block state shows as occupied with no sleeper in it. A bed can stay in this state,
     * for example when the game stops between the save of the blocks and the save of the entities. The vanilla rules
     * never free such a bed: its villager loses its memory {@code HOME} each time it comes near the bed.
     *
     * @param level the level
     * @param heart the position of the village heart
     * @param beds  the beds of the homes of the village (the head part of each bed)
     * @return the number of freed beds
     */
    public static int freeEmptyBeds(ServerLevel level, BlockPos heart, List<BlockPos> beds) {
        List<BlockPos> occupied = beds.stream().filter(level::isLoaded)
                .filter(bed -> level.areEntitiesLoaded(ChunkPos.pack(bed)))
                .filter(bed -> level.getBlockState(bed).is(BlockTags.BEDS)
                        && level.getBlockState(bed).getValue(BedBlock.OCCUPIED))
                .toList();
        if (occupied.isEmpty()) {
            return 0;
        }
        Set<BlockPos> used = new HashSet<>();
        level.getEntitiesOfClass(LivingEntity.class, VillageHearts.area(level, heart), LivingEntity::isSleeping)
                .forEach(sleeper -> sleeper.getSleepingPos().ifPresent(used::add));
        List<BlockPos> empty = occupied.stream().filter(bed -> !used.contains(bed)).toList();
        empty.forEach(bed -> level.setBlockAndUpdate(bed, level.getBlockState(bed).setValue(BedBlock.OCCUPIED,
                false)));
        return empty.size();
    }

    /**
     * At night, a villager of the village with no bed rests at its job site, or at the heart with no job site. A
     * villager has no bed only in a village of an old world with more villagers than beds (see the rules of the
     * class). The villager walks to the place when it is more than {@value #REST_RADIUS} blocks from it. It does not
     * walk from bed to bed through the gates of the village.
     *
     * @param level       the level
     * @param heart       the position of the village heart
     * @param inhabitants the loaded inhabitants of the village
     * @return the number of villagers that walk to their place of rest
     */
    public static int restWithNoBed(ServerLevel level, BlockPos heart, List<Villager> inhabitants) {
        int count = 0;
        for (Villager villager : inhabitants) {
            if (villager.isSleeping() || villager.isPassenger() || villager.isBaby()
                    || !villager.getBrain().isActive(Activity.REST) || home(level, villager).isPresent()) {
                continue;
            }
            BlockPos place = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE)
                    .filter(site -> site.dimension() == level.dimension()).map(GlobalPos::pos).orElse(heart);
            if (villager.blockPosition().closerThan(place, REST_RADIUS)
                    || villager.getBrain().getMemory(MemoryModuleType.WALK_TARGET)
                            .filter(target -> target.getTarget().currentBlockPosition().equals(place)).isPresent()) {
                continue;
            }
            villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(place, REST_SPEED,
                    REST_CLOSE_ENOUGH));
            count++;
        }
        return count;
    }

    /**
     * A villager with the activity {@code REST} near its bed lies down in it. The vanilla behavior
     * {@code SleepInBed} needs the villager at less than 2 blocks from the head of the bed. In a small house, the
     * only free places at this distance can be between two beds or on the foot of the bed, and a villager can stay
     * at the foot of its bed with no path to them. A villager at {@value #LIE_DOWN_DISTANCE} blocks or less from the
     * head of its bed (horizontal distance, and 1 block or less up or down) lies down when the bed is free. A wall
     * between the villager and the head of its bed stops this rule: a villager behind the wall of its house does not
     * lie down (see {@link #clearLine}). A villager that woke up less than {@value #WOKEN_TICKS} ticks ago stays
     * awake, as with the vanilla behavior.
     *
     * @param level       the level
     * @param inhabitants the loaded inhabitants of the village
     * @return the number of villagers that lie down
     */
    public static int lieDown(ServerLevel level, List<Villager> inhabitants) {
        int count = 0;
        for (Villager villager : inhabitants) {
            if (villager.isSleeping() || villager.isPassenger() || !villager.getBrain().isActive(Activity.REST)
                    || villager.getBrain().getMemory(MemoryModuleType.LAST_WOKEN)
                            .filter(woken -> level.getGameTime() - woken < WOKEN_TICKS).isPresent()) {
                continue;
            }
            Optional<BlockPos> bed = home(level, villager);
            if (bed.isEmpty() || !level.isLoaded(bed.get())) {
                continue;
            }
            BlockPos pos = bed.get();
            double dx = villager.getX() - (pos.getX() + 0.5);
            double dz = villager.getZ() - (pos.getZ() + 0.5);
            BlockState state = level.getBlockState(pos);
            if (dx * dx + dz * dz > LIE_DOWN_DISTANCE * LIE_DOWN_DISTANCE
                    || Math.abs(villager.getBlockY() - pos.getY()) > 1 || !state.is(BlockTags.BEDS)
                    || state.getValue(BedBlock.OCCUPIED) || !clearLine(level, villager, pos)) {
                continue;
            }
            villager.getNavigation().stop();
            villager.startSleeping(pos);
            count++;
        }
        return count;
    }

    /**
     * At night, a villager with no way to its bed takes a free bed that it can reach. A wall, a cliff or a gate at the
     * foot of a cliff can stand between the core and a home, with no path through them. The villager then stays at
     * the end of its failed path all night, for example against a wall.
     *
     * <ul>
     *   <li>The villager has the activity {@code REST}, is awake and is more than {@value #LIE_DOWN_DISTANCE} blocks
     *       from its bed. A builder and a handyman do not count: their work can keep them still on a site. It stays for
     *       {@value #STILL_TICKS} ticks in a cube of {@value #STILL_RADIUS} blocks around a position. A villager that
     *       walks to its bed on a long way is not still.</li>
     *   <li>A bed in an other region of the rings of the village (see {@link WallRings}) keeps its villager while a
     *       gate of the next wall on the way is not a tried gate for this bed (see
     *       {@link FolkNavigation#hasUntriedGate}). The walk through a gate can be much longer than the range of a
     *       search, so a failed search is not a proof that the villager has no way. This check does no search.</li>
     *   <li>A still villager that cannot search a path now (see {@link FolkNavigation#canSearch}) gets no check: for
     *       example a villager in a jump. Its way is not known, and it cannot drop. Its watch stays, and the next call
     *       checks it again.</li>
     *   <li>The still villager gets a check of a way to its bed. First its navigation searches its path to the bed
     *       (see {@link FolkNavigation#pathReaches}): a path that reaches the bed is a way. With no such path, a
     *       search of a way follows (see {@link FolkNavigation#hasLongWay}). Its walk can be longer than the walk
     *       of the navigation, and it visits the number of nodes of a search with a range of the distance to the bed.
     *       A wall can make the walk much longer than the distance. With a way, the villager waits
     *       {@value #STILL_TICKS} ticks for the next check. Each call does {@value #SEARCHES} of these checks at
     *       most.</li>
     *   <li>With no way from a high place with no walk out (for example the eave of a low roof next to a slope), the
     *       villager drops to the walkable ground next to it (see {@link FolkNavigation#stepDown}) and keeps its bed.
     *       The place of the villager is the cause, not the bed.</li>
     *   <li>Else, the villager tries the {@value #FREE_BED_TRIES} nearest free beds of the village, and takes
     *       the first bed with a way. A free bed has a free ticket (no villager holds it), and no villager in it.</li>
     *   <li>With no free bed with a way, the villager loses its bed. With no bed, it rests at its job site or at the
     *       heart (see {@link #restWithNoBed}), and the next claim gives it a free bed with no place (see
     *       {@link #claim}).</li>
     *   <li>The bed with no way has no place for {@value #NO_WAY_BED_TICKS} ticks (see {@link #claim}). Thus the
     *       next claim does not give it back to the villager.</li>
     * </ul>
     *
     * @param level       the level
     * @param inhabitants the loaded inhabitants of the village
     * @param beds        the beds of the village (the head part of each bed)
     * @param noWay       the beds with no way, with the game time of the end of the rule; this method adds to it
     * @param watches     the still villagers, by id; this method updates it
     * @return the number of villagers that lose their bed
     */
    public static int reroute(ServerLevel level, List<Villager> inhabitants, List<BlockPos> beds,
            Map<BlockPos, Long> noWay, Map<UUID, Watch> watches) {
        return reroute(level, inhabitants, beds, noWay, watches, id -> false);
    }

    /**
     * At night, a villager with no way to its bed takes a free bed that it can reach (see
     * {@link #reroute(ServerLevel, List, List, Map, Map)}). A blocked villager (see {@link BlockedVillagers}) has no
     * way to the heart either: its place is the cause, not the bed. It keeps its bed, and the move out of its place
     * (see {@link StrandedVillagers}) takes it near its bed.
     *
     * @param level       the level
     * @param inhabitants the loaded inhabitants of the village
     * @param beds        the beds of the village (the head part of each bed)
     * @param noWay       the beds with no way, with the game time of the end of the rule; this method adds to it
     * @param watches     the still villagers, by id; this method updates it
     * @param blocked     true for a blocked villager, by UUID
     * @return the number of villagers that lose their bed
     */
    public static int reroute(ServerLevel level, List<Villager> inhabitants, List<BlockPos> beds,
            Map<BlockPos, Long> noWay, Map<UUID, Watch> watches, Predicate<UUID> blocked) {
        long now = level.getGameTime();
        noWay.values().removeIf(until -> until <= now);
        Set<UUID> present = new HashSet<>();
        int searches = SEARCHES;
        int count = 0;
        for (Villager villager : inhabitants) {
            Optional<BlockPos> bed = home(level, villager);
            if (villager.isSleeping() || !villager.getBrain().isActive(Activity.REST) || bed.isEmpty()
                    || isStaff(villager) || isNear(villager, bed.get())) {
                continue;
            }
            UUID id = villager.getUUID();
            present.add(id);
            BlockPos pos = villager.blockPosition();
            Watch watch = watches.get(id);
            if (watch == null || !watch.isNear(pos)) {
                watches.put(id, new Watch(pos.immutable(), now));
                continue;
            }
            if (now - watch.since() < STILL_TICKS || searches <= 0) {
                continue;
            }
            if (!FolkNavigation.canSearch(villager)) {
                // The villager is not on the ground, for example in a jump: its way is not known now, and it cannot
                // drop. The watch stays, and the next call checks the villager again.
                continue;
            }
            searches--;
            watches.put(id, new Watch(watch.anchor(), now));
            if (FolkNavigation.hasUntriedGate(villager, bed.get()) || FolkNavigation.pathReaches(villager, bed.get())
                    || FolkNavigation.hasLongWay(villager, bed.get(), 1)) {
                continue;
            }
            if (FolkNavigation.stepDown(level, villager, bed.get())) {
                // The place of the villager has no walk out: the bed is not the cause, and the villager keeps it.
                watches.remove(id);
                continue;
            }
            if (blocked.test(id)) {
                // The villager has no way to the heart either: the place is the cause, and the villager keeps its bed.
                continue;
            }
            noWay.put(bed.get(), now + NO_WAY_BED_TICKS);
            Optional<BlockPos> free = beds.stream().filter(other -> !noWay.containsKey(other))
                    .filter(other -> isFree(level, other))
                    .sorted(Comparator.comparingDouble(other -> other.distSqr(pos)))
                    .limit(FREE_BED_TRIES).filter(other -> FolkNavigation.hasWay(villager, other, 1)).findFirst();
            boolean moved = free.isPresent() && claim(level, villager, free.get());
            if (!moved) {
                villager.releasePoi(MemoryModuleType.HOME);
                villager.getBrain().eraseMemory(MemoryModuleType.HOME);
            }
            FolkholdWorld.LOGGER.debug("Villager {} at {} has no way to its bed {}: {}", id, pos.toShortString(),
                    bed.get().toShortString(), moved ? "new bed " + free.get().toShortString() : "no bed");
            count++;
        }
        watches.keySet().retainAll(present);
        return count;
    }

    /** True if a villager is a builder or a handyman: the staff of the village (see {@link VillageBeds#staff}). */
    private static boolean isStaff(Villager villager) {
        VillagerProfession profession = villager.getVillagerData().profession().value();
        return profession == ModProfessions.BUILDER.get() || profession == ModProfessions.HANDYMAN.get();
    }

    /** True if a villager is at {@value #LIE_DOWN_DISTANCE} blocks from its bed or nearer (horizontal distance). */
    private static boolean isNear(Villager villager, BlockPos bed) {
        double dx = villager.getX() - (bed.getX() + 0.5);
        double dz = villager.getZ() - (bed.getZ() + 0.5);
        return dx * dx + dz * dz <= LIE_DOWN_DISTANCE * LIE_DOWN_DISTANCE;
    }

    /**
     * The watch of a still villager at night (see {@link #reroute}).
     *
     * @param anchor the position at the start of the watch
     * @param since  the game time of the start of the watch
     */
    public record Watch(BlockPos anchor, long since) {
        /** True if a position is in the cube of {@value #STILL_RADIUS} blocks around the anchor. */
        boolean isNear(BlockPos pos) {
            return Math.abs(pos.getX() - anchor.getX()) <= STILL_RADIUS
                    && Math.abs(pos.getY() - anchor.getY()) <= STILL_RADIUS
                    && Math.abs(pos.getZ() - anchor.getZ()) <= STILL_RADIUS;
        }
    }

    /** True if a bed has a free ticket and no villager in it. */
    private static boolean isFree(ServerLevel level, BlockPos bed) {
        if (!level.isLoaded(bed)) {
            return false;
        }
        BlockState state = level.getBlockState(bed);
        return state.is(BlockTags.BEDS) && !state.getValue(BedBlock.OCCUPIED) && hasFreeTicket(level, bed);
    }

    /**
     * True if no block stops a line from the villager to the head of its bed, at {@value #LINE_HEIGHT} blocks above
     * the bottom of the bed. The line goes above the top of a bed: the foot of the bed and the beds next to it do not
     * stop it. A wall or a closed door stops it.
     *
     * @param level    the level
     * @param villager the villager
     * @param bed      the head of the bed
     * @return true with no block on the line
     */
    static boolean clearLine(ServerLevel level, Villager villager, BlockPos bed) {
        double y = bed.getY() + LINE_HEIGHT;
        Vec3 from = new Vec3(villager.getX(), y, villager.getZ());
        Vec3 to = new Vec3(bed.getX() + 0.5, y, bed.getZ() + 0.5);
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                villager));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(bed);
    }

    /**
     * True if the villager stays in its bed when an other entity touches it. The vanilla behavior {@code SleepInBed}
     * wakes a villager that is not on its bed. Two beds can be side by side, and a villager that walks on the next bed
     * can push the sleeper off its bed. Thus a villager of a faction village in its bed is not pushable.
     *
     * @param villager the villager
     * @return true for a sleeping villager of a faction village
     */
    public static boolean staysInBed(Villager villager) {
        return villager.isSleeping() && VillageFolk.isVillageFolk(villager);
    }

    /** The bed of a villager in this level, from its memory {@code HOME}. */
    public static Optional<BlockPos> home(ServerLevel level, Villager villager) {
        return villager.getBrain().getMemory(MemoryModuleType.HOME)
                .filter(home -> home.dimension() == level.dimension()).map(GlobalPos::pos);
    }

    /** True if the bed has a free ticket: no villager holds it. */
    private static boolean hasFreeTicket(ServerLevel level, BlockPos bed) {
        return level.isLoaded(bed) && level.getPoiManager().getInRange(type -> type.is(PoiTypes.HOME), bed, 1,
                PoiManager.Occupancy.HAS_SPACE).anyMatch(record -> record.getPos().equals(bed));
    }

    /** Gives a bed to a villager: it releases its old bed and takes the ticket of the new bed. */
    private static boolean claim(ServerLevel level, Villager villager, BlockPos bed) {
        PoiManager poi = level.getPoiManager();
        if (!level.isLoaded(bed) || !poi.exists(bed, type -> type.is(PoiTypes.HOME))) {
            return false;
        }
        villager.releasePoi(MemoryModuleType.HOME);
        poi.release(bed);
        poi.take(type -> type.is(PoiTypes.HOME), (type, pos) -> pos.equals(bed), bed, 1);
        villager.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), bed));
        return true;
    }
}
