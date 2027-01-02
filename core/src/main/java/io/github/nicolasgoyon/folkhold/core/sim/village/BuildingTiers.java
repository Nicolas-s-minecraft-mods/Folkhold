package io.github.nicolasgoyon.folkhold.core.sim.village;

import io.github.nicolasgoyon.folkhold.core.sim.level.LevelTable;
import io.github.nicolasgoyon.folkhold.core.sim.level.Tier;

/**
 * The tiers of the homes and of the workshops. A building keeps its footprint from one tier to the next: each tier adds
 * a storey with {@link #BEDS_PER_TIER} beds.
 *
 * <ul>
 *   <li>The tier of the village gives the highest tier of its buildings: tier 1 below the town tier, tier 2 at the
 *       town tier, tier 3 at the city tier and above.</li>
 *   <li>A village that needs a home (see {@link HomeNeed}) and has no free plot makes one building larger by one tier,
 *       when the building is below the highest tier of the village.</li>
 * </ul>
 */
public final class BuildingTiers {
    /** The tier of a building of the generation. */
    public static final int FIRST = 1;
    /** The highest tier of a building. */
    public static final int LAST = 3;
    /** The beds of each storey of a house-workshop, and the beds of the household of one job post. */
    public static final int BEDS_PER_TIER = 2;
    /** The index of the town tier in the tier table: the first tier with buildings that grow in place. */
    private static final int TOWN_TIER = 2;

    private BuildingTiers() {
    }

    /**
     * The highest tier of the buildings of a village.
     *
     * @param table the level table
     * @param level the level of the village
     * @return {@link #FIRST} below the town tier, 2 at the town tier, {@link #LAST} at the city tier and above
     */
    public static int maxTier(LevelTable table, int level) {
        Tier tier = table.tier(level);
        int index = table.tiers().indexOf(tier);
        return Math.max(FIRST, Math.min(LAST, FIRST + index - TOWN_TIER + 1));
    }

    /**
     * The highest tier of the homes of a narrow village at its generation: 1 tier above {@link #maxTier}. The ground of
     * a narrow village does not hold the plots that its level needs: its homes go up in place of the missing homes.
     *
     * @param table the level table
     * @param level the level of the village
     * @return 2 below the town tier, {@link #LAST} at the town tier and above
     */
    public static int narrowTier(LevelTable table, int level) {
        return Math.min(LAST, maxTier(table, level) + 1);
    }

    /**
     * True if a village makes a building larger: it needs a home, it has no free plot for a new home, and the building
     * is below the highest tier of the village.
     *
     * @param needsHome true if the village needs a home
     * @param freePlot  true if a free plot holds a new home
     * @param tier      the tier of the building
     * @param maxTier   the highest tier of the village (see {@link #maxTier})
     * @return true if the builders add a storey to the building
     */
    public static boolean grows(boolean needsHome, boolean freePlot, int tier, int maxTier) {
        return needsHome && !freePlot && tier >= FIRST && tier < maxTier;
    }
}
