package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import io.github.nicolasgoyon.folkhold.core.sim.village.WaterExit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Selects the gates of the outer wall. Each new gate is the candidate that makes the walk from the ground of the
 * village to a gate the shortest.
 *
 * <p>A gate needs a street from the plaza with steps of {@link Region#MAX_STEP} blocks or less. A gate in the palisade
 * needs walkable ground out of the wall. A natural barrier can have a bridge to the other bank. A village with no
 * bridge gets one pier, if it is next to wide water. In a village with 2 banks, one land gate or more is on the other
 * bank: the last gate goes there when no other gate does. A village on the coast has a port on open water, and a pier
 * that is far from it: a ferry goes between them.
 */
final class GateFinder {
    /** The largest number of gates. The pier is not in this number. */
    static final int MAX_GATES = 4;
    /** The longest bridge, in cells. */
    static final int MAX_SPAN = 24;
    private static final int MAX_BANK_RISE = 3;
    private static final int PIER_LENGTH = 10;
    /** The walk out of a gate, in cells. */
    private static final int RUN = 8;
    private static final double STEEP_COST = 3.0;
    /** One candidate for each square of this number of cells. */
    private static final int SQUARE = 12;
    private static final int SAMPLE_STEP = 4;
    /** A port with this number of cells of open water more than another port is better. */
    private static final int WATER_STEP = 16;
    /** The smallest distance between the port and the pier of a village on the coast, in cells. */
    private static final int LANDING_DISTANCE = 40;
    /** The smallest distance between another gate and the port or the pier of a village on the coast, in cells. */
    private static final int GATE_DISTANCE = 12;
    /** A new gate makes the sum of the walks shorter by this share, or more. */
    private static final double MIN_GAIN = 0.05;

    private static final Comparator<List<Integer>> SPAN_ORDER = (a, b) -> {
        for (int k = 0; k < Math.min(a.size(), b.size()); k++) {
            int order = Integer.compare(a.get(k), b.get(k));
            if (order != 0) {
                return order;
            }
        }
        return Integer.compare(a.size(), b.size());
    };
    private static final Comparator<Candidate> ORDER = Comparator.comparingDouble(Candidate::score)
            .thenComparingInt(c -> c.gate.cell()).thenComparing(c -> c.gate.kind())
            .thenComparing(c -> c.gate.span(), SPAN_ORDER);

    private final SiteGrid site;
    private final Region region;
    private final Wall wall;
    private final Predicate<Gate> allowed;
    private final boolean[] reach;
    /** The cells of the village on the other bank. */
    private final boolean[] far;

    private record Candidate(double score, Gate gate) {
    }

    /** The walks from the sample cells of the village to one candidate. */
    private static final class Walk {
        private final Candidate candidate;
        private final int[] distance;

        Walk(Candidate candidate, int[] distance) {
            this.candidate = candidate;
            this.distance = distance;
        }
    }

    private GateFinder(SiteGrid site, int[] sources, IntPredicate ground, Predicate<Gate> allowed, Region region,
            Wall wall) {
        this.site = site;
        this.region = region;
        this.wall = wall;
        this.allowed = allowed;
        this.reach = reach(sources, ground);
        this.far = wall.farBank(site);
    }

    /**
     * Selects the gates.
     *
     * @param site   the site
     * @param plaza  the plaza
     * @param region the ground of the village
     * @param wall   the outer wall
     * @return the gates
     */
    static List<Gate> find(SiteGrid site, Plaza plaza, Region region, Wall wall) {
        return find(site, plaza.cells(site), i -> true, i -> true, region, wall);
    }

    /**
     * Selects the gates of a part of the ground.
     *
     * @param site    the site
     * @param sources the cells where the streets start
     * @param ground  the cells that a street can use
     * @param allowed the gates that the village can have
     * @param region  the ground of the village
     * @param wall    the outer wall
     * @return the gates
     */
    static List<Gate> find(SiteGrid site, int[] sources, IntPredicate ground, Predicate<Gate> allowed, Region region,
            Wall wall) {
        return new GateFinder(site, sources, ground, allowed, region, wall).find();
    }

    /** The cells with a street from the sources. A street stops at the line of the wall. */
    private boolean[] reach(int[] sources, IntPredicate ground) {
        boolean[] found = new boolean[site.cells()];
        Deque<Integer> stack = new ArrayDeque<>();
        for (int cell : sources) {
            found[cell] = true;
            stack.push(cell);
        }
        while (!stack.isEmpty()) {
            int i = stack.pop();
            for (int side = 0; side < Cells.SIDES; side++) {
                int j = site.neighbor(i, side);
                if (j >= 0 && !found[j] && ground.test(j) && wall.inside(j) && !site.blocked(j)
                        && site.step(i, j) <= Region.MAX_STEP) {
                    found[j] = true;
                    if (!wall.line(j)) {
                        stack.push(j);
                    }
                }
            }
        }
        return found;
    }

    private List<Gate> find() {
        List<Candidate> candidates = new ArrayList<>();
        List<Candidate> piers = new ArrayList<>();
        for (int cell = 0; cell < site.cells(); cell++) {
            if (!reach[cell] || !wall.line(cell)) {
                continue;
            }
            if (wall.palisade(cell)) {
                double score = region.cost(cell) + STEEP_COST * steepest(cell);
                candidates.add(new Candidate(score, new Gate(cell, Gate.Kind.LAND, List.of())));
                continue;
            }
            for (int side = 0; side < Cells.SIDES; side++) {
                Gate gate = crossing(cell, side);
                if (gate != null && gate.kind() == Gate.Kind.PIER) {
                    piers.add(new Candidate(region.cost(cell), gate));
                } else if (gate != null) {
                    candidates.add(new Candidate(region.cost(cell) + gate.span().size(), gate));
                }
            }
        }
        candidates.removeIf(candidate -> !allowed.test(candidate.gate));
        piers.removeIf(candidate -> !allowed.test(candidate.gate));
        List<Gate> gates = spread(candidates);
        if (site.coast()) {
            List<Candidate> free = piers.stream().filter(pier -> gates.stream()
                    .allMatch(gate -> distance(gate.cell(), pier.gate.cell()) >= GATE_DISTANCE)).toList();
            gates.addAll(landings(free));
        } else if (!piers.isEmpty() && gates.stream().noneMatch(g -> g.kind() == Gate.Kind.BRIDGE)) {
            gates.add(Collections.min(piers, ORDER).gate);
        }
        return List.copyOf(gates);
    }

    /** The port of a village on the coast, or a pier with no open water, and a pier that is far from it. */
    private List<Gate> landings(List<Candidate> piers) {
        if (piers.isEmpty()) {
            return List.of();
        }
        List<Candidate> ports = piers.stream().filter(pier -> openWater(pier.gate)).toList();
        Gate first = ports.isEmpty() ? Collections.min(piers, ORDER).gate : Collections.min(ports,
                Comparator.<Candidate>comparingInt(port -> -waterOut(port.gate) / WATER_STEP)
                        .thenComparing(ORDER)).gate;
        Gate main = ports.isEmpty() ? first : new Gate(first.cell(), Gate.Kind.PORT, first.span());
        return Stream.concat(Stream.of(main), piers.stream()
                .filter(pier -> distance(pier.gate.cell(), first.cell()) >= LANDING_DISTANCE).min(ORDER).stream()
                .map(Candidate::gate)).toList();
    }

    /** The larger of the distances between 2 cells on the 2 axes. */
    private int distance(int a, int b) {
        int size = site.size();
        return Math.max(Math.abs(a % size - b % size), Math.abs(a / size - b / size));
    }

    /** The cells of water in front of a pier, {@link WaterExit#PORT_REACH} at most. */
    private int waterOut(Gate pier) {
        int out = pier.span().getFirst() - pier.cell();
        int side = IntStream.range(0, Cells.SIDES).filter(s -> site.neighbor(pier.cell(), s) == pier.cell() + out)
                .findFirst().orElseThrow();
        int cells = 0;
        for (int j = site.neighbor(pier.cell(), side); j >= 0 && site.water(j) && !wall.inside(j)
                && cells < WaterExit.PORT_REACH; j = site.neighbor(j, side)) {
            cells++;
        }
        return cells;
    }

    /** True if the water in front of a pier has the space of a port, with no part of the village in it. */
    private boolean openWater(Gate pier) {
        int size = site.size();
        int x = pier.cell() % size;
        int z = pier.cell() / size;
        int out = pier.span().getFirst() - pier.cell();
        int dx = Math.abs(out) == 1 ? out : 0;
        int dz = dx == 0 ? Integer.signum(out) : 0;
        for (int row = 1; row <= WaterExit.PORT_ROWS; row++) {
            for (int along = -WaterExit.PORT_HALF; along <= WaterExit.PORT_HALF; along++) {
                int cellX = x + row * dx + along * dz;
                int cellZ = z + row * dz + along * dx;
                int cell = cellZ * size + cellX;
                if (cellX < 0 || cellZ < 0 || cellX >= size || cellZ >= size || !site.water(cell)
                        || wall.inside(cell)) {
                    return false;
                }
            }
        }
        return true;
    }

    private int steepest(int cell) {
        int steepest = 0;
        for (int side = 0; side < Cells.SIDES; side++) {
            int j = site.neighbor(cell, side);
            steepest = j < 0 ? steepest : Math.max(steepest, site.step(cell, j));
        }
        return steepest;
    }

    /** Selects the gates that make the walks to a gate the shortest, from the best candidate of each square. */
    private List<Gate> spread(List<Candidate> candidates) {
        candidates.sort(ORDER);
        int[] sample = sample();
        Set<Integer> squares = new HashSet<>();
        List<Walk> walks = new ArrayList<>();
        for (Candidate candidate : candidates) {
            int cell = candidate.gate.cell();
            int square = cell / site.size() / SQUARE * site.size() + cell % site.size() / SQUARE;
            if (!squares.contains(square) && (candidate.gate.kind() != Gate.Kind.LAND || groundOut(cell))) {
                squares.add(square);
                int[] distance = Cells.distance(site, new int[] {cell}, i -> reach[i], true);
                walks.add(new Walk(candidate, Arrays.stream(sample).map(i -> distance[i]).toArray()));
            }
        }
        // The walk with no gate: longer than each walk on the site.
        int[] best = new int[sample.length];
        Arrays.fill(best, SAMPLE_STEP * site.size());
        List<Gate> gates = new ArrayList<>();
        while (!walks.isEmpty() && gates.size() < MAX_GATES) {
            List<Walk> missing = gates.stream().anyMatch(this::isFarGate) ? List.of()
                    : walks.stream().filter(walk -> isFarGate(walk.candidate.gate)).toList();
            Walk next = shortest(!missing.isEmpty() && gates.size() == MAX_GATES - 1 ? missing : walks, best);
            if (total(next, best) > (1 - MIN_GAIN) * Arrays.stream(best).asLongStream().sum()) {
                if (missing.isEmpty()) {
                    break;
                }
                next = shortest(missing, best);
            }
            walks.remove(next);
            gates.add(next.candidate.gate);
            for (int k = 0; k < best.length; k++) {
                best[k] = Math.min(best[k], next.distance[k]);
            }
        }
        return gates;
    }

    private boolean isFarGate(Gate gate) {
        return gate.kind() == Gate.Kind.LAND && far[gate.cell()];
    }

    /** The first gate that makes the sum of the walks the shortest. */
    private static Walk shortest(List<Walk> walks, int[] best) {
        return Collections.min(walks, Comparator.comparingLong(walk -> total(walk, best)));
    }

    /** The sum of the walks with one more gate. */
    private static long total(Walk walk, int[] best) {
        long sum = 0;
        for (int k = 0; k < best.length; k++) {
            sum += Math.min(best[k], walk.distance[k]);
        }
        return sum;
    }

    private int[] sample() {
        return IntStream.range(0, site.cells())
                .filter(i -> reach[i] && i % site.size() % SAMPLE_STEP == 0 && i / site.size() % SAMPLE_STEP == 0)
                .toArray();
    }

    /** True if the ground out of a gate of the palisade is walkable. */
    private boolean groundOut(int cell) {
        List<Integer> starts = new ArrayList<>();
        for (int side = 0; side < Cells.SIDES; side++) {
            int j = site.neighbor(cell, side);
            if (j >= 0 && outside(j) && site.step(cell, j) <= Region.MAX_STEP) {
                starts.add(j);
            }
        }
        return walkOut(starts, cell);
    }

    private boolean outside(int cell) {
        return !wall.inside(cell) && !site.barrier(cell);
    }

    /** True if a walk out of the wall gets {@link #RUN} cells away from a cell. */
    private boolean walkOut(List<Integer> starts, int origin) {
        int size = site.size();
        Set<Integer> seen = new HashSet<>(starts);
        Deque<Integer> stack = new ArrayDeque<>();
        starts.forEach(stack::push);
        for (int budget = RUN * RUN * 4; !stack.isEmpty() && budget > 0; budget--) {
            int i = stack.pop();
            if (Math.max(Math.abs(i % size - origin % size), Math.abs(i / size - origin / size)) >= RUN) {
                return true;
            }
            for (int side = 0; side < Cells.SIDES; side++) {
                int j = site.neighbor(i, side);
                if (j >= 0 && outside(j) && site.step(i, j) <= Region.MAX_STEP && seen.add(j)) {
                    stack.push(j);
                }
            }
        }
        return false;
    }

    /**
     * The bridge gate or the pier gate of a natural barrier to one side, or null when no crossing is possible or when
     * no street can come straight to the gate.
     */
    private Gate crossing(int cell, int side) {
        // The sides of an axis are a pair: the street comes from the other side of the gate.
        int behind = site.neighbor(cell, side ^ 1);
        if (behind < 0 || !reach[behind] || wall.line(behind)) {
            return null;
        }
        List<Integer> span = new ArrayList<>();
        int j = site.neighbor(cell, side);
        while (j >= 0 && span.size() <= MAX_SPAN) {
            if (wall.inside(j)) {
                return null;
            }
            if (!site.barrier(j)) {
                boolean gap = span.stream().anyMatch(i -> site.water(i) || site.crevasse(i));
                if (gap && site.step(cell, j) <= MAX_BANK_RISE && walkOut(List.of(j), j)) {
                    return new Gate(cell, Gate.Kind.BRIDGE, span);
                }
                break;
            }
            span.add(j);
            j = site.neighbor(j, side);
        }
        boolean wide = span.size() >= PIER_LENGTH && span.subList(0, PIER_LENGTH).stream().allMatch(site::water);
        return wide ? new Gate(cell, Gate.Kind.PIER, span.subList(0, PIER_LENGTH)) : null;
    }
}
