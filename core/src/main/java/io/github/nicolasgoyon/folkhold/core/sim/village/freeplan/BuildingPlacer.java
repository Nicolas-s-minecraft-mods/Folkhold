package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The plots of all the buildings along the streets, type by type in the order of their priority. */
final class BuildingPlacer {
    /** The share of the walled area under the plots with the spare plots. */
    private static final double SPARE_COVER = 0.3;

    private final PlanDraft draft;
    private final LargePlots lanes;
    /** The footprints with no plot on the free ground. */
    private final Set<BuildingType.Footprint> full = new HashSet<>();
    private Placer placer;

    BuildingPlacer(PlanDraft draft) {
        this.draft = draft;
        this.lanes = new LargePlots(draft);
        this.placer = new Placer(draft);
    }

    /**
     * Puts the buildings with no plot on their plots. When no plot is free in the limits of a type, the best plot out
     * of these limits takes its place (see {@link BuildingType#onAnyGround}). When no such plot is free along the
     * streets, the building goes on free ground, and a new lane goes to its entrance.
     *
     * @param counts the number of buildings of each type
     */
    void place(Map<String, Integer> counts) {
        for (BuildingType type : draft.catalogue.types()) {
            long placed = draft.plots.stream().filter(plot -> plot.type().equals(type.name())).count();
            long missing = counts.getOrDefault(type.name(), 0) - placed;
            missing -= place(type, missing);
            BuildingType loose = type.onAnyGround(Placer.MAX_FLOOR_GAP);
            missing -= place(loose, missing);
            placeWithLanes(loose, missing);
        }
    }

    /** Puts buildings of a type on free ground, each with a new lane. */
    private void placeWithLanes(BuildingType type, long wanted) {
        boolean dry = type.distances().maxWater() == BuildingType.NO_LIMIT;
        for (long k = 0; k < wanted && !full.contains(type.footprint()); k++) {
            if (!lanes.placeWithLane(type, 1)) {
                if (dry) {
                    full.add(type.footprint());
                }
                return;
            }
            placer = new Placer(draft);
        }
    }

    /** Puts buildings of a type on the best plots in its limits. Gives the number of buildings with a plot. */
    private long place(BuildingType type, long wanted) {
        long placed = 0;
        if (wanted <= 0) {
            return placed;
        }
        for (Placer.Candidate candidate : candidates(type)) {
            if (placed < wanted && placer.fits(candidate.plot())) {
                draft.addPlot(candidate.plot());
                placed++;
            }
        }
        return placed;
    }

    /** The candidates of a type: all the large plots, then the small plots. */
    private List<Placer.Candidate> candidates(BuildingType type) {
        List<Placer.Candidate> found = new ArrayList<>();
        for (BuildingType.Footprint footprint : type.footprints()) {
            found.addAll(placer.streetCandidates(type, footprint));
        }
        return found;
    }

    /**
     * Adds plots of homes for a later growth, until the plots cover {@link #SPARE_COVER} of an area. A spare plot is
     * not on stilts.
     *
     * @param cells the number of cells of the area
     */
    void addSparePlots(int cells) {
        double limit = SPARE_COVER * cells;
        int area = draft.plots.stream().mapToInt(plot -> plot.sizeX() * plot.sizeZ()).sum();
        for (Placer.Candidate candidate : candidates(draft.catalogue.home())) {
            if (area >= limit) {
                return;
            }
            Plot plot = candidate.plot();
            if (placer.fits(plot) && plot.cells(draft.site).stream().noneMatch(draft.site::stilts)) {
                draft.addPlot(plot);
                area += plot.sizeX() * plot.sizeZ();
            }
        }
    }
}
