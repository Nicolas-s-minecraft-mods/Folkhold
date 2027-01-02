package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.List;
import java.util.Map;
import java.util.function.IntPredicate;

/**
 * The plots of the large buildings. They come before the lanes, which cut the ground in small parts.
 *
 * <p>A large building takes a plot on a street. With no free plot there, it takes a plot on free ground, and a lane
 * goes from its entrance to a street.
 */
final class LargePlots {
    /** A type is large with this number of times the area of the home, or more. */
    private static final double FACTOR = 1.5;
    /** The largest walk from an entrance to a street for a new lane, in cells. */
    private static final int REACH = 40;
    private static final int GRID_STEP = 3;
    /** The number of plots that fit and get a search of a lane. */
    private static final int MAX_TRIES = 20;

    private final PlanDraft draft;
    private final StreetSearch search;

    LargePlots(PlanDraft draft) {
        this.draft = draft;
        this.search = new StreetSearch(draft);
    }

    /**
     * Puts the large buildings on their plots.
     *
     * @param counts the number of buildings of each type
     */
    void reserve(Map<String, Integer> counts) {
        BuildingType home = draft.catalogue.home();
        Placer placer = new Placer(draft);
        for (BuildingType type : draft.catalogue.types()) {
            int missing = counts.getOrDefault(type.name(), 0);
            if (missing == 0 || type.equals(home) || type.footprint().area() < FACTOR * home.footprint().area()) {
                continue;
            }
            for (Placer.Candidate candidate : placer.streetCandidates(type, type.footprint())) {
                if (missing > 0 && placer.fits(candidate.plot())) {
                    draft.addPlot(candidate.plot());
                    missing--;
                }
            }
            while (missing > 0 && placeWithLane(type, GRID_STEP)) {
                missing--;
                placer = new Placer(draft);
            }
        }
    }

    /**
     * Puts a building on free ground and lays its lane.
     *
     * @param type the type
     * @param step the distance between 2 positions of the search, in cells
     * @return false when no plot has a lane
     */
    boolean placeWithLane(BuildingType type, int step) {
        Placer placer = new Placer(draft);
        IntPredicate ground = draft.laneGround();
        int[] walk = Cells.distance(draft.site, draft.cells(draft::open), ground, false);
        List<Placer.Candidate> found = placer
                .groundCandidates(type, step, entrance -> walk[entrance] <= REACH && ground.test(entrance))
                .stream().map(candidate -> candidate.plus(walk[candidate.plot().entrance()])).sorted().toList();
        int tries = 0;
        for (Placer.Candidate candidate : found) {
            Plot plot = candidate.plot();
            if (tries >= MAX_TRIES) {
                return false;
            }
            if (!placer.fits(plot)) {
                continue;
            }
            tries++;
            int size = draft.site.size();
            List<Integer> path = search.path(new int[] {plot.entrance()}, draft::open,
                    i -> draft.plaza(i) || (ground.test(i) && !plot.near(i % size, i / size, 1)));
            if (!path.isEmpty() && path.size() <= 2 * REACH) {
                draft.addPlot(plot);
                draft.addStreet(new Street(Street.Kind.LANE, path));
                return true;
            }
        }
        return false;
    }
}
