package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.Arrays;
import java.util.Optional;

/**
 * The plaza of a village: a square of {@link #SIZE} cells on flat ground.
 *
 * @param x      the smallest X
 * @param z      the smallest Z
 * @param height the middle height of its cells, in blocks
 */
public record Plaza(int x, int z, int height) {
    /** The number of cells of a side. */
    public static final int SIZE = 15;
    /** The largest height difference in the plaza, in blocks. */
    static final int MAX_RANGE = 2;
    /** The largest distance of the plaza from the middle of the site, in cells. */
    static final int SEARCH_RADIUS = 48;
    private static final int SEARCH_STEP = 8;
    private static final int SCORE_RADIUS = 40;
    private static final int SCORE_STEP = 4;
    /** The flat ground that each village needs, in cells: a hamlet has all its buildings on it. */
    public static final int MIN_GROUND = 1500;
    /** The flat ground that a village needs for each of its plots, in cells. */
    private static final int PLOT_GROUND = 110;

    private record Candidate(int score, int distance, Plaza plaza) {
        boolean before(Candidate other) {
            if (score != other.score) {
                return score > other.score;
            }
            if (distance != other.distance) {
                return distance < other.distance;
            }
            return plaza.z != other.plaza.z ? plaza.z < other.plaza.z : plaza.x < other.plaza.x;
        }
    }

    /** The X of the middle cell. */
    public int centerX() {
        return x + SIZE / 2;
    }

    /** The Z of the middle cell. */
    public int centerZ() {
        return z + SIZE / 2;
    }

    /** The middle cell on a site. */
    int center(SiteGrid site) {
        return centerZ() * site.size() + centerX();
    }

    /** The distance of a cell from the plaza on the 2 axes, 0 in the plaza. */
    int distance(int cellX, int cellZ) {
        int gapX = Math.max(x - cellX, cellX - (x + SIZE - 1));
        int gapZ = Math.max(z - cellZ, cellZ - (z + SIZE - 1));
        return Math.max(0, Math.max(gapX, gapZ));
    }

    /** True for a cell of the plaza. */
    public boolean contains(int cellX, int cellZ) {
        return distance(cellX, cellZ) == 0;
    }

    /** The cells of the plaza on a site, row by row. */
    int[] cells(SiteGrid site) {
        int[] cells = new int[SIZE * SIZE];
        for (int k = 0; k < cells.length; k++) {
            cells[k] = (z + k / SIZE) * site.size() + x + k % SIZE;
        }
        return cells;
    }

    /**
     * Finds the flat position near the middle of the site with the most good ground around it. Good ground is not
     * blocked and is {@link Region#MAX_RISE} blocks or less above or below the plaza. With no flat position, the plaza
     * is at the middle.
     *
     * @param site the site
     * @return the plaza
     */
    public static Plaza find(SiteGrid site) {
        return findFlat(site).orElseGet(() -> {
            int corner = site.size() / 2 - SIZE / 2;
            int[] heights = sortedHeights(site, new Plaza(corner, corner, 0));
            return new Plaza(corner, corner, heights[heights.length / 2]);
        });
    }

    /**
     * Finds the plaza as {@link #find}, only with enough ground for a village: the plaza is flat and not blocked, and a
     * walk goes from it to enough flat cells.
     *
     * @param site   the site
     * @param ground the flat ground that the village needs, in cells (see {@link #ground})
     * @return the plaza, or empty if the site has too little ground
     */
    public static Optional<Plaza> findWithGround(SiteGrid site, int ground) {
        return findFlat(site).filter(plaza -> new Region(site, plaza).usable() >= ground);
    }

    /**
     * The flat ground that a village needs.
     *
     * @param plots the plots of the village, with the spare plots
     * @return the ground, in cells
     */
    public static int ground(int plots) {
        return Math.max(MIN_GROUND, plots * PLOT_GROUND);
    }

    private static Optional<Plaza> findFlat(SiteGrid site) {
        if (site.size() < SIZE) {
            throw new IllegalArgumentException("The site is smaller than the plaza: " + site.size());
        }
        int middle = site.size() / 2;
        Candidate best = null;
        int steps = SEARCH_RADIUS / SEARCH_STEP;
        for (int dz = -steps; dz <= steps; dz++) {
            for (int dx = -steps; dx <= steps; dx++) {
                int distance = (dx * dx + dz * dz) * SEARCH_STEP * SEARCH_STEP;
                if (distance > SEARCH_RADIUS * SEARCH_RADIUS) {
                    continue;
                }
                Candidate candidate = candidate(site, middle + dx * SEARCH_STEP, middle + dz * SEARCH_STEP, distance);
                if (candidate != null && (best == null || candidate.before(best))) {
                    best = candidate;
                }
            }
        }
        return Optional.ofNullable(best).map(Candidate::plaza);
    }

    private static Candidate candidate(SiteGrid site, int centerX, int centerZ, int distance) {
        Plaza place = new Plaza(centerX - SIZE / 2, centerZ - SIZE / 2, 0);
        if (place.x < 0 || place.z < 0 || place.x + SIZE > site.size() || place.z + SIZE > site.size()
                || Arrays.stream(place.cells(site)).anyMatch(site::barrier)) {
            return null;
        }
        int[] heights = sortedHeights(site, place);
        if (heights[heights.length - 1] - heights[0] > MAX_RANGE) {
            return null;
        }
        Plaza plaza = new Plaza(place.x, place.z, heights[heights.length / 2]);
        return new Candidate(score(site, plaza), distance, plaza);
    }

    private static int[] sortedHeights(SiteGrid site, Plaza plaza) {
        return Arrays.stream(plaza.cells(site)).map(site::height).sorted().toArray();
    }

    private static int score(SiteGrid site, Plaza plaza) {
        int score = 0;
        for (int dz = -SCORE_RADIUS; dz <= SCORE_RADIUS; dz += SCORE_STEP) {
            for (int dx = -SCORE_RADIUS; dx <= SCORE_RADIUS; dx += SCORE_STEP) {
                int px = plaza.centerX() + dx;
                int pz = plaza.centerZ() + dz;
                if (dx * dx + dz * dz > SCORE_RADIUS * SCORE_RADIUS || px < 0 || pz < 0 || px >= site.size()
                        || pz >= site.size()) {
                    continue;
                }
                int cell = pz * site.size() + px;
                if (!site.blocked(cell) && Math.abs(site.height(cell) - plaza.height) <= Region.MAX_RISE) {
                    score++;
                }
            }
        }
        return score;
    }
}
