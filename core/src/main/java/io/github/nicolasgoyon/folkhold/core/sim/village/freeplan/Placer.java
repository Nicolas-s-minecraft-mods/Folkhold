package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

/**
 * The candidates for the plots of a type, for the streets and the plots at the creation of the object.
 *
 * <p>The entrance of a plot is on a street or on the plaza, or a path of {@link #MAX_SETBACK} cells or less goes there.
 * The best candidate has the lowest score: the distance that the type prefers, and less with blocked cells around the
 * plot. Thus the plots leave no thin strips of ground. A plot does not go on the rows of a gate of the outer wall.
 */
final class Placer {
    private static final int MAX_SETBACK = 3;
    private static final int GAP = 1;
    /** The largest height difference between the floor of a building and the ground of its plot, in blocks. */
    private static final int MAX_FLOOR_GAP = 5;
    /** The largest distance to the water that counts, in cells. */
    private static final int WATER_REACH = 40;
    /** The score of a plot with no path to the place that the type prefers. */
    private static final double NO_PATH = 1.0e6;
    /** A longer building gets {@link BuildingType#maxSlope} and 1 block more for each {@link #LONG_STEP} cells. */
    private static final int LONG_SIDE = 12;
    private static final int LONG_STEP = 4;
    private static final double PACK_WEIGHT = 12.0;
    private static final int PACK_RING = 2;

    private final PlanDraft draft;
    private final SiteGrid site;
    private final int size;
    private final boolean[] blocked;
    private final CellCounts counts;
    private final int[] gateDistance;
    private final int[] waterDistance;
    private final Map<BuildingType.Footprint, int[]> ranges = new HashMap<>();

    /** A plot with its score. */
    record Candidate(double score, int corner, Plot plot) implements Comparable<Candidate> {
        @Override
        public int compareTo(Candidate other) {
            int byScore = Double.compare(score, other.score);
            if (byScore != 0) {
                return byScore;
            }
            int byCorner = Integer.compare(corner, other.corner);
            return byCorner != 0 ? byCorner : plot.facing().compareTo(other.plot.facing());
        }

        /** The same plot with a higher score. */
        Candidate plus(double cost) {
            return new Candidate(score + cost, corner, plot);
        }
    }

    Placer(PlanDraft draft) {
        this.draft = draft;
        this.site = draft.site;
        this.size = site.size();
        List<Wall> walls = draft.ground.walls();
        boolean[] lines = new boolean[site.cells()];
        for (Wall wall : walls) {
            for (int i = 0; i < lines.length; i++) {
                lines[i] |= wall.line(i);
            }
        }
        boolean[] nearWall = Cells.dilate(size, lines, 1);
        int[] gates = draft.ground.gates().stream().mapToInt(Gate::cell).toArray();
        boolean[] gateRows = new boolean[site.cells()];
        for (int gate : gates) {
            gateRows[gate] = true;
        }
        gateRows = Cells.dilate(size, gateRows, WallSurface.GATE_WIDTH / 2);
        Wall outer = draft.ground.outerWall();
        this.blocked = new boolean[site.cells()];
        for (int i = 0; i < blocked.length; i++) {
            blocked[i] = !outer.inside(i) || site.blocked(i) || nearWall[i] || gateRows[i] || draft.open(i)
                    || draft.occupied(i);
        }
        this.counts = new CellCounts(size, i -> blocked[i]);
        this.gateDistance = Cells.distance(site, gates, outer::inside, false);
        this.waterDistance = waterDistance(site);
    }

    /** The distance of each dry cell to the water, {@link Cells#FAR} above {@link #WATER_REACH} cells. */
    static int[] waterDistance(SiteGrid site) {
        int[] water = new int[site.cells()];
        int count = 0;
        for (int i = 0; i < water.length; i++) {
            if (site.water(i)) {
                water[count++] = i;
            }
        }
        int[] distance = Cells.distance(site, Arrays.copyOf(water, count), i -> !site.water(i), false);
        for (int i = 0; i < distance.length; i++) {
            distance[i] = distance[i] > WATER_REACH ? Cells.FAR : distance[i];
        }
        return distance;
    }

