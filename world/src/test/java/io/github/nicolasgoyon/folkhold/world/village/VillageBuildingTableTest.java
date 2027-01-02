package io.github.nicolasgoyon.folkhold.world.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
import io.github.nicolasgoyon.folkhold.core.sim.level.TierGate;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillageBuildings;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillageBuildings.Requirement;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class VillageBuildingTableTest {
    /**
     * The data file of the mod gives a storehouse from the level 3, a barracks from the level 9 and one market from the
     * level 5. Each kind is a kind
     * of building sign, with a piece in the base variant of the village. The forge is the building of the blacksmith,
     * not a building of a level.
     */
    @Test
    void dataFileHasTheBuildingsOfTheLevels() throws IOException {
        try (InputStream stream = VillageBuildingTableTest.class.getResourceAsStream(
                "/data/folkhold_world/folkhold/village_buildings.json");
                Reader reader = new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8)) {
            List<Requirement> requirements = VillageBuildingTable.parse(
                    JsonParser.parseReader(reader).getAsJsonObject());

            assertEquals(new Requirement("storehouse", 3), requirements.get(0));
            assertEquals(new Requirement("barracks", 9), requirements.get(1));
            assertEquals(1, requirements.stream()
                    .filter(requirement -> requirement.equals(new Requirement(VillageBuildings.MARKET, 5))).count(),
                    "One market from the level 5: " + requirements);
            assertTrue(requirements.stream().noneMatch(requirement -> requirement.kind().equals("forge")),
                    "The forge is a job building: " + requirements);
            List<String> kinds = Arrays.stream(BuildingSignKind.values()).map(BuildingSignKind::serializedName)
                    .toList();
            for (Requirement requirement : requirements) {
                assertTrue(kinds.contains(requirement.kind()), "Not a kind of building sign: " + requirement);
                String piece = requirement.kind().equals(VillageBuildings.MARKET) ? "market"
                        : "house_" + requirement.kind();
                assertTrue(VillageBuildingTableTest.class.getResource("/data/folkhold_world/structure/village/"
                        + piece + ".nbt") != null, "No piece for " + requirement);
            }
        }
    }

    /**
     * The data file of the mod gives the land outside the palisade: a field from the level 5, a mill from the level 9.
     * Each kind has a piece in the base variant of the village.
     */
    @Test
    void dataFileHasTheLandOfTheLevels() throws IOException {
        try (InputStream stream = VillageBuildingTableTest.class.getResourceAsStream(
                "/data/folkhold_world/folkhold/village_buildings.json");
                Reader reader = new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8)) {
            List<Requirement> land = VillageBuildingTable.parseLand(JsonParser.parseReader(reader).getAsJsonObject());

            assertEquals(new Requirement(VillageLand.FIELD, 5), land.get(0));
            assertEquals(new Requirement(VillageLand.MILL, 9), land.get(1));
            for (Requirement requirement : land) {
                String piece = requirement.kind().equals(VillageLand.FIELD) ? "field_small" : requirement.kind();
                assertTrue(VillageBuildingTableTest.class.getResource("/data/folkhold_world/structure/village/"
                        + piece + ".nbt") != null, "No piece for " + requirement);
            }
        }
    }

    /** A file with no land gives no land requirement. */
    @Test
    void fileWithNoLandGivesNoLand() {
        assertEquals(List.of(), VillageBuildingTable.parseLand(JsonParser.parseString("{\"buildings\": []}")
                .getAsJsonObject()));
    }

    /**
     * The data file of the mod gives the buildings of the next tier: a market and a storehouse to become a village, a
     * barracks to become a town, and 2 storehouses to become a city. Each kind is a kind of building sign.
     */
    @Test
    void dataFileHasTheBuildingsOfTheNextTier() throws IOException {
        try (InputStream stream = VillageBuildingTableTest.class.getResourceAsStream(
                "/data/folkhold_world/folkhold/village_buildings.json");
                Reader reader = new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8)) {
            List<TierGate.Gate> gates = VillageBuildingTable.parseGates(
                    JsonParser.parseReader(reader).getAsJsonObject());

            assertEquals(List.of(new TierGate.Gate("hamlet", List.of(VillageBuildings.MARKET, "storehouse")),
                    new TierGate.Gate("village", List.of("barracks")),
                    new TierGate.Gate("town", List.of("storehouse", "storehouse"))), gates);
            List<String> kinds = Arrays.stream(BuildingSignKind.values()).map(BuildingSignKind::serializedName)
                    .toList();
            gates.forEach(gate -> gate.kinds().forEach(kind -> assertTrue(kinds.contains(kind),
                    "Not a kind of building sign: " + kind)));
        }
    }

    /** A file with no next tier gives no gate. */
    @Test
    void fileWithNoNextTierGivesNoGate() {
        assertEquals(List.of(), VillageBuildingTable.parseGates(JsonParser.parseString("{\"buildings\": []}")
                .getAsJsonObject()));
    }
    /**
     * The data file of the mod gives the rows of the village plan: a chapel, a tavern and a farmhouse from the level 5.
     * A church, a tavern, a market hall, a windmill and a townhouse from the level 9. A second townhouse and a manor
     * from the level 13, and a second manor from the level 17. The large stables from the level 9, on the edge plot L
     * deep.
     * Each building of a row has a building file in the mod.
     */
    @Test
    void dataFileHasThePlanRows() throws IOException {
        try (InputStream stream = VillageBuildingTableTest.class.getResourceAsStream(
                "/data/folkhold_world/folkhold/village_buildings.json");
                Reader reader = new InputStreamReader(Objects.requireNonNull(stream), StandardCharsets.UTF_8)) {
            List<VillageBuildingTable.PlanRow> rows = VillageBuildingTable.parsePlan(
                    JsonParser.parseReader(reader).getAsJsonObject());

            assertEquals(List.of("storehouse"), kinds(rows, 4), "A hamlet gets only the smokehouse of the coast");
            assertEquals(List.of("church", "tavern", "fish_market", "storehouse", "farmhouse"), kinds(rows, 5));
            assertEquals(List.of("church", "tavern", VillageBuildings.MARKET, "watermill", "windmill", "fish_market",
                    "storehouse", "farmhouse", "townhouse", "stables"),
                    kinds(rows, 9));
            assertEquals(List.of("church", "tavern", VillageBuildings.MARKET, "town_hall", "watermill", "windmill",
                    "fish_market",
                    "storehouse", "farmhouse", "townhouse", "townhouse_2", "manor", "stables"), kinds(rows, 13));
            assertEquals(List.of("church", "tavern", VillageBuildings.MARKET, "town_hall", "watermill", "windmill",
                    "fish_market",
                    "storehouse", "farmhouse", "townhouse", "townhouse_2", "manor", "manor_2",
                    "stables"), kinds(rows, 20));
            assertEquals("plot_l_deep_edge", rows.stream().filter(row -> row.kind().equals("stables")).findFirst()
                    .orElseThrow().plot());
            for (VillageBuildingTable.PlanRow row : rows) {
                row.buildings().stream().flatMap(List::stream).forEach(id -> assertTrue(
                        VillageBuildingTableTest.class.getResource("/data/" + id.getNamespace()
                                + "/folkhold/buildings/" + id.getPath() + ".json") != null,
                        "No building file " + id + " for the row " + row.kind()));
            }
        }
    }

    /**
     * A row reads its levels and its groups of ids. A row with no maximum level has all the levels from its minimum.
     */
    @Test
    void planRowReadsItsLevelsAndGroups() {
        List<VillageBuildingTable.PlanRow> rows = VillageBuildingTable.parsePlan(JsonParser.parseString(
                "{\"plan\": [{\"kind\": \"church\", \"min_level\": 5, \"max_level\": 8, \"buildings\": [\"a:b\","
                        + " [\"a:c\", \"a:d\"]]}, {\"kind\": \"tavern\", \"min_level\": 9, \"buildings\": []}]}")
                .getAsJsonObject());

        assertEquals(2, rows.size());
        assertEquals(List.of(List.of(Identifier.parse("a:b")),
                List.of(Identifier.parse("a:c"), Identifier.parse("a:d"))), rows.get(0).buildings());
        assertTrue(rows.get(0).applies(5) && rows.get(0).applies(8) && !rows.get(0).applies(9));
        assertTrue(rows.get(1).applies(20) && !rows.get(1).applies(8));
    }

    /** A row reads its plot class. A row with no plot class has an empty plot. */
    @Test
    void planRowReadsItsPlotClass() {
        List<VillageBuildingTable.PlanRow> rows = VillageBuildingTable.parsePlan(JsonParser.parseString(
                "{\"plan\": [{\"kind\": \"stables\", \"min_level\": 9, \"plot\": \"plot_l_deep_edge\","
                        + " \"buildings\": [\"a:b\"]}, {\"kind\": \"tavern\", \"min_level\": 9,"
                        + " \"buildings\": []}]}").getAsJsonObject());

        assertEquals("plot_l_deep_edge", rows.get(0).plot());
        assertTrue(rows.get(0).hasPlot());
        assertEquals("", rows.get(1).plot());
        assertTrue(!rows.get(1).hasPlot());
    }

    /** A file with no plan gives no row. */
    @Test
    void fileWithNoPlanGivesNoRow() {
        assertEquals(List.of(), VillageBuildingTable.parsePlan(JsonParser.parseString("{\"buildings\": []}")
                .getAsJsonObject()));
    }

    private static List<String> kinds(List<VillageBuildingTable.PlanRow> rows, int level) {
        return rows.stream().filter(row -> row.applies(level)).map(VillageBuildingTable.PlanRow::kind).distinct()
                .toList();
    }
}
