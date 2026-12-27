package io.github.nicolasgoyon.folkhold.world.village;

import io.github.nicolasgoyon.folkhold.world.entity.ArcherEntity;
import io.github.nicolasgoyon.folkhold.world.entity.CaptainEntity;
import io.github.nicolasgoyon.folkhold.world.entity.FactionUnit;
import io.github.nicolasgoyon.folkhold.world.entity.GuardEntity;
import io.github.nicolasgoyon.folkhold.world.entity.RiderEntity;
import java.util.Comparator;
import java.util.List;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raider;

/**
 * The moves of the garrison of a faction village during a raid.
 *
 * <ul>
 *   <li>Rally ({@link #gather}): in a village with an inner wall, the units come together at the heart, the target of
 *       the raiders, and attack the raiders that come near it (see {@link FactionUnit#rally}). Their stations at the
 *       outer wall are too far from each other: a wave kills the units one after the other. The archers stay on their
 *       towers. In a smaller village, the units stay at their stations.</li>
 *   <li>Hunt ({@link #hunt}): the guards and the riders with no target attack the nearest raider in their chase area
 *       (see {@link FactionUnit#isInChaseArea}). The archers stay on their towers, the healer and the golem stay in the
 *       village. The captain hunts only when the village has no guard and no rider.</li>
 *   <li>Raiders of the hunt: a raider is not a target in its first {@link #RAIDER_AGE} ticks, the time of its march to
 *       the heart. Then a raider in the outer wall is a target. A raider out of the walls is a target when no unit of
 *       the village fights for {@link #QUIET_TICKS} ticks. Thus a raider that stops out of the sight of the units does
 *       not keep the raid open.</li>
 * </ul>
 */
public final class RaidHunts {
    /** The hunt out of the walls starts after this time with no fight, in ticks. */
    public static final int QUIET_TICKS = 600;
    /** The smallest age of a raider in the hunt, in ticks. */
    public static final int RAIDER_AGE = 1200;
    /** A call to the heart ends after this time with no new call, in ticks. */
    static final int RALLY_TICKS = 60;

    private RaidHunts() {
    }

    /**
     * Calls the units that are not archers to the heart, in a village with an inner wall.
     *
     * @param units the loaded units of the village
     * @param walls the walls of the village
     */
    public static void gather(List<FactionUnit> units, VillageWalls walls) {
        if (!walls.hasInnerWall()) {
            return;
        }
        for (FactionUnit unit : units) {
            if (!(unit instanceof ArcherEntity)) {
                unit.rally(walls.heart(), RALLY_TICKS);
            }
        }
    }

    /**
     * Gives a raider as target to each hunter.
     *
     * @param units the loaded units of the village
     * @param raid  the raid at the village
     * @param walls the walls of the village
     * @param quiet true when no unit of the village fights for {@link #QUIET_TICKS} ticks
     * @return the number of units with a new target
     */
    public static int hunt(List<FactionUnit> units, Raid raid, VillageWalls walls, boolean quiet) {
        List<Raider> raiders = raid.getAllRaiders().stream()
                .filter(raider -> raider.isAlive() && raider.tickCount >= RAIDER_AGE
                        && (quiet || walls.isInOuterWall(raider.blockPosition()))).toList();
        if (raiders.isEmpty()) {
            return 0;
        }
        List<FactionUnit> hunters = units.stream()
                .filter(unit -> unit instanceof RiderEntity
                        || (unit instanceof GuardEntity && !(unit instanceof CaptainEntity)))
                .toList();
        if (hunters.isEmpty()) {
            hunters = units.stream().filter(CaptainEntity.class::isInstance).toList();
        }
        int sent = 0;
        for (FactionUnit unit : hunters) {
            if (unit.getTarget() != null) {
                continue;
            }
            Raider nearest = raiders.stream().filter(raider -> unit.isInChaseArea(raider.blockPosition()))
                    .min(Comparator.comparingDouble(unit::distanceToSqr)).orElse(null);
            unit.setTarget(nearest);
            if (unit.getTarget() != null) {
                sent++;
            }
        }
        return sent;
    }
}
