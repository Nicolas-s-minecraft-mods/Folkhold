package io.github.nicolasgoyon.folkhold.world.village;

import io.github.nicolasgoyon.folkhold.world.entity.CaptainEntity;
import io.github.nicolasgoyon.folkhold.world.entity.FactionUnit;
import io.github.nicolasgoyon.folkhold.world.entity.GuardEntity;
import io.github.nicolasgoyon.folkhold.world.entity.RiderEntity;
import java.util.Comparator;
import java.util.List;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raider;

/**
 * The hunt of the last raiders of a raid at a faction village. The units stay at their stations, and a raider can stop
 * out of their sight: then no unit fights, and the raid does not end.
 *
 * <ul>
 *   <li>Start: no unit of the village fights for {@link #QUIET_TICKS} ticks during a raid.</li>
 *   <li>Hunters: the guards and the riders with no target. The archers stay on their towers, the healer and the golem
 *       stay in the village. The captain hunts only when the village has no guard and no rider.</li>
 *   <li>Target: the nearest raider in the chase area of the unit (see {@link FactionUnit#isInChaseArea}). A raider is
 *       not a target of the hunt in its first {@link #RAIDER_AGE} ticks: a new wave comes to the walls, where the
 *       garrison waits for it.</li>
 * </ul>
 */
public final class RaidHunts {
    /** The hunt starts after this time with no fight, in ticks. */
    public static final int QUIET_TICKS = 600;
    /** The smallest age of a raider in the hunt, in ticks. */
    public static final int RAIDER_AGE = 1200;

    private RaidHunts() {
    }

    /**
     * Gives a raider as target to each hunter.
     *
     * @param units the loaded units of the village
     * @param raid  the raid at the village
     * @return the number of units with a new target
     */
    public static int hunt(List<FactionUnit> units, Raid raid) {
        List<Raider> raiders = raid.getAllRaiders().stream()
                .filter(raider -> raider.isAlive() && raider.tickCount >= RAIDER_AGE).toList();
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
            Raider nearest = raiders.stream().filter(unit::canTargetFromHome)
                    .min(Comparator.comparingDouble(unit::distanceToSqr)).orElse(null);
            unit.setTarget(nearest);
            if (unit.getTarget() != null) {
                sent++;
            }
        }
        return sent;
    }
}
