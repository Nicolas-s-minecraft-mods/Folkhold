package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;

/**
 * The columns of the palisade of a wall and its gates.
 *
 * <ul>
 *   <li>A gate is {@link #GATE_WIDTH} cells wide and 3 cells deep: the line, one row in the village and one row out of
 *       it. The line of the wall is straight there: the rows of the gate move the cells of the outline.</li>
 *   <li>A cell of the line with walkable ground out of it has a column. A cell with a natural barrier on all its open
 *       sides has none. The columns touch on a side or on a corner, thus nothing walks between them.</li>
 *   <li>A short space between 2 columns also has columns: a run of cells at a natural barrier, as long as the limit of
 *       the plan or shorter. Else a side with steps of different heights has single posts.</li>
 *   <li>The base of a column is the ground. It is 1 block or less under the ground in a band of {@link #NEAR} cells. A
 *       mob on this ground cannot jump onto the palisade. The bases of 2 columns that touch have a difference of 1
 *       block or less.</li>
 *   <li>The front of a gate, or the bank at the end of its bridge, is a ramp from the floor of the gate to the ground,
 *       {@link #FRONT} rows long at most.</li>
 *   <li>The outer wall has the towers of the garrison behind it (see {@link TowerFinder}). The ground of a tower is
 *       flat.</li>
 *   <li>The rows of a gate are flat. The floor of an outer gate has the height of the street behind it.</li>
 *   <li>A street through an inner wall has an opening, and a gate where a gate has space and where the street is not
 *       steep.</li>
 *   <li>Where 2 walls have the same line, the outer one has the columns and the gates. A cell has one column at
 *       most.</li>
 * </ul>
 */
public final class WallSurface {
    /** The width of a gate with its 2 posts, in cells. */
    public static final int GATE_WIDTH = 5;
    /** The band around the line with the ground that a column obeys, in cells. */
    static final int NEAR = 2;
    /** The largest difference of the ground in a short space that gets columns, in blocks. */
    private static final int MAX_RISE = 10;
    /** The longest ramp in front of a gate, in cells. */
    static final int FRONT = 8;
    /** The shortest ramp in front of a gate, in cells. */
    private static final int SHORT_FRONT = 2;
    private static final int HALF = GATE_WIDTH / 2;

    private final List<Gateway> gateways;
    private final SortedMap<Integer, Integer> columns;
    private final SortedMap<Integer, Integer> fronts;
    private final List<Tower> towers;

    /**
     * A gate on the straight line of a wall.
     *
     * @param cell   the cell of the middle of the gate
     * @param out    the side out of the village
     * @param height the height of its floor, in the unit of the heights of the site
     * @param span   the cells of the bridge, of the pier or of the port in front of it, empty for none
     * @param kind   the kind of the gate
     */
    public record Gateway(int cell, Facing out, int height, List<Integer> span, Gate.Kind kind) {
        /** Copies the span. */
        public Gateway {
            span = List.copyOf(span);
        }

        /** True for a bridge to the other bank. */
        public boolean bridge() {
            return kind == Gate.Kind.BRIDGE;
        }

        /** The cells of the 3 rows of the gate on a site with a number of cells of a side. */
        List<Integer> cells(int size) {
            List<Integer> cells = new ArrayList<>();
            for (int depth = -1; depth <= 1; depth++) {
                for (int along = -HALF; along <= HALF; along++) {
                    int x = cell % size + out.dx() * depth + out.dz() * along;
                    int z = cell / size + out.dz() * depth + out.dx() * along;
                    if (x >= 0 && z >= 0 && x < size && z < size) {
                        cells.add(z * size + x);
                    }
                }
            }
            return cells;
        }
    }

    private WallSurface(List<Gateway> gateways, SortedMap<Integer, Integer> columns,
            SortedMap<Integer, Integer> fronts, List<Tower> towers) {
        this.gateways = List.copyOf(gateways);
        this.columns = Collections.unmodifiableSortedMap(columns);
        this.fronts = Collections.unmodifiableSortedMap(fronts);
        this.towers = List.copyOf(towers);
    }

    /** The walls of a plan, the inner wall first. */
    static List<WallSurface> of(PlanDraft draft, List<Plot> built, StreetSurface surface, int towers,
            int shortSpace) {
        Deque<WallSurface> walls = new ArrayDeque<>();
        boolean[] taken = new boolean[draft.site.cells()];
        for (Wall wall : draft.newWalls().reversed()) {
            WallSurface next = new Builder(draft, surface, wall, taken, shortSpace).build(built, towers);
            next.columns.keySet().forEach(cell -> taken[cell] = true);
            next.gateways.forEach(gateway -> gateway.cells(draft.site.size()).forEach(cell -> taken[cell] = true));
            next.towers.forEach(tower -> tower.cells(draft.site).forEach(cell -> taken[cell] = true));
            walls.addFirst(next);
        }
        return List.copyOf(walls);
    }

