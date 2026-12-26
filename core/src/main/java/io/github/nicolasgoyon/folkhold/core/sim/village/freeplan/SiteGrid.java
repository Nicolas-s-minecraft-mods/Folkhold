package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

/**
 * The ground of the site of a village: a square grid of columns, one cell for each block. The index of the cell (x, z)
 * is {@code z * size + x}.
 *
 * <p>A cell is blocked when a building or a street cannot go on it: water, a crevasse, or the top of a cliff. A cell is
 * a cliff when it is {@link #CLIFF_DROP} blocks or more above one of its 4 neighbors.
 */
public final class SiteGrid {
    /** The height difference that makes a cliff, in blocks. */
    public static final int CLIFF_DROP = 3;

    private final int size;
    private final int[] heights;
    private final boolean[] water;
    private final boolean[] crevasse;
    private final boolean[] blocked;
    private final double reach;

    /**
     * Makes a grid.
     *
     * @param size     the number of cells of a side
     * @param heights  the height of each cell, in blocks
     * @param water    the cells with water
     * @param crevasse the cells of a crevasse
     */
    public SiteGrid(int size, int[] heights, boolean[] water, boolean[] crevasse) {
        this(size, heights, water, crevasse, Double.POSITIVE_INFINITY);
    }

    private SiteGrid(int size, int[] heights, boolean[] water, boolean[] crevasse, double reach) {
        int cells = size * size;
        if (heights.length != cells || water.length != cells || crevasse.length != cells) {
            throw new IllegalArgumentException("The site needs " + cells + " cells");
        }
        this.size = size;
        this.heights = heights.clone();
        this.water = water.clone();
        this.crevasse = crevasse.clone();
        this.reach = reach;
        this.blocked = new boolean[cells];
        for (int i = 0; i < cells; i++) {
            blocked[i] = water[i] || crevasse[i] || cliff(i);
        }
    }

    /**
     * The same ground with a limit for the ground of a new village. The cells out of the limit are not barriers: the walls
     * and the gates go in front of them.
     *
     * @param radius the largest distance from the middle of the site, in cells
     * @return the grid with the limit
     */
    public SiteGrid within(double radius) {
        return new SiteGrid(size, heights, water, crevasse, radius);
    }

    /** True if a new village can take the cell (see {@link #within}). */
    boolean inReach(int cell) {
        double middle = (size - 1) / 2.0;
        int x = cell % size;
        int z = cell / size;
        return Math.hypot(x - middle, z - middle) <= reach;
    }

    private boolean cliff(int i) {
        for (int side = 0; side < Cells.SIDES; side++) {
            int j = neighbor(i, side);
            if (j >= 0 && heights[i] - heights[j] >= CLIFF_DROP) {
                return true;
            }
        }
        return false;
    }

    /** The number of cells of a side. */
    public int size() {
        return size;
    }

    /** The number of cells of the grid. */
    public int cells() {
        return heights.length;
    }

    /** The height of a cell, in blocks. */
    public int height(int cell) {
        return heights[cell];
    }

    /** True if the cell has water. */
    public boolean water(int cell) {
        return water[cell];
    }

    /** True if the cell is in a crevasse. */
    public boolean crevasse(int cell) {
        return crevasse[cell];
    }

    /** True if no building and no street can go on the cell. */
    public boolean blocked(int cell) {
        return blocked[cell];
    }

    /** The height difference between 2 cells, in blocks. */
    int step(int a, int b) {
        return Math.abs(heights[a] - heights[b]);
    }

    /**
     * The neighbor of a cell.
     *
     * @param cell the cell
     * @param side the side: 0 for east, 1 for west, 2 for south, 3 for north
     * @return the neighbor, or -1 out of the grid
     */
    int neighbor(int cell, int side) {
        int x = cell % size;
        int z = cell / size;
        return switch (side) {
            case 0 -> x < size - 1 ? cell + 1 : -1;
            case 1 -> x > 0 ? cell - 1 : -1;
            case 2 -> z < size - 1 ? cell + size : -1;
            default -> z > 0 ? cell - size : -1;
        };
    }
}
