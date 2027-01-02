package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.List;

/**
 * The center line of a street.
 *
 * @param kind the kind of the street
 * @param path the cells of the line. A lane goes from its far end to its junction with the network.
 */
public record Street(Kind kind, List<Integer> path) {
    /** The kind of a street. */
    public enum Kind {
        /** A street from the plaza to a gate. */
        MAIN,
        /** A street between 2 main streets, in the band between 2 walls. */
        BAND,
        /** A street that opens the ground far from the other streets. */
        LANE
    }

    /** Copies the path. */
    public Street {
        path = List.copyOf(path);
    }
}
