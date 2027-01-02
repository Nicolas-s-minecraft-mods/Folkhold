package io.github.nicolasgoyon.folkhold.core.sim.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.sim.level.LevelTable;
import org.junit.jupiter.api.Test;

class BuildingTiersTest {
    private static final LevelTable TABLE = LevelTable.DEFAULT;

    /** The town tier permits the tier 2, and the city tier and above the tier 3. */
    @Test
    void villageTierGivesTheHighestTier() {
        assertEquals(1, BuildingTiers.maxTier(TABLE, 1));
        assertEquals(1, BuildingTiers.maxTier(TABLE, 8));
        assertEquals(2, BuildingTiers.maxTier(TABLE, 9));
        assertEquals(2, BuildingTiers.maxTier(TABLE, 12));
        assertEquals(3, BuildingTiers.maxTier(TABLE, 13));
        assertEquals(3, BuildingTiers.maxTier(TABLE, 20));
    }

    /** The homes of a narrow village have 1 more tier, up to the last tier. */
    @Test
    void narrowVillageHasOneMoreTier() {
        assertEquals(2, BuildingTiers.narrowTier(TABLE, 1));
        assertEquals(2, BuildingTiers.narrowTier(TABLE, 8));
        assertEquals(3, BuildingTiers.narrowTier(TABLE, 9));
        assertEquals(3, BuildingTiers.narrowTier(TABLE, 20));
    }

    /** A home grows only for a need, with no free plot, below the highest tier. */
    @Test
    void homeGrowsWithANeedAndNoFreePlot() {
        assertTrue(BuildingTiers.grows(true, false, 1, 2));
        assertTrue(BuildingTiers.grows(true, false, 2, 3));
        assertFalse(BuildingTiers.grows(true, false, 2, 2));
        assertFalse(BuildingTiers.grows(true, true, 1, 2));
        assertFalse(BuildingTiers.grows(false, false, 1, 3));
        assertFalse(BuildingTiers.grows(true, false, 1, 1));
    }
}
