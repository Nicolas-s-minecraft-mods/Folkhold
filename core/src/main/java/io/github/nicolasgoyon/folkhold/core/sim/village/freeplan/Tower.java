package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * A tower of the garrison in the outer wall. Its ground is {@link #LENGTH} cells along the wall and {@link #DEPTH} cells deep: the
 * room of the tower, then its stair. The way to the stair and to the door starts after the stair.
 *
 * @param cell   the cell of the outer corner of the room, at the start of the tower
 * @param out    the side of the wall, away from the door
 * @param height the height of its ground, in the unit of the heights of the site
 */
public record Tower(int cell, Facing out, int height) {
    /** The cells of a tower and of its stair along the wall. */
    public static final int LENGTH = 13;
    /** The cells of a tower from its outer side to its inner side. */
    public static final int DEPTH = 5;
    /** The rows of the stair. */
    static final int STAIR_ROW = 1;

    /** The cells of the ground of the tower on a site. */
    public List<Integer> cells(SiteGrid site) {
        List<Integer> cells = new ArrayList<>();
        for (int depth = 0; depth < DEPTH; depth++) {
            for (int along = 0; along < LENGTH; along++) {
                cells.add(at(site, along, depth));
            }
        }
        return cells;
    }

    /** The cells of the ground of the tower with a free cell around it, also after its stair. */
    Set<Integer> ground(SiteGrid site) {
        Set<Integer> ground = new HashSet<>();
        for (int depth = -1; depth <= DEPTH; depth++) {
            for (int along = -1; along <= LENGTH; along++) {
                ground.add(at(site, along, depth));
            }
        }
        return ground;
    }

    /** The cell in front of the first step of the stair. */
    public int landing(SiteGrid site) {
        return at(site, LENGTH, STAIR_ROW);
    }

    /** The cell in the middle of the room. */
    public int middle(SiteGrid site) {
        return at(site, DEPTH / 2, DEPTH / 2);
    }

    /** The cell at a distance along the wall and at a depth in the village, -1 out of the site. */
    int at(SiteGrid site, int along, int depth) {
        int x = cell % site.size() - out.dz() * along - out.dx() * depth;
        int z = cell / site.size() + out.dx() * along - out.dz() * depth;
        return x < 0 || z < 0 || x >= site.size() || z >= site.size() ? -1 : z * site.size() + x;
    }
}
