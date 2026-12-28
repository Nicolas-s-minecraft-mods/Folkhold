package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The plots of all the buildings along the streets, type by type in the order of their priority. */
final class BuildingPlacer {
    /** The share of the walled area under the plots with the spare plots. */
    private static final double SPARE_COVER = 0.3;

    private final PlanDraft draft;
    private final Placer placer;

    BuildingPlacer(PlanDraft draft) {
        this.draft = draft;
        this.placer = new Placer(draft);
    }

    /**
     * Puts the buildings with no plot on their plots. When no plot is free in the limits of a type, the best plot out
     * of these limits takes its place (see {@link BuildingType#onAnyGround}).
     *
     * @param counts the number of buildings of each type
     */
    void place(Map<String, Integer> counts) {
        for (BuildingType type : draft.catalogue.types()) {
            long placed = draft.plots.stream().filter(plot -> plot.type().equals(type.name())).count();
            long missing = counts.getOrDefault(type.name(), 0) - placed;
            missing -= place(type, missing);
            place(type.onAnyGround(Placer.MAX_FLOOR_GAP), missing);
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
     * Adds plots of homes for a later growth, until the plots cover {@link #SPARE_COVER} of an area.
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
            if (placer.fits(plot)) {
                draft.addPlot(plot);
                area += plot.sizeX() * plot.sizeZ();
            }
        }
    }
}
