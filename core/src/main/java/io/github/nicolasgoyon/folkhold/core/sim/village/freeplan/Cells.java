package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.Arrays;
import java.util.function.IntPredicate;

/** Masks, distances and height windows on the cells of a {@link SiteGrid}. */
final class Cells {
    /** The number of sides of a cell. */
    static final int SIDES = 4;
    /** The distance of a cell that a search does not reach. */
    static final int FAR = Integer.MAX_VALUE;

    private Cells() {
    }

    /** Marks each cell that is {@code radius} cells or less from a cell of the mask, on the 2 axes. */
    static boolean[] dilate(int size, boolean[] mask, int radius) {
        boolean[] rows = new boolean[mask.length];
        boolean[] out = new boolean[mask.length];
        for (int line = 0; line < size; line++) {
            spread(mask, rows, line * size, 1, size, radius);
        }
        for (int line = 0; line < size; line++) {
            spread(rows, out, line, size, size, radius);
        }
        return out;
    }

    private static void spread(boolean[] from, boolean[] to, int start, int stride, int size, int radius) {
        int[] count = new int[size + 1];
        for (int k = 0; k < size; k++) {
            count[k + 1] = count[k] + (from[start + k * stride] ? 1 : 0);
        }
        for (int k = 0; k < size; k++) {
            to[start + k * stride] = count[Math.min(size, k + radius + 1)] > count[Math.max(0, k - radius)];
        }
    }

    /** Keeps each cell with all the cells at {@code radius} or less in the mask. */
    static boolean[] erode(int size, boolean[] mask, int radius) {
        return not(dilate(size, not(mask), radius));
    }

    private static boolean[] not(boolean[] mask) {
        boolean[] out = new boolean[mask.length];
        for (int i = 0; i < mask.length; i++) {
            out[i] = !mask[i];
        }
        return out;
    }

    /** Keeps the part of the mask that is connected to a cell. */
    static boolean[] component(SiteGrid site, boolean[] mask, int start) {
        boolean[] keep = new boolean[mask.length];
        if (mask[start]) {
            int[] distance = distance(site, new int[] {start}, i -> mask[i], false);
            for (int i = 0; i < keep.length; i++) {
                keep[i] = distance[i] != FAR;
            }
        }
        return keep;
    }

    /** Adds to the mask each cell that a walk out of the mask does not reach from the border of the grid. */
    static boolean[] fillHoles(SiteGrid site, boolean[] mask) {
        int size = site.size();
        boolean[] border = new boolean[mask.length];
        int count = 0;
        for (int i = 0; i < mask.length; i++) {
            int x = i % size;
            int z = i / size;
            border[i] = (x == 0 || z == 0 || x == size - 1 || z == size - 1) && !mask[i];
            count += border[i] ? 1 : 0;
        }
        int[] sources = new int[count];
        int next = 0;
        for (int i = 0; i < mask.length; i++) {
            if (border[i]) {
                sources[next++] = i;
            }
        }
        int[] distance = distance(site, sources, i -> !mask[i], false);
        boolean[] out = new boolean[mask.length];
        for (int i = 0; i < mask.length; i++) {
            out[i] = distance[i] == FAR;
        }
        return out;
    }

    /**
     * The number of steps from the nearest source to each cell, on the 4 sides.
     *
     * @param site     the site
     * @param sources  the cells at the distance 0
     * @param passable the cells that a walk can use
     * @param walk     true if a step goes up or down 1 block at most
     * @return the distances, {@link #FAR} for a cell with no walk
     */
    static int[] distance(SiteGrid site, int[] sources, IntPredicate passable, boolean walk) {
        int[] distance = new int[site.cells()];
        Arrays.fill(distance, FAR);
        int[] queue = new int[site.cells()];
        int tail = 0;
        for (int source : sources) {
            if (distance[source] == FAR) {
                distance[source] = 0;
                queue[tail++] = source;
            }
        }
        for (int head = 0; head < tail; head++) {
            int i = queue[head];
            for (int side = 0; side < SIDES; side++) {
                int j = site.neighbor(i, side);
                if (j >= 0 && distance[j] == FAR && passable.test(j) && (!walk || site.step(i, j) <= 1)) {
                    distance[j] = distance[i] + 1;
                    queue[tail++] = j;
                }
            }
        }
        return distance;
    }

    /** The number of steps from the nearest source to each cell, on the 4 sides and the 4 corners. */
    static int[] squareDistance(SiteGrid site, int[] sources, IntPredicate passable) {
        int size = site.size();
        int[] distance = new int[site.cells()];
        Arrays.fill(distance, FAR);
        int[] queue = new int[site.cells()];
        int tail = 0;
        for (int source : sources) {
            distance[source] = 0;
            queue[tail++] = source;
        }
        for (int head = 0; head < tail; head++) {
            int i = queue[head];
            for (int z = Math.max(0, i / size - 1); z <= Math.min(size - 1, i / size + 1); z++) {
                for (int x = Math.max(0, i % size - 1); x <= Math.min(size - 1, i % size + 1); x++) {
                    int j = z * size + x;
                    if (distance[j] == FAR && passable.test(j)) {
                        distance[j] = distance[i] + 1;
                        queue[tail++] = j;
                    }
                }
            }
        }
        return distance;
    }

    /** Marks the middle cell of each square window with a height range of {@code range} blocks or less. */
    static boolean[] flat(SiteGrid site, int window, int range) {
        int[] ranges = ranges(site, window, window);
        boolean[] flat = new boolean[site.cells()];
        for (int i = 0; i < flat.length; i++) {
            if (ranges[i] <= range) {
                flat[i + window / 2 * (site.size() + 1)] = true;
            }
        }
        return flat;
    }

    /**
     * The height range of each window of cells.
     *
     * @param site  the site
     * @param sizeX the number of cells of a window on the X axis
     * @param sizeZ the number of cells of a window on the Z axis
     * @return the range of each window at its cell with the smallest X and Z, {@link #FAR} for a window that goes out of
     *         the grid
     */
    static int[] ranges(SiteGrid site, int sizeX, int sizeZ) {
        int size = site.size();
        int[] low = new int[site.cells()];
        int[] high = new int[site.cells()];
        for (int z = 0; z < size; z++) {
            for (int x = 0; x + sizeX <= size; x++) {
                int i = z * size + x;
                low[i] = high[i] = site.height(i);
                for (int k = 1; k < sizeX; k++) {
                    low[i] = Math.min(low[i], site.height(i + k));
                    high[i] = Math.max(high[i], site.height(i + k));
                }
            }
        }
        int[] ranges = new int[site.cells()];
        Arrays.fill(ranges, FAR);
        for (int z = 0; z + sizeZ <= size; z++) {
            for (int x = 0; x + sizeX <= size; x++) {
                int i = z * size + x;
                int min = low[i];
                int max = high[i];
                for (int k = 1; k < sizeZ; k++) {
                    min = Math.min(min, low[i + k * size]);
                    max = Math.max(max, high[i + k * size]);
                }
                ranges[i] = max - min;
            }
        }
        return ranges;
    }
}
