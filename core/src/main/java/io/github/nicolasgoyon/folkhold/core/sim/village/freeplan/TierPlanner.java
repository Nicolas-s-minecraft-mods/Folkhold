package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * The tiers of the buildings. Each building starts at the tier 1. While the village has too few beds or jobs, the
 * building with the lowest tier goes up one tier, the nearest to the plaza first.
 */
final class TierPlanner {
    private final PlanDraft draft;
    private final List<Building> buildings;

    TierPlanner(PlanDraft draft, List<Plot> plots) {
        this.draft = draft;
        this.buildings = new ArrayList<>(plots.stream().map(plot -> new Building(plot, 1)).toList());
    }

    /** Gives the buildings with their tiers for a number of beds and of jobs. */
    List<Building> assign(int beds, int jobs) {
        raise(beds, BuildingType.Tier::beds);
        raise(jobs, BuildingType.Tier::jobs);
        return List.copyOf(buildings);
    }

    private void raise(int want, ToIntFunction<BuildingType.Tier> value) {
        int have = buildings.stream().mapToInt(building -> value.applyAsInt(tier(building, 0))).sum();
        Comparator<Building> order = Comparator.comparingInt(Building::tier)
                .thenComparingDouble(building -> draft.region.cost(building.plot().entrance()))
                .thenComparingInt(building -> building.plot().z()).thenComparingInt(building -> building.plot().x());
        while (have < want) {
            Building next = buildings.stream().filter(building -> gain(building, value) > 0).min(order).orElse(null);
            if (next == null) {
                return;
            }
            have += gain(next, value);
            buildings.set(buildings.indexOf(next), new Building(next.plot(), next.tier() + 1));
        }
    }

    /** The beds or the jobs that one more tier gives. */
    private int gain(Building building, ToIntFunction<BuildingType.Tier> value) {
        return value.applyAsInt(tier(building, 1)) - value.applyAsInt(tier(building, 0));
    }

    /** The values of a building with more tiers, at the top tier when the type has no higher tier. */
    private BuildingType.Tier tier(Building building, int more) {
        List<BuildingType.Tier> tiers = draft.catalogue.type(building.plot().type()).tiers();
        return tiers.get(Math.min(building.tier() + more, tiers.size()) - 1);
    }
}
