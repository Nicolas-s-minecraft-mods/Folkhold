package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.List;
import java.util.Map;

/**
 * The needs of a village at a level.
 *
 * @param counts the number of buildings of each type
 * @param cover  the share of the walled area under the buildings
 * @param shares the share of the area in each inner wall, the inner wall first
 * @param beds   the beds of the village
 * @param jobs   the jobs of the village
 */
public record VillageLevel(Map<String, Integer> counts, double cover, List<Double> shares, int beds, int jobs) {
    /** Checks the cover and copies the collections. */
    public VillageLevel {
        if (!(cover > 0.0 && cover <= 1.0)) {
            throw new IllegalArgumentException("The cover is not a share: " + cover);
        }
        counts = Map.copyOf(counts);
        shares = List.copyOf(shares);
    }

    /** The size of the ground for the buildings and the plaza. */
    GroundPlan.Size size(Catalogue catalogue) {
        int plots = 0;
        for (Map.Entry<String, Integer> count : counts.entrySet()) {
            plots += catalogue.type(count.getKey()).footprint().area() * count.getValue();
        }
        return new GroundPlan.Size((int) (plots / cover) + Plaza.SIZE * Plaza.SIZE, shares);
    }
}