    /** The candidates with an entrance on a street or on the plaza, the best first. */
    List<Candidate> streetCandidates(BuildingType type, BuildingType.Footprint footprint) {
        List<Candidate> found = new ArrayList<>();
        int[] edges = draft.cells(this::edge);
        for (Facing facing : Facing.values()) {
            Set<Integer> seen = new HashSet<>();
            // A plot can have its entrance in line with 2 edges of a street. The nearest edge gives its path.
            for (int setback = 0; setback <= MAX_SETBACK; setback++) {
                for (int street : edges) {
                    int x = street % size - facing.dx() * setback;
                    int z = street / size - facing.dz() * setback;
                    Plot plot = plot(type, footprint, facing, x, z, setback);
                    if (seen.add(plot.z() * 2 * size + plot.x())) {
                        addCandidate(found, type, plot, this::onStreet);
                    }
                }
            }
        }
        Collections.sort(found);
        return found;
    }

    private boolean edge(int cell) {
        if (!draft.open(cell)) {
            return false;
        }
        for (int side = 0; side < Cells.SIDES; side++) {
            int j = site.neighbor(cell, side);
            if (j >= 0 && !draft.open(j)) {
                return true;
            }
        }
        return false;
    }

    /** The candidates on a grid of cells, with a test of the entrance cell. */
    List<Candidate> groundCandidates(BuildingType type, int step, IntPredicate entrance) {
        List<Candidate> found = new ArrayList<>();
        BuildingType.Footprint footprint = type.footprint();
        for (Facing facing : Facing.values()) {
            boolean turned = facing.dx() != 0;
            int sizeX = turned ? footprint.depth() : footprint.width();
            int sizeZ = turned ? footprint.width() : footprint.depth();
            for (int z = 0; z < size - sizeZ; z += step) {
                for (int x = 0; x < size - sizeX; x += step) {
                    int doorX = facing.dx() == 0 ? x + sizeX / 2 : facing.dx() > 0 ? x + sizeX : x - 1;
                    int doorZ = facing.dz() == 0 ? z + sizeZ / 2 : facing.dz() > 0 ? z + sizeZ : z - 1;
                    if (inside(doorX, doorZ)) {
                        addCandidate(found, type, plot(type, footprint, facing, doorX, doorZ, 0),
                                plot -> entrance.test(plot.entrance()));
                    }
                }
            }
        }
        Collections.sort(found);
        return found;
    }

    /** The plot of a building with its entrance on a cell. The entrance cell can be out of the grid. */
    private Plot plot(BuildingType type, BuildingType.Footprint footprint, Facing facing, int doorX, int doorZ,
            int setback) {
        boolean turned = facing.dx() != 0;
        int sizeX = turned ? footprint.depth() : footprint.width();
        int sizeZ = turned ? footprint.width() : footprint.depth();
        int x = switch (facing) {
            case WEST -> doorX + 1;
            case EAST -> doorX - sizeX;
            default -> doorX - sizeX / 2;
        };
        int z = switch (facing) {
            case NORTH -> doorZ + 1;
            case SOUTH -> doorZ - sizeZ;
            default -> doorZ - sizeZ / 2;
        };
        int entrance = inside(doorX, doorZ) ? doorZ * size + doorX : -1;
        return new Plot(type.name(), x, z, sizeX, sizeZ, facing, entrance, setback);
    }

    private boolean inside(int x, int z) {
        return x >= 0 && z >= 0 && x < size && z < size;
    }

    private void addCandidate(List<Candidate> found, BuildingType type, Plot plot,
            Predicate<Plot> entrance) {
        if (counts.count(plot.x(), plot.z(), plot.sizeX(), plot.sizeZ()) > 0 || plot.entrance() < 0
                || range(plot) > slopeLimit(type, plot) || !entrance.test(plot) || !distancesGood(type, plot)
                || floorGap(plot) > MAX_FLOOR_GAP) {
            return;
        }
        int around = counts.count(plot.x() - PACK_RING, plot.z() - PACK_RING, plot.sizeX() + 2 * PACK_RING,
                plot.sizeZ() + 2 * PACK_RING);
        int ring = (plot.sizeX() + 2 * PACK_RING) * (plot.sizeZ() + 2 * PACK_RING) - plot.sizeX() * plot.sizeZ();
        double score = preference(type, plot) - PACK_WEIGHT * around / ring;
        found.add(new Candidate(score, plot.z() * size + plot.x(), plot));
    }

    private int range(Plot plot) {
        int[] windows = ranges.computeIfAbsent(new BuildingType.Footprint(plot.sizeX(), plot.sizeZ()),
                key -> Cells.ranges(site, plot.sizeX(), plot.sizeZ()));
        return windows[plot.z() * size + plot.x()];
    }

