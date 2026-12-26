package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.ArrayList;
import java.util.List;

/**
 * The end of the lanes that serve no building goes away.
 *
 * <p>A lane keeps the part from its junction to the last cell near an entrance, or to the last junction with a kept
 * lane. Thus the streets stay one network.
 */
final class LanePruner {
    /** The largest distance of a lane from the street cell of an entrance, on the 2 axes. */
    private static final int REACH = 2;

    private LanePruner() {
    }

    /** Cuts the lanes of a draft. */
    static void prune(PlanDraft draft) {
        SiteGrid site = draft.site;
        boolean[] needed = nearEntrances(draft);
        List<Street> kept = new ArrayList<>();
        for (Street street : draft.streets.reversed()) {
            if (street.kind() != Street.Kind.LANE) {
                kept.addFirst(street);
                continue;
            }
            List<Integer> path = street.path();
            int first = 0;
            while (first < path.size() && !needed[path.get(first)]) {
                first++;
            }
            if (first == path.size()) {
                continue;
            }
            List<Integer> part = path.subList(first, path.size());
            for (int cell : part) {
                needed[cell] = true;
            }
            // The lane can end on the side of the other street. The center line is then on a neighbor cell.
            for (int side = 0; side < Cells.SIDES; side++) {
                int j = site.neighbor(part.getLast(), side);
                if (j >= 0) {
                    needed[j] = true;
                }
            }
            kept.addFirst(new Street(Street.Kind.LANE, part));
        }
        draft.replaceStreets(kept);
    }

    private static boolean[] nearEntrances(PlanDraft draft) {
        int size = draft.site.size();
        boolean[] doors = new boolean[draft.site.cells()];
        for (Plot plot : draft.plots) {
            doors[plot.streetCell(draft.site)] = true;
        }
        return Cells.dilate(size, doors, REACH);
    }
}
