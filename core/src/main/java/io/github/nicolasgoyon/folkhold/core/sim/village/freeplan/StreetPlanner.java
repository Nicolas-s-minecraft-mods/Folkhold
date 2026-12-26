package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.IntPredicate;

/** The streets of a village: the main streets, the streets of the bands and the lanes. */
final class StreetPlanner {
    private static final double TURN = 2.0 * Math.PI;
    /** The cost of a street of a band for each cell away from its best line. */
    private static final double OFF_LINE = 0.15;
    /** The added angle on each side of the sector of a street of a band. */
    private static final double SECTOR_MARGIN = TURN / 24.0;
    private static final int MAX_LANES = 80;
    /** A lane starts in a window of flat ground with this number of cells on each side. */
    private static final int LANE_WINDOW = 9;
    private static final int LANE_RANGE = 3;

    private final PlanDraft draft;
    private final SiteGrid site;
    private final StreetSearch search;

    StreetPlanner(PlanDraft draft) {
        this.draft = draft;
        this.site = draft.site;
        this.search = new StreetSearch(draft);
    }

    /** Lays a street from the plaza to each gate. A street crosses the outer wall at its gate only. */
    void layMainStreets() {
        int size = site.size();
        Wall outer = draft.ground.outerWall();
        int[] plaza = draft.ground.plaza().cells(site);
        for (Gate gate : draft.ground.gates()) {
            int goal = gate.cell();
            List<Integer> path = search.path(plaza, i -> i == goal,
                    i -> outer.inside(i) && !site.blocked(i) && (!outer.line(i) || i == goal),
                    i -> 0.5 * (Math.abs(i % size - goal % size) + Math.abs(i / size - goal / size)), i -> 0.0);
            if (!path.isEmpty()) {
                draft.addStreet(new Street(Street.Kind.MAIN, path.stream().filter(i -> !draft.plaza(i)).toList()));
            }
        }
    }

    /**
     * Lays the main streets of a band: a street from the gates of the village to each new gate, then a street from each
     * other gate of the village.
     *
     * @param exits the cells in front of the gates of the village
     */
    void layGateStreets(int[] exits) {
        Wall outer = draft.ground.outerWall();
        for (Gate gate : draft.ground.gates()) {
            int goal = gate.cell();
            lay(search.path(exits, i -> i == goal, i -> bandGround(outer, i) || i == goal));
        }
        for (int exit : exits) {
            if (!draft.street(exit)) {
                lay(search.path(new int[] {exit}, draft::street, i -> bandGround(outer, i)));
            }
        }
    }

    private boolean bandGround(Wall outer, int cell) {
        return outer.inside(cell) && !outer.line(cell) && !site.blocked(cell) && !draft.occupied(cell);
    }

    private void lay(List<Integer> path) {
        if (!path.isEmpty()) {
            draft.addStreet(new Street(Street.Kind.MAIN, path));
        }
    }

    /**
     * Lays the streets that connect the main streets in each band between 2 walls. The best line of a street has the
     * depth of a home and 4 cells between it and the inner wall. The street goes around a cliff and does not stop.
     */
    void layBandStreets() {
        for (int k = 1; k < draft.ground.walls().size(); k++) {
            layBandStreet(k);
        }
    }

    /** Lays the street of the band between a wall and the wall in it. The inner wall has the number 0. */
    void layBandStreet(int k) {
        int offset = draft.catalogue.home().footprint().depth() + 4;
        IntPredicate ground = draft.laneGround();
        List<Wall> walls = draft.ground.walls();
        Wall inner = walls.get(k - 1);
        Wall outer = walls.get(k);
        int[] distance = Cells.squareDistance(site, draft.cells(inner::line),
                i -> outer.inside(i) && !inner.inside(i));
        IntPredicate band = i -> distance[i] > 0 && distance[i] != Cells.FAR && ground.test(i);
        List<Integer> anchors = draft.streets.stream().filter(street -> street.kind() == Street.Kind.MAIN)
                .map(street -> street.path().stream().filter(band::test)
                        .min(Comparator.<Integer>comparingInt(i -> Math.abs(distance[i] - offset))
                                .thenComparing(Comparator.naturalOrder())).orElse(null))
                .filter(Objects::nonNull).distinct()
                .sorted(Comparator.<Integer>comparingDouble(this::angle).thenComparing(Comparator.naturalOrder()))
                .toList();
        for (int a = 0; a < anchors.size() && anchors.size() > 1; a++) {
            int from = anchors.get(a);
            int to = anchors.get((a + 1) % anchors.size());
            double start = angle(from) - SECTOR_MARGIN;
            double width = turn(angle(to) - angle(from)) + 2.0 * SECTOR_MARGIN;
            List<Integer> path = search.path(new int[] {from}, i -> i == to,
                    i -> band.test(i) && turn(angle(i) - start) <= width, i -> 0.0,
                    i -> OFF_LINE * Math.abs(distance[i] - offset));
            if (!path.isEmpty()) {
                draft.addStreet(new Street(Street.Kind.BAND, path));
            }
        }
    }

    /** The angle of a cell around the plaza, from 0 to a turn. */
    private double angle(int cell) {
        Plaza plaza = draft.ground.plaza();
        return turn(StrictMath.atan2(cell / site.size() - plaza.centerZ(), cell % site.size() - plaza.centerX()));
    }

    private static double turn(double angle) {
        double rest = angle % TURN;
        return rest < 0.0 ? rest + TURN : rest;
    }

    /**
     * Lays lanes from the flat ground that is the farthest from the streets. At the end, 2 rows of homes go between 2
     * lanes. A lane can cross an inner wall.
     */
    void layLanes() {
        int size = site.size();
        int depth = draft.catalogue.home().footprint().depth() + 2;
        IntPredicate ground = draft.laneGround();
        CellCounts busy = new CellCounts(size, i -> !ground.test(i) || draft.innerLine(i));
        boolean[] flat = Cells.flat(site, LANE_WINDOW, LANE_RANGE);
        boolean[] rejected = new boolean[site.cells()];
        for (int i = 0; i < rejected.length; i++) {
            rejected[i] = !flat[i] || busy.count(i % size - LANE_WINDOW / 2, i / size - LANE_WINDOW / 2, LANE_WINDOW,
                    LANE_WINDOW) > 0;
        }
        int lanes = 0;
        while (lanes < MAX_LANES) {
            int[] distance = Cells.distance(site, draft.cells(draft::open), ground, false);
            int start = -1;
            for (int i = 0; i < distance.length; i++) {
                if (!rejected[i] && distance[i] != Cells.FAR && distance[i] > depth
                        && (start < 0 || distance[i] > distance[start])) {
                    start = i;
                }
            }
            if (start < 0) {
                return;
            }
            List<Integer> path = search.path(new int[] {start}, draft::open, ground);
            if (path.isEmpty()) {
                // The ground around this cell has no lane with the slope limit.
                for (int i = 0; i < distance.length; i++) {
                    rejected[i] |= distance[i] != Cells.FAR
                            && Math.abs(i % size - start % size) + Math.abs(i / size - start / size) <= depth;
                }
            } else {
                draft.addStreet(new Street(Street.Kind.LANE, path));
                lanes++;
            }
        }
    }
}
