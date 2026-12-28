package io.github.nicolasgoyon.folkhold.core.sim.village;

import java.util.List;
import java.util.Optional;
import java.util.SplittableRandom;

/**
 * The rules of the rebuild of a village of an old world: a building of the first set goes, and a building of the
 * catalogue takes its place on the same plot.
 *
 * <ul>
 *   <li>The new building has the same use, the same tier, the same footprint and the same entrance (see
 *       {@link #fits}). Thus the streets, the plots and the paths of the village do not change.</li>
 *   <li>The new building has the same number of home beds or more: the village loses no place.</li>
 *   <li>The choice comes from the position of the plot and from a seed (see {@link #pick}). Thus a restart of the
 *       server gives the same choice.</li>
 * </ul>
 */
public final class BuildingRebuild {
    /** The time of the last rebuild of a village with no rebuild. */
    public static final long NEVER = -1L;

    private BuildingRebuild() {
    }

    /**
     * The parts of a building that a rebuild compares.
     *
     * @param type     the type of the building, for example {@code home} or {@code job_post}
     * @param job      the job of the building, or empty
     * @param tier     the tier of the building (see {@link BuildingTiers})
     * @param beds     the number of home beds
     * @param width    the size of the box along x
     * @param depth    the size of the box along z
     * @param groundY  the layer of the floor at the door
     * @param entrance the position and the side of the entrance
     */
    public record Shape(String type, Optional<String> job, int tier, int beds, int width, int depth, int groundY,
            Entrance entrance) {
    }

    /**
     * The entrance of a building, in the coordinates of the building.
     *
     * @param x    block X
     * @param y    block Y
     * @param z    block Z
     * @param side the name of the side that faces the street
     */
    public record Entrance(int x, int y, int z, String side) {
    }

    /**
     * A building that can take the place of an old building.
     *
     * @param building the building
     * @param weight   the weight of the building in the choice, 1 or more
     * @param <T>      the type of the building
     */
    public record Choice<T>(T building, int weight) {
        public Choice {
            if (weight < 1) {
                throw new IllegalArgumentException("The weight must be 1 or more: " + weight);
            }
        }
    }

    /**
     * True if a building can take the place of an old building.
     *
     * @param old  the old building
     * @param next the new building
     * @return true for the same use, tier, footprint, floor and entrance, and the same number of beds or more
     */
    public static boolean fits(Shape old, Shape next) {
        return next.type().equals(old.type()) && next.job().equals(old.job()) && next.tier() == old.tier()
                && next.width() == old.width() && next.depth() == old.depth() && next.groundY() == old.groundY()
                && next.entrance().equals(old.entrance()) && next.beds() >= old.beds();
    }

    /**
     * Selects a building with the weights.
     *
     * @param choices the buildings, in a fixed order
     * @param seed    the seed: the same seed and the same choices give the same building
     * @param <T>     the type of the building
     * @return the building, or empty with no choice
     */
    public static <T> Optional<T> pick(List<Choice<T>> choices, long seed) {
        int total = choices.stream().mapToInt(Choice::weight).sum();
        if (total <= 0) {
            return Optional.empty();
        }
        int value = new SplittableRandom(seed).nextInt(total);
        for (Choice<T> choice : choices) {
            value -= choice.weight();
            if (value < 0) {
                return Optional.of(choice.building());
            }
        }
        return Optional.empty();
    }

    /**
     * True if the delay after the start of the last rebuild is over.
     *
     * @param last  the time of the start of the last rebuild, or {@link #NEVER}
     * @param now   the time now
     * @param delay the delay
     * @return true if the village can start the next rebuild
     */
    public static boolean isDue(long last, long now, long delay) {
        return last < 0 || now - last >= delay;
    }
}
