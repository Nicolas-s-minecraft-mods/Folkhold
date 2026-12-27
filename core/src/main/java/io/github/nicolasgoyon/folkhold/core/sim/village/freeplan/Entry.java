package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The way from the door of a building to the streets.
 *
 * <ul>
 *   <li>The door can be out of the middle of its side. The path then goes along the side, from the cell in front of the
 *       door to the entrance of the plot. It stops at the first cell of a street or of the plaza.</li>
 *   <li>The path and the floor of the building have the height of the street or of the plaza at the end of the
 *       path.</li>
 * </ul>
 *
 * @param plot   the plot
 * @param height the height of the floor, in the unit of the heights of the site
 * @param path   the cells of the path, from the door to the street. Empty for a door on a street
 */
public record Entry(Plot plot, int height, List<Integer> path) {
    public Entry {
        path = List.copyOf(path);
    }

    /**
     * The way of a door.
     *
     * @param draft   the plan
     * @param surface the surface of its streets
     * @param plot    the plot of the building
     * @param door    the number of cells between the door and the smallest X or Z of the entrance side
     * @return the way
     */
    static Entry of(PlanDraft draft, StreetSurface surface, Plot plot, int door) {
        int length = plot.facing().dx() == 0 ? plot.sizeX() : plot.sizeZ();
        if (door < 0 || door >= length) {
            throw new IllegalArgumentException("The door " + door + " is not on the entrance side of " + plot);
        }
        int size = draft.site.size();
        int along = plot.facing().dx() == 0 ? 1 : size;
        int out = plot.facing().dz() * size + plot.facing().dx();
        int middle = length / 2;
        Set<Integer> cells = new LinkedHashSet<>();
        for (int k = door; k != middle; k += Integer.signum(middle - k)) {
            cells.add(plot.entrance() + (k - middle) * along);
        }
        for (int k = 0; k <= plot.setback(); k++) {
            cells.add(plot.entrance() + k * out);
        }
        List<Integer> path = new ArrayList<>();
        for (int cell : cells) {
            if (surface.street(cell)) {
                return new Entry(plot, surface.height(cell), path);
            }
            if (draft.plaza(cell)) {
                return new Entry(plot, draft.ground.plaza().height(), path);
            }
            path.add(cell);
        }
        throw new IllegalStateException("No street at the entrance of " + plot);
    }
}
