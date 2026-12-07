package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingFiles;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the village buildings of the catalogue with no job (folder {@code catalogue/} of the building files, see {@code tools/structures/village.py}). Each test reads the
 * template of the base variant and of each biome variant of each file of the type.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CatalogueVillageBuildingGameTests {
    /** The start of the ids of the catalogue buildings of the mod. */
    private static final String CATALOGUE = "catalogue/";

    private CatalogueVillageBuildingGameTests() {
    }

    /** Each church has a bell, a door and no bed: a church gives no home places. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "catalogue_village_buildings")
    public static void churchesHaveABellAndNoBed(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        int checked = check(helper, "church", (id, template) -> {
            if (count(template, block -> block == Blocks.BELL) == 0) {
                problems.add(id + " has no bell");
            }
            if (count(template, block -> block.defaultBlockState().is(BlockTags.BEDS)) > 0) {
                problems.add(id + " has a bed");
            }
            if (count(template, block -> block.defaultBlockState().is(BlockTags.WOODEN_DOORS)) == 0) {
                problems.add(id + " has no door");
            }
        });
        helper.assertTrue(checked >= 3, "Church templates: " + checked);
        helper.assertTrue(problems.isEmpty(), "Problems of the churches: " + problems);
        helper.succeed();
    }

    /**
     * Each tavern has a hanging sign, 3 barrels or more and no bed: the guest rooms have straw pallets, and a tavern
     * gives no home places.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "catalogue_village_buildings")
    public static void tavernsHaveASignBarrelsAndNoBed(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        int checked = check(helper, "tavern", (id, template) -> {
            if (count(template, block -> block.defaultBlockState().is(BlockTags.WALL_HANGING_SIGNS)) == 0) {
                problems.add(id + " has no hanging sign");
            }
            if (count(template, block -> block == Blocks.BARREL) < 3) {
                problems.add(id + " has less than 3 barrels");
            }
            if (count(template, block -> block.defaultBlockState().is(BlockTags.BEDS)) > 0) {
                problems.add(id + " has a bed");
            }
        });
        helper.assertTrue(checked >= 3, "Tavern templates: " + checked);
        helper.assertTrue(problems.isEmpty(), "Problems of the taverns: " + problems);
        helper.succeed();
    }

    /** A check of one template. */
    private interface TemplateCheck {
        void check(ResourceLocation id, StructureTemplate template);
    }

    /** The building files of the mod of a type in the folder of the catalogue. */
    private static List<BuildingMeta> files(String type) {
        return BuildingCatalogue.all().values().stream()
                .filter(meta -> BuildingFiles.builtIn(meta.id()) && meta.id().getPath().startsWith(CATALOGUE)
                        && meta.type().equals(type))
                .toList();
    }

    /**
     * Runs a check on the template of the base variant and of each biome variant of each file of a type.
     *
     * @return the number of templates of the check
     */
    private static int check(GameTestHelper helper, String type, TemplateCheck check) {
        StructureTemplateManager templates = helper.getLevel().getStructureManager();
        int checked = 0;
        for (BuildingMeta meta : files(type)) {
            List<ResourceLocation> ids = new ArrayList<>();
            ids.add(meta.structure());
            ids.addAll(meta.variants().values());
            for (ResourceLocation id : ids) {
                Optional<StructureTemplate> template = templates.get(id);
                helper.assertTrue(template.isPresent(), "No template " + id);
                check.check(id, template.orElseThrow());
                checked++;
            }
        }
        return checked;
    }

    /** The number of blocks of a template that match a test. */
    private static int count(StructureTemplate template, Predicate<Block> test) {
        int count = 0;
        StructurePlaceSettings settings = new StructurePlaceSettings();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (test.test(block)) {
                count += template.filterBlocks(BlockPos.ZERO, settings, block).size();
            }
        }
        return count;
    }
}
