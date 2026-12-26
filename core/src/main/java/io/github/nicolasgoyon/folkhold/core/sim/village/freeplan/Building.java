package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

/**
 * A building of a plan.
 *
 * @param plot the plot
 * @param tier the tier, from 1. The tier changes the beds and the jobs, not the plot.
 */
public record Building(Plot plot, int tier) {
}
