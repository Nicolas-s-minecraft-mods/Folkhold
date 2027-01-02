package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.List;
import java.util.Optional;

/**
 * The ground of a village on a site: its plaza, its walls and its gates. The shape follows the terrain. The study
 * {@code docs/research/greedy-2d-prototype.md} gives the rules and their measures.
 *
 * <p>The same site and the same size give the same plan.
 *
 * @param plaza the plaza
 * @param walls the walls, the inner wall first
 * @param gates the gates of the outer wall
 * @param bridge the bridge in the village, empty for a village on one bank
 */
public record GroundPlan(Plaza plaza, List<Wall> walls, List<Gate> gates, Optional<Bridge> bridge) {
    /**
     * The size of a village.
     *
     * @param area   the number of usable cells in the outer wall
     * @param shares the share of the area in each inner wall, the inner wall first. A village with one wall has none.
     */
    public record Size(int area, List<Double> shares) {
        /** Checks the area and copies the shares. */
        public Size {
            if (area <= 0) {
                throw new IllegalArgumentException("The area of a village is not positive: " + area);
            }
            shares = List.copyOf(shares);
        }
    }

    /** Copies the lists. */
    public GroundPlan {
        walls = List.copyOf(walls);
        gates = List.copyOf(gates);
    }

    /**
     * Plans the ground of a village.
     *
     * @param site the site. The plaza is near its middle.
     * @param size the size of the village
     * @return the plan
     */
    public static GroundPlan of(SiteGrid site, Size size) {
        return Ground.of(site, size).plan();
    }

    /** Plans the walls and the gates of a village with a plaza. */
    static GroundPlan of(SiteGrid site, Plaza plaza, Region region, Size size) {
        int[] cells = new int[size.shares().size() + 1];
        for (int k = 0; k < cells.length; k++) {
            double share = k < cells.length - 1 ? size.shares().get(k) : 1.0;
            cells[k] = region.cellsFor((int) (size.area() * share));
        }
        List<Wall> walls = Wall.around(site, region, plaza, cells);
        return new GroundPlan(plaza, walls, GateFinder.find(site, plaza, region, walls.getLast()), site.bridge());
    }

    /** The outer wall. */
    public Wall outerWall() {
        return walls.getLast();
    }
}
