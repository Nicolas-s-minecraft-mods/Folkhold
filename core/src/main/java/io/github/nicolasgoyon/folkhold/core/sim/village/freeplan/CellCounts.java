package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.function.IntPredicate;

/** The number of marked cells in each rectangle of a grid. A count does not read the cells again. */
final class CellCounts {
    private final int size;
    private final int[] sums;

    CellCounts(int size, IntPredicate marked) {
        this.size = size;
        int line = size + 1;
        this.sums = new int[line * line];
        for (int z = 0; z < size; z++) {
            int run = 0;
            for (int x = 0; x < size; x++) {
                run += marked.test(z * size + x) ? 1 : 0;
                sums[(z + 1) * line + x + 1] = sums[z * line + x + 1] + run;
            }
        }
    }

    /** The marked cells of a rectangle. All the cells of a rectangle that goes out of the grid are marked. */
    int count(int x, int z, int sizeX, int sizeZ) {
        if (x < 0 || z < 0 || x + sizeX > size || z + sizeZ > size) {
            return sizeX * sizeZ;
        }
        int north = z * (size + 1);
        int south = (z + sizeZ) * (size + 1);
        return sums[south + x + sizeX] - sums[north + x + sizeX] - sums[south + x] + sums[north + x];
    }
}
