package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.IntPredicate;
import java.util.function.IntToDoubleFunction;

/**
 * The search of the cheapest path of a street, on the 4 sides of the cells.
 *
 * <p>A step goes up or down {@link Region#MAX_STEP} blocks or less. It costs 1, plus {@link #SLOPE_COST} for each block
 * of climb, and half of it on a street. A cell on stilts costs {@link #STILTS_COST} more. Each turn costs
 * {@link #TURN_COST}, thus a street has long straight parts.
 */
final class StreetSearch {
    private static final double SLOPE_COST = 4.0;
    private static final double TURN_COST = 3.0;
    /** The cost of a cell on stilts: a street stays on the dry ground when the way is not much longer. */
    private static final double STILTS_COST = 1.0;
    /** The direction of a source. The other directions are the sides of a cell. */
    private static final int START = Cells.SIDES;
    private static final int DIRECTIONS = Cells.SIDES + 1;
    private static final int NONE = -1;

    private final PlanDraft draft;

    private record Node(double order, double cost, int state) implements Comparable<Node> {
        @Override
        public int compareTo(Node other) {
            int byOrder = Double.compare(order, other.order);
            if (byOrder != 0) {
                return byOrder;
            }
            int byCost = Double.compare(cost, other.cost);
            return byCost != 0 ? byCost : Integer.compare(state, other.state);
        }
    }

    StreetSearch(PlanDraft draft) {
        this.draft = draft;
    }

    /**
     * Finds the cheapest path.
     *
     * @param sources  the first cells
     * @param goal     the test of the last cell
     * @param passable the cells that the street can use
     * @param estimate the estimate of the cost from a cell to the goal
     * @param extra    the added cost of a cell
     * @return the cells from a source to the goal, empty with no path
     */
    List<Integer> path(int[] sources, IntPredicate goal, IntPredicate passable, IntToDoubleFunction estimate,
            IntToDoubleFunction extra) {
        SiteGrid site = draft.site;
        double[] best = new double[site.cells() * DIRECTIONS];
        int[] parent = new int[best.length];
        Arrays.fill(best, Double.POSITIVE_INFINITY);
        Arrays.fill(parent, NONE);
        PriorityQueue<Node> queue = new PriorityQueue<>();
        for (int source : sources) {
            int state = source * DIRECTIONS + START;
            best[state] = 0.0;
            queue.add(new Node(estimate.applyAsDouble(source), 0.0, state));
        }
        while (!queue.isEmpty()) {
            Node node = queue.remove();
            if (node.cost > best[node.state]) {
                continue;
            }
            int i = node.state / DIRECTIONS;
            int direction = node.state % DIRECTIONS;
            if (goal.test(i)) {
                return trace(parent, node.state);
            }
            for (int side = 0; side < Cells.SIDES; side++) {
                int j = site.neighbor(i, side);
                if (j < 0 || site.step(i, j) > Region.MAX_STEP || !passable.test(j)) {
                    continue;
                }
                double step = 1.0 + SLOPE_COST * site.step(i, j);
                if (draft.street(j)) {
                    step *= 0.5;
                }
                if (direction != START && side != direction) {
                    step += TURN_COST;
                }
                step += extra.applyAsDouble(j) + (site.stilts(j) ? STILTS_COST : 0.0);
                double cost = node.cost + step;
                int state = j * DIRECTIONS + side;
                if (cost < best[state]) {
                    best[state] = cost;
                    parent[state] = node.state;
                    queue.add(new Node(cost + estimate.applyAsDouble(j), cost, state));
                }
            }
        }
        return List.of();
    }

    /** Finds the cheapest path with no estimate and no added cost. */
    List<Integer> path(int[] sources, IntPredicate goal, IntPredicate passable) {
        return path(sources, goal, passable, i -> 0.0, i -> 0.0);
    }

    private static List<Integer> trace(int[] parent, int last) {
        List<Integer> path = new ArrayList<>();
        for (int state = last; state != NONE; state = parent[state]) {
            path.add(state / DIRECTIONS);
        }
        Collections.reverse(path);
        return path;
    }
}