    /** The gates of the wall. */
    public List<Gateway> gateways() {
        return gateways;
    }

    /** The height of the ground at the base of each column of the palisade, by cell. */
    public SortedMap<Integer, Integer> columns() {
        return columns;
    }

    /** The height of the ground in front of the gates, by cell. */
    public SortedMap<Integer, Integer> fronts() {
        return fronts;
    }

    /** The towers of the garrison, the towers of the gates first. */
    public List<Tower> towers() {
        return towers;
    }

    /** The work on one wall. */
    private static final class Builder {
        private final PlanDraft draft;
        private final SiteGrid site;
        private final StreetSurface surface;
        private final Wall wall;
        private final boolean outer;
        /** The longest space between 2 columns that gets columns, in cells. */
        private final int shortSpace;
        /** The cells of the columns, of the gates and of the towers of the walls around this one. */
        private final boolean[] taken;
        private final boolean[] inside;
        /** The cells of the gates. */
        private final boolean[] gate;
        /** The cells of the opening and of the posts of the gates. */
        private final boolean[] built;
        /** The height of each cell with the towers. */
        private final int[] ground;
        private final List<Gateway> gateways = new ArrayList<>();

        Builder(PlanDraft draft, StreetSurface surface, Wall wall, boolean[] taken,
                int shortSpace) {
            this.draft = draft;
            this.site = draft.site;
            this.surface = surface;
            this.wall = wall;
            this.taken = taken;
            this.shortSpace = shortSpace;
            this.outer = wall == draft.ground.outerWall();
            this.inside = new boolean[site.cells()];
            this.gate = new boolean[site.cells()];
            this.built = new boolean[site.cells()];
            this.ground = new int[site.cells()];
            for (int i = 0; i < inside.length; i++) {
                inside[i] = wall.inside(i);
                ground[i] = site.height(i);
            }
        }

        WallSurface build(List<Plot> built, int count) {
            if (outer) {
                for (Gate planned : draft.ground.gates()) {
                    outerGate(planned);
                }
            } else {
                for (int cell : draft.innerGates()) {
                    if (wall.line(cell)) {
                        side(cell, false).filter(out -> isLevel(cell, out))
                                .ifPresent(out -> open(new Gateway(cell, out, surface.height(cell), List.of(),
                                        Gate.Kind.LAND)));
                    }
                }
            }
            List<Tower> towers = outer ? new TowerFinder(draft, built, surface.lamps(), gate)
                    .find(gateways.stream().map(Gateway::cell).toList(), count) : List.of();
            towers.forEach(tower -> tower.cells(site).forEach(cell -> ground[cell] = tower.height()));
            return new WallSurface(gateways, columns(), fronts(), towers);
        }

        private void outerGate(Gate planned) {
            int cell = planned.cell();
            Facing out = planned.kind() == Gate.Kind.LAND ? side(cell, true).orElseThrow()
                    : toward(cell, planned.span().getFirst());
            open(new Gateway(cell, out, floor(cell, out), planned.span(), planned.kind()));
        }

        /**
         * The height of the floor of an outer gate: the street behind its rows, thus the village side of the gate has
         * no step. The ramp in front of the gate takes the difference. A gate at the side of the plaza has no street.
         */
        private int floor(int cell, Facing out) {
            if (draft.plaza(cell)) {
                return draft.ground.plaza().height();
            }
            for (int depth : new int[] {-2, -1}) {
                int behind = shift(cell, out, depth, 0);
                if (behind >= 0 && surface.street(behind)) {
                    return surface.height(behind);
                }
            }
            return surface.height(cell);
        }

        /** True if the flat rows of an inner gate have no high step to the street on its 2 sides. */
        private boolean isLevel(int cell, Facing out) {
            for (int depth : new int[] {-2, 2}) {
                for (int along = 1 - HALF; along < HALF; along++) {
                    int i = shift(cell, out, depth, along);
                    if (i >= 0 && surface.street(i) && isHighStep(surface.height(cell), i)) {
                        return false;
                    }
                }
            }
            return true;
        }

        /**
         * True if a mob cannot walk from the flat rows of a gate to a street cell next to them: the difference is more
         * than 1 block, or the cell is 1 block higher and has a stair on it.
         */
        private boolean isHighStep(int floor, int street) {
            int step = surface.height(street) - floor;
            return Math.abs(step) > 1 || (step == 1 && surface.stair(street).isPresent());
        }

