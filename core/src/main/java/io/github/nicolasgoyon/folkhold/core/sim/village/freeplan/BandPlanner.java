package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * The plan of the band between a village that stands and its next wall.
 *
 * <ul>
 *   <li>The ground of the band is the ground with a walk from the gates of the village. It goes the width of the band
 *       away from the village, and less where the ground is steep. Its shape is smooth, as the shape of the first
 *       wall.</li>
 *   <li>A part of the band has a gate of the village and a new gate in the next wall. Another part is not in the band:
 *       the gates of the village there stay the gates of the outer wall. A bridge gate also stays.</li>
 *   <li>The streets go from the gates of the village to the new gates. The streets between them, the lanes and the
 *       plots obey the rules of a new village. All the plots are spare plots.</li>
 *   <li>A new gate is a land gate: the builders do not make a bridge or a pier.</li>
 * </ul>
 */
final class BandPlanner {
    /** A part of the band with fewer cells goes away. */
    static final int MIN_PART = 600;
    /** The smallest distance between a new gate and the village, in cells. */
    private static final int GATE_DISTANCE = 6;

    private final SiteGrid site;
    private final VillageOutline village;
    private final int band;
    private final boolean[] standing;

    BandPlanner(SiteGrid site, VillageOutline village, int band) {
        if (site.size() != village.size()) {
            throw new IllegalArgumentException("The village is not on this site");
        }
        this.site = site;
        this.village = village;
        this.band = band;
        this.standing = new boolean[site.cells()];
        for (int i = 0; i < standing.length; i++) {
            standing[i] = village.contains(i);
        }
    }

    /** Plans the band, empty when the ground around the village has no space for a new gate or for a plot. */
    Optional<PlanDraft> plan(Catalogue catalogue, Map<String, Integer> counts) {
        int[] exits = village.gates().stream().filter(gate -> gate.span().isEmpty()).mapToInt(village::exit)
                .filter(cell -> cell >= 0 && !standing[cell] && !site.blocked(cell)).toArray();
        Region region = region(exits);
        boolean[] ground = Wall.smooth(site, region, region.within(band));
        boolean[] near = Cells.dilate(site.size(), standing, GATE_DISTANCE);
        while (true) {
            boolean[] inside = new boolean[site.cells()];
            for (int i = 0; i < inside.length; i++) {
                inside[i] = standing[i] || ground[i];
            }
            Wall wall = Wall.of(site, Cells.fillHoles(site, inside));
            int[] starts = Arrays.stream(exits).filter(wall::inside).toArray();
            if (starts.length == 0) {
                return Optional.empty();
            }
            List<Gate> gates = GateFinder.find(site, starts, i -> !standing[i],
                    gate -> gate.kind() == Gate.Kind.LAND && !near[gate.cell()], region, wall);
            if (!dropParts(ground, wall, starts, gates)) {
                PlanDraft draft = draft(new GroundPlan(village.plaza(), List.of(Wall.of(site, standing), wall), gates,
                        Optional.empty()),
                        region, catalogue, counts, starts);
                return draft.plots.isEmpty() ? Optional.empty() : Optional.of(draft);
            }
        }
    }

    /** The cost from the border of the village, on the ground with a walk from its gates. */
    private Region region(int[] exits) {
        int height = village.plaza().height();
        Region walk = new Region(site, exits, height, i -> standing[i]);
        int[] border = IntStream.range(0, site.cells()).filter(i -> !Double.isInfinite(walk.cost(i))
                && IntStream.range(0, Cells.SIDES).map(side -> site.neighbor(i, side))
                        .anyMatch(j -> j >= 0 && standing[j])).toArray();
        return new Region(site, border, height, i -> standing[i]);
    }

    /**
     * Removes the parts of the band that are small, have no gate of the village or have no new gate.
     *
     * @return true when the band changed
     */
    private boolean dropParts(boolean[] ground, Wall wall, int[] starts, List<Gate> gates) {
        boolean changed = false;
        boolean[] seen = new boolean[ground.length];
        for (int cell = 0; cell < ground.length; cell++) {
            if (!ground[cell] || seen[cell]) {
                continue;
            }
            int[] distance = Cells.distance(site, new int[] {cell}, i -> ground[i], false);
            int[] part = IntStream.range(0, ground.length).filter(i -> distance[i] != Cells.FAR).toArray();
            Arrays.stream(part).forEach(i -> seen[i] = true);
            int[] doors = Arrays.stream(starts).filter(start -> distance[start] != Cells.FAR).toArray();
            int[] walk = Cells.distance(site, gates.stream().mapToInt(Gate::cell)
                    .filter(gate -> distance[gate] != Cells.FAR).toArray(),
                    i -> wall.inside(i) && !standing[i] && !site.blocked(i), true);
            if (part.length < MIN_PART || doors.length == 0
                    || Arrays.stream(doors).anyMatch(door -> walk[door] == Cells.FAR)) {
                Arrays.stream(part).forEach(i -> ground[i] = false);
                changed = true;
            }
        }
        return changed;
    }

    private PlanDraft draft(GroundPlan ground, Region region, Catalogue catalogue, Map<String, Integer> counts,
            int[] starts) {
        List<WallSurface.Gateway> kept = village.gates().stream().filter(gate -> !gate.span().isEmpty()
                || village.exit(gate) < 0 || !ground.outerWall().inside(village.exit(gate))).toList();
        PlanDraft draft = new PlanDraft(site, ground, region, catalogue, standing, kept);
        StreetPlanner streets = new StreetPlanner(draft);
        streets.layGateStreets(starts);
        new LargePlots(draft).reserve(counts);
        streets.layBandStreet(1);
        streets.layLanes();
        BuildingPlacer placer = new BuildingPlacer(draft);
        placer.place(counts);
        placer.addSparePlots(draft.cells(i -> ground.outerWall().inside(i) && !standing[i]).length);
        LanePruner.prune(draft);
        return draft;
    }
}
