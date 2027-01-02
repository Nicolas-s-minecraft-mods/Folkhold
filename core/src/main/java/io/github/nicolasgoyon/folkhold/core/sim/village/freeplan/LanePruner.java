package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * The streets that serve no building go away: the end of a lane, and the part of a street of a band on stilts.
 *
 * <p>A lane keeps the part from its junction to the last cell near an entrance, or to the last junction with a kept
 * lane. A street of a band connects 2 main streets: it loses its longest part with no entrance and no junction, when
 * {@link #EMPTY_STILTS} cells or more of this part are on stilts. Thus the streets stay one network.
 */
final class LanePruner {
    /** The largest distance of a lane from the street cell of an entrance, on the 2 axes. */
    private static final int REACH = 2;

    /** A street of a band keeps a shorter part on stilts, in cells. */
    private static final int EMPTY_STILTS = 12;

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
        draft.replaceStreets(kept.stream().flatMap(street -> street.kind() == Street.Kind.BAND
                ? withoutEmptyStilts(site, street, needed) : Stream.of(street)).toList());
    }

    private static Stream<Street> withoutEmptyStilts(SiteGrid site, Street street, boolean[] needed) {
        List<Integer> path = street.path();
        int from = 0;
        int to = 0;
        for (int start = 0; start < path.size(); start++) {
            int end = start;
            while (end < path.size() && !needed[path.get(end)]) {
                end++;
            }
            if (end - start > to - from) {
                from = start;
                to = end;
            }
            start = end;
        }
        if (path.subList(from, to).stream().filter(site::stilts).count() < EMPTY_STILTS) {
            return Stream.of(street);
        }
        return Stream.of(path.subList(0, from), path.subList(to, path.size())).filter(part -> !part.isEmpty())
                .map(part -> new Street(Street.Kind.BAND, part));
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