        private Facing toward(int cell, int next) {
            for (Facing side : Facing.values()) {
                if (next - cell == side.dz() * site.size() + side.dx()) {
                    return side;
                }
            }
            throw new IllegalArgumentException("The cells " + cell + " and " + next + " do not touch");
        }

        /**
         * The side of a gate that changes the outline the least. An inner gate must also be free: no plot and no other
         * gate in its rows, and the street goes through it.
         */
        private Optional<Facing> side(int cell, boolean always) {
            Facing best = null;
            int least = Integer.MAX_VALUE;
            for (Facing out : Facing.values()) {
                int front = shift(cell, out, 1, 0);
                if (front < 0 || wall.inside(front)) {
                    continue;
                }
                int changes = changes(cell, out, always);
                if (changes < least) {
                    least = changes;
                    best = out;
                }
            }
            return Optional.ofNullable(best);
        }

        /** The number of cells that a gate moves, {@link Integer#MAX_VALUE} for a gate with no space. */
        private int changes(int cell, Facing out, boolean always) {
            int changes = 0;
            for (int depth = -1; depth <= 1; depth++) {
                for (int along = -HALF; along <= HALF; along++) {
                    int i = shift(cell, out, depth, along);
                    boolean full = i < 0 || draft.occupied(i) || site.blocked(i) || gate[i] || taken[i];
                    if (full && !always) {
                        return Integer.MAX_VALUE;
                    }
                    changes += full ? GATE_WIDTH : i >= 0 && inside[i] != depth <= 0 ? 1 : 0;
                }
            }
            return always ? changes : changes > GATE_WIDTH ? Integer.MAX_VALUE : changes;
        }

        private void open(Gateway gateway) {
            gateways.add(gateway);
            for (int depth = -1; depth <= 1; depth++) {
                for (int along = -HALF; along <= HALF; along++) {
                    int i = shift(gateway.cell(), gateway.out(), depth, along);
                    if (i >= 0) {
                        inside[i] = depth <= 0;
                        gate[i] = true;
                        built[i] |= depth == 0 || Math.abs(along) < HALF;
                    }
                }
            }
        }

        /** The cell at a number of rows out of a cell and at a number of cells along the wall, -1 out of the site. */
        private int shift(int cell, Facing out, int depth, int along) {
            int x = cell % site.size() + out.dx() * depth + out.dz() * along;
            int z = cell / site.size() + out.dz() * depth + out.dx() * along;
            return x < 0 || z < 0 || x >= site.size() || z >= site.size() ? -1 : z * site.size() + x;
        }

        /** The ramps from the floor of the gates of the outer wall to the ground. */
        private SortedMap<Integer, Integer> fronts() {
            SortedMap<Integer, Integer> fronts = new TreeMap<>();
            for (Gateway gateway : outer ? gateways : List.<Gateway>of()) {
                if (!gateway.span().isEmpty() && !gateway.bridge()) {
                    continue;
                }
                int first = gateway.bridge() ? gateway.span().size() + 1 : 2;
                int height = gateway.height();
                for (int row = 0; row < FRONT; row++) {
                    int middle = shift(gateway.cell(), gateway.out(), first + row, 0);
                    if (middle < 0 || site.blocked(middle)) {
                        break;
                    }
                    int ground = site.height(middle);
                    if (row >= SHORT_FRONT && ground == height) {
                        break;
                    }
                    height += Integer.signum(ground - height);
                    for (int along = 1 - HALF; along < HALF; along++) {
                        int i = shift(gateway.cell(), gateway.out(), first + row, along);
                        if (i >= 0 && !site.water(i) && !inside[i]) {
                            fronts.put(i, height);
                        }
                    }
                }
            }
            return fronts;
        }

        private SortedMap<Integer, Integer> columns() {
            SortedMap<Integer, Integer> bases = new TreeMap<>();
            for (int i = 0; i < inside.length; i++) {
                if (inside[i] && !built[i] && !taken[i] && !draft.standing(i) && !site.barrier(i)
                        && !site.deck(i)
                        && (outer || !draft.open(i)) && palisade(i)) {
                    bases.put(i, base(i));
                }
            }
            shortSpaces(bases.keySet()).forEach(cell -> bases.put(cell, base(cell)));
            // The columns next to a gate go up to its floor.
            Map<Integer, Integer> fixed = new TreeMap<>(bases);
            for (Gateway gateway : gateways) {
                for (int along : new int[] {-HALF, HALF}) {
                    int i = shift(gateway.cell(), gateway.out(), 0, along);
                    if (i >= 0) {
                        fixed.put(i, gateway.height());
                    }
                }
            }
            smooth(fixed);
            bases.replaceAll((cell, base) -> fixed.get(cell));
            return bases;
        }

