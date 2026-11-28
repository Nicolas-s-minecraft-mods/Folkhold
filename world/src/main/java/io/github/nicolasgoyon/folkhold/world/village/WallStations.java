package io.github.nicolasgoyon.folkhold.world.village;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/**
 * The share of the guards of each wall of a village: the first wall and each ring.
 *
 * <ul>
 *   <li>The wall of a station is the wall of its gate or its tower. The side of a gate or a tower is the side of the
 *       heart on the axis with its largest horizontal distance from the heart: north, east, south or west. Its
 *       distance is the distance on this axis. On one side, the distances of one wall are near. The next wall of the
 *       side starts after a gap of more than {@link #WALL_GAP} blocks between 2 distances in their order. Thus the
 *       walls are the first wall and the rings also when they are rectangles. A side with no station on a wall gives
 *       the next wall the index of this wall.</li>
 *   <li>The guards with a station go to the walls in proportion to the stations of each wall (largest remainder). Each
 *       wall with a station gets 1 guard at least, when the guards are as many as these walls or more.</li>
 *   <li>The guards of a wall share its stations in turn, the gates first. When a wall has fewer guards than gates, the
 *       guards take gates with the same distance between them in the order of their angle.</li>
 * </ul>
 */
public final class WallStations {
    /** A gap of more than this number of blocks between 2 distances starts the next wall. */
    public static final int WALL_GAP = 12;

    private WallStations() {
    }

    /**
     * The wall of each gate or tower: 0 for the first wall, then 1, 2 and more for the next walls.
     *
     * @param dx the X offset of each gate and tower from the heart, in blocks
     * @param dz the Z offset of each gate and tower from the heart, in blocks
     * @return the index of the wall of each gate and tower, in the order of the offsets
     */
    public static int[] walls(int[] dx, int[] dz) {
        int[] walls = new int[dx.length];
        int[] sides = new int[dx.length];
        int[] distances = new int[dx.length];
        for (int i = 0; i < dx.length; i++) {
            boolean alongX = Math.abs(dx[i]) >= Math.abs(dz[i]);
            sides[i] = alongX ? (dx[i] >= 0 ? 0 : 1) : (dz[i] >= 0 ? 2 : 3);
            distances[i] = Math.max(Math.abs(dx[i]), Math.abs(dz[i]));
        }
        for (int side = 0; side < 4; side++) {
            int current = side;
            Integer[] order = IntStream.range(0, dx.length).filter(i -> sides[i] == current)
                    .boxed().sorted((a, b) -> Integer.compare(distances[a], distances[b])).toArray(Integer[]::new);
            int wall = 0;
            for (int i = 0; i < order.length; i++) {
                if (i > 0 && distances[order[i]] - distances[order[i - 1]] > WALL_GAP) {
                    wall++;
                }
                walls[order[i]] = wall;
            }
        }
        return walls;
    }

    /**
     * The number of the guards of each wall.
     *
     * @param guards   the guards with a station
     * @param stations the number of the stations of each wall
     * @return the guards of each wall, with a sum of {@code guards} when a wall has a station
     */
    public static int[] shares(int guards, int[] stations) {
        int[] shares = new int[stations.length];
        int total = Arrays.stream(stations).sum();
        if (guards <= 0 || total == 0) {
            return shares;
        }
        int walls = (int) Arrays.stream(stations).filter(count -> count > 0).count();
        int left = guards;
        if (guards >= walls) {
            for (int i = 0; i < stations.length; i++) {
                if (stations[i] > 0) {
                    shares[i] = 1;
                    left--;
                }
            }
        }
        // The other guards go in proportion to the stations: the whole part, then the largest remainders.
        double[] remainders = new double[stations.length];
        int given = 0;
        for (int i = 0; i < stations.length; i++) {
            double exact = (double) left * stations[i] / total;
            int whole = (int) Math.floor(exact);
            shares[i] += whole;
            given += whole;
            remainders[i] = exact - whole;
        }
        for (int k = given; k < left; k++) {
            int best = -1;
            for (int i = 0; i < stations.length; i++) {
                if (stations[i] > 0 && (best < 0 || remainders[i] > remainders[best])) {
                    best = i;
                }
            }
            shares[best]++;
            remainders[best] = -1.0;
        }
        return shares;
    }

    /**
     * The stations of the guards of one wall, in the order of the guards.
     *
     * @param gates  the stations at the gates of the wall, in the order of their angle around the heart
     * @param towers the stations at the towers of the wall, in the order of their angle around the heart
     * @param guards the number of the guards of the wall
     * @param <T>    the type of a station
     * @return the station of each guard, empty for a wall with no station
     */
    public static <T> List<T> assign(List<T> gates, List<T> towers, int guards) {
        List<T> result = new ArrayList<>();
        int all = gates.size() + towers.size();
        if (all == 0) {
            return result;
        }
        if (guards < gates.size()) {
            for (int i = 0; i < guards; i++) {
                result.add(gates.get(i * gates.size() / guards));
            }
            return result;
        }
        List<T> order = new ArrayList<>(gates);
        int extra = Math.min(guards - gates.size(), towers.size());
        for (int i = 0; i < extra; i++) {
            order.add(towers.get(i * towers.size() / extra));
        }
        for (T tower : towers) {
            if (!order.contains(tower)) {
                order.add(tower);
            }
        }
        for (int i = 0; i < guards; i++) {
            result.add(order.get(i % order.size()));
        }
        return result;
    }
}
