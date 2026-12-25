package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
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
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * In-game tests of the job buildings, the granaries and the barracks of the catalogue (folder {@code catalogue/} of
 * the building files, see {@code tools/structures/village.py}). Each job building is the house-workshop of its job: 2
 * beds, one job sign and the blocks of the signature of its type. Each test reads the template of the base variant and
 * of each biome variant of each file of the job or the type.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class CatalogueJobBuildingGameTests {
    /** The start of the ids of the catalogue buildings of the mod. */
    private static final String CATALOGUE = "catalogue/";
    /** The beds of a house-workshop. */
    private static final int HOME_BEDS = 2;
    /** The templates of a job type: 3 forms, each with the base variant and 5 biome variants. */
    private static final int FORM_TEMPLATES = 3 * 6;

    private CatalogueJobBuildingGameTests() {
    }

    /** A block that a job building must have, and its least number. */
    private record Need(String what, Predicate<Block> test, int least) {
    }

    /**
     * Each bakery has a smoker (the oven), a lit campfire (the smoke of the oven chimney or the fire in the oven), a
     * kneading table (a crafting table) and a barrel of flour.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "catalogue_job_buildings")
    public static void bakeriesHaveAnOvenWithSmokeAndTwoBeds(GameTestHelper helper) {
        checkJob(helper, "baker", List.of(new Need("smoker", block -> block == Blocks.SMOKER, 1),
                new Need("campfire", block -> block == Blocks.CAMPFIRE, 1),
                new Need("crafting table", block -> block == Blocks.CRAFTING_TABLE, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
    }

    /**
     * Each butchery has meat at the street (hams: ripe cocoa pods on a meat rail of stripped jungle logs), ice of the
     * cold cellar (packed ice), a smoker and a lit campfire (the smoke of the smoker chimney).
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "catalogue_job_buildings")
    public static void butcheriesHaveMeatIceAndASmoker(GameTestHelper helper) {
        checkJob(helper, "butcher", List.of(new Need("ham", block -> block == Blocks.COCOA, 4),
                new Need("meat rail", block -> block == Blocks.STRIPPED_JUNGLE_LOG, 1),
                new Need("packed ice", block -> block == Blocks.PACKED_ICE, 1),
                new Need("smoker", block -> block == Blocks.SMOKER, 1),
                new Need("campfire", block -> block == Blocks.CAMPFIRE, 1)));
    }

    /**
     * Each carpenter shop has a saw (a stonecutter), logs in a stack, a crafting table and a barrel.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "catalogue_job_buildings")
    public static void carpenterShopsHaveASawAndLogs(GameTestHelper helper) {
        checkJob(helper, "carpenter", List.of(new Need("stonecutter", block -> block == Blocks.STONECUTTER, 1),
                new Need("logs", block -> block.defaultBlockState().is(BlockTags.LOGS), 6),
                new Need("crafting table", block -> block == Blocks.CRAFTING_TABLE, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
    }

    /**
     * Each mason yard has a crane (a chain with a block under it), a stonecutter, cut blocks and a crafting table.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "catalogue_job_buildings")
    public static void masonYardsHaveACraneAndCutBlocks(GameTestHelper helper) {
        checkJob(helper, "mason", List.of(new Need("chain", block -> block == Blocks.IRON_CHAIN, 2),
                new Need("stonecutter", block -> block == Blocks.STONECUTTER, 1),
                new Need("cut blocks", block -> block == Blocks.STONE_BRICKS || block == Blocks.CUT_SANDSTONE
                        || block == Blocks.MUD_BRICKS, 3),
                new Need("crafting table", block -> block == Blocks.CRAFTING_TABLE, 1)));
    }

    /**
     * Each fisher hut has nets (cobwebs), a boat (spruce or birch stairs), barrels of fish and a smoker.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "catalogue_job_buildings")
    public static void fisherHutsHaveNetsABoatAndBarrels(GameTestHelper helper) {
        checkJob(helper, "fisher", List.of(new Need("net", block -> block == Blocks.COBWEB, 2),
                new Need("boat", block -> block.defaultBlockState().is(BlockTags.WOODEN_STAIRS), 4),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
    }

    /**
     * Each apiary has 6 hives or more (beehives or bee nests), flowers and a barrel of honey.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "catalogue_job_buildings")
    public static void apiariesHaveRowsOfHivesAndFlowers(GameTestHelper helper) {
        checkJob(helper, "beekeeper", List.of(new Need("hive", block -> block == Blocks.BEEHIVE || block == Blocks.BEE_NEST, 6),
                new Need("flower", block -> block.defaultBlockState().is(BlockTags.SMALL_FLOWERS)
                        || block.defaultBlockState().is(BlockTags.FLOWER_POTS), 4),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
    }

    /**
     * Each granary (a catalogue building of the type {@code storehouse}) has the storehouse sign, a hoist (a chain),
     * 3 barrels or more and no bed.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "catalogue_job_buildings")
    public static void granariesHaveAHoistBarrelsAndNoBed(GameTestHelper helper) {
        Block sign = ModBlocks.buildingSign(BuildingSignKind.STOREHOUSE);
        checkType(helper, "storehouse", 3 * 6, 0, List.of(new Need("storehouse sign", block -> block == sign, 1),
                new Need("chain", block -> block == Blocks.IRON_CHAIN, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 3)));
    }

    /**
     * Each barracks of the catalogue has the barracks sign, 4 beds, training dummies (a carved pumpkin on hay), a
     * target and a banner.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "catalogue_job_buildings")
    public static void barracksHaveADrillYardAndFourBeds(GameTestHelper helper) {
        Block sign = ModBlocks.buildingSign(BuildingSignKind.BARRACKS);
        checkType(helper, "barracks", 2 * 6, 4, List.of(new Need("barracks sign", block -> block == sign, 1),
                new Need("dummy", block -> block == Blocks.CARVED_PUMPKIN, 2),
                new Need("target", block -> block == Blocks.TARGET, 1),
                new Need("banner", block -> block.defaultBlockState().is(BlockTags.BANNERS), 1)));
    }

    /**
     * Checks the templates of the catalogue buildings of a job: 2 beds, one job sign and the needs. Then the test
     * succeeds.
     */
    private static void checkJob(GameTestHelper helper, String job, List<Need> needs) {
        Block jobSign = ModBlocks.JOB_SIGN.get();
        List<String> problems = new ArrayList<>();
        int checked = check(helper, job, (id, template) -> {
            int beds = count(template, block -> block.defaultBlockState().is(BlockTags.BEDS)) / 2;
            if (beds != HOME_BEDS) {
                problems.add(id + " has " + beds + " beds");
            }
            if (count(template, block -> block == jobSign) != 1) {
                problems.add(id + " has no job sign, or more than one");
            }
            for (Need need : needs) {
                int found = count(template, need.test());
                if (found < need.least()) {
                    problems.add(id + " has " + found + " " + need.what() + ", expected " + need.least());
                }
            }
        });
        helper.assertTrue(checked >= FORM_TEMPLATES, "Templates of the job " + job + ": " + checked);
        helper.assertTrue(problems.isEmpty(), "Problems of the buildings of the job " + job + ": " + problems);
        helper.succeed();
    }

    /**
     * Checks the templates of the catalogue buildings of a type with no job: the number of beds and the needs. Then
     * the test succeeds. {@link FishingPortGameTests} checks the buildings of the fishing ports.
     */
    private static void checkType(GameTestHelper helper, String type, int leastTemplates, int beds, List<Need> needs) {
        List<String> problems = new ArrayList<>();
        int checked = 0;
        StructureTemplateManager templates = helper.getLevel().getStructureManager();
        for (BuildingMeta meta : BuildingCatalogue.all().values()) {
            if (!BuildingFiles.builtIn(meta.id()) || !meta.id().getPath().startsWith(CATALOGUE)
                    || FishingPortGameTests.isFishingPort(meta.id().getPath())
                    || !meta.type().equals(type)) {
                continue;
            }
            List<Identifier> ids = new ArrayList<>();
            ids.add(meta.structure());
            ids.addAll(meta.variants().values());
            for (Identifier id : ids) {
                Optional<StructureTemplate> template = templates.get(id);
                helper.assertTrue(template.isPresent(), "No template " + id);
                int found = count(template.orElseThrow(), block -> block.defaultBlockState().is(BlockTags.BEDS)) / 2;
                if (found != beds) {
                    problems.add(id + " has " + found + " beds, expected " + beds);
                }
                for (Need need : needs) {
                    int count = count(template.orElseThrow(), need.test());
                    if (count < need.least()) {
                        problems.add(id + " has " + count + " " + need.what() + ", expected " + need.least());
                    }
                }
                checked++;
            }
        }
        helper.assertTrue(checked >= leastTemplates, "Templates of the type " + type + ": " + checked);
        helper.assertTrue(problems.isEmpty(), "Problems of the buildings of the type " + type + ": " + problems);
        helper.succeed();
    }

    /** A check of one template. */
    private interface TemplateCheck {
        void check(Identifier id, StructureTemplate template);
    }

    /**
     * Runs a check on the template of the base variant and of each biome variant of each catalogue file of a job.
     *
     * @return the number of templates of the check
     */
    private static int check(GameTestHelper helper, String job, TemplateCheck check) {
        String jobId = FolkholdWorld.MOD_ID + ":" + job;
        StructureTemplateManager templates = helper.getLevel().getStructureManager();
        int checked = 0;
        for (BuildingMeta meta : BuildingCatalogue.all().values()) {
            if (!BuildingFiles.builtIn(meta.id()) || !meta.id().getPath().startsWith(CATALOGUE)
                    || FishingPortGameTests.isFishingPort(meta.id().getPath())
                    || !meta.job().equals(Optional.of(jobId))) {
                continue;
            }
            List<Identifier> ids = new ArrayList<>();
            ids.add(meta.structure());
            ids.addAll(meta.variants().values());
            for (Identifier id : ids) {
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
