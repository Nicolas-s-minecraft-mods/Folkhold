package io.github.nicolasgoyon.folkhold.world.village;

import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;

/**
 * The route of a raider on its march to a faction village (see {@link VillageRaids}). {@link VillageWalls} has the
 * walls of the village and the gates of each wall.
 *
 * <ul>
 *   <li>Outside a wall, the raider walks to the approach of the nearest gate of this wall that fits it: a gate that is
 *       wide and high enough for the raider or its vehicle when all its fence gates are open. When no gate fits, the
 *       raider walks to the approach of the nearest gate. The outer wall comes first.</li>
 *   <li>At the approach of an open gate, the raider goes through this gate to the heart. It keeps this gate until it
 *       is inside the wall.</li>
 *   <li>At the approach of a closed gate, the raider walks to the front of the gate and forces the gate (see
 *       {@code MarchOnVillageGoal}). When the gate opens, the raider goes through it to the heart. A gate that
 *       closes again in front of the raider is forced again. A raider with no complete path to the heart walks to the
 *       position behind the gate first. With no path through the gate, it goes to another gate.</li>
 *   <li>Inside all the closed walls, an inner wall of a free outline can stop the raider: it has openings, but its
 *       gates can be closed. A raider with no way to the heart goes to the nearest closed gate of an inner wall and
 *       forces it.</li>
 *   <li>Inside all the walls, or in a village with no known gates, the raider walks to the heart.</li>
 * </ul>
 */
public final class RaidMarch {
    /** The raider is at an approach at this distance from it, in blocks. */
    public static final double AT_APPROACH = 3.0;

    private RaidMarch() {
    }

    /**
     * One leg of the march.
     *
     * @param target   the position where the raider walks
     * @param entering the approach of the gate that the raider goes through, or null
     * @param forcing  the gate that the raider forces, or null when the gate is open or the raider is not at a gate
     */
    public record Leg(BlockPos target, @Nullable BlockPos entering, @Nullable VillageExits.Approach forcing) {
    }

    /**
     * The next leg of the march, in a village where all the gates fit the raider.
     *
     * @param walls      the walls of the village
     * @param isOpen     true for the approach of an open gate
     * @param pos        the position of the raider
     * @param entering   the approach of the gate that the raider goes through, from the previous leg, or null
     * @return the leg
     */
    public static Leg next(VillageWalls walls,
            Predicate<VillageExits.Approach> isOpen, BlockPos pos, @Nullable BlockPos entering) {
        return next(walls, isOpen, approach -> true, pos, entering);
    }

    /**
     * The next leg of the march.
     *
     * @param walls      the walls of the village
     * @param isOpen     true for the approach of an open gate
     * @param fits       true for the approach of a gate that fits the raider when all its fence gates are open
     * @param pos        the position of the raider
     * @param entering   the approach of the gate that the raider goes through, from the previous leg, or null
     * @return the leg
     */
    public static Leg next(VillageWalls walls,
            Predicate<VillageExits.Approach> isOpen, Predicate<VillageExits.Approach> fits, BlockPos pos,
            @Nullable BlockPos entering) {
        return toGate(walls.heart(), walls.nextGates(pos), isOpen, fits, pos, entering);
    }

    /**
     * The next leg of the march for a raider that is in all the closed walls and has no way to the heart: it goes to
     * the nearest closed gate of an inner wall (see {@link VillageWalls#innerGates}).
     *
     * @param walls    the walls of the village
     * @param isOpen   true for the approach of an open gate
     * @param fits     true for the approach of a gate that fits the raider when all its fence gates are open
     * @param pos      the position of the raider
     * @param entering the approach of the gate that the raider goes through, from the previous leg, or null
     * @return the leg, to the heart when no inner gate is closed
     */
    public static Leg nextInner(VillageWalls walls, Predicate<VillageExits.Approach> isOpen,
            Predicate<VillageExits.Approach> fits, BlockPos pos, @Nullable BlockPos entering) {
        return toGate(walls.heart(), walls.innerGates(pos).stream().filter(isOpen.negate()).toList(), isOpen, fits, pos,
                entering);
    }

    /** The leg to the nearest gate of a list that fits the raider, or to the heart with no gate. */
    private static Leg toGate(BlockPos heart, List<VillageExits.Approach> approaches,
            Predicate<VillageExits.Approach> isOpen, Predicate<VillageExits.Approach> fits, BlockPos pos,
            @Nullable BlockPos entering) {
        if (approaches.isEmpty()) {
            return new Leg(heart, null, null);
        }
        if (entering != null) {
            for (VillageExits.Approach approach : approaches) {
                if (approach.point().equals(entering)) {
                    return through(heart, approach, isOpen);
                }
            }
        }
        List<VillageExits.Approach> fitting = approaches.stream().filter(fits).toList();
        VillageExits.Approach nearest = (fitting.isEmpty() ? approaches : fitting).stream()
                .min(Comparator.comparingDouble(approach -> approach.point().distSqr(pos)))
                .orElseThrow();
        if (!nearest.point().closerThan(pos, AT_APPROACH)) {
            return new Leg(nearest.point(), null, null);
        }
        return through(heart, nearest, isOpen);
    }

    /** The leg through a gate: to the heart through an open gate, else to the front of the closed gate. */
    private static Leg through(BlockPos heart, VillageExits.Approach approach,
            Predicate<VillageExits.Approach> isOpen) {
        return isOpen.test(approach) ? new Leg(heart, approach.point(), null)
                : new Leg(front(approach), approach.point(), approach);
    }

    /**
     * The position in front of a gate, outside the palisade: one block from the middle fence gate, toward the
     * approach.
     *
     * @param approach the approach of the gate
     * @return the position
     */
    public static BlockPos front(VillageExits.Approach approach) {
        return onAxis(approach, 1);
    }

    /**
     * The position behind a gate, in the wall: 2 blocks from the middle fence gate, away from the approach.
     *
     * @param approach the approach of the gate
     * @return the position
     */
    public static BlockPos behind(VillageExits.Approach approach) {
        return onAxis(approach, -2);
    }

    /** The position at a distance from the middle fence gate, on the side of the approach when it is more than 0. */
    private static BlockPos onAxis(VillageExits.Approach approach, int distance) {
        BlockPos middle = approach.gates().get(approach.gates().size() / 2);
        int dx = approach.point().getX() - middle.getX();
        int dz = approach.point().getZ() - middle.getZ();
        return Math.abs(dx) >= Math.abs(dz) ? middle.offset(distance * Integer.signum(dx), 0, 0)
                : middle.offset(0, 0, distance * Integer.signum(dz));
    }
}
