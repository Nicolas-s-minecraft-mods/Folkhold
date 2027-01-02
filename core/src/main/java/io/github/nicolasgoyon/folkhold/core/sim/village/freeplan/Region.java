package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.Arrays;
import java.util.PriorityQueue;
import java.util.function.IntPredicate;

/**
 * The ground that a village can reach from its plaza, the nearest good ground first.
 *
 * <p>A flood goes from the plaza with steps of {@link #MAX_STEP} blocks or less. It stays {@link #MAX_RISE} blocks or
 * less above or below the plaza. The cost of a cell is the length of the path from the plaza, plus {@link #RISE_COST}
 * for each block of climb. The flood of a new village stays in the reach of the site ({@link SiteGrid#inReach}).
 */
final class Region {
    /** The largest step between 2 cells, in blocks. */
    static final int MAX_STEP = 1;
    /** The largest height difference from the plaza, in blocks. */
    static final int MAX_RISE = 12;
    private static final double RISE_COST = 2.0;
    /** The cost of a cell on stilts: the village takes the dry ground first. */
    private static final double STILTS_COST = 0.5;
    private static final double DIAGONAL = Math.sqrt(2.0);
    /** The window of the usable ground: the footprint of a small home. */
    private static final int USABLE_WINDOW = 9;
    private static final int USABLE_RANGE = 3;

    private final SiteGrid site;
    private final double[] cost;
    private final int[] ranked;
    private int count;

    private record Node(double cost, int cell) implements Comparable<Node> {
        @Override
        public int compareTo(Node other) {
            int byCost = Double.compare(cost, other.cost);
            return byCost != 0 ? byCost : Integer.compare(cell, other.cell);
        }
    }

    Region(SiteGrid site, Plaza plaza) {
        this(site, plaza.cells(site), plaza.height(), i -> !site.inReach(i));
    }

    /**
     * The ground around some cells.
     *
     * @param site    the site
     * @param sources the cells with no cost
     * @param height  the height of the plaza
     * @param closed  the cells that the flood does not enter
     */
    Region(SiteGrid site, int[] sources, int height, IntPredicate closed) {
        this.site = site;
        this.cost = new double[site.cells()];
        this.ranked = new int[site.cells()];
        flood(sources, height, closed);
    }

    private void flood(int[] sources, int height, IntPredicate closed) {
        Arrays.fill(cost, Double.POSITIVE_INFINITY);
        PriorityQueue<Node> queue = new PriorityQueue<>();
        for (int cell : sources) {
            cost[cell] = 0.0;
            queue.add(new Node(0.0, cell));
        }
        boolean[] done = new boolean[site.cells()];
        int size = site.size();
        while (!queue.isEmpty()) {
            int i = queue.remove().cell;
            if (done[i]) {
                continue;
            }
            done[i] = true;
            ranked[count++] = i;
            for (int dz = -1; dz <= 1; dz++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int x = i % size + dx;
                    int z = i / size + dz;
                    if ((dx == 0 && dz == 0) || x < 0 || z < 0 || x >= size || z >= size) {
                        continue;
                    }
                    int j = z * size + x;
                    boolean diagonal = dx != 0 && dz != 0;
                    if (done[j] || site.blocked(j) || closed.test(j) || site.step(i, j) > MAX_STEP
                            || Math.abs(site.height(j) - height) > MAX_RISE
                            || (diagonal && !corner(i, i + dx, j) && !corner(i, i + dz * size, j))) {
                        continue;
                    }
                    double next = cost[i] + (diagonal ? DIAGONAL : 1.0) + RISE_COST * site.step(i, j)
                            + (site.stilts(j) ? STILTS_COST : 0.0);
                    if (next < cost[j]) {
                        cost[j] = next;
                        queue.add(new Node(next, j));
                    }
                }
            }
        }
    }

    /** True if a walk goes from a cell to its diagonal neighbor through a side cell. */
    private boolean corner(int from, int side, int to) {
        return !site.blocked(side) && site.step(from, side) <= MAX_STEP && site.step(side, to) <= MAX_STEP;
    }

    /** The cost of the path from the plaza to a cell, infinite for a cell with no path. */
    double cost(int cell) {
        return cost[cell];
    }

    /** The number of cells with a cost of {@code limit} or less. */
    int within(double limit) {
        int cells = 0;
        while (cells < count && cost[ranked[cells]] <= limit) {
            cells++;
        }
        return cells;
    }

    /** The number of cells with a path from the plaza. */
    int size() {
        return count;
    }

    /** The cell at a rank: the rank 0 has the lowest cost. */
    int ranked(int rank) {
        return ranked[rank];
    }

    /**
     * The number of cells to take for an area. Only the cells on flat ground count, thus the village goes along a shelf
     * and does not take the steep ground.
     *
     * @param area the number of usable cells
     * @return the number of cells, all the cells of the region when the ground is short
     */
    int cellsFor(int area) {
        boolean[] usable = Cells.flat(site, USABLE_WINDOW, USABLE_RANGE);
        int found = 0;
        for (int k = 0; k < count; k++) {
            found += usable[ranked[k]] ? 1 : 0;
            if (found >= area) {
                return k + 1;
            }
        }
        return count;
    }

    /** The number of cells on flat ground, with a path from the plaza. */
    int usable() {
        boolean[] usable = Cells.flat(site, USABLE_WINDOW, USABLE_RANGE);
        return (int) Arrays.stream(ranked, 0, count).filter(cell -> usable[cell]).count();
    }
}
