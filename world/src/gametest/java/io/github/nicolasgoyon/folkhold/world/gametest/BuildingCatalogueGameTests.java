package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingFiles;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the catalogue of the building files (see {@link BuildingCatalogue}).
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BuildingCatalogueGameTests {
    /** The pools of the buildings on the plots, as {@code tools/structures/village.py} names them. */
    private static final Set<String> BUILDING_POOLS = Set.of("houses", "homes", "bank", "jobs", "jobs_step2",
            "jobs_step3", "market", "cliff_houses", "fields", "mills");

    private BuildingCatalogueGameTests() {
    }

    /**
     * Each template of the building pools of the village (not the cave village and not the test pools) has a building
     * file: the template of its base variant or of one of its biome variants. The building file of a template in a
     * pool has this pool, with the weight of the pool.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "building_catalogue")
    public static void eachTemplateOfTheBuildingPoolsHasAFile(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Map<ResourceLocation, BuildingMeta> buildings = BuildingCatalogue.all();
        Set<ResourceLocation> covered = new HashSet<>();
        for (BuildingMeta meta : buildings.values()) {
            covered.add(meta.structure());
            covered.addAll(meta.variants().values());
        }
        List<String> missing = new ArrayList<>();
        int templates = 0;
        var pools = level.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL);
        for (ResourceKey<StructureTemplatePool> key : pools.registryKeySet()) {
            ResourceLocation id = key.location();
            String path = id.getPath();
            String name = path.substring(path.lastIndexOf('/') + 1);
            if (!id.getNamespace().equals(FolkholdWorld.MOD_ID) || !path.startsWith("village/")
                    || path.contains("/cave/") || path.startsWith("village/cave/") || path.contains("/test/")
                    || !BUILDING_POOLS.contains(name)) {
                continue;
            }
            for (StructurePoolElement element : pools.getOrThrow(key).getShuffledTemplates(RandomSource.create(0L))) {
                var template = VillageReference.templateOf(level, element);
                if (template.isEmpty()) {
                    continue;
                }
                templates++;
                if (!covered.contains(template.get())) {
                    missing.add(id + " -> " + template.get());
                }
            }
        }
        helper.assertTrue(templates > 1000, "Templates of the building pools: " + templates);
        helper.assertTrue(missing.isEmpty(), "Templates of the pools with no building file: " + missing);
        helper.succeed();
    }

    /**
     * The building files of the mod have no problem: each template exists with the size of the file, the door
     * connector is at the entrance, and the counts of the beds and the job signs match the templates.
     */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "building_catalogue")
    public static void buildingFilesOfTheModHaveNoProblem(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> problems = BuildingCatalogue.validate(level.getServer().getStructureManager()).stream()
                .filter(problem -> BuildingFiles.builtIn(problem.id())).map(BuildingCatalogue.Problem::line)
                .toList();
        helper.assertTrue(BuildingCatalogue.all().size() > 300, "Building files: " + BuildingCatalogue.all().size());
        helper.assertTrue(problems.isEmpty(), "Problems of the building files of the mod: " + problems);
        helper.succeed();
    }
}
