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
    void aSiteInTheSeaHasNoGround() {
        boolean[] water = new boolean[SIZE * SIZE];
        Arrays.fill(water, true);
        SiteGrid sea = site(water);

        assertTrue(Plaza.findWithGround(sea, Plaza.MIN_GROUND).isEmpty());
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
        Plaza plaza = Plaza.findWithGround(shore, Plaza.MIN_GROUND).orElseThrow();

        assertTrue(Arrays.stream(plaza.cells(shore)).noneMatch(shore::blocked));
        assertEquals(plaza, Plaza.find(shore));
    }

    /** A flat hill holds a village only when it is large enough for the plots of the village. */
    @Test
    void aSmallHillHasTooLittleGround() {
        assertTrue(Plaza.findWithGround(hill(15), Plaza.ground(14)).isEmpty());
        assertTrue(Plaza.findWithGround(hill(35), Plaza.ground(14)).isPresent());
        assertTrue(Plaza.findWithGround(hill(35), Plaza.ground(66)).isEmpty(), "A capital needs more ground");
    }

    /** A flat hill with cliffs around it, at the middle of a low ground with no flat place. */
    private static SiteGrid hill(int radius) {
        int[] heights = new int[SIZE * SIZE];
        for (int i = 0; i < heights.length; i++) {
            int x = i % SIZE;
            int z = i / SIZE;
            boolean top = Math.hypot(x - SIZE / 2, z - SIZE / 2) <= radius;
            heights[i] = top ? 40 : (x + z) % 2 * SiteGrid.CLIFF_DROP;
        }
        return new SiteGrid(SIZE, heights, new boolean[heights.length], new boolean[heights.length]);
    }

    private static SiteGrid site(boolean[] water) {
        return new SiteGrid(SIZE, new int[water.length], water, new boolean[water.length]);
    }
}
