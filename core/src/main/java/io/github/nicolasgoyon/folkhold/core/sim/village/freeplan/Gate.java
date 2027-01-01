package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.List;

/**
 * A gate of the outer wall.
 *
 * @param cell the cell of the gate on the line of the wall
 * @param kind the kind of the gate
 * @param span the cells of the bridge or of the pier, from the gate to its end. A land gate has no such cell.
 */
public record Gate(int cell, Kind kind, List<Integer> span) {
    /** The kind of a gate. */
    public enum Kind {
        /** A gate with a bridge to the other bank of a river or of a crevasse. */
        BRIDGE,
        /** A gate in the palisade, with walkable ground out of it. */
        LAND,
        /** A gate with a pier in the water. It is not a way out on foot. */
        PIER,
        /**
         * The gate of a port on open water, for a village on the coast (see {@link SiteGrid#withStilts}): a pier with
         * a wide quay. It is not a way out on foot.
         */
        PORT
    }

    /** Copies the span. */
    public Gate {
        span = List.copyOf(span);
    }
}
