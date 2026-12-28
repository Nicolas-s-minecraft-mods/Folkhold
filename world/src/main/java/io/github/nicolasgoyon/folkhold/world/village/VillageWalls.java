package io.github.nicolasgoyon.folkhold.world.village;

import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import net.minecraft.core.BlockPos;

/**
 * The closed walls of a village and their gates, for the raiders (see {@link RaidMarch} and {@link RaidSpawns}).
 *
 * <ul>
 *   <li>In a village with a free outline, each closed wall has its {@link VillageGround}. The gates of the wall are the
 *       gates on the edge of this ground. An inner wall can have an opening for each street that has no gate: it
 *       closes no ground (see {@link #innerGates}).</li>
 *   <li>In another village, the walls are squares around the heart, and the gates are on the sides of these squares.
 *       The inner square goes through the nearest gate to the heart, and the outer square through the farthest
 *       gate.</li>
 * </ul>
 *
 * @param heart      the position of the heart
 * @param approaches the approaches of the gates of the village
 * @param grounds    the ground in each closed wall, the inner wall first, or no ground for a village with squares
 */
public record VillageWalls(BlockPos heart, List<VillageExits.Approach> approaches, List<VillageGround> grounds) {
    /** A position in front of a gate, at this distance from its line or nearer, is not in the wall of the gate. */
    private static final int GATE_FRONT = 2;
    /** The outline of an inner wall can be nearer to the heart than its gates by this distance, in blocks. */
    private static final int INNER_MARGIN = 4;

    /** Copies the lists. */
    public VillageWalls {
        approaches = List.copyOf(approaches);
        grounds = List.copyOf(grounds);
    }

    /**
     * The walls of a village with no free outline.
     *
     * @param heart      the position of the heart
     * @param approaches the approaches of the gates of the village
     */
    public VillageWalls(BlockPos heart, List<VillageExits.Approach> approaches) {
        this(heart, approaches, List.of());
    }

    /**
     * True if a position is in all the walls: no gate is between the position and the heart.
     *
     * @param pos the position
     * @return true in the walls, false for a village with no known gates
     */
    public boolean isInside(BlockPos pos) {
        if (approaches.isEmpty()) {
            return false;
        }
        return grounds.isEmpty() ? squareDistance(heart, pos) < gateDistances().min().orElse(0)
                : isIn(grounds.getFirst(), pos);
    }

    /**
     * True if a position is out of the outer wall.
     *
     * @param pos the position
     * @return true out of the walls, false for a village with no known gates
     */
    public boolean isOutside(BlockPos pos) {
        if (approaches.isEmpty()) {
            return false;
        }
        return grounds.isEmpty() ? squareDistance(heart, pos) > gateDistances().max().orElse(0)
                : !grounds.getLast().contains(pos.getX(), pos.getZ());
    }

    /**
     * True if a position is in the outer wall.
     *
     * @param pos the position
     * @return true in the outer wall, false for a village with no known gates
     */
    public boolean isInOuterWall(BlockPos pos) {
        return !approaches.isEmpty() && !isOutside(pos);
    }

    /**
     * True for a village with a free outline and an inner wall, closed or with openings: a town, a city or a capital.
     */
    public boolean hasInnerWall() {
        return !grounds.isEmpty() && approaches.stream().anyMatch(approach -> !isGateOf(approach, grounds.getLast()));
    }

    /**
     * True if a raider that was at the heart is out of a wall again. In a village with a free outline, each closed wall
     * counts, also when the raider is between 2 walls. In another village, only the outer wall counts: the gates of a
     * wall can be at different distances from the heart.
     *
     * @param pos the position of the raider
     * @return true if the raider must march again, false for a village with no known gates
     */
    public boolean isLockedOut(BlockPos pos) {
        return grounds.isEmpty() ? isOutside(pos) : isGateBetween(pos, heart);
    }

    /**
     * True if an entity must go through a gate to a target: the target is in a wall, and the entity is out of it.
     *
     * @param from the position of the entity
     * @param to   the position of the target
     * @return true if a wall is between them
     */
    public boolean isGateBetween(BlockPos from, BlockPos to) {
        return grounds.isEmpty() ? isInside(to) && !isInside(from)
                : grounds.stream().anyMatch(ground -> isIn(ground, to) && !isIn(ground, from));
    }

    /**
     * The approaches of the gates of the next wall on the way from a position to the heart. In a village with a free
     * outline, this wall is the outer one of the walls that do not contain the position. In another village, all the
     * gates count.
     *
     * @param pos the position
     * @return the approaches, or an empty list when the position is in all the walls or when the next wall has no
     *         known gate
     */
    public List<VillageExits.Approach> nextGates(BlockPos pos) {
        if (grounds.isEmpty()) {
            return isInside(pos) ? List.of() : approaches;
        }
        for (VillageGround ground : grounds.reversed()) {
            if (!isIn(ground, pos)) {
                return approaches.stream().filter(approach -> isGateOf(approach, ground)).toList();
            }
        }
        return List.of();
    }

