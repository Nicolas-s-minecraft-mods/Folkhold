package io.github.nicolasgoyon.folkhold.core.sim.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.sim.village.BuildingRebuild.Choice;
import io.github.nicolasgoyon.folkhold.core.sim.village.BuildingRebuild.Entrance;
import io.github.nicolasgoyon.folkhold.core.sim.village.BuildingRebuild.Shape;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class BuildingRebuildTest {
    private static final Entrance DOOR = new Entrance(4, 1, 0, "north");
    private static final Optional<String> BAKER = Optional.of("folkhold_world:baker");
    private static final Shape BAKERY = new Shape("job_post", BAKER, 1, 2, 9, 9, 1, DOOR);

    @Test
    void sameUseAndSameFootprintFit() {
        assertTrue(BuildingRebuild.fits(BAKERY, BAKERY));
        assertTrue(BuildingRebuild.fits(BAKERY, new Shape("job_post", BAKER, 1, 3, 9, 9, 1, DOOR)));
    }

    @Test
    void anotherBuildingDoesNotFit() {
        List<Shape> others = List.of(
                new Shape("home", BAKER, 1, 2, 9, 9, 1, DOOR),
                new Shape("job_post", Optional.of("folkhold_world:miner"), 1, 2, 9, 9, 1, DOOR),
                new Shape("job_post", BAKER, 2, 4, 9, 9, 1, DOOR),
                new Shape("job_post", BAKER, 1, 1, 9, 9, 1, DOOR),
                new Shape("job_post", BAKER, 1, 2, 11, 9, 1, DOOR),
                new Shape("job_post", BAKER, 1, 2, 9, 7, 1, DOOR),
                new Shape("job_post", BAKER, 1, 2, 9, 9, 2, DOOR),
                new Shape("job_post", BAKER, 1, 2, 9, 9, 1, new Entrance(3, 1, 0, "north")),
                new Shape("job_post", BAKER, 1, 2, 9, 9, 1, new Entrance(4, 1, 0, "south")));
        for (Shape other : others) {
            assertFalse(BuildingRebuild.fits(BAKERY, other), other.toString());
        }
    }

    @Test
    void theSeedGivesTheChoice() {
        List<Choice<String>> choices = List.of(new Choice<>("a", 1), new Choice<>("b", 3));
        Map<String, Integer> counts = new HashMap<>();
        for (long seed = 0; seed < 4000; seed++) {
            Optional<String> picked = BuildingRebuild.pick(choices, seed);
            assertEquals(picked, BuildingRebuild.pick(choices, seed));
            counts.merge(picked.orElseThrow(), 1, Integer::sum);
        }
        assertEquals(1000, counts.get("a"), 150);
        assertEquals(3000, counts.get("b"), 150);
        assertTrue(BuildingRebuild.pick(List.of(), 1L).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> new Choice<>("a", 0));
    }

    @Test
    void theNextRebuildWaitsForTheDelay() {
        assertTrue(BuildingRebuild.isDue(BuildingRebuild.NEVER, 0L, 100L));
        assertFalse(BuildingRebuild.isDue(50L, 149L, 100L));
        assertTrue(BuildingRebuild.isDue(50L, 150L, 100L));
    }
}
