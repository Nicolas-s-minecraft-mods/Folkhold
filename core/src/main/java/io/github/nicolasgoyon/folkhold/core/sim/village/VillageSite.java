package io.github.nicolasgoyon.folkhold.core.sim.village;

import java.util.function.IntBinaryOperator;

/**
 * The check of the terrain before a village starts. A village does not start on water or on the steepest slopes. A
 * village in a large deep water (an island, a peninsula, a coast) is a maritime village. The streets of the village
 * follow the terrain. The terrain adaptation and the foundations of the structure accept the other slopes. Over shallow
 * water, the buildings stand on stilts and the streets go on planks.
 *
 * <p>The check reads the surface of the terrain (the Y of the first free block, water included) on a square grid of
 * {@link #GRID} x {@link #GRID} points, {@link #STEP} blocks apart. The middle of the plaza is the middle of the grid.
 * The calculation of a surface takes time: the grid has few points.
 *
 * <ul>
 *   <li>The middle of the plaza is on water when its surface is higher than its floor (the top solid block).</li>
 *   <li>A point is low when its surface is at the sea level or lower: the sea, a lake or a river. A low point is deep
 *       when its water is deeper than {@link #MAX_SHALLOW_DEPTH} blocks. At most {@link #MAX_DEEP_PERCENT} percent of
 *       the points are deep, else the village is a maritime village. The check reads the floor of a point only when
 *       the point is low.</li>
 *   <li>The slope between 2 neighbor points is the difference of their surfaces, divided by {@link #STEP}. The mean
 *       slope of the pairs of neighbor points is at most {@link #MAX_SLOPE_PERCENT} percent.</li>
 * </ul>
 *
 * <p>The water rule of the heart (see {@link #check(int, int, int, IntBinaryOperator, IntBinaryOperator, int, int)})
 * reads 2 more grids around the middle. A point is wet when its surface is higher than its floor: water or lava.
 *
 * <ul>
 *   <li>The fine grid: {@link #WET_GRID} x {@link #WET_GRID} points, {@link #WET_STEP} blocks apart (radius 8). A site
 *       with too many wet points is refused: the plaza does not stand in a lake. A shore stays possible: the water can
 *       cover one side of the fine grid when it stays more than {@link #WET_STEP} blocks from the middle.</li>
 *   <li>The wide grid: {@link #WET_GRID} x {@link #WET_GRID} points, {@link #WIDE_STEP} blocks apart (radius 32), with
 *       a higher limit. A land site with too many wet points is refused: the core does not stand across a lake. A
 *       maritime site has no limit on the wide grid: the sea covers a large part of it.</li>
 * </ul>
 */
public final class VillageSite {
    /** The number of points on each side of the grid. */
    public static final int GRID = 3;
    /** The distance between 2 neighbor points of the grid, in blocks. */
    public static final int STEP = 32;
    /** The largest part of the deep points, in percent. */
    public static final int MAX_DEEP_PERCENT = 45;
    /** The deepest shallow water, in blocks: the buildings stand on stilts over it. */
    public static final int MAX_SHALLOW_DEPTH = 5;
    /** The largest mean slope between the neighbor points, in percent. */
    public static final int MAX_SLOPE_PERCENT = 40;
    /** The number of points on each side of the fine grid of the water rule. */
    public static final int WET_GRID = 5;
    /** The distance between 2 neighbor points of the fine grid of the water rule, in blocks. */
    public static final int WET_STEP = 4;
    /** The default largest part of the wet points of the fine grid, in percent. */
    public static final int MAX_WET_PERCENT = 25;
    /** The distance between 2 neighbor points of the wide grid of the water rule, in blocks. */
    public static final int WIDE_STEP = 16;
    /** The default largest part of the wet points of the wide grid, in percent. */
    public static final int MAX_WIDE_WET_PERCENT = 50;
    /** The value of the largest part of the wet points that turns off the water rule. */
    public static final int NO_WET_LIMIT = 100;

    /** The result of a check. */
    public enum Result {
        /** The village can start. */
        ACCEPTED,
        /** The middle of the plaza is on water. */
        WATER_IN_THE_MIDDLE,
        /**
         * The village can start as a maritime village: the middle is on land, and more than
         * {@link #MAX_DEEP_PERCENT} percent of the points are deep. An island, a peninsula or a coast.
         */
        MARITIME,
        /** The mean slope is too steep. */
        TOO_STEEP,
        /** Too many points of the fine grid around the middle are wet: the plaza is in a lake. */
        WET_HEART
    }

    private VillageSite() {
    }

