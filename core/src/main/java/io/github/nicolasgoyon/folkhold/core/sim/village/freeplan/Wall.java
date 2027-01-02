package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.ArrayList;
import java.util.List;

/**
 * A wall of a village. Its line is the border of the ground that it holds, thus it follows the terrain.
 *
 * <p>A cell of the line next to water, a cliff or a crevasse is a natural barrier. It gets no palisade.
 */
public final class Wall {
    private static final int SMOOTH_RADIUS = 3;
    /** The ground at this distance from the 2 ends of a bridge, in cells, stays in the wall. */
    private static final int APPROACH = 4;
    /** The cells with a lower cost stay in the wall: the plaza has free ground around it. */
    private static final double PLAZA_MARGIN = 8.0;

    /** The part of a cell. */
    private enum Part {
        OUTSIDE, INSIDE, PALISADE, NATURAL
    }

    private final Part[] parts;

    private Wall(SiteGrid site, boolean[] inside) {
        this.parts = new Part[inside.length];
        for (int i = 0; i < parts.length; i++) {
            parts[i] = inside[i] ? part(site, inside, i) : Part.OUTSIDE;
        }
    }

    private static Part part(SiteGrid site, boolean[] inside, int cell) {
        if (site.blocked(cell)) {
            return Part.INSIDE;
        }
        Part part = Part.INSIDE;
        for (int side = 0; side < Cells.SIDES; side++) {
            int j = site.neighbor(cell, side);
            if (j >= 0 && inside[j]) {
                continue;
            }
            if (j >= 0 && (site.barrier(cell) || site.barrier(j) || site.step(cell, j) >= SiteGrid.CLIFF_DROP)) {
                return Part.NATURAL;
            }
            part = Part.PALISADE;
        }
        return part;
    }

    /**
     * Makes one wall for each number of cells of the region.
     *
     * @param site   the site
     * @param region the ground of the village
     * @param plaza  the plaza
     * @param cells  the numbers of cells of the region in each wall, the inner wall first
     * @return the walls, the inner wall first. Each wall is in the next wall.
     */
    static List<Wall> around(SiteGrid site, Region region, Plaza plaza, int[] cells) {
        List<Wall> walls = new ArrayList<>();
        boolean[] outer = null;
        for (int k = cells.length - 1; k >= 0; k--) {
            boolean[] inside = outline(site, region, plaza, cells[k]);
            if (outer != null) {
                for (int i = 0; i < inside.length; i++) {
                    inside[i] &= outer[i];
                }
            }
            outer = inside;
            walls.addFirst(new Wall(site, inside));
        }
        return List.copyOf(walls);
    }

    private static boolean[] outline(SiteGrid site, Region region, Plaza plaza, int cells) {
        int size = site.size();
        boolean[] mask = smooth(site, region, cells);
        for (int k = 0; k < cells && region.cost(region.ranked(k)) < PLAZA_MARGIN; k++) {
            mask[region.ranked(k)] = true;
        }
        int start = plaza.centerZ() * size + plaza.centerX();
        return Cells.fillHoles(site, site.bridge().map(bridge -> joinBanks(site, region, mask, cells, bridge, start))
                .orElseGet(() -> Cells.component(site, mask, start)));
    }

    /**
     * The part of a mask with the plaza, with the deck and the other bank when the mask has
     * {@link RiverCrossing#MIN_BANK} cells or more there. The ground in front of the 2 ends of the deck is in it.
     */
    private static boolean[] joinBanks(SiteGrid site, Region region, boolean[] mask, int cells, Bridge bridge,
            int start) {
        int size = site.size();
        bridge.cells(size).forEach(cell -> mask[cell] = false);
        boolean[] near = Cells.component(site, mask, start);
        boolean[] ends = new boolean[mask.length];
        ends[bridge.near(size)] = true;
        ends[bridge.far(size)] = true;
        ends = Cells.dilate(size, ends, APPROACH);
        for (int k = 0; k < cells; k++) {
            mask[region.ranked(k)] |= ends[region.ranked(k)];
        }
        bridge.cells(size).forEach(cell -> mask[cell] = true);
        boolean[] both = Cells.component(site, mask, start);
        int far = 0;
        for (int i = 0; i < both.length; i++) {
            far += both[i] && !near[i] && !site.deck(i) ? 1 : 0;
        }
        return far >= RiverCrossing.MIN_BANK ? both : near;
    }

    /** The cells in the wall on the other side of the bridge of a site, none on a site with no bridge. */
    boolean[] farBank(SiteGrid site) {
        boolean[] bank = new boolean[parts.length];
        for (int i = 0; i < bank.length; i++) {
            bank[i] = inside(i) && !site.deck(i);
        }
        return site.bridge().map(bridge -> bridge.far(site.size())).filter(far -> bank[far])
                .map(far -> Cells.component(site, bank, far)).orElseGet(() -> new boolean[bank.length]);
    }

    /** The first cells of a region with a smooth border, with no blocked cell. */
    static boolean[] smooth(SiteGrid site, Region region, int cells) {
        int size = site.size();
        boolean[] mask = new boolean[site.cells()];
        for (int k = 0; k < cells; k++) {
            mask[region.ranked(k)] = true;
        }
        // The closing fills the small gaps, then the opening removes the thin parts.
        mask = Cells.erode(size, Cells.dilate(size, mask, SMOOTH_RADIUS), SMOOTH_RADIUS);
        mask = Cells.dilate(size, Cells.erode(size, mask, SMOOTH_RADIUS), SMOOTH_RADIUS);
        for (int i = 0; i < mask.length; i++) {
            mask[i] &= !site.blocked(i);
        }
        return mask;
    }

    /** The wall around some cells. */
    static Wall of(SiteGrid site, boolean[] inside) {
        return new Wall(site, inside);
    }

    /** True if a cell is in the wall or on its line. */
    public boolean inside(int cell) {
        return parts[cell] != Part.OUTSIDE;
    }

    /** True if a cell is on the line of the wall. */
    public boolean line(int cell) {
        return palisade(cell) || natural(cell);
    }

    /** True if the wall has a palisade on a cell. */
    public boolean palisade(int cell) {
        return parts[cell] == Part.PALISADE;
    }

    /** True if a cell of the line is a natural barrier, with no palisade. */
    public boolean natural(int cell) {
        return parts[cell] == Part.NATURAL;
    }
}
