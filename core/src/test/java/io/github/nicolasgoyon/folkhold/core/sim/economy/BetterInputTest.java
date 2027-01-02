package io.github.nicolasgoyon.folkhold.core.sim.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

/** The better item of an input (see {@link Recipe.Better}): the baker takes flour first, and wheat with no flour. */
class BetterInputTest {
    private static final Job BAKER = new Job("baker", new Recipe(
            List.of(new Recipe.Input("wheat", 12, 1.0, Optional.of(new Recipe.Better("flour", 8)))),
            List.of(new Recipe.Output("bread", 4, 1.0))), 1, 1, List.of());

    private static EconomyState village(int wheat, int flour) {
        EconomyState state = new EconomyState();
        state.setPopulation(10);
        state.stock().add("wheat", wheat, 100);
        state.stock().add("flour", flour, 100);
        return state;
    }

    private static CycleReport run(EconomyState state) {
        return Economy.runCycle(state, List.of(BAKER), 10, 100, EconomySettings.DEFAULT,
                new SplittableRandom(1));
    }

    @Test
    void theJobTakesTheBetterItemFirst() {
        CycleReport report = run(village(20, 10));
        assertEquals(Map.of("flour", 8), report.consumed());
        assertEquals(Map.of("bread", 4), report.produced());
    }

    @Test
    void theJobTakesTheInputWithTooFewOfTheBetterItem() {
        CycleReport report = run(village(20, 7));
        assertEquals(Map.of("wheat", 12), report.consumed());
        assertEquals(Map.of("bread", 4), report.produced());
    }

    /** The need of the job is its input, not the better item: a village with no mill asks for wheat. */
    @Test
    void theNeedIsTheInput() {
        CycleReport report = run(village(3, 3));
        assertEquals(List.of("wheat"), report.needs());
        assertEquals(Map.of(), report.produced());
    }

    @Test
    void aBetterItemNeedsACount() {
        assertThrows(IllegalArgumentException.class, () -> new Recipe.Better("flour", 0));
    }
}
