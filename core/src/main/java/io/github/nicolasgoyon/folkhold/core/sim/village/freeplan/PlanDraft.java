package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;
import javax.annotation.Nullable;

/** The state of a plan between its steps: the streets and the plots on the ground of the village. */
final class PlanDraft {
    final SiteGrid site;
    final GroundPlan ground;
    final Region region;
    final Catalogue catalogue;
    /** The center lines, in the order of the plan. */
    final List<Street> streets = new ArrayList<>();
    final List<Plot> plots = new ArrayList<>();
    private final boolean[] plaza;
    /** The gates of the village that stands that stay gates of the outer wall. */
    final List<WallSurface.Gateway> kept;
    /** The cells of the village that stands, none for a new village. */
    private final boolean[] standing;
    private final boolean[] occupied;
    private final Street.Kind[] kinds;

    PlanDraft(SiteGrid site, GroundPlan ground, Region region, Catalogue catalogue) {
        this(site, ground, region, catalogue, new boolean[site.cells()], List.of());
    }

    /**
     * The plan around a village that stands.
     *
     * @param standing the cells of the village
     * @param kept     the gates of the village that stay gates of the outer wall
     */
    PlanDraft(SiteGrid site, GroundPlan ground, Region region, Catalogue catalogue, boolean[] standing,
            List<WallSurface.Gateway> kept) {
        this.standing = standing.clone();
        this.kept = List.copyOf(kept);
        this.site = site;
        this.ground = ground;
        this.region = region;
        this.catalogue = catalogue;
        this.plaza = new boolean[site.cells()];
        for (int cell : ground.plaza().cells(site)) {
            plaza[cell] = true;
        }
        this.occupied = standing.clone();
        this.kinds = new Street.Kind[site.cells()];
    }

    /** True if a cell is in the plaza. */
    boolean plaza(int cell) {
        return plaza[cell];
    }

    /** True if a cell is in the village that stands. */
    boolean standing(int cell) {
        return standing[cell];
    }

    /** The walls to build, the inner wall first: all the walls, or the last wall around a village that stands. */
    List<Wall> newWalls() {
        List<Wall> walls = ground.walls();
        return standing[ground.plaza().center(site)] ? List.of(walls.getLast()) : walls;
    }

    /** True if a cell is in a plot, in the path of an entrance or in the village that stands. */
    boolean occupied(int cell) {
        return occupied[cell];
    }

    /** True if a cell is in a street. */
    boolean street(int cell) {
        return kinds[cell] != null;
    }

    /** The kind of the street on a cell, null for no street. */
    @Nullable
    Street.Kind kind(int cell) {
        return kinds[cell];
    }

    /** True if a cell is in a street or in the plaza. */
    boolean open(int cell) {
        return plaza[cell] || street(cell);
    }

    /** The cells that obey a test, in the order of their index. */
    int[] cells(IntPredicate test) {
        return IntStream.range(0, site.cells()).filter(test).toArray();
    }

    /** True if a cell is on the line of an inner wall. */
    boolean innerLine(int cell) {
        List<Wall> walls = ground.walls();
        return walls.subList(0, walls.size() - 1).stream().anyMatch(wall -> wall.line(cell));
    }

    /**
     * The ground of a lane at this moment: in the outer wall, not next to a plot, out of the plaza.
     *
     * @return the test of a cell
     */
    IntPredicate laneGround() {
        boolean[] near = Cells.dilate(site.size(), occupied, 1);
        Wall outer = ground.outerWall();
        return i -> outer.inside(i) && !site.blocked(i) && !outer.line(i) && !plaza[i] && !near[i];
    }

    /**
     * Adds a center line and makes the street 3 cells wide. The street does not go on a plot, and not on a side cell
     * with a step of more than {@link Region#MAX_STEP} blocks. Thus a lane that ends on a side cell has a walk to the
     * center line.
     */
    void addStreet(Street street) {
        streets.add(street);
        for (int cell : street.path()) {
            pave(cell, street.kind(), true);
            for (int side = 0; side < Cells.SIDES; side++) {
                int j = site.neighbor(cell, side);
                if (j >= 0 && site.step(cell, j) <= Region.MAX_STEP) {
                    pave(j, street.kind(), false);
                }
            }
        }
    }

    private void pave(int cell, Street.Kind kind, boolean center) {
        Wall outer = ground.outerWall();
        if (kinds[cell] == null && !occupied[cell] && outer.inside(cell) && !site.blocked(cell)
                && (center || !outer.line(cell))) {
            kinds[cell] = kind;
        }
    }

    /** Puts other streets in the place of all the streets. */
    void replaceStreets(List<Street> other) {
        streets.clear();
        Arrays.fill(kinds, null);
        other.forEach(this::addStreet);
    }

    /** Takes the cells of a plot and of the path of its entrance. */
    void addPlot(Plot plot) {
        plots.add(plot);
        plot.cells(site).forEach(cell -> occupied[cell] = true);
    }

    /** The cells where a center line crosses an inner wall, with a distance of 4 cells or more between them. */
    List<Integer> innerGates() {
        int size = site.size();
        List<Integer> gates = new ArrayList<>();
        for (Street street : streets) {
            for (int i : street.path()) {
                if (innerLine(i) && gates.stream().noneMatch(
                        g -> Math.abs(i % size - g % size) + Math.abs(i / size - g / size) < 4)) {
                    gates.add(i);
                }
            }
        }
        return gates;
    }
}
