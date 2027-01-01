package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** The search of the plaza. */
class PlazaTest {
    private static final int SIZE = 209;

    /** In the sea, no place is dry: the search gives no plaza, and the plan has its plaza at the middle. */
    @Test
    void aSiteInTheSeaHasNoFlatPlaza() {
        boolean[] water = new boolean[SIZE * SIZE];
        Arrays.fill(water, true);
        SiteGrid sea = site(water);

        assertTrue(Plaza.findFlat(sea).isEmpty());
        assertEquals(SIZE / 2, Plaza.find(sea).centerX());
        assertEquals(SIZE / 2, Plaza.find(sea).centerZ());
    }

    /** With dry ground on one side of the middle only, the plaza is on this ground. */
    @Test
    void thePlazaGoesToTheDryGround() {
        boolean[] water = new boolean[SIZE * SIZE];
        for (int i = 0; i < water.length; i++) {
            water[i] = i % SIZE < SIZE / 2 + 10;
        }
        SiteGrid shore = site(water);
        Plaza plaza = Plaza.findFlat(shore).orElseThrow();

        assertTrue(Arrays.stream(plaza.cells(shore)).noneMatch(shore::blocked));
        assertEquals(plaza, Plaza.find(shore));
    }

    private static SiteGrid site(boolean[] water) {
        return new SiteGrid(SIZE, new int[water.length], water, new boolean[water.length]);
    }
}
