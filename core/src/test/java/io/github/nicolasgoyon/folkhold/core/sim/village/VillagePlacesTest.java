package io.github.nicolasgoyon.folkhold.core.sim.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import org.junit.jupiter.api.Test;

class VillagePlacesTest {
    /** Each bed gives a place. The staff has no place with no bed. */
    @Test
    void bedsGiveThePlaces() {
        assertEquals(4, VillagePlaces.places(4));
        assertEquals(0, VillagePlaces.places(0));
        assertEquals(VillagePlaces.UNKNOWN, VillagePlaces.places(VillagePlaces.UNKNOWN));
    }

    /** The places are the maximum of the inhabitants. A village with more places keeps the target. */
    @Test
    void placesLimitTheInhabitants() {
        assertEquals(4, VillagePlaces.inhabitants(20, 4));
        assertEquals(4, VillagePlaces.inhabitants(5, 4));
        assertEquals(3, VillagePlaces.inhabitants(3, 4));
        assertEquals(0, VillagePlaces.inhabitants(0, 4));
    }

    /** A village has an inhabitant only if it has a bed for it: a village with no bed has no inhabitant. */
    @Test
    void villageWithNoBedHasNoInhabitant() {
        assertEquals(0, VillagePlaces.inhabitants(20, 0));
    }

    /** Before the first count of the beds, the places give no limit. */
    @Test
    void unknownBedsGiveNoLimit() {
        assertEquals(20, VillagePlaces.inhabitants(20, VillagePlaces.UNKNOWN));
    }

    /** A settlement starts with an unknown number of beds, and tells when the number changes. */
    @Test
    void settlementKeepsItsBeds() {
        Settlement settlement = new Settlement("id", 0, 0, "faction", "name", 0, 0);

        assertEquals(VillagePlaces.UNKNOWN, settlement.beds());
        assertTrue(settlement.setBeds(4));
        assertFalse(settlement.setBeds(4));
        assertEquals(4, settlement.beds());
    }
}
