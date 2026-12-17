package io.github.nicolasgoyon.folkhold.world.village;

import io.github.nicolasgoyon.folkhold.world.construction.BuilderNavigation;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.material.FluidState;

/**
 * The blocked villagers of a village: the villagers and the units of the garrison that cannot walk back to the heart,
 * for example in a hole or on the top of the palisade.
 *
 * <ul>
 *   <li>The check covers the villagers of the village, and the units of its garrison with a width of less than 1
 *       block. A golem is not in the check. Below, a villager is a villager or a unit.</li>
 *   <li>A villager is still when it stays for {@value #STILL_TICKS} ticks in a cube of {@value #STILL_RADIUS} blocks
 *       around a position. A villager that goes out of this cube is not still and not blocked.</li>
 *   <li>A still villager in flowing water (not a source) is pinned: the current of shallow flowing water is stronger
 *       than the swim of a villager, also when its path goes out of the water. The heart moves it to a dry position
 *       (see {@link FolkNavigation#leaveCurrent}). A villager is pinned again only more than {@value #PIN_DISTANCE}
 *       blocks from its last pin. Thus a villager that goes back into the same water gets no loop of moves near the
 *       water. The search of a way to the heart also applies to a pinned villager.</li>
 *   <li>A still villager in flowing water {@value #PIN_DISTANCE} blocks from its last pin or nearer is pinned again:
 *       its walk goes again through the same water, for example across a flooded plaza on the way to its bed. The
 *       heart moves it to the place of its walk (see {@link FolkNavigation#leaveCurrentToPlace}): its bed, its job
 *       site or the meeting point. The move occurs only when this place is more than {@value #PIN_DISTANCE} blocks
 *       from the last pin: a place in the same water gives no move. The heart tries this move one time each
 *       {@value #STILL_TICKS} ticks at most.</li>
 *   <li>A still villager gets a search of a way to the heart (see {@link #hasWayToHeart}). With no way, the
 *       villager is blocked. With a way, the villager waits {@value #STILL_TICKS} ticks for the next search.</li>
 *   <li>The search of a way to the heart is a search of a long walk (see {@link FolkNavigation#hasLongWay}). The walk
 *       to the heart goes along the houses, the fences and the walls of the village, and through the gates of the
 *       walls. This walk can be much longer than the distance to the heart. The vanilla path finder also counts a
 *       walk that is longer than the walk of the path at some nodes. With a range of the distance and a small
 *       margin, the search stops before the heart, and a villager at its work block or near its bed is blocked.</li>
 *   <li>A blocked villager gets a new search each {@value #SEARCH_TICKS} ticks: with a way, it is not blocked.</li>
 *   <li>Each update does {@value #SEARCHES} searches at most: a large village does not slow the server.</li>
 *   <li>A villager in its bed, and a builder at work (with the navigation of a builder), are not still and not
 *       blocked.</li>
 *   <li>The heart updates its blocked villagers at each check of the villagers (see
 *       {@link io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity}): only with a player near the
 *       heart. The list is not saved: after a load, the villagers wait {@value #STILL_TICKS} ticks again.</li>
 * </ul>
 */
public final class BlockedVillagers {
    /** A still villager stays in a cube with this half size around its position, in blocks. */
    public static final int STILL_RADIUS = 3;
    /** A villager is still after this time in its cube, in ticks. */
    public static final int STILL_TICKS = 600;
    /** A blocked villager gets a new search of a way after this time, in ticks. */
    public static final int SEARCH_TICKS = 200;
    /** The number of searches of a way at most in each update. */
    public static final int SEARCHES = 2;
    /**
     * A villager is pinned again only more than this number of blocks from its last pin: the size of the cube of a
     * watch and the distance of a move out of a current.
     */
    public static final int PIN_DISTANCE = STILL_RADIUS + FolkNavigation.CURRENT_EXIT_RADIUS;
    /** The path to the heart reaches the heart at this distance or nearer, in blocks. */
    public static final int HEART_DISTANCE = 3;

    private final Map<UUID, Watch> watches = new HashMap<>();
    private final Set<UUID> blocked = new LinkedHashSet<>();
    private final Set<UUID> pinned = new LinkedHashSet<>();
    private final Set<UUID> pinnedAgain = new LinkedHashSet<>();
    /** The position of the last pin of each villager. */
    private final Map<UUID, BlockPos> pinAnchors = new HashMap<>();
    /** The game time of the last pin again of each villager. */
    private final Map<UUID, Long> pinAgainTimes = new HashMap<>();

