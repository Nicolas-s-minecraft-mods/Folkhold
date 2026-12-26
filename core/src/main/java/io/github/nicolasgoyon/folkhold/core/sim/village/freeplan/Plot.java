package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.ArrayList;
import java.util.List;

/**
 * The plot of a building.
 *
 * @param type     the name of the type of the building
 * @param x        the smallest X
 * @param z        the smallest Z
 * @param sizeX    the number of cells on the X axis
 * @param sizeZ    the number of cells on the Z axis
 * @param facing   the side with the entrance
 * @param entrance the cell in front of the middle of the entrance side
 * @param setback  the number of cells of the path from the entrance to the street, 0 when the entrance is on a street
 */
public record Plot(String type, int x, int z, int sizeX, int sizeZ, Facing facing, int entrance, int setback) {
    /** The middle cell on a site. */
    int center(SiteGrid site) {
        return (z + sizeZ / 2) * site.size() + x + sizeX / 2;
    }

    /** The street cell of the entrance: the entrance cell, or the end of its path. */
    int streetCell(SiteGrid site) {
        return entrance + setback * (facing.dz() * site.size() + facing.dx());
    }

    /** True if a cell is {@code margin} cells or less from the plot, on the 2 axes. */
    boolean near(int cellX, int cellZ, int margin) {
        return cellX >= x - margin && cellX < x + sizeX + margin && cellZ >= z - margin && cellZ < z + sizeZ + margin;
    }

    /** The distance of a cell from the plot on the 2 axes, 0 in the plot. */
    int distance(int cellX, int cellZ) {
        int gapX = Math.max(x - cellX, cellX - (x + sizeX - 1));
        int gapZ = Math.max(z - cellZ, cellZ - (z + sizeZ - 1));
        return Math.max(0, Math.max(gapX, gapZ));
    }

    /** The distance between the nearest cells of 2 plots: 1 when they touch, 0 when they overlap. */
    int distance(Plot other) {
        int gapX = Math.max(other.x - (x + sizeX), x - (other.x + other.sizeX));
        int gapZ = Math.max(other.z - (z + sizeZ), z - (other.z + other.sizeZ));
        return Math.max(0, Math.max(gapX, gapZ) + 1);
    }

    /** The cells of the plot and of the path of its entrance on a site. */
    List<Integer> cells(SiteGrid site) {
        List<Integer> cells = new ArrayList<>();
        for (int cellZ = z; cellZ < z + sizeZ; cellZ++) {
            for (int cellX = x; cellX < x + sizeX; cellX++) {
                cells.add(cellZ * site.size() + cellX);
            }
        }
        int out = facing.dz() * site.size() + facing.dx();
        for (int k = 0; k < setback; k++) {
            cells.add(entrance + out * k);
        }
        return cells;
    }
}
