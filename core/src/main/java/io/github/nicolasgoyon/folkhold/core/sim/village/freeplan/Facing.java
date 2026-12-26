package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

/** The side of a building with its entrance. */
public enum Facing {
    /** The side of the larger X. */
    EAST(1, 0),
    /** The side of the smaller Z. */
    NORTH(0, -1),
    /** The side of the larger Z. */
    SOUTH(0, 1),
    /** The side of the smaller X. */
    WEST(-1, 0);

    private final int dx;
    private final int dz;

    Facing(int dx, int dz) {
        this.dx = dx;
        this.dz = dz;
    }

    /** The X step out of the entrance. */
    public int dx() {
        return dx;
    }

    /** The Z step out of the entrance. */
    public int dz() {
        return dz;
    }
}