    /**
     * Updates the blocked villagers of a village.
     *
     * @param heart the position of the heart
     * @param mobs  the loaded villagers and units of the village
     * @param now   the game time
     * @return the number of blocked villagers and units
     */
    public int update(BlockPos heart, List<? extends PathfinderMob> mobs, long now) {
        Set<UUID> present = new HashSet<>();
        pinned.clear();
        pinnedAgain.clear();
        int searches = SEARCHES;
        for (PathfinderMob mob : mobs) {
            if (mob.getBbWidth() >= 1.0F) {
                continue;
            }
            UUID id = mob.getUUID();
            present.add(id);
            BlockPos pos = mob.blockPosition();
            Watch watch = watches.get(id);
            if (watch == null || mob.isSleeping() || mob.getNavigation() instanceof BuilderNavigation
                    || !watch.isNear(pos)) {
                watches.put(id, new Watch(pos.immutable(), now, now));
                blocked.remove(id);
                continue;
            }
            if (now - watch.since() >= STILL_TICKS && isInFlowingWater(mob)) {
                if (isFarFromLastPin(id, pos)) {
                    pinned.add(id);
                    pinAnchors.put(id, pos.immutable());
                } else if (now - pinAgainTimes.getOrDefault(id, Long.MIN_VALUE / 2) >= STILL_TICKS) {
                    pinnedAgain.add(id);
                    pinAgainTimes.put(id, now);
                }
            }
            if (searches <= 0 || now - watch.since() < STILL_TICKS || now < watch.nextSearch()) {
                continue;
            }
            searches--;
            if (hasWayToHeart(mob, heart)) {
                blocked.remove(id);
                watches.put(id, new Watch(watch.anchor(), now, now));
            } else {
                blocked.add(id);
                watches.put(id, new Watch(watch.anchor(), watch.since(), now + SEARCH_TICKS));
            }
        }
        watches.keySet().retainAll(present);
        pinAnchors.keySet().retainAll(present);
        pinAgainTimes.keySet().retainAll(present);
        blocked.retainAll(present);
        return blocked.size();
    }

    /**
     * True if a villager or a unit has a way to the heart: the search of a long walk (see
     * {@link FolkNavigation#hasLongWay}) finds a path that gets {@value #HEART_DISTANCE} blocks from the heart or
     * nearer.
     *
     * @param mob   the villager or the unit
     * @param heart the position of the heart
     * @return true with a way
     */
    public static boolean hasWayToHeart(PathfinderMob mob, BlockPos heart) {
        return FolkNavigation.hasLongWay(mob, heart, HEART_DISTANCE);
    }

    /**
     * The villagers and units that the current of flowing water pins, from the last update.
     *
     * @return the UUIDs, in the order of the villagers of the update
     */
    public List<UUID> pinned() {
        return List.copyOf(pinned);
    }

    /**
     * The villagers and units that the current pins again near their last pin, from the last update (see the rules of
     * the class).
     *
     * @return the UUIDs, in the order of the villagers of the update
     */
    public List<UUID> pinnedAgain() {
        return List.copyOf(pinnedAgain);
    }

    /**
     * The position of the last pin of a villager or of a unit.
     *
     * @param id the UUID of the villager or of the unit
     * @return the position, or empty with no pin
     */
    public Optional<BlockPos> lastPin(UUID id) {
        return Optional.ofNullable(pinAnchors.get(id));
    }

    /** True if a villager has no pin, or if a position is more than {@value #PIN_DISTANCE} blocks from its last pin. */
    private boolean isFarFromLastPin(UUID id, BlockPos pos) {
        BlockPos last = pinAnchors.get(id);
        return last == null || isFar(pos, last);
    }

    /**
     * True if 2 positions are more than {@value #PIN_DISTANCE} blocks apart on one axis or more.
     *
     * @param pos  a position
     * @param last the other position, for example the last pin
     * @return true for positions far apart
     */
    public static boolean isFar(BlockPos pos, BlockPos last) {
        return Math.abs(pos.getX() - last.getX()) > PIN_DISTANCE || Math.abs(pos.getY() - last.getY()) > PIN_DISTANCE
                || Math.abs(pos.getZ() - last.getZ()) > PIN_DISTANCE;
    }

    private static boolean isInFlowingWater(PathfinderMob mob) {
        FluidState fluid = mob.level().getFluidState(mob.blockPosition());
        return fluid.is(FluidTags.WATER) && !fluid.isSource();
    }

    /** The number of blocked villagers and units. */
    public int count() {
        return blocked.size();
    }

    /**
     * True if a villager or a unit is blocked.
     *
     * @param id the UUID of the villager or of the unit
     * @return true for a blocked villager
     */
    public boolean isBlocked(UUID id) {
        return blocked.contains(id);
    }

    /** The UUIDs of the blocked villagers and units, in the order of their detection. */
    public List<UUID> blocked() {
        return List.copyOf(blocked);
    }

    /**
     * The watch of a villager.
     *
     * @param anchor     the position of the villager at the start of the watch
     * @param since      the start of the time in the cube around the anchor
     * @param nextSearch the game time of the next search of a way
     */
    private record Watch(BlockPos anchor, long since, long nextSearch) {
        boolean isNear(BlockPos pos) {
            return Math.abs(pos.getX() - anchor.getX()) <= STILL_RADIUS
                    && Math.abs(pos.getY() - anchor.getY()) <= STILL_RADIUS
                    && Math.abs(pos.getZ() - anchor.getZ()) <= STILL_RADIUS;
        }
    }
}
