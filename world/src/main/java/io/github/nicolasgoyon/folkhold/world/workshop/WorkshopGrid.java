package io.github.nicolasgoyon.folkhold.world.workshop;

import net.minecraft.core.BlockPos;

/**
 * The positions of the plots of the building workshop (see {@link Workshop}).
 *
 * <ul>
 *   <li>The plots are in rows of {@value #COLUMNS}, in square cells of {@value #CELL} blocks. The columns go to the east
 *       and the rows go to the south.</li>
 *   <li>The area of a plot is a square of {@value #AREA} blocks in its cell. The largest building of the workshop has
 *       this width and this depth.</li>
 *   <li>The street is a strip of {@value #STREET} blocks on the north side of the area. The front of each building is
 *       the first row of the area.</li>
 * </ul>
 */
public final class WorkshopGrid {
    /** The size of a cell: the area of a plot and the free blocks around it. */
    public static final int CELL = 48;
    /** The width and the depth of the area of a plot. */
    public static final int AREA = 40;
    /** The plots in a row. */
    public static final int COLUMNS = 16;
    /** The depth of the street in front of the area of a plot. */
    public static final int STREET = 4;
    /** The free blocks on the west side of the area, in the cell. */
    static final int WEST = 4;
    /** The blocks of the cell on the north side of the area: 2 free blocks, then the street. */
    static final int NORTH = 6;
    /** The first row of cells starts here: the spawn point (0, 0) is in front of it. */
    static final int FIRST_ROW_Z = 8;

    private WorkshopGrid() {
    }

    /**
     * The north-west corner of the area of a plot.
     *
     * @param index  the index of the plot, from 0
     * @param ground the Y of the top layer of the ground
     */
    public static BlockPos corner(int index, int ground) {
        return new BlockPos(index % COLUMNS * CELL + WEST, ground, index / COLUMNS * CELL + FIRST_ROW_Z + NORTH);
    }

    /**
     * The index of the plot with a position in its cell, or -1 for a position out of the grid.
     *
     * @param x the block X
     * @param z the block Z
     */
    public static int indexAt(int x, int z) {
        int column = Math.floorDiv(x, CELL);
        int row = Math.floorDiv(z - FIRST_ROW_Z, CELL);
        return column < 0 || column >= COLUMNS || row < 0 ? -1 : row * COLUMNS + column;
    }

    /**
     * The index of the first plot of the row after a plot.
     *
     * @param index the index of a plot
     */
    static int nextRow(int index) {
        return (index / COLUMNS + 1) * COLUMNS;
    }
}
