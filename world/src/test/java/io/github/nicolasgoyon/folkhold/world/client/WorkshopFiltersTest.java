package io.github.nicolasgoyon.folkhold.world.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.world.client.WorkshopFilters.State;
import io.github.nicolasgoyon.folkhold.world.network.WorkshopEntry;
import io.github.nicolasgoyon.folkhold.world.workshop.Definition;
import io.github.nicolasgoyon.folkhold.world.workshop.PlotStatus.Warning;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class WorkshopFiltersTest {
    private static final String NAMES = "valeholm/job_baker_step2 Baker Valeholm";

    private static WorkshopEntry bakery(boolean created, boolean changed, List<Warning> warnings) {
        Definition definition = new Definition(Identifier.parse("folkhold_world:village/valeholm/job_baker_step2"),
                Definition.JOB_POST, Optional.of("folkhold_world:baker"), 2, List.of("valeholm"), Optional.empty(),
                Map.of(), true,
                "nicolas-goyon", Definition.SOURCE, "CC-BY-4.0");
        return new WorkshopEntry(0, definition, created, changed, Optional.empty(), OptionalInt.empty(), warnings);
    }

    private static boolean accepts(WorkshopFilters filters) {
        return filters.accepts(bakery(false, false, List.of()), NAMES, "");
    }

    @Test
    void eachFilterComparesItsValue() {
        assertTrue(accepts(WorkshopFilters.NONE));
        assertTrue(accepts(WorkshopFilters.NONE.withCulture("valeholm")));
        assertFalse(accepts(WorkshopFilters.NONE.withCulture("sunreach")));
        assertTrue(accepts(WorkshopFilters.NONE.withType(Definition.JOB_POST)));
        assertFalse(accepts(WorkshopFilters.NONE.withType("home")));
        assertTrue(accepts(WorkshopFilters.NONE.withJob("folkhold_world:baker")));
        assertFalse(accepts(WorkshopFilters.NONE.withJob("folkhold_world:mason")));
        assertTrue(accepts(WorkshopFilters.NONE.withTier(2)));
        assertFalse(accepts(WorkshopFilters.NONE.withTier(1)));
    }

    @Test
    void cultureFilterFindsAStyleAndACulture() {
        Definition market = new Definition(Identifier.parse("folkhold_world:market"), "market", Optional.empty(), 1,
                List.of("maritime"), Optional.of("sunreach"), Map.of(), true, "", "", "");
        WorkshopEntry entry = new WorkshopEntry(0, market, false, false, Optional.empty(), OptionalInt.empty(),
                List.of());
        assertTrue(WorkshopFilters.NONE.withCulture("maritime").accepts(entry, "", ""));
        assertTrue(WorkshopFilters.NONE.withCulture("sunreach").accepts(entry, "", ""));
        assertFalse(WorkshopFilters.NONE.withCulture("valeholm").accepts(entry, "", ""));
    }

    @Test
    void filtersApplyTogether() {
        WorkshopFilters bakers = WorkshopFilters.NONE.withJob("folkhold_world:baker");
        assertTrue(accepts(bakers.withCulture("valeholm").withTier(2)));
        assertFalse(accepts(bakers.withCulture("valeholm").withTier(3)));
    }

    @Test
    void eachWordOfTheTextMustBeInTheNames() {
        WorkshopEntry entry = bakery(false, false, List.of());
        assertTrue(WorkshopFilters.NONE.accepts(entry, NAMES, " BAKER valeholm "));
        assertFalse(WorkshopFilters.NONE.accepts(entry, NAMES, "baker sunreach"));
    }

    @Test
    void stateFilterUsesTheStateOfThePlot() {
        WorkshopEntry same = bakery(false, false, List.of());
        WorkshopEntry changed = bakery(false, true, List.of(Warning.LARGER));
        WorkshopEntry created = bakery(true, true, List.of());
        assertFalse(WorkshopFilters.NONE.withState(State.CHANGED).accepts(same, NAMES, ""));
        assertTrue(WorkshopFilters.NONE.withState(State.CHANGED).accepts(changed, NAMES, ""));
        assertFalse(WorkshopFilters.NONE.withState(State.NEW).accepts(changed, NAMES, ""));
        assertTrue(WorkshopFilters.NONE.withState(State.NEW).accepts(created, NAMES, ""));
        assertFalse(WorkshopFilters.NONE.withState(State.WARNINGS).accepts(created, NAMES, ""));
        assertTrue(WorkshopFilters.NONE.withState(State.WARNINGS).accepts(changed, NAMES, ""));
    }
}
