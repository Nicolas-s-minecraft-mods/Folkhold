package io.github.nicolasgoyon.folkhold.core.sim.village;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * The route of a boat over the water, from one point to another point, around the land.
 *
 * <ul>
 *   <li>The search goes from a cell to its 8 neighbors (A*). A diagonal step needs the 2 cells next to it.</li>
 *   <li>The route has only the points where the boat turns: a straight part has no point in it.</li>
 *   <li>The search stops after a number of cells: a route that is too long is no route.</li>
 * </ul>
 */
public final class WaterRoute {
    private static final double DIAGONAL = Math.sqrt(2.0);
    /** The distance between 2 checks of a straight part, in blocks. */
    private static final double CHECK_STEP = 0.5;

    private WaterRoute() {
    }

    /**
     * A cell of the water.
     *
     * @param x the X of the column
     * @param z the Z of the column
     */
    public record Point(int x, int z) {
        double distance(Point other) {
            return Math.hypot(x - other.x, z - other.z);
        }
    }

    /** The test of a cell. */
    @FunctionalInterface
    public interface Water {
        /**
         * True if a boat with its middle on the cell floats with no block at its hull.
         *
         * @param x the X of the column
         * @param z the Z of the column
         */
        boolean isFree(int x, int z);
    }

    private record Node(Point point, double estimate) {
    }

    /**
     * Finds a route.
     *
     * @param start    the start
     * @param end      the end
     * @param water    the test of a cell. The search asks one time for each cell.
     * @param maxCells the largest number of cells of the search
     * @return the points of the route with its start and its end, or empty with no route
     */
    public static Optional<List<Point>> find(Point start, Point end, Water water, int maxCells) {
        Map<Point, Boolean> cells = new HashMap<>();
        Water cached = (x, z) -> cells.computeIfAbsent(new Point(x, z), point -> water.isFree(x, z));
        if (!cached.isFree(start.x(), start.z()) || !cached.isFree(end.x(), end.z())) {
            return Optional.empty();
        }
        Map<Point, Point> previous = new HashMap<>();
        Map<Point, Double> costs = new HashMap<>();
        Set<Point> closed = new HashSet<>();
        // The points break the ties: the same water gives the same route.
        PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> {
            int order = Double.compare(a.estimate(), b.estimate());
            order = order != 0 ? order : Integer.compare(a.point().x(), b.point().x());
            return order != 0 ? order : Integer.compare(a.point().z(), b.point().z());
        });
        costs.put(start, 0.0);
        open.add(new Node(start, start.distance(end)));
        while (!open.isEmpty() && closed.size() < maxCells) {
            Point point = open.remove().point();
            if (point.equals(end)) {
                return Optional.of(straighten(trace(previous, end), cached));
            }
            if (!closed.add(point)) {
                continue;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    Point next = new Point(point.x() + dx, point.z() + dz);
                    if (closed.contains(next) || !cached.isFree(next.x(), next.z())
                            || !cached.isFree(point.x() + dx, point.z()) || !cached.isFree(point.x(), point.z() + dz)) {
                        continue;
                    }
                    double cost = costs.get(point) + (dx != 0 && dz != 0 ? DIAGONAL : 1.0);
                    if (cost < costs.getOrDefault(next, Double.MAX_VALUE)) {
                        costs.put(next, cost);
                        previous.put(next, point);
                        open.add(new Node(next, cost + next.distance(end)));
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static List<Point> trace(Map<Point, Point> previous, Point end) {
        List<Point> route = new ArrayList<>();
        for (Point point = end; point != null; point = previous.get(point)) {
            route.add(point);
        }
        Collections.reverse(route);
        return route;
    }

    /** Keeps only the points where the boat turns: from each point, the route goes to the last point in a free line. */
    private static List<Point> straighten(List<Point> route, Water water) {
        List<Point> points = new ArrayList<>();
        int from = 0;
        points.add(route.get(0));
        while (from < route.size() - 1) {
            int to = from + 1;
            while (to + 1 < route.size() && isFreeLine(route.get(from), route.get(to + 1), water)) {
                to++;
            }
            points.add(route.get(to));
            from = to;
        }
        return List.copyOf(points);
    }

    private static boolean isFreeLine(Point from, Point to, Water water) {
        int steps = (int) Math.ceil(from.distance(to) / CHECK_STEP);
        for (int i = 0; i <= steps; i++) {
            double part = steps == 0 ? 0.0 : (double) i / steps;
            if (!water.isFree((int) Math.floor(from.x() + 0.5 + (to.x() - from.x()) * part),
                    (int) Math.floor(from.z() + 0.5 + (to.z() - from.z()) * part))) {
                return false;
            }
        }
        return true;
    }
}
