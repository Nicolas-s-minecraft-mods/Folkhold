package io.github.nicolasgoyon.folkhold.world.workshop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class DefinitionTest {
    private static Definition definition(String type, Optional<String> job, int tier) {
        return new Definition(Identifier.parse("folkhold_world:workshop/bakery"), type, job, tier,
                List.of("base", "valeholm"), Optional.of("sunreach"), Map.of("jobs", 2), true, "Jane",
                "https://example.org/bakery", "CC0-1.0");
    }

    @Test
    void saveKeepsEachValue() {
        Definition bakery = definition(Definition.JOB_POST, Optional.of("folkhold_world:baker"), 2);
        assertEquals(bakery, Definition.load(bakery.save()));
        Definition market = definition("market", Optional.empty(), 1);
        assertEquals(market, Definition.load(market.save()));
    }

    @Test
    void onlyAJobPostHasAJob() {
        assertThrows(IllegalArgumentException.class, () -> definition(Definition.JOB_POST, Optional.empty(), 1));
        assertThrows(IllegalArgumentException.class,
                () -> definition("market", Optional.of("folkhold_world:baker"), 1));
    }

    @Test
    void typeAndTierMustExist() {
        assertThrows(IllegalArgumentException.class, () -> definition("spaceship", Optional.empty(), 1));
        assertThrows(IllegalArgumentException.class, () -> definition("market", Optional.empty(), 0));
        assertThrows(IllegalArgumentException.class,
                () -> definition("market", Optional.empty(), Definition.MAX_TIER + 1));
    }

    @Test
    void newBuildingGetsTheListOfItsTypeAndItsTier() {
        assertEquals(Map.of("jobs", 1), Definition.defaultPools(Definition.JOB_POST, 1));
        assertEquals(Map.of("jobs_step2", 1), Definition.defaultPools(Definition.JOB_POST, 2));
        assertEquals(Map.of("market", 1), Definition.defaultPools("market", 1));
    }
}
