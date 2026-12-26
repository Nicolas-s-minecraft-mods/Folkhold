package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The plan of a village with a free outline: its ground, its streets and its buildings. The study
 * {@code docs/research/greedy-2d-prototype.md} gives the rules and their measures.
 *
 * <p>The same site, catalogue and level give the same plan. The generation of the game does not use this plan.
 */
public final class FreePlan {
    private final PlanDraft draft;
    private final Map<String, Integer> counts;
    private final List<Building> buildings;
    private final List<Integer> innerGates;

    private FreePlan(PlanDraft draft, Map<String, Integer> counts, List<Building> buildings) {
        this.draft = draft;
        this.counts = Map.copyOf(counts);
        this.buildings = buildings;
        this.innerGates = List.copyOf(draft.innerGates());
    }

    /**
     * Plans a village.
     *
     * @param site      the site. The plaza is near its middle.
     * @param catalogue the types of building
     * @param level     the needs of the village
     * @return the plan
     */
    public static FreePlan of(SiteGrid site, Catalogue catalogue, VillageLevel level) {
        GroundPlan.Size size = level.size(catalogue);
        Plaza plaza = Plaza.find(site);
        Region region = new Region(site, plaza);
        GroundPlan ground = GroundPlan.of(site, plaza, region, size);
        PlanDraft draft = new PlanDraft(site, ground, region, catalogue);
        Map<String, Integer> counts = counts(site, ground.outerWall(), catalogue, level);
        StreetPlanner streets = new StreetPlanner(draft);
        streets.layMainStreets();
        new LargePlots(draft).reserve(counts);
        streets.layBandStreets();
        streets.layLanes();
        BuildingPlacer placer = new BuildingPlacer(draft);
        placer.place(counts);
        List<Plot> plots = List.copyOf(draft.plots);
        placer.addSparePlots();
        LanePruner.prune(draft);
        return new FreePlan(draft, counts, new TierPlanner(draft, plots).assign(level.beds(), level.jobs()));
    }

    /** The number of buildings of each type on a site. A type that needs water changes on a site with no water. */
    private static Map<String, Integer> counts(SiteGrid site, Wall outer, Catalogue catalogue, VillageLevel level) {
        Map<String, Integer> counts = new HashMap<>(level.counts());
        int[] distance = Placer.waterDistance(site);
        for (BuildingType type : catalogue.types()) {
            if (type.withoutWater().isEmpty() || counts.getOrDefault(type.name(), 0) == 0) {
                continue;
            }
            boolean water = false;
            for (int i = 0; i < distance.length && !water; i++) {
                water = outer.inside(i) && distance[i] <= type.distances().maxWater() && distance[i] != Cells.FAR;
            }
            if (!water) {
                int count = counts.put(type.name(), 0);
                type.withoutWater().get().type().ifPresent(other -> counts.merge(other, count, Integer::sum));
            }
        }
        return counts;
    }

    /** The plaza, the walls and the gates. */
    public GroundPlan ground() {
        return draft.ground;
    }

    /** The number of buildings that the village needs, by type. */
    public Map<String, Integer> counts() {
        return counts;
    }

    /** The center lines of the streets. */
    public List<Street> streets() {
        return List.copyOf(draft.streets);
    }

    /** The kind of the street on a cell, empty for a cell with no street. */
    public Optional<Street.Kind> street(int cell) {
        return Optional.ofNullable(draft.kind(cell));
    }

    /** The heights of the streets, their stairs and their lamps. */
    public StreetSurface surface() {
        return StreetSurface.of(draft);
    }

    /** The buildings, the large buildings first. */
    public List<Building> buildings() {
        return buildings;
    }

    /** The plots with no building, for later homes. */
    public List<Plot> sparePlots() {
        return List.copyOf(draft.plots.subList(buildings.size(), draft.plots.size()));
    }

    /** The cells of the gates of the inner walls, one for each street that crosses a wall. */
    public List<Integer> innerGates() {
        return innerGates;
    }
}
