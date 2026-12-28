package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;

/**
 * The places of the towers of the garrison, on the free ground behind the outer wall.
 *
 * <ul>
 *   <li>A tower does not stand on the plot of a building, a street, a lamp, the plaza or a gate. It can take the ground
 *       of a spare plot.</li>
 *   <li>Its ground is at one level: the terrain moves {@link #MAX_FILL} blocks or less.</li>
 *   <li>A villager walks from a street to its stair.</li>
 *   <li>The first towers are the nearest towers of the gates, at {@link #GATE_REACH} cells or less. They can have each
 *       direction.</li>
 *   <li>The outer side of each other tower is {@link #WALL_REACH} cells or less from the wall or from the natural
 *       barrier. Each of these towers goes to the place that is farthest from the other towers.</li>
 * </ul>
 */
final class TowerFinder {
    /** The largest distance between a tower and the line of the wall, in cells. */
    static final int WALL_REACH = 4;
    /** The largest distance between the middle of a gate and the middle of its tower, in cells. */
    static final int GATE_REACH = 32;
    /** The largest change of the ground of a tower, in blocks. */
    static final int MAX_FILL = 2;
    /** The free cells between a plot and a tower. */
    private static final int GAP = 1;

    private final SiteGrid site;
    private final boolean[] free;
    private final boolean[] walk;
    private final Wall wall;

    /**
     * Reads the free ground.
     *
     * @param draft the plan
     * @param built the plots of the buildings
     * @param lamps the cells of the lamps
     * @param gates the cells of the gates of the walls
     */
    TowerFinder(PlanDraft draft, List<Plot> built, List<Integer> lamps, boolean[] gates) {
        this.site = draft.site;
        this.wall = draft.ground.outerWall();
        boolean[] plots = new boolean[site.cells()];
        built.forEach(plot -> plot.cells(site).forEach(cell -> plots[cell] = true));
        boolean[] near = Cells.dilate(site.size(), plots, GAP);
        this.free = new boolean[site.cells()];
        for (int i = 0; i < free.length; i++) {
            free[i] = wall.inside(i) && !wall.line(i) && !site.blocked(i) && !near[i] && !draft.open(i) && !gates[i]
                    && !draft.standing(i) && !site.deck(i)
                    && !draft.innerLine(i);
        }
        lamps.forEach(lamp -> free[lamp] = false);
        this.walk = walk(draft);
    }

    /** The cells with a walk to a street or to the plaza, on ground with no plot. */
    private boolean[] walk(PlanDraft draft) {
        boolean[] seen = new boolean[site.cells()];
        Deque<Integer> queue = new ArrayDeque<>();
        for (int i = 0; i < seen.length; i++) {
            if (draft.open(i)) {
                seen[i] = true;
                queue.add(i);
            }
        }
        while (!queue.isEmpty()) {
            int i = queue.remove();
            for (int side = 0; side < Cells.SIDES; side++) {
                int j = site.neighbor(i, side);
                if (j >= 0 && !seen[j] && free[j] && site.step(i, j) <= Region.MAX_STEP) {
                    seen[j] = true;
                    queue.add(j);
                }
            }
        }
        return seen;
    }

    /**
     * Finds the places.
     *
     * @param gates the cells of the gates of the outer wall
     * @param count the number of towers. A wall has a tower for each gate also when this number is lower.
     * @return the towers, the towers of the gates first. The list is shorter when the free ground has no more place.
     */
    List<Tower> find(List<Integer> gates, int count) {
        List<Tower> places = new ArrayList<>();
        for (int cell = 0; cell < free.length; cell++) {
            for (Facing out : Facing.values()) {
                if (free[cell]) {
                    place(cell, out).ifPresent(places::add);
                }
            }
        }
        List<Tower> towers = new ArrayList<>();
        for (int gate : gates) {
            ToIntFunction<Tower> distance = tower -> distance(gate, tower.middle(site));
            places.stream().filter(tower -> distance.applyAsInt(tower) <= GATE_REACH * GATE_REACH)
                    .min(Comparator.comparingInt(distance)).ifPresent(tower -> take(tower, towers, places));
        }
        places.removeIf(tower -> !behindWall(tower));
        while (towers.size() < count && !places.isEmpty()) {
            take(places.stream().max(Comparator.comparingInt(tower -> towers.stream()
                    .mapToInt(other -> distance(tower.middle(site), other.middle(site))).min()
                    .orElse(0))).orElseThrow(), towers, places);
        }
        return towers;
    }

    /** Adds a tower and removes the places that it covers, with a free cell around it for the walk. */
    private void take(Tower tower, List<Tower> towers, List<Tower> places) {
        towers.add(tower);
        boolean[] taken = new boolean[site.cells()];
        tower.cells(site).forEach(cell -> taken[cell] = true);
        taken[tower.landing(site)] = true;
        boolean[] near = Cells.dilate(site.size(), taken, GAP);
        places.removeIf(place -> near[place.landing(site)] || place.cells(site).stream().anyMatch(cell -> near[cell]));
    }

    private int distance(int a, int b) {
        int dx = a % site.size() - b % site.size();
        int dz = a / site.size() - b / site.size();
        return dx * dx + dz * dz;
    }

    private Optional<Tower> place(int cell, Facing out) {
        Tower first = new Tower(cell, out, 0);
        int landing = first.landing(site);
        if (landing < 0 || !walk[landing]) {
            return Optional.empty();
        }
        Tower tower = new Tower(cell, out, site.height(landing));
        for (int depth = 0; depth < Tower.DEPTH; depth++) {
            for (int along = 0; along < Tower.LENGTH; along++) {
                int i = tower.at(site, along, depth);
                if (i < 0 || !free[i] || Math.abs(site.height(i) - tower.height()) > MAX_FILL) {
                    return Optional.empty();
                }
            }
        }
        return Optional.of(tower);
    }

    /** True if the line of the wall is near the outer side of the room. */
    private boolean behindWall(Tower tower) {
        for (int k = 1; k <= WALL_REACH; k++) {
            int i = tower.at(site, Tower.DEPTH / 2, -k);
            if (i < 0 || !wall.inside(i) || wall.line(i)) {
                return true;
            }
        }
        return false;
    }
}