    /**
     * The approach at a position.
     *
     * @param point the position of the approach ({@link VillageExits.Approach#point()})
     * @return the approach, or empty
     */
    public Optional<VillageExits.Approach> approachAt(BlockPos point) {
        return approaches.stream().filter(approach -> approach.point().equals(point)).findFirst();
    }

    /**
     * The approaches of the gates of the inner walls that a position can be out of. An inner wall is a wall of a free
     * outline that closes no ground: it can have openings, and its gates can close it. A position is in front of such a
     * gate, or at its distance from the heart or farther (less {@link #INNER_MARGIN} blocks): the walls are round.
     *
     * @param pos the position
     * @return the approaches
     */
    public List<VillageExits.Approach> innerGates(BlockPos pos) {
        return grounds.isEmpty() ? List.of() : approaches.stream()
                .filter(approach -> grounds.stream().noneMatch(ground -> isGateOf(approach, ground))
                        && (outward(approach, pos) > 0
                                || distance(pos) >= distance(middle(approach)) - INNER_MARGIN))
                .toList();
    }

    /**
     * The distance from the heart to the outer wall in a direction. A village with no known gates has no wall.
     *
     * @param angle the direction as an angle in radians (0 is east, {@code PI / 2} is south)
     * @return the distance in blocks, 0 with no wall
     */
    public double reach(double angle) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        if (grounds.isEmpty()) {
            return gateDistances().max().orElse(0) / Math.max(Math.abs(cos), Math.abs(sin));
        }
        VillageGround ground = grounds.getLast();
        int distance = 2 * ground.outline().size();
        while (distance > 0 && !ground.contains((int) Math.floor(heart.getX() + 0.5 + cos * distance),
                (int) Math.floor(heart.getZ() + 0.5 + sin * distance))) {
            distance--;
        }
        return distance;
    }

    /**
     * True if a position is in the wall of a ground. The ground contains the line of the wall and the row in front of
     * each gate: a position on the line of a gate, or in front of it, is not in the wall.
     */
    private boolean isIn(VillageGround ground, BlockPos pos) {
        return ground.contains(pos.getX(), pos.getZ()) && approaches.stream()
                .noneMatch(approach -> isGateOf(approach, ground) && isAtFront(approach, pos));
    }

    private static boolean isGateOf(VillageExits.Approach approach, VillageGround ground) {
        BlockPos gate = middle(approach);
        return ground.isGate(gate.getX(), gate.getZ());
    }

    /** True if a position is on the line of a gate or in front of it, with one position more on each side. */
    private static boolean isAtFront(VillageExits.Approach approach, BlockPos pos) {
        BlockPos middle = middle(approach);
        BlockPos out = RaidMarch.front(approach).subtract(middle);
        int front = outward(approach, pos);
        int side = Math.abs((pos.getX() - middle.getX()) * out.getZ() + (pos.getZ() - middle.getZ()) * out.getX());
        return front >= 0 && front <= GATE_FRONT && side <= approach.gates().size() / 2 + 1;
    }

    /** The horizontal distance of a position from the heart. */
    private double distance(BlockPos pos) {
        return Math.hypot(pos.getX() - heart.getX(), pos.getZ() - heart.getZ());
    }

    /** The distance of a position from the line of a gate, more than 0 on the outer side. */
    private static int outward(VillageExits.Approach approach, BlockPos pos) {
        BlockPos middle = middle(approach);
        BlockPos out = RaidMarch.front(approach).subtract(middle);
        return (pos.getX() - middle.getX()) * out.getX() + (pos.getZ() - middle.getZ()) * out.getZ();
    }

    private static BlockPos middle(VillageExits.Approach approach) {
        return approach.gates().get(approach.gates().size() / 2);
    }

    private IntStream gateDistances() {
        return approaches.stream().flatMap(approach -> approach.gates().stream())
                .mapToInt(gate -> squareDistance(heart, gate));
    }

    /**
     * The distance from a center to a position on the square around the center: the larger of the distances on the
     * X axis and on the Z axis.
     *
     * @param center the center
     * @param pos    the position
     * @return the distance, in blocks
     */
    public static int squareDistance(BlockPos center, BlockPos pos) {
        return Math.max(Math.abs(pos.getX() - center.getX()), Math.abs(pos.getZ() - center.getZ()));
    }
}
