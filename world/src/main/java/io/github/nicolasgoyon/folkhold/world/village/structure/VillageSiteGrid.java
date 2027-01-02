package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.core.sim.village.HeightGrid;
import io.github.nicolasgoyon.folkhold.core.sim.village.PlotTerrain;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.SiteGrid;
import io.github.nicolasgoyon.folkhold.world.level.TerrainCache;
import java.util.function.BiPredicate;
import java.util.function.IntBinaryOperator;

/**
 * The ground of a village site for the plan with a free outline ({@link SiteGrid}), before the generation of the
 * chunks.
 *
 * <p>The heights come from the grid columns of the {@link TerrainCache}, with an interpolation between them. The height
 * of a cell is the height of its surface, the surface of the water included. A cell has water when its floor is lower
 * than its surface. Lava is a barrier, as a crevasse. The caves and the ravines are not in the noise. The grid shows
 * an open ravine as a crevasse ({@link TerrainCache#ravine}). It does not show the caves.
 *
 * @param grid the cells
 * @param minX the X of the first cell in the world
 * @param minZ the Z of the first cell in the world
 */
public record VillageSiteGrid(SiteGrid grid, int minX, int minZ) {
    /**
     * The largest distance from the middle of the start chunk to a side of the grid, in blocks. The pieces of a
     * structure stay 8 chunks or less from its start chunk.
     */
    public static final int MAX_RADIUS = 128;

    /**
     * The distance between the ground of a village and the sides of the grid, in blocks. The walls, the towers and the
     * bridges are in the grid.
     */
    static final int SIDE_MARGIN = 12;
    /** The largest distance of the ground on stilts from the dry ground, in blocks. */
    private static final int STILTS_REACH = 20;

    /**
     * Reads the ground around a position. A village on this ground stays in a circle, {@link #SIDE_MARGIN} blocks or
     * more from the sides of the grid.
     *
     * @param terrain the terrain cache of the layout
     * @param x       the X of the middle
     * @param z       the Z of the middle
     * @param radius  the distance from the middle to each side, {@link #MAX_RADIUS} blocks or less
     * @return the grid
     */
    public static VillageSiteGrid read(TerrainCache terrain, int x, int z, int radius) {
        if (radius <= 0 || radius > MAX_RADIUS) {
            throw new IllegalArgumentException("Wrong radius of a site: " + radius);
        }
        int size = 2 * radius;
        int minX = x - radius;
        int minZ = z - radius;
        int[] heights = new int[size * size];
        boolean[] water = new boolean[size * size];
        boolean[] crevasse = new boolean[size * size];
        for (int i = 0; i < heights.length; i++) {
            int blockX = minX + i % size;
            int blockZ = minZ + i / size;
            heights[i] = HeightGrid.interpolate(blockX, blockZ, TerrainCache.GRID,
                    (cornerX, cornerZ) -> terrain.ground(cornerX, cornerZ).surface());
            int floor = HeightGrid.interpolate(blockX, blockZ, TerrainCache.GRID,
                    (cornerX, cornerZ) -> terrain.ground(cornerX, cornerZ).floor());
            if (floor < heights[i]) {
                PlotTerrain.Column nearest = terrain.ground(nearest(blockX), nearest(blockZ));
                crevasse[i] = nearest.lava();
                water[i] = !nearest.lava();
            } else {
                crevasse[i] = terrain.ravine(blockX, blockZ, heights[i]);
            }
        }
        return new VillageSiteGrid(new SiteGrid(size, heights, water, crevasse).within(radius - SIDE_MARGIN),
                minX, minZ);
    }

    /**
     * Reads the ground of the world, for the plan of a village that stands.
     *
     * @param minX   the smallest X
     * @param minZ   the smallest Z
     * @param size   the number of blocks of a side
     * @param height the Y of the top block of the terrain at a position (X, Z), water included
     * @param water  true for a position (X, Z) with water at the top
     * @return the grid
     */
    static VillageSiteGrid of(int minX, int minZ, int size, IntBinaryOperator height,
            BiPredicate<Integer, Integer> water) {
        int[] heights = new int[size * size];
        boolean[] wet = new boolean[size * size];
        for (int i = 0; i < heights.length; i++) {
            heights[i] = height.applyAsInt(minX + i % size, minZ + i / size) + 1;
            wet[i] = water.test(minX + i % size, minZ + i / size);
        }
        return new VillageSiteGrid(new SiteGrid(size, heights, wet, new boolean[size * size]), minX, minZ);
    }

    /** The coordinate of the nearest grid column. */
    private static int nearest(int coordinate) {
        return Math.floorDiv(coordinate + TerrainCache.GRID / 2, TerrainCache.GRID) * TerrainCache.GRID;
    }

    /** The same ground for a village that can have ground on the 2 banks of a river. */
    public VillageSiteGrid withTwoBanks() {
        return new VillageSiteGrid(grid.withTwoBanks(), minX, minZ);
    }

    /** The same ground for a village on the coast, with ground on stilts (see {@link SiteGrid#withStilts}). */
    public VillageSiteGrid withStilts() {
        return new VillageSiteGrid(grid.withStilts(STILTS_REACH), minX, minZ);
    }

    /** The X of a cell in the world. */
    public int x(int cell) {
        return minX + cell % grid.size();
    }

    /** The Z of a cell in the world. */
    public int z(int cell) {
        return minZ + cell / grid.size();
    }
}