    /**
     * Checks the terrain around the middle of a plaza. The check reads the surface of the other points of the grid
     * only when the middle is not on water.
     *
     * @param middleSurface the Y of the first free block above the middle, water included
     * @param middleFloor   the Y of the first free block above the top solid block of the middle
     * @param seaLevel      the sea level: a surface at this Y or lower is low
     * @param surface       the Y of the first free block above the terrain at an offset from the middle, water
     *                      included, from the offset on the X axis and the offset on the Z axis, in blocks
     * @param floor         the Y of the first free block above the top solid block at an offset from the middle,
     *                      from the offset on the X axis and the offset on the Z axis, in blocks
     * @return the result of the check
     */
    public static Result check(int middleSurface, int middleFloor, int seaLevel, IntBinaryOperator surface,
            IntBinaryOperator floor) {
        if (middleSurface > middleFloor) {
            return Result.WATER_IN_THE_MIDDLE;
        }
        int half = GRID / 2;
        int[] heights = new int[GRID * GRID];
        int deep = 0;
        for (int row = 0; row < GRID; row++) {
            for (int column = 0; column < GRID; column++) {
                int dx = (column - half) * STEP;
                int dz = (row - half) * STEP;
                boolean middle = dx == 0 && dz == 0;
                int height = middle ? middleSurface : surface.applyAsInt(dx, dz);
                heights[row * GRID + column] = height;
                if (height <= seaLevel
                        && height - (middle ? middleFloor : floor.applyAsInt(dx, dz)) > MAX_SHALLOW_DEPTH) {
                    deep++;
                }
            }
        }
        int differences = 0;
        int pairs = 0;
        for (int row = 0; row < GRID; row++) {
            for (int column = 0; column < GRID; column++) {
                int height = heights[row * GRID + column];
                if (column + 1 < GRID) {
                    differences += Math.abs(height - heights[row * GRID + column + 1]);
                    pairs++;
                }
                if (row + 1 < GRID) {
                    differences += Math.abs(height - heights[(row + 1) * GRID + column]);
                    pairs++;
                }
            }
        }
        if (100 * differences > MAX_SLOPE_PERCENT * pairs * STEP) {
            return Result.TOO_STEEP;
        }
        return 100 * deep > MAX_DEEP_PERCENT * GRID * GRID ? Result.MARITIME : Result.ACCEPTED;
    }

    /**
     * Checks the terrain around the middle of a plaza with the water rule of the heart. The check is the check with no
     * water rule (see {@link #check(int, int, int, IntBinaryOperator, IntBinaryOperator)}). Then a site that this check
     * accepts (a village or a maritime village) is refused when more than {@code maxWetPercent} percent of the points
     * of the fine grid are wet. A land site (not maritime) is also refused when more than {@code maxWideWetPercent}
     * percent of the points of the wide grid are wet (see {@link #wetPoints}). A steep site stays
     * {@link Result#TOO_STEEP}: the cave village has its own site.
     *
     * @param middleSurface     the Y of the first free block above the middle, water included
     * @param middleFloor       the Y of the first free block above the top solid block of the middle
     * @param seaLevel          the sea level: a surface at this Y or lower is low
     * @param surface           the Y of the first free block above the terrain at an offset from the middle, water
     *                          included, from the offset on the X axis and the offset on the Z axis, in blocks
     * @param floor             the Y of the first free block above the top solid block at an offset from the middle,
     *                          from the offset on the X axis and the offset on the Z axis, in blocks
     * @param maxWetPercent     the largest part of the wet points of the fine grid, in percent:
     *                          {@link #NO_WET_LIMIT} turns off this limit
     * @param maxWideWetPercent the largest part of the wet points of the wide grid, in percent:
     *                          {@link #NO_WET_LIMIT} turns off this limit
     * @return the result of the check
     */
    public static Result check(int middleSurface, int middleFloor, int seaLevel, IntBinaryOperator surface,
            IntBinaryOperator floor, int maxWetPercent, int maxWideWetPercent) {
        Result result = check(middleSurface, middleFloor, seaLevel, surface, floor);
        if (result != Result.ACCEPTED && result != Result.MARITIME) {
            return result;
        }
        int all = WET_GRID * WET_GRID;
        if (maxWetPercent < NO_WET_LIMIT && 100 * wetPoints(surface, floor, WET_STEP) > maxWetPercent * all) {
            return Result.WET_HEART;
        }
        if (result == Result.ACCEPTED && maxWideWetPercent < NO_WET_LIMIT
                && 100 * wetPoints(surface, floor, WIDE_STEP) > maxWideWetPercent * all) {
            return Result.WET_HEART;
        }
        return result;
    }

    /**
     * The number of wet points of a grid of {@link #WET_GRID} x {@link #WET_GRID} points around a dry middle: the
     * points with a surface higher than their floor (water or lava). The middle is dry, and the check does not read
     * it.
     *
     * @param surface the Y of the first free block above the terrain at an offset from the middle, fluids included
     * @param floor   the Y of the first free block above the top solid block at an offset from the middle
     * @param step    the distance between 2 neighbor points: {@link #WET_STEP} for the fine grid,
     *                {@link #WIDE_STEP} for the wide grid
     * @return the number of wet points, from 0 to {@code WET_GRID * WET_GRID - 1}
     */
    public static int wetPoints(IntBinaryOperator surface, IntBinaryOperator floor, int step) {
        int half = WET_GRID / 2;
        int wet = 0;
        for (int row = -half; row <= half; row++) {
            for (int column = -half; column <= half; column++) {
                if (row == 0 && column == 0) {
                    continue;
                }
                int dx = column * step;
                int dz = row * step;
                if (surface.applyAsInt(dx, dz) > floor.applyAsInt(dx, dz)) {
                    wet++;
                }
            }
        }
        return wet;
    }
}
