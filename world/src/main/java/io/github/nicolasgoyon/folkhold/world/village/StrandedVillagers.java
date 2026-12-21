package io.github.nicolasgoyon.folkhold.world.village;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.construction.VillageRescues;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * The move out of a place with no way: the last rule for a blocked villager (see {@link BlockedVillagers}) that no
 * other rule gets out. For example a villager in a deep hole at night: the builders sleep, and no rescue (see
 * {@link VillageRescues}) comes before the morning.
 *
 * <ul>
 *   <li>The rule covers the villagers of the village, the builders and the handymen too. The units of the garrison
 *       are not in the rule.</li>
 *   <li>A villager is stranded when it is blocked for {@value #WAIT_TICKS} ticks with no rescue by a builder. A
 *       rescue with a builder (see {@link VillageRescues#isReached}) starts the time again: the visible rescue of a
 *       builder comes first.</li>
 *   <li>A stranded villager moves directly to the nearest dry position near its bed, with a way to the bed (see
 *       {@link FolkNavigation#moveNear}). A villager with no bed moves near the heart, with a way to the heart.</li>
 *   <li>The move occurs only with no player {@value #PLAYER_DISTANCE} blocks from the villager or nearer, and from
 *       the position of the move or nearer: a player does not see the villager go away.</li>
 *   <li>A villager moves one time each {@value #MOVE_TICKS} ticks at most.</li>
 *   <li>A villager does not move again from a position {@value #GUARD_DISTANCE} blocks from the position of its last
 *       move or nearer (on each axis). Thus a villager that goes back into the same place gets no loop of moves.</li>
 *   <li>A villager in a bed, on a mount or not on the ground does not move.</li>
 *   <li>Each move writes a line in the debug log: the villager, the 2 positions, and the cause of no rescue.</li>
 *   <li>The data is not saved: after a load, the villagers wait for the delays again.</li>
 * </ul>
 */
public final class StrandedVillagers {
    /** A blocked villager with no rescue by a builder for this time moves out of its place, in ticks (90 s). */
    public static final int WAIT_TICKS = 1800;
    /** A villager moves out of a place one time each this number of ticks at most (5 minutes). */
    public static final int MOVE_TICKS = 6000;
    /** A villager does not move again from this number of blocks from its last move or nearer. */
    public static final int GUARD_DISTANCE = 7;
    /** A move occurs only with no player this number of blocks from the villager or nearer. */
    public static final int PLAYER_DISTANCE = 8;
    /** The way to the bed reaches the bed at this distance or nearer, in blocks. */
    private static final int BED_DISTANCE = 1;

    /** The start of the time with no rescue of each blocked villager. */
    private final Map<UUID, Long> since = new HashMap<>();
    /** The game time of the last move of each villager. */
    private final Map<UUID, Long> movedAt = new HashMap<>();
    /** The position of the last move of each villager: the position before the move. */
    private final Map<UUID, BlockPos> movedFrom = new HashMap<>();

    /**
     * Moves the stranded villagers of a village out of their places. The village heart calls it at each check of the
     * villagers, after the update of the blocked villagers and of the rescues.
     *
     * @param level     the level
     * @param heart     the position of the heart
     * @param villagers the loaded villagers of the village
     * @param blocked   the blocked villagers of the village
     * @param rescues   the rescues of the village
     * @param now       the game time
     * @return the number of villagers that move
     */
    public int update(ServerLevel level, BlockPos heart, List<Villager> villagers, BlockedVillagers blocked,
            VillageRescues rescues, long now) {
        int count = 0;
        for (Villager villager : villagers) {
            UUID id = villager.getUUID();
            if (!blocked.isBlocked(id)) {
                since.remove(id);
                continue;
            }
            if (rescues.isReached(id)) {
                since.put(id, now);
                continue;
            }
            long start = since.computeIfAbsent(id, key -> now);
            if (now - start < WAIT_TICKS || now - movedAt.getOrDefault(id, Long.MIN_VALUE / 2) < MOVE_TICKS
                    || villager.isSleeping() || villager.isPassenger() || !villager.onGround()) {
                continue;
            }
            BlockPos from = villager.blockPosition().immutable();
            BlockPos last = movedFrom.get(id);
            if (last != null && isNear(from, last, GUARD_DISTANCE)) {
                continue;
            }
            if (isNearPlayer(level, from)) {
                continue;
            }
            Optional<BlockPos> bed = VillageHomes.home(level, villager);
            BlockPos place = bed.orElse(heart);
            int closeEnough = bed.isPresent() ? BED_DISTANCE : BlockedVillagers.HEART_DISTANCE;
            String cause = rescues.noRescueCause(level, heart, id);
            Optional<BlockPos> to = FolkNavigation.moveNear(level, villager, place, closeEnough,
                    pos -> isNearPlayer(level, pos));
            if (to.isEmpty()) {
                continue;
            }
            FolkholdWorld.LOGGER.debug("Stranded villager {} {} at {} moves to {} near its {} {}: blocked for {} ticks,"
                    + " {}", villager.getVillagerData().profession().value(), id, from.toShortString(),
                    to.get().toShortString(), bed.isPresent() ? "bed" : "heart", place.toShortString(), now - start,
                    cause);
            movedFrom.put(id, from);
            movedAt.put(id, now);
            since.remove(id);
            rescues.forget(level, id);
            count++;
        }
        return count;
    }

    /**
     * The position of the last move of a villager: the position before the move.
     *
     * @param id the UUID of the villager
     * @return the position, or empty with no move
     */
    public Optional<BlockPos> lastMove(UUID id) {
        return Optional.ofNullable(movedFrom.get(id));
    }

    /** True if 2 positions are this number of blocks apart or nearer, on each axis. */
    private static boolean isNear(BlockPos pos, BlockPos other, int distance) {
        return Math.abs(pos.getX() - other.getX()) <= distance && Math.abs(pos.getY() - other.getY()) <= distance
                && Math.abs(pos.getZ() - other.getZ()) <= distance;
    }

    /** True if a player that is alive and not a spectator is {@value #PLAYER_DISTANCE} blocks from a position. */
    private static boolean isNearPlayer(ServerLevel level, BlockPos pos) {
        return level.hasNearbyAlivePlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, PLAYER_DISTANCE);
    }
}
