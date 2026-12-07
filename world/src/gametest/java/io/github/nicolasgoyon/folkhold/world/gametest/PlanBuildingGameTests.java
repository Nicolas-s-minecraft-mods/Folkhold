package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageBuildingTable;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the rows {@code plan} of the building table in the village plan (see
 * {@link VillageBuildingTable.PlanRow} and {@link PlanVersion#PLAN_BUILDINGS}): the chapel, the church, the tavern
 * and the market hall of the catalogue in the villages of the base variant.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PlanBuildingGameTests {
    /** The top level of the hamlet tier. */
    private static final int HAMLET_LEVEL = 4;
    /** The first level of the village tier. */
    private static final int VILLAGE_LEVEL = 5;
    /** The first level of the town tier. */
    private static final int TOWN_LEVEL = 9;
    /** The start chunk of the village is this number of chunks east of the test. */
    private static final int DISTANCE = 60;
    /** The start chunk of the placed town is this number of chunks east of the test. */
    private static final int PLACED_DISTANCE = 520;
    private static final String CHURCH = "church";
    private static final String TAVERN = "tavern";
    private static final String MARKET = "market";
    private static final String CATALOGUE = "catalogue/";

    private PlanBuildingGameTests() {
    }

    /** A hamlet gets no building of the rows of the plan: no church, no tavern and no market. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plan_buildings_hamlet")
    public static void hamletHasNoLargeBuilding(GameTestHelper helper) {
        FortifiedVillageStructure.Layout layout = layout(helper, DISTANCE, HAMLET_LEVEL);
        helper.assertTrue(layout.problems().isEmpty(), "Problems of the hamlet: " + layout.problems());
        Map<String, Integer> types = types(helper.getLevel(), layout);
        helper.assertTrue(types.getOrDefault(CHURCH, 0) == 0 && types.getOrDefault(TAVERN, 0) == 0
                && types.getOrDefault(MARKET, 0) == 0, "A hamlet has no church, no tavern and no market: " + types);
        helper.succeed();
    }

    /** A village of the level 5 gets one chapel, one tavern and the open market square, not a market hall. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plan_buildings_village")
    public static void villageHasAChapelATavernAndTheOpenMarket(GameTestHelper helper) {
        FortifiedVillageStructure.Layout layout = layout(helper, DISTANCE, VILLAGE_LEVEL);
        helper.assertTrue(layout.problems().isEmpty(), "Problems of the village: " + layout.problems());
        ServerLevel level = helper.getLevel();
        Map<String, Integer> types = types(level, layout);
        helper.assertTrue(types.getOrDefault(CHURCH, 0) == 1 && types.getOrDefault(TAVERN, 0) == 1,
                "A village has one chapel and one tavern: " + types);
        List<ResourceLocation> markets = ids(level, layout, MARKET);
        helper.assertTrue(markets.size() == 1 && !markets.get(0).getPath().startsWith(CATALOGUE),
                "A village has the open market square: " + markets);
        List<ResourceLocation> churches = ids(level, layout, CHURCH);
        helper.assertTrue(churches.stream().allMatch(id -> id.getPath().contains("/chapel_")),
                "The church of a village is a chapel: " + churches);
        helper.succeed();
    }

    /**
     * A town gets exactly one church, one tavern and one market hall of the catalogue, with no problem. The town of a
     * world of the plan version {@link PlanVersion#CATALOGUE} gets none of them: an old world keeps its villages.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plan_buildings_town")
    public static void townHasOneChurchATavernAndAMarketHall(GameTestHelper helper) {
        FortifiedVillageStructure.Layout layout = layout(helper, DISTANCE, TOWN_LEVEL);
        helper.assertTrue(layout.problems().isEmpty(), "Problems of the town: " + layout.problems());
        ServerLevel level = helper.getLevel();
        Map<String, Integer> types = types(level, layout);
        helper.assertTrue(types.getOrDefault(CHURCH, 0) == 1 && types.getOrDefault(TAVERN, 0) == 1,
                "A town has one church and one tavern: " + types);
        List<ResourceLocation> markets = ids(level, layout, MARKET);
        helper.assertTrue(markets.size() == 1 && markets.get(0).getPath().startsWith(CATALOGUE),
                "A town has one market hall: " + markets);

        FortifiedVillageStructure.Layout old = BuildingPlanGameTests.atVersion(PlanVersion.CATALOGUE,
                () -> layout(helper, DISTANCE, TOWN_LEVEL));
        Map<String, Integer> oldTypes = types(level, old);
        List<ResourceLocation> oldMarkets = ids(level, old, MARKET);
        helper.assertTrue(oldTypes.getOrDefault(CHURCH, 0) == 0 && oldTypes.getOrDefault(TAVERN, 0) == 0
                && oldMarkets.stream().noneMatch(id -> id.getPath().startsWith(CATALOGUE)),
                "A town of the plan version " + PlanVersion.CATALOGUE + " has no building of the plan rows: "
                        + oldTypes + " " + oldMarkets);
        helper.succeed();
    }

    /**
     * The core of a town placed with its pieces: the church, the tavern and the market hall are in the core, and a
     * walk from the heart, inside the first wall, gets to the front of each building of the core.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plan_buildings_reach")
    public static void townBuildingsAreReachableFromThePlaza(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure.Layout layout = layout(helper, PLACED_DISTANCE, TOWN_LEVEL);
        helper.assertTrue(layout.problems().isEmpty(), "Problems of the town: " + layout.problems());
        List<ResourceLocation> core = BuildingPlanGameTests.buildings(level, layout.village());
        Map<ResourceLocation, BuildingMeta> files = files();
        Map<String, Integer> types = new HashMap<>();
        core.stream().map(files::get).filter(meta -> meta != null)
                .forEach(meta -> types.merge(meta.type(), 1, Integer::sum));
        helper.assertTrue(types.getOrDefault(CHURCH, 0) == 1 && types.getOrDefault(TAVERN, 0) == 1
                && ids(level, layout, MARKET).stream().allMatch(id -> id.getPath().startsWith(CATALOGUE))
                && types.getOrDefault(MARKET, 0) == 1, "The core of the town has one church, one tavern and one"
                        + " market hall: " + types);
        VillageStreetGameTests.assertEachBuildingIsReachable(helper, structure(level), start(helper, PLACED_DISTANCE),
                layout, core.size());
        helper.succeed();
    }

    private static FortifiedVillageStructure structure(ServerLevel level) {
        return (FortifiedVillageStructure) level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                .getOrThrow(Settlements.VILLAGE_STRUCTURE);
    }

    private static ChunkPos start(GameTestHelper helper, int distance) {
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        return new ChunkPos((origin.getX() >> 4) + distance, origin.getZ() >> 4);
    }

    /** The layout of a village of the base variant on land, at a start level. */
    private static FortifiedVillageStructure.Layout layout(GameTestHelper helper, int distance, int startLevel) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure structure = structure(level);
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        Structure.GenerationContext context = new Structure.GenerationContext(level.registryAccess(), generator,
                generator.getBiomeSource(), level.getChunkSource().randomState(), level.getStructureManager(),
                level.getSeed(), start(helper, distance), level, biome -> true);
        FortifiedVillageStructure.Variant land = new FortifiedVillageStructure.Variant(HolderSet.direct(),
                structure.startPool(), structure.wall(), structure.homes(), Optional.empty());
        return structure.layout(context, land, false, startLevel).orElseThrow();
    }

    /** The building file of each template of the catalogue. */
    private static Map<ResourceLocation, BuildingMeta> files() {
        Map<ResourceLocation, BuildingMeta> files = new HashMap<>();
        BuildingCatalogue.all().values().forEach(meta -> {
            files.put(meta.structure(), meta);
            meta.variants().values().forEach(template -> files.put(template, meta));
        });
        return files;
    }

    /** The number of buildings of each catalogue type in a layout, the bands included. */
    private static Map<String, Integer> types(ServerLevel level, FortifiedVillageStructure.Layout layout) {
        Map<ResourceLocation, BuildingMeta> files = files();
        Map<String, Integer> types = new HashMap<>();
        BuildingPlanGameTests.buildings(level, layout.buildings()).stream().map(files::get)
                .filter(meta -> meta != null).forEach(meta -> types.merge(meta.type(), 1, Integer::sum));
        return types;
    }

    /** The ids of the buildings of a catalogue type in a layout, the bands included. */
    private static List<ResourceLocation> ids(ServerLevel level, FortifiedVillageStructure.Layout layout,
            String type) {
        Map<ResourceLocation, BuildingMeta> files = files();
        return BuildingPlanGameTests.buildings(level, layout.buildings()).stream().map(files::get)
                .filter(meta -> meta != null && meta.type().equals(type)).map(BuildingMeta::id).toList();
    }
}
