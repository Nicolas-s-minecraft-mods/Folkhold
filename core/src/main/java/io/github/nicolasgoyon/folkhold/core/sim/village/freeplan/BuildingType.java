package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A type of building for the plan of a village.
 *
 * @param name           the name of the type
 * @param footprint      the footprint
 * @param smallFootprint the footprint that takes the place when no plot is free for the footprint
 * @param priority       the order of the placement, the lowest first
 * @param maxSlope       the largest height difference in the plot, in blocks. A long building gets a higher limit.
 * @param prefer         the order of the plots
 * @param distances      the limits of the distances
 * @param avoid          the types that stay away from this type
 * @param withoutWater   the change of the type on a site with no water, empty for a type that needs no water
 * @param tiers          the values of each tier, the tier 1 first
 */
public record BuildingType(String name, Footprint footprint, Optional<Footprint> smallFootprint, int priority,
        int maxSlope, Preference prefer, Distances distances, Avoid avoid, Optional<Replacement> withoutWater,
        List<Tier> tiers) {
    /** The value of a distance with no limit. */
    public static final int NO_LIMIT = Integer.MAX_VALUE;

    /**
     * The size of a plot.
     *
     * @param width the cells along the entrance side
     * @param depth the cells from the entrance side to the rear
     */
    public record Footprint(int width, int depth) {
        /** Checks the size. */
        public Footprint {
            if (width <= 0 || depth <= 0) {
                throw new IllegalArgumentException("Wrong footprint: " + width + " x " + depth);
            }
        }

        /** The number of cells. */
        public int area() {
            return width * depth;
        }
    }

    /** The plots that a type takes first. */
    public enum Preference {
        /** The plots near the plaza. */
        PLAZA,
        /** The plots near a gate. */
        GATE,
        /** The plots near the water. */
        WATER,
        /** The plots far from the plaza. */
        EDGE
    }

    /**
     * The limits of the distances, in cells. {@link #NO_LIMIT} turns off a maximum.
     *
     * @param minPlaza the smallest cost of the path from the plaza
     * @param maxPlaza the largest cost of the path from the plaza
     * @param maxGate  the largest walk to a gate
     * @param maxWater the largest distance of a side to the water
     */
    public record Distances(int minPlaza, int maxPlaza, int maxGate, int maxWater) {
        /** No limit. */
        public static final Distances FREE = new Distances(0, NO_LIMIT, NO_LIMIT, NO_LIMIT);
    }

    /**
     * The types that stay away from a type.
     *
     * @param types    the names of the types
     * @param distance the smallest distance, in cells
     */
    public record Avoid(Set<String> types, int distance) {
        /** No type. */
        public static final Avoid NONE = new Avoid(Set.of(), 0);

        /** Copies the names. */
        public Avoid {
            types = Set.copyOf(types);
        }
    }

    /**
     * The change of a type on a site with no water.
     *
     * @param type the name of the type that takes the place, empty for no building
     */
    public record Replacement(Optional<String> type) {
    }

    /**
     * The values of a building at a tier.
     *
     * @param beds the beds
     * @param jobs the jobs
     */
    public record Tier(int beds, int jobs) {
    }

    /** Checks and copies the tiers. */
    public BuildingType {
        tiers = List.copyOf(tiers);
        if (tiers.isEmpty()) {
            throw new IllegalArgumentException("The type " + name + " has no tier");
        }
    }

    /**
     * The same type with no limit for its distances to the plaza and to a gate. A type of the water stays near the
     * water.
     *
     * @param slope the smallest value of {@link #maxSlope}, in blocks
     */
    BuildingType onAnyGround(int slope) {
        return new BuildingType(name, footprint, smallFootprint, priority, Math.max(maxSlope, slope), prefer,
                new Distances(0, NO_LIMIT, NO_LIMIT, distances.maxWater()), avoid, withoutWater, tiers);
    }

    /** All the footprints, the large footprint first. */
    List<Footprint> footprints() {
        return smallFootprint.map(small -> List.of(footprint, small)).orElse(List.of(footprint));
    }
}