        /** True if a cell of the outline has walkable ground out of it, also when another side is a natural barrier. */
        private boolean palisade(int cell) {
            for (int side = 0; side < Cells.SIDES; side++) {
                int j = site.neighbor(cell, side);
                if (j < 0 || (!inside[j] && !site.barrier(j) && site.step(cell, j) < SiteGrid.CLIFF_DROP)) {
                    return true;
                }
            }
            return false;
        }

        /** The cells of the short spaces between the columns. */
        private Set<Integer> shortSpaces(Set<Integer> columns) {
            Set<Integer> found = new TreeSet<>();
            boolean[] seen = new boolean[inside.length];
            for (int i = 0; i < inside.length && shortSpace > 0; i++) {
                if (seen[i] || !isSpace(i, columns)) {
                    continue;
                }
                Set<Integer> run = group(i, cell -> isSpace(cell, columns));
                run.forEach(cell -> seen[cell] = true);
                IntSummaryStatistics heights = run.stream().mapToInt(cell -> ground[cell]).summaryStatistics();
                if (run.size() <= shortSpace && heights.getMax() - heights.getMin() <= MAX_RISE
                        && isBetween(run, columns)) {
                    found.addAll(run);
                }
            }
            return found;
        }

        /** True for a dry cell at the border of the wall with no column, no gate and no tower. */
        private boolean isSpace(int cell, Set<Integer> columns) {
            if (!inside[cell] || built[cell] || taken[cell] || columns.contains(cell) || draft.standing(cell)
                    || site.water(cell) || site.crevasse(cell) || site.deck(cell) || (!outer && draft.open(cell))) {
                return false;
            }
            return IntStream.range(0, Cells.SIDES).map(side -> site.neighbor(cell, side))
                    .anyMatch(j -> j < 0 || !inside[j]);
        }

        /** True if the columns and the gate posts around a run do not touch each other: the run is the space. */
        private boolean isBetween(Set<Integer> run, Set<Integer> columns) {
            Set<Integer> ends = new TreeSet<>();
            run.forEach(cell -> around(cell).filter(j -> columns.contains(j) || built[j]).forEach(ends::add));
            return !ends.isEmpty() && group(ends.iterator().next(), ends::contains).size() < ends.size();
        }

        /** The cells that touch a cell, in one group: on a side or on a corner. */
        private Set<Integer> group(int start, IntPredicate test) {
            Set<Integer> group = new TreeSet<>(Set.of(start));
            Deque<Integer> queue = new ArrayDeque<>(group);
            while (!queue.isEmpty()) {
                around(queue.remove()).filter(test).filter(group::add).forEach(queue::add);
            }
            return group;
        }

        /** The 8 cells around a cell. */
        private IntStream around(int cell) {
            int x = cell % site.size();
            int z = cell / site.size();
            return IntStream.range(0, 9).filter(k -> k != 4 && x + k % 3 > 0 && x + k % 3 <= site.size()
                    && z + k / 3 > 0 && z + k / 3 <= site.size())
                    .map(k -> (z + k / 3 - 1) * site.size() + x + k % 3 - 1);
        }

        private int base(int cell) {
            int base = ground[cell];
            int x = cell % site.size();
            int z = cell / site.size();
            for (int dz = -NEAR; dz <= NEAR; dz++) {
                for (int dx = -NEAR; dx <= NEAR; dx++) {
                    if (x + dx >= 0 && z + dz >= 0 && x + dx < site.size() && z + dz < site.size()) {
                        base = Math.max(base, ground[(z + dz) * site.size() + x + dx] - 1);
                    }
                }
            }
            return base;
        }

        /** Moves the bases up until 2 columns that touch have a difference of 1 block or less. No base goes down. */
        private void smooth(Map<Integer, Integer> bases) {
            PriorityQueue<int[]> queue = new PriorityQueue<>(Comparator.comparingInt((int[] entry) -> -entry[1])
                    .thenComparingInt(entry -> entry[0]));
            bases.forEach((cell, base) -> queue.add(new int[] {cell, base}));
            while (!queue.isEmpty()) {
                int[] entry = queue.remove();
                int x = entry[0] % site.size();
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int next = entry[0] + dz * site.size() + dx;
                        Integer base = x + dx < 0 || x + dx >= site.size() ? null : bases.get(next);
                        if (base != null && base < entry[1] - 1) {
                            bases.put(next, entry[1] - 1);
                            queue.add(new int[] {next, entry[1] - 1});
                        }
                    }
                }
            }
        }
    }
}
