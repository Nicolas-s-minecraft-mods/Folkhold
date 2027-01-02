package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The surface of the streets of a plan: the height of each street cell, the stairs and the lamps.
 *
 * <ul>
 *   <li>The plaza is flat. A street goes up or down to it with steps of 1 block.</li>
 *   <li>Each other cell on a center line has the height of the ground. A cell on a side has the height of the center
 *       line next to it. Thus a villager walks on each street with steps of 1 block or less.</li>
 *   <li>The street behind a gate with a bridge or a pier is not lower than the water. It goes down from there with
 *       steps of 1 block.</li>
 *   <li>A cell with a street cell 1 block higher next to it gets a stair that faces the higher cell. The stair goes
 *       along the street where this is possible.</li>
 *   <li>The lamps stand next to the streets, on free ground, with {@link #LAMP_DISTANCE} cells or more between
 *       them.</li>
 * </ul>
 */
public final class StreetSurface {
    /** The smallest distance between 2 lamps, in cells. */
    public static final int LAMP_DISTANCE = 10;
    /** The distance from the line of a gate to the street behind its rows, in cells. */
    private static final int GATE_ROWS = 2;
    private static final int NONE = Integer.MIN_VALUE;

    private final SiteGrid site;
    private final int[] heights;
    private final List<Integer> lamps;

    private StreetSurface(SiteGrid site, int[] heights, List<Integer> lamps) {
        this.site = site;
        this.heights = heights;
        this.lamps = List.copyOf(lamps);
    }

    /** The surface of the streets of a plan. */
    static StreetSurface of(PlanDraft draft) {
        SiteGrid site = draft.site;
        int[] heights = new int[site.cells()];
        Arrays.fill(heights, NONE);
        for (Street street : draft.streets) {
            for (int cell : street.path()) {
                heights[cell] = nearPlaza(draft, cell);
            }
        }
        for (Street street : draft.streets) {
            for (int cell : street.path()) {
                for (int side = 0; side < Cells.SIDES; side++) {
                    int j = site.neighbor(cell, side);
                    if (j >= 0 && draft.street(j) && heights[j] == NONE) {
                        heights[j] = heights[cell];
                    }
                }
            }
        }
        return new StreetSurface(site, heights, lamps(draft));
    }

    /**
     * The height of the street on a cell: the height of the ground, or of the water near a gate on water. It has 1
     * block of difference from the plaza at most for each cell away from it.
     */
    static int nearPlaza(PlanDraft draft, int cell) {
        Plaza plaza = draft.ground.plaza();
        int distance = plaza.distance(cell % draft.site.size(), cell / draft.site.size());
        int height = Math.max(draft.site.height(cell), nearWater(draft, cell));
        return Math.clamp(height, plaza.height() - distance, plaza.height() + distance);
    }

    /**
     * The lowest height of a cell near the gates on water: the height of the water on the rows of a gate and on the
     * street behind them, then 1 block less for each cell away from them.
     */
    private static int nearWater(PlanDraft draft, int cell) {
        SiteGrid site = draft.site;
        int size = site.size();
        int lowest = NONE;
        for (Gate gate : draft.ground.gates()) {
            int away = Math.max(Math.abs(cell % size - gate.cell() % size), Math.abs(cell / size - gate.cell() / size));
            for (int i : gate.span()) {
                if (site.water(i)) {
                    lowest = Math.max(lowest, site.height(i) - Math.max(0, away - GATE_ROWS));
                }
            }
        }
        return lowest;
    }

    private static List<Integer> lamps(PlanDraft draft) {
        SiteGrid site = draft.site;
        int size = site.size();
        List<Integer> lamps = new ArrayList<>();
        for (Street street : draft.streets) {
            for (int cell : street.path()) {
                for (Facing side : Facing.values()) {
                    int x = cell % size + 2 * side.dx();
                    int z = cell / size + 2 * side.dz();
                    if (x >= 0 && z >= 0 && x < size && z < size && lampGround(draft, z * size + x)
                            && lamps.stream().noneMatch(lamp -> Math.max(Math.abs(lamp % size - x),
                                    Math.abs(lamp / size - z)) < LAMP_DISTANCE)) {
                        lamps.add(z * size + x);
                    }
                }
            }
        }
        return lamps;
    }

    /** True if a cell is free ground of the village: no street, no plot, no plaza and no line of a wall. */
    private static boolean lampGround(PlanDraft draft, int cell) {
        return draft.ground.outerWall().inside(cell) && !draft.site.blocked(cell) && !draft.site.deck(cell)
                && !draft.open(cell)
                && !draft.occupied(cell) && draft.ground.walls().stream().noneMatch(wall -> wall.line(cell));
    }

    /** True if a cell is in a street. */
    public boolean street(int cell) {
        return heights[cell] != NONE;
    }

    /** The height of the surface of a street cell, in the unit of the heights of the site. */
    public int height(int cell) {
        if (!street(cell)) {
            throw new IllegalArgumentException("No street on the cell " + cell);
        }
        return heights[cell];
    }

    /** The side that the stair on a street cell faces, empty for no stair. */
    public Optional<Facing> stair(int cell) {
        Optional<Facing> stair = Optional.empty();
        for (Facing side : Facing.values()) {
            if (step(cell, side) == 1) {
                // The best stair has a street cell at its foot.
                if (step(cell, opposite(side)) == 0) {
                    return Optional.of(side);
                }
                stair = stair.isEmpty() ? Optional.of(side) : stair;
            }
        }
        return stair;
    }

    /** The step from a street cell to the street cell on a side, {@link #NONE} with no street there. */
    private int step(int cell, Facing side) {
        int x = cell % site.size() + side.dx();
        int z = cell / site.size() + side.dz();
        if (x < 0 || z < 0 || x >= site.size() || z >= site.size() || !street(z * site.size() + x)) {
            return NONE;
        }
        return heights[z * site.size() + x] - height(cell);
    }

    private static Facing opposite(Facing side) {
        return switch (side) {
            case EAST -> Facing.WEST;
            case WEST -> Facing.EAST;
            case NORTH -> Facing.SOUTH;
            case SOUTH -> Facing.NORTH;
        };
    }

    /** The cells of the lamps. */
    public List<Integer> lamps() {
        return lamps;
    }
}