    /** The largest height difference between the ground of a plot and the street at its entrance. */
    private int floorGap(Plot plot) {
        int floor = StreetSurface.nearPlaza(draft, plot.streetCell(site));
        int gap = 0;
        for (int z = plot.z(); z < plot.z() + plot.sizeZ(); z++) {
            for (int x = plot.x(); x < plot.x() + plot.sizeX(); x++) {
                gap = Math.max(gap, Math.abs(site.height(z * size + x) - floor));
            }
        }
        return gap;
    }

    private static int slopeLimit(BuildingType type, Plot plot) {
        return type.maxSlope() + Math.max(0, Math.max(plot.sizeX(), plot.sizeZ()) - LONG_SIDE) / LONG_STEP;
    }

    /** True if the entrance is on a street, or if a path of free cells goes from the entrance to a street. */
    private boolean onStreet(Plot plot) {
        int x = plot.entrance() % size;
        int z = plot.entrance() / size;
        for (int k = 0; k < plot.setback(); k++) {
            if (blocked[(z + plot.facing().dz() * k) * size + x + plot.facing().dx() * k]) {
                return false;
            }
        }
        return draft.open((z + plot.facing().dz() * plot.setback()) * size + x + plot.facing().dx() * plot.setback());
    }

    private boolean distancesGood(BuildingType type, Plot plot) {
        BuildingType.Distances limits = type.distances();
        double cost = draft.region.cost(plot.entrance());
        if (Double.isInfinite(cost)) {
            cost = draft.region.cost(plot.center(site));
        }
        return cost >= limits.minPlaza()
                && (limits.maxPlaza() == BuildingType.NO_LIMIT || cost <= limits.maxPlaza())
                && (limits.maxGate() == BuildingType.NO_LIMIT || gateDistance[plot.entrance()] <= limits.maxGate())
                && (limits.maxWater() == BuildingType.NO_LIMIT || waterNear(plot, limits.maxWater()));
    }

    private boolean waterNear(Plot plot, int limit) {
        for (Facing side : Facing.values()) {
            int x = side.dx() == 0 ? plot.x() + plot.sizeX() / 2 : side.dx() > 0 ? plot.x() + plot.sizeX()
                    : plot.x() - 1;
            int z = side.dz() == 0 ? plot.z() + plot.sizeZ() / 2 : side.dz() > 0 ? plot.z() + plot.sizeZ()
                    : plot.z() - 1;
            if (inside(x, z) && waterDistance[z * size + x] <= limit) {
                return true;
            }
        }
        return false;
    }

    private double preference(BuildingType type, Plot plot) {
        return switch (type.prefer()) {
            case PLAZA -> plazaCost(plot);
            case EDGE -> -plazaCost(plot);
            case GATE -> finite(gateDistance[plot.entrance()]);
            case WATER -> finite(waterDistance[plot.center(site)]);
        };
    }

    private double plazaCost(Plot plot) {
        double cost = draft.region.cost(plot.center(site));
        if (Double.isInfinite(cost)) {
            cost = draft.region.cost(plot.entrance());
        }
        return Double.isInfinite(cost) ? NO_PATH : cost;
    }

    private static double finite(int distance) {
        return distance == Cells.FAR ? NO_PATH : distance;
    }

    /** True if no other plot is in the way of a plot, and if the types that stay away are far. */
    boolean fits(Plot plot) {
        for (int z = Math.max(0, plot.z() - GAP); z < Math.min(size, plot.z() + plot.sizeZ() + GAP); z++) {
            for (int x = Math.max(0, plot.x() - GAP); x < Math.min(size, plot.x() + plot.sizeX() + GAP); x++) {
                if (draft.occupied(z * size + x)) {
                    return false;
                }
            }
        }
        int out = plot.facing().dz() * size + plot.facing().dx();
        for (int k = 0; k < Math.max(1, plot.setback()); k++) {
            if (draft.occupied(plot.entrance() + out * k)) {
                return false;
            }
        }
        return draft.plots.stream().noneMatch(other -> avoids(plot, other) || avoids(other, plot));
    }

    private boolean avoids(Plot plot, Plot other) {
        BuildingType.Avoid avoid = draft.catalogue.type(plot.type()).avoid();
        return avoid.types().contains(other.type()) && plot.distance(other) < avoid.distance();
    }
}
