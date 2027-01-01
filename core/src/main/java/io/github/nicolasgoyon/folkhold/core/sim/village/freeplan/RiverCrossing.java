package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.Optional;
import java.util.function.IntPredicate;

/**
 * The search of the bridge that gives a village its second bank.
 *
 * <p>The bridge goes straight over the water, {@link GateFinder#MAX_SPAN} cells at most, between 2 banks with a
 * difference of 1 block or less. The other bank has no walk from the plaza, and {@link #MIN_BANK} cells of ground or
 * more. The best bridge has the shortest way from the plaza to the other bank.
 */
final class RiverCrossing {
    /** The smallest ground of a village on its second bank, in cells. */
    static final int MIN_BANK = 1200;
    /** The largest height difference between the deck and a bank, in blocks. */
    private static final int MAX_BANK_STEP = 1;
    /** The number of street cells on each side of the middle of the deck. */
    private static final int STREET_HALF = Bridge.WIDTH / 2 - 1;
    /** The directions of a bridge, in the order of the sides of {@link SiteGrid#neighbor}. */
    private static final Facing[] SIDES = {Facing.EAST, Facing.WEST, Facing.SOUTH, Facing.NORTH};

    private final SiteGrid site;
    private final int plaza;
    private final Region region;
    /** The ground of the bank of each cell, in cells: 0 for a bank with no search. */
    private final int[] banks;

    private RiverCrossing(SiteGrid site, Plaza plaza, Region region) {
        this.site = site;
        this.plaza = plaza.height();
        this.region = region;
        this.banks = new int[site.cells()];
    }

    /**
     * Finds the bridge.
     *
     * @param site   the site
     * @param plaza  the plaza
     * @param region the ground with a walk from the plaza
     * @return the bridge, empty for a site with no second bank near the plaza
     */
    static Optional<Bridge> find(SiteGrid site, Plaza plaza, Region region) {
        return new RiverCrossing(site, plaza, region).find();
    }

    private Optional<Bridge> find() {
        Optional<Bridge> best = Optional.empty();
        double least = Double.POSITIVE_INFINITY;
        int first = -1;
        for (int rank = 0; rank < region.size() && region.cost(region.ranked(rank)) < least; rank++) {
            int near = region.ranked(rank);
            for (Facing out : SIDES) {
                Optional<Bridge> bridge = bridge(near, out).filter(this::isNewBank);
                double cost = region.cost(near) + bridge.map(Bridge::rows).orElse(0);
                if (bridge.isPresent() && (cost < least || (cost == least && near < first))) {
                    best = bridge;
                    least = cost;
                    first = near;
                }
            }
        }
        return best;
    }

    /** The bridge from a cell of a bank, empty when the line has no water or no good bank. */
    private Optional<Bridge> bridge(int near, Facing out) {
        return bridge(near, out, site.height(near));
    }

    /** As {@link #bridge(int, Facing)}, with the lowest height of the deck. The deck is not lower than the water. */
    private Optional<Bridge> bridge(int near, Facing out, int height) {
        if (!isRow(near, out, STREET_HALF, i -> isBank(i, height))) {
            return Optional.empty();
        }
        boolean wet = false;
        for (int k = 1; k <= GateFinder.MAX_SPAN + 1; k++) {
            int cell = shift(near, out, k, 0);
            if (cell >= 0 && isRow(cell, out, STREET_HALF, i -> isBank(i, height))) {
                return wet ? Optional.of(new Bridge(shift(near, out, 1, 0), out, k - 1, height)) : Optional.empty();
            }
            if (cell < 0 || !isRow(cell, out, Bridge.WIDTH / 2, i -> site.water(i) || site.height(i) <= height)) {
                return Optional.empty();
            }
            if (site.water(cell) && site.height(cell) > height) {
                return bridge(near, out, site.height(cell));
            }
            wet |= site.water(cell);
        }
        return Optional.empty();
    }

    private boolean isBank(int cell, int height) {
        return !site.blocked(cell) && Math.abs(site.height(cell) - height) <= MAX_BANK_STEP;
    }

    /** True if a test is true for the cells of a row across a direction. */
    private boolean isRow(int cell, Facing out, int half, IntPredicate test) {
        for (int along = -half; along <= half; along++) {
            int i = shift(cell, out, 0, along);
            if (i < 0 || !test.test(i)) {
                return false;
            }
        }
        return true;
    }

    /** The cell at a number of rows in a direction and at a number of cells across it, -1 out of the site. */
    private int shift(int cell, Facing out, int rows, int along) {
        int x = cell % site.size() + out.dx() * rows + out.dz() * along;
        int z = cell / site.size() + out.dz() * rows + out.dx() * along;
        return x < 0 || z < 0 || x >= site.size() || z >= site.size() ? -1 : z * site.size() + x;
    }

    /** True if a bridge goes to ground with no walk from the plaza, and if this ground is large. */
    private boolean isNewBank(Bridge bridge) {
        int far = bridge.far(site.size());
        if (!Double.isInfinite(region.cost(far)) || !isGround(far)) {
            return false;
        }
        if (banks[far] == 0) {
            int[] walk = Cells.distance(site, new int[] {far}, this::isGround, true);
            int cells = 0;
            for (int distance : walk) {
                cells += distance != Cells.FAR ? 1 : 0;
            }
            for (int i = 0; i < walk.length; i++) {
                banks[i] = walk[i] != Cells.FAR ? cells : banks[i];
            }
        }
        return banks[far] >= MIN_BANK;
    }

    private boolean isGround(int cell) {
        return !site.blocked(cell) && site.inReach(cell) && Math.abs(site.height(cell) - plaza) <= Region.MAX_RISE;
    }
}
