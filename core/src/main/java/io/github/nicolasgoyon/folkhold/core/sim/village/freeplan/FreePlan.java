package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * The plan of a village with a free outline: its ground, its streets and its buildings. The study
 * {@code docs/research/greedy-2d-prototype.md} gives the rules and their measures.
 *
 * <p>The same site, catalogue and level give the same plan.
 */
public final class FreePlan {
    /** The band around a building with no high ground, in cells. */
    public static final int CUT_MARGIN = 2;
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
        placer.addSparePlots(draft.cells(ground.outerWall()::inside).length);
        LanePruner.prune(draft);
        return new FreePlan(draft, counts, new TierPlanner(draft, plots).assign(level.beds(), level.jobs()));
    }

    /**
     * Plans the next wall of a village that stands, with the streets and the plots between its walls (see
     * {@link BandPlanner}). The plan has only the new parts: all its plots are spare plots, and {@link #walls} gives
     * only the new wall.
     *
     * @param site      the site around the village. The heights in the village have no effect.
     * @param village   the village that stands
     * @param catalogue the types of building
     * @param counts    the number of new plots of each type. The plan also has spare plots of homes.
     * @param band      the largest walk from the village to the new wall, in cells
     * @return the plan, empty when the ground has no place for a new gate or for a plot
     */
    public static Optional<FreePlan> around(SiteGrid site, VillageOutline village, Catalogue catalogue,
            Map<String, Integer> counts, int band) {
        return new BandPlanner(site, village, band).plan(catalogue, counts)
                .map(draft -> new FreePlan(draft, counts, List.of()));
    }

    /**
     * The ground of the village with this plan, for its next wall.
     *
     * @param outer the outer wall, the last wall of {@link #walls}
     */
    public VillageOutline outline(WallSurface outer) {
        SiteGrid site = draft.site;
        BitSet cells = new BitSet(site.cells());
        for (int i = 0; i < site.cells(); i++) {
            cells.set(i, draft.standing(i) || draft.ground.outerWall().inside(i));
        }
        outer.columns().keySet().forEach(cells::set);
        outer.gateways().forEach(gate -> gate.cells(site.size()).forEach(cells::set));
        List<WallSurface.Gateway> gates = new ArrayList<>(draft.kept);
        gates.addAll(outer.gateways());
        return new VillageOutline(site.size(), cells, draft.ground.plaza(), gates);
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

    /**
     * The way from the door of a building to the streets.
     *
     * @param surface the surface of the streets of this plan
     * @param plot    a plot of this plan
     * @param door    the number of cells between the door and the smallest X or Z of the entrance side
     * @return the way, with the height of the floor
     */
    public Entry entry(StreetSurface surface, Plot plot, int door) {
        return Entry.of(draft, surface, plot, door);
    }

    /**
     * The way of a spare plot: the whole entrance side has a path, thus a later building can have its door at each
     * place of this side.
     *
     * @param surface the surface of the streets of this plan
     * @param plot    a spare plot of this plan
     * @return the way, with the height of the entrance in the middle of the side
     */
    public Entry spareEntry(StreetSurface surface, Plot plot) {
        int last = (plot.facing().dx() == 0 ? plot.sizeX() : plot.sizeZ()) - 1;
        Set<Integer> path = new LinkedHashSet<>();
        for (int door = 0; door <= last; door++) {
            path.addAll(entry(surface, plot, door).path());
        }
        return new Entry(plot, entry(surface, plot, (last + 1) / 2).height(), List.copyOf(path));
    }

    /**
     * The cells next to the buildings where the ground is too high. The ground goes up 1 block at most for each cell
     * away from the floor of a building, in a band of {@link #CUT_MARGIN} cells. Thus a villager cannot walk onto a low
     * roof. The streets, the plots, the paths, the water and the lines of the walls do not change.
     *
     * @param entries the ways of the buildings
     * @return the highest height of each of these cells
     */
    public SortedMap<Integer, Integer> cuts(List<Entry> entries) {
        SiteGrid site = draft.site;
        Set<Integer> paths = entries.stream().flatMap(entry -> entry.path().stream()).collect(Collectors.toSet());
        SortedMap<Integer, Integer> limits = new TreeMap<>();
        for (Entry entry : entries) {
            Plot plot = entry.plot();
            for (int z = plot.z() - CUT_MARGIN; z < plot.z() + plot.sizeZ() + CUT_MARGIN; z++) {
                for (int x = plot.x() - CUT_MARGIN; x < plot.x() + plot.sizeX() + CUT_MARGIN; x++) {
                    int cell = z * site.size() + x;
                    if (x < 0 || z < 0 || x >= site.size() || z >= site.size() || draft.open(cell)
                            || draft.occupied(cell) || site.blocked(cell) || paths.contains(cell)
                            || draft.ground.walls().stream().anyMatch(wall -> wall.line(cell))) {
                        continue;
                    }
                    int limit = entry.height() + plot.distance(x, z);
                    if (site.height(cell) > limit) {
                        limits.merge(cell, limit, Math::min);
                    }
                }
            }
        }
        return limits;
    }

    /**
     * The columns, the gates and the towers of the walls, the inner wall first. Only the outer wall has towers.
     *
     * @param surface    the surface of the streets of this plan
     * @param towers     the number of towers of the garrison. The outer wall has a tower for each gate also when this
     *                   number is lower.
     * @param shortSpace the longest space between 2 columns that gets columns, in cells: 0 for none
     */
    public List<WallSurface> walls(StreetSurface surface, int towers, int shortSpace) {
        return WallSurface.of(draft, draft.plots.subList(0, buildings.size()), surface, towers, shortSpace);
    }

    /** The spare plots that the towers of the walls do not cover. */
    public List<Plot> sparePlots(List<WallSurface> walls) {
        Set<Integer> towers = walls.stream().flatMap(wall -> wall.towers().stream())
                .flatMap(tower -> tower.ground(draft.site).stream()).collect(Collectors.toSet());
        return sparePlots().stream().filter(plot -> plot.cells(draft.site).stream().noneMatch(towers::contains))
                .toList();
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
