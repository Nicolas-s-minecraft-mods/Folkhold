package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.sim.level.Tier;
import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.VillageSizes;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillagePlanVersion;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the village plan with the buildings of the catalogue (see {@link PlanVersion#CATALOGUE}).
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BuildingPlanGameTests {
    /** The start chunk of the village is this number of chunks east of the test. */
    private static final int DISTANCE = 40;
    private static final ResourceLocation TEST_BUILDING = ResourceLocation.fromNamespaceAndPath("folkhold_test",
            "village_test_home");
    private static final ResourceLocation CLIFF_HOUSE = ResourceLocation.fromNamespaceAndPath(FolkholdWorld.MOD_ID,
            "village/cliff_house_2");

    private BuildingPlanGameTests() {
    }

    /**
     * A village of a plan version before {@link PlanVersion#CATALOGUE} does not read the catalogue: with an empty
     * catalogue, it has the same pieces.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "building_plan_old")
    public static void earlierPlanVersionDoesNotReadTheCatalogue(GameTestHelper helper) {
        Map<ResourceLocation, BuildingMeta> catalogue = BuildingCatalogue.all();
        helper.assertTrue(!catalogue.isEmpty(), "The catalogue must have buildings");
        List<String> withCatalogue = atVersion(PlanVersion.CATALOGUE - 1, () -> pieces(helper));
        List<String> withoutCatalogue;
        try {
            BuildingCatalogue.replaceAll(Map.of(), Map.of());
            withoutCatalogue = atVersion(PlanVersion.CATALOGUE - 1, () -> pieces(helper));
        } finally {
            BuildingCatalogue.replaceAll(catalogue, Map.of());
        }
        helper.assertTrue(withCatalogue.equals(withoutCatalogue), "An earlier plan version must not read the"
                + " catalogue: " + withCatalogue + " / " + withoutCatalogue);
        helper.succeed();
    }

    /**
     * A village of the version {@link PlanVersion#CATALOGUE} gets the same pieces for the same seed. It has as many
     * buildings as the village of the earlier version, and each building is a template of a building file.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "building_plan_same")
    public static void catalogueVillageHasABuildingOnEachPlot(GameTestHelper helper) {
        FortifiedVillageStructure.Layout earlier = atVersion(PlanVersion.CATALOGUE - 1, () -> layout(helper));
        FortifiedVillageStructure.Layout first = atVersion(PlanVersion.CATALOGUE, () -> layout(helper));
        FortifiedVillageStructure.Layout second = atVersion(PlanVersion.CATALOGUE, () -> layout(helper));
        ServerLevel level = helper.getLevel();
        helper.assertTrue(names(level, first.village()).equals(names(level, second.village())),
                "The same seed must give the same pieces");
        helper.assertTrue(first.built() == earlier.built() && first.free() == earlier.free(), "Plots with a"
                + " building: " + first.built() + " (earlier version " + earlier.built() + "), free plots: "
                + first.free() + " (earlier version " + earlier.free() + ")");
        Set<ResourceLocation> files = new HashSet<>();
        BuildingCatalogue.all().values().forEach(meta -> {
            files.add(meta.structure());
            files.addAll(meta.variants().values());
        });
        List<ResourceLocation> others = buildings(level, first.village()).stream()
                .filter(template -> !files.contains(template)).toList();
        helper.assertTrue(others.isEmpty(), "Buildings with no building file: " + others);
        helper.succeed();
    }

    /** A new building file with a large weight in the pool of the houses goes into a village of the catalogue. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "building_plan_new")
    public static void newBuildingFileGoesIntoTheVillage(GameTestHelper helper) {
        Map<ResourceLocation, BuildingMeta> catalogue = BuildingCatalogue.all();
        BuildingMeta cliff = catalogue.get(CLIFF_HOUSE);
        helper.assertTrue(cliff != null, "No building file " + CLIFF_HOUSE);
        Map<ResourceLocation, BuildingMeta> test = new LinkedHashMap<>(catalogue);
        test.put(TEST_BUILDING, new BuildingMeta(TEST_BUILDING, "home", Optional.empty(), 1, Map.of(),
                List.of("base"), cliff.structure(), Map.of(), cliff.width(), cliff.depth(), cliff.height(),
                cliff.entrance(), cliff.groundY(), Optional.empty(), List.of(), cliff.foundation(), cliff.sign(),
                cliff.beds(), cliff.workBlocks(), Map.of("houses", 1000), "test", "test", "CC0-1.0"));
        List<ResourceLocation> buildings;
        try {
            BuildingCatalogue.replaceAll(test, Map.of());
            buildings = atVersion(PlanVersion.CATALOGUE, () -> buildings(helper.getLevel(), layout(helper).village()));
        } finally {
            BuildingCatalogue.replaceAll(catalogue, Map.of());
        }
        long count = buildings.stream().filter(CLIFF_HOUSE::equals).count();
        helper.assertTrue(count >= 2, "The new building must be on the plots: " + count + " in " + buildings);
        helper.succeed();
    }

    static <T> T atVersion(int version, Supplier<T> supplier) {
        int current = VillagePlanVersion.current();
        try {
            VillagePlanVersion.set(version);
            return supplier.get();
        } finally {
            VillagePlanVersion.set(current);
        }
    }

    /** The layout of a village of the base variant on land, with the last level that has no ring district. */
    static FortifiedVillageStructure.Layout layout(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure structure = (FortifiedVillageStructure) level.registryAccess()
                .registryOrThrow(Registries.STRUCTURE).getOrThrow(Settlements.VILLAGE_STRUCTURE);
        Tier tier = LevelTables.get().tiers().stream()
                .filter(candidate -> VillageSizes.forLevel(candidate.maxLevel()).rings() == 0)
                .reduce((first, second) -> second).orElseThrow();
        FortifiedVillageStructure.Variant land = new FortifiedVillageStructure.Variant(HolderSet.direct(),
                structure.startPool(), structure.wall(), structure.homes(), Optional.empty());
        return structure.layout(context(helper), land, false, tier.maxLevel()).orElseThrow();
    }

    private static List<String> pieces(GameTestHelper helper) {
        return names(helper.getLevel(), layout(helper).village());
    }

    /** For each piece: its template, its rotation and its box. */
    private static List<String> names(ServerLevel level, List<? extends StructurePiece> pieces) {
        return pieces.stream().map(piece -> (piece instanceof PoolElementStructurePiece element
                ? VillageReference.templateOf(level, element.getElement()).map(ResourceLocation::toString).orElse("")
                : piece.getClass().getSimpleName()) + " " + piece.getRotation() + " " + piece.getBoundingBox())
                .toList();
    }

    /** The templates of the rigid pieces that are not the plaza: the buildings on the plots. */
    static List<ResourceLocation> buildings(ServerLevel level, List<PoolElementStructurePiece> pieces) {
        return pieces.stream().skip(1)
                .filter(piece -> piece.getElement().getProjection() == StructureTemplatePool.Projection.RIGID)
                .flatMap(piece -> VillageReference.templateOf(level, piece.getElement()).stream()).toList();
    }

    private static Structure.GenerationContext context(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        ChunkPos start = new ChunkPos((origin.getX() >> 4) + DISTANCE, origin.getZ() >> 4);
        return new Structure.GenerationContext(level.registryAccess(), generator, generator.getBiomeSource(),
                level.getChunkSource().randomState(), level.getStructureManager(), level.getSeed(), start, level,
                biome -> true);
    }
}
