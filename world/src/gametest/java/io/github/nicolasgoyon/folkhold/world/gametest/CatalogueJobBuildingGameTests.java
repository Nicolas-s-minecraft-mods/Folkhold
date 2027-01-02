package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingFiles;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import io.github.nicolasgoyon.folkhold.world.village.building.JobSigns;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * In-game tests of the job buildings, the granaries and the barracks of the catalogue (folder {@code catalogue/} of
 * the building files, see {@code tools/structures/village.py}). Each job building is the house-workshop of its job: 2
 * beds and one job sign for each tier, and the blocks of the signature of its type. Each test reads the template of the
 * base variant and of each biome variant of each file of the job or the type.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class CatalogueJobBuildingGameTests {
    /** The start of the ids of the catalogue buildings of the mod. */
    private static final String CATALOGUE = "catalogue/";
    /** The beds of each storey of a house-workshop. */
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
        checkJob(helper, "beekeeper",
                List.of(new Need("hive", block -> block == Blocks.BEEHIVE || block == Blocks.BEE_NEST, 6),
                new Need("flower", block -> block.defaultBlockState().is(BlockTags.SMALL_FLOWERS)
                        || block.defaultBlockState().is(BlockTags.FLOWER_POTS), 4),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
    }

    /**
     * Each woodcutter lodge has a grindstone, a potted sapling, a barrel or a chest, and many logs of the wood of its
     * job in each biome variant.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void woodcutterLodgesHaveTheLogsOfTheirWood(GameTestHelper helper) {
        Map<String, TagKey<Block>> woods = Map.of("lumberjack", BlockTags.OAK_LOGS, "lumberjack_acacia",
                BlockTags.ACACIA_LOGS, "lumberjack_birch", BlockTags.BIRCH_LOGS, "lumberjack_cherry",
                BlockTags.CHERRY_LOGS, "lumberjack_dark_oak", BlockTags.DARK_OAK_LOGS, "lumberjack_jungle",
                BlockTags.JUNGLE_LOGS, "lumberjack_mangrove", BlockTags.MANGROVE_LOGS, "lumberjack_spruce",
                BlockTags.SPRUCE_LOGS);
        woods.forEach((job, logs) -> assertJob(helper, job, List.of(
                new Need("logs of the job", block -> block.defaultBlockState().is(logs), 30),
                new Need("grindstone", block -> block == Blocks.GRINDSTONE, 1),
                new Need("potted sapling", block -> block.defaultBlockState().is(BlockTags.FLOWER_POTS), 1),
                new Need("barrel or chest", block -> block == Blocks.BARREL || block == Blocks.CHEST, 1))));
        helper.succeed();
    }

    /**
     * Each sawmill has a saw (a stonecutter), logs, a crafting table and a barrel.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void sawmillsHaveASawLogsAndPlanks(GameTestHelper helper) {
        assertJob(helper, "sawyer", List.of(
                new Need("stonecutter", block -> block == Blocks.STONECUTTER, 1),
                new Need("logs", block -> block.defaultBlockState().is(BlockTags.LOGS), 12),
                new Need("planks", block -> block.defaultBlockState().is(BlockTags.PLANKS), 6),
                new Need("crafting table", block -> block == Blocks.CRAFTING_TABLE, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
        assertJob(helper, "sawyer_spruce", List.of(
                new Need("stonecutter", block -> block == Blocks.STONECUTTER, 1),
                new Need("logs", block -> block.defaultBlockState().is(BlockTags.LOGS), 12),
                new Need("planks", block -> block.defaultBlockState().is(BlockTags.PLANKS), 6),
                new Need("crafting table", block -> block == Blocks.CRAFTING_TABLE, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
        helper.succeed();
    }

    /**
     * Each mine head has a track of rails, heaps of ore, a smithing table and a barrel.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void mineHeadsHaveATrackAndOre(GameTestHelper helper) {
        assertJob(helper, "miner", List.of(
                new Need("rail", block -> block == Blocks.RAIL, 3),
                new Need("ore", block -> block.defaultBlockState().is(BlockTags.COAL_ORES)
                        || block.defaultBlockState().is(BlockTags.IRON_ORES)
                        || block.defaultBlockState().is(BlockTags.COPPER_ORES), 4),
                new Need("smithing table", block -> block == Blocks.SMITHING_TABLE, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
        helper.succeed();
    }

    /**
     * Each dig yard has heaps of sand, clay and gravel, a stonecutter and a barrel.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void digYardsHaveHeapsOfSandAndClay(GameTestHelper helper) {
        assertJob(helper, "digger", List.of(
                new Need("sand", block -> block == Blocks.SAND, 3),
                new Need("clay", block -> block == Blocks.CLAY, 3),
                new Need("gravel", block -> block == Blocks.GRAVEL, 2),
                new Need("stonecutter", block -> block == Blocks.STONECUTTER, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
        helper.succeed();
    }

    /**
     * Each smeltery has 2 blast furnaces, a furnace, a lit campfire (the smoke of the chimney), a water cauldron and
     * a barrel.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void smelteriesHaveFurnacesAndSmoke(GameTestHelper helper) {
        assertJob(helper, "smelter", List.of(
                new Need("blast furnace", block -> block == Blocks.BLAST_FURNACE, 2),
                new Need("furnace", block -> block == Blocks.FURNACE, 1),
                new Need("campfire", block -> block == Blocks.CAMPFIRE, 1),
                new Need("coal", block -> block == Blocks.COAL_BLOCK, 1),
                new Need("water cauldron", block -> block == Blocks.WATER_CAULDRON, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
        assertJob(helper, "gold_smelter", List.of(
                new Need("blast furnace", block -> block == Blocks.BLAST_FURNACE, 2),
                new Need("furnace", block -> block == Blocks.FURNACE, 1),
                new Need("campfire", block -> block == Blocks.CAMPFIRE, 1),
                new Need("coal", block -> block == Blocks.COAL_BLOCK, 1),
                new Need("water cauldron", block -> block == Blocks.WATER_CAULDRON, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
        helper.succeed();
    }

    /**
     * Each tannery has hides (strips of wool), 2 vats of water, a cauldron and a barrel.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void tanneriesHaveHidesAndVats(GameTestHelper helper) {
        assertJob(helper, "tanner", List.of(
                new Need("hide", block -> block.defaultBlockState().is(BlockTags.WOOL), 8),
                new Need("vat", block -> block == Blocks.WATER_CAULDRON, 2),
                new Need("cauldron", block -> block == Blocks.CAULDRON, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
        helper.succeed();
    }

    /**
     * Each dye works has cloths of red, yellow and blue, 2 vats of water, a loom and a barrel.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void dyeWorksHaveClothsOfManyColors(GameTestHelper helper) {
        assertJob(helper, "dyer", List.of(
                new Need("red cloth", block -> block == Blocks.RED_WOOL, 2),
                new Need("yellow cloth", block -> block == Blocks.YELLOW_WOOL, 1),
                new Need("blue cloth", block -> block == Blocks.BLUE_WOOL, 2),
                new Need("vat", block -> block == Blocks.WATER_CAULDRON, 2),
                new Need("loom", block -> block == Blocks.LOOM, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
        helper.succeed();
    }

    /**
     * Each weaver house has 2 looms, cloth, a crafting table and a barrel.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void weaverHousesHaveLoomsAndCloth(GameTestHelper helper) {
        assertJob(helper, "weaver", List.of(
                new Need("loom", block -> block == Blocks.LOOM, 2),
                new Need("cloth", block -> block.defaultBlockState().is(BlockTags.WOOL)
                        || block.defaultBlockState().is(BlockTags.WOOL_CARPETS), 6),
                new Need("crafting table", block -> block == Blocks.CRAFTING_TABLE, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
        helper.succeed();
    }

    /**
     * Each scriptorium has books, a lectern, sheets of paper (white wool or white carpets), 2 vats of water, a
     * crafting table and a barrel.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void scriptoriaHaveBooksAndSheets(GameTestHelper helper) {
        assertJob(helper, "papermaker", List.of(
                new Need("bookshelf", block -> block == Blocks.BOOKSHELF, 4),
                new Need("lectern", block -> block == Blocks.LECTERN, 1),
                new Need("sheet", block -> block == Blocks.WHITE_WOOL || block == Blocks.WHITE_CARPET, 8),
                new Need("vat", block -> block == Blocks.WATER_CAULDRON, 2),
                new Need("crafting table", block -> block == Blocks.CRAFTING_TABLE, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
        helper.succeed();
    }

    /**
     * Each bowyer house has 2 targets, a fletching table and a barrel.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void bowyerHousesHaveTargets(GameTestHelper helper) {
        assertJob(helper, "fletcher", List.of(
                new Need("target", block -> block == Blocks.TARGET, 2),
                new Need("fletching table", block -> block == Blocks.FLETCHING_TABLE, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
        helper.succeed();
    }

    /**
     * Each tinker shop has 4 lanterns, a vane (a lightning rod), a smithing table, a crafting table and a barrel.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void tinkerShopsHaveLanternsAndCopper(GameTestHelper helper) {
        assertJob(helper, "tinker", List.of(
                new Need("lantern", block -> block == Blocks.LANTERN, 4),
                new Need("vane", block -> block.defaultBlockState().is(BlockTags.LIGHTNING_RODS), 1),
                new Need("smithing table", block -> block == Blocks.SMITHING_TABLE, 1),
                new Need("crafting table", block -> block == Blocks.CRAFTING_TABLE, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
        helper.succeed();
    }

    /**
     * Each pastry shop has 3 candle cakes, a smoker, pumpkins, a crafting table and a barrel.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void pastryShopsHaveCakesAndASmoker(GameTestHelper helper) {
        assertJob(helper, "pastry_cook", List.of(
                new Need("cake", block -> block.defaultBlockState().is(BlockTags.CANDLE_CAKES), 3),
                new Need("smoker", block -> block == Blocks.SMOKER, 1),
                new Need("pumpkin", block -> block == Blocks.PUMPKIN, 2),
                new Need("crafting table", block -> block == Blocks.CRAFTING_TABLE, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
        helper.succeed();
    }

    /**
     * Each farmstead has a field with crops, a composter, bales of hay and a barrel.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void farmsteadsHaveAFieldAndHay(GameTestHelper helper) {
        assertJob(helper, "farmer", List.of(
                new Need("farmland", block -> block == Blocks.FARMLAND, 14),
                new Need("crop", block -> block.defaultBlockState().is(BlockTags.CROPS), 14),
                new Need("composter", block -> block == Blocks.COMPOSTER, 1),
                new Need("hay", block -> block == Blocks.HAY_BLOCK, 3),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
        helper.succeed();
    }

    /**
     * Each market garden has melons, a composter and a barrel. The gardener has pumpkins, and the gardener of the
     * jungle has cocoa pods.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void marketGardensHaveTheirFruits(GameTestHelper helper) {
        assertJob(helper, "gardener", List.of(
                new Need("pumpkin", block -> block == Blocks.PUMPKIN, 2),
                new Need("melon", block -> block == Blocks.MELON, 2),
                new Need("composter", block -> block == Blocks.COMPOSTER, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
        assertJob(helper, "gardener_jungle", List.of(
                new Need("cocoa", block -> block == Blocks.COCOA, 4),
                new Need("melon", block -> block == Blocks.MELON, 2),
                new Need("composter", block -> block == Blocks.COMPOSTER, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
        helper.succeed();
    }

    /**
     * Each sheepfold has a fence gate and a bale of hay (the pen), a loom, wool and a barrel.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void sheepfoldsHaveAPenAndWool(GameTestHelper helper) {
        assertJob(helper, "shepherd", List.of(
                new Need("fence gate", block -> block.defaultBlockState().is(BlockTags.FENCE_GATES), 1),
                new Need("hay", block -> block == Blocks.HAY_BLOCK, 1),
                new Need("loom", block -> block == Blocks.LOOM, 1),
                new Need("wool", block -> block.defaultBlockState().is(BlockTags.WOOL), 3),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
        helper.succeed();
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
     * Each blacksmith house has an anvil, a blast furnace, a smithing table, a grindstone, a water cauldron and a lit
     * campfire (the smoke of the hearth).
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void blacksmithHousesHaveAnAnvilAndAHearth(GameTestHelper helper) {
        checkJob(helper, "blacksmith", List.of(
                new Need("anvil", block -> block == Blocks.ANVIL, 1),
                new Need("blast furnace", block -> block == Blocks.BLAST_FURNACE, 1),
                new Need("smithing table", block -> block == Blocks.SMITHING_TABLE, 1),
                new Need("grindstone", block -> block == Blocks.GRINDSTONE, 1),
                new Need("water cauldron", block -> block == Blocks.WATER_CAULDRON, 1),
                new Need("campfire", block -> block == Blocks.CAMPFIRE, 1)));
    }

    /**
     * Each herbalist house has a brewing stand, a water cauldron and a barrel.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void herbalistHousesHaveABrewingStand(GameTestHelper helper) {
        checkJob(helper, "herbalist", List.of(
                new Need("brewing stand", block -> block == Blocks.BREWING_STAND, 1),
                new Need("water cauldron", block -> block == Blocks.WATER_CAULDRON, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
    }

    /** Each forager house has its finds in pots on a rack, and a barrel. */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void foragerHousesHaveARackOfFinds(GameTestHelper helper) {
        checkJob(helper, "forager", List.of(
                new Need("find in a pot", block -> block instanceof FlowerPotBlock, 3),
                new Need("barrel", block -> block == Blocks.BARREL, 1)));
    }

    /** Each mill of the catalogue is the home of a miller: it has a millstone, barrels of flour and bales of wheat. */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "catalogue_job_buildings")
    public static void millsAreTheHomeOfAMiller(GameTestHelper helper) {
        checkJob(helper, "miller", List.of(
                new Need("millstone", block -> block == Blocks.GRINDSTONE || block == Blocks.SMOOTH_STONE_SLAB, 1),
                new Need("barrel", block -> block == Blocks.BARREL, 2),
                new Need("bale of wheat", block -> block == Blocks.HAY_BLOCK, 1)));
    }

    /**
     * Each barracks of the catalogue has the barracks sign, 4 beds, training dummies (a carved pumpkin on hay), a
     * target and a banner.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "catalogue_job_buildings")
    public static void barracksHaveADrillYardAndFourBeds(GameTestHelper helper) {
        Block sign = ModBlocks.buildingSign(BuildingSignKind.BARRACKS);
        checkType(helper, "barracks", 3 * 6, 4, List.of(new Need("barracks sign", block -> block == sign, 1),
                new Need("dummy", block -> block == Blocks.CARVED_PUMPKIN, 2),
                new Need("target", block -> block == Blocks.TARGET, 1),
                new Need("banner", block -> block.defaultBlockState().is(BlockTags.BANNERS), 1)));
    }

    /**
     * Checks the templates of the catalogue buildings of a job: 2 beds and one job sign for each tier, and the needs.
     * Then the test succeeds.
     */
    private static void checkJob(GameTestHelper helper, String job, List<Need> needs) {
        assertJob(helper, job, needs);
        helper.succeed();
    }

    /** Checks the templates of the catalogue buildings of a job (see {@link #checkJob}). */
    private static void assertJob(GameTestHelper helper, String job, List<Need> needs) {
        List<String> problems = new ArrayList<>();
        int checked = check(helper, job, (id, tier, template) -> {
            int beds = count(template, block -> block.defaultBlockState().is(BlockTags.BEDS)) / 2;
            if (beds != HOME_BEDS * tier) {
                problems.add(id + " has " + beds + " beds");
            }
            int signs = JobSigns.of(template).size();
            if (signs != tier) {
                problems.add(id + " has " + signs + " job signs, expected " + tier);
            }
            // A village does not place a building with no door connector.
            if (count(template, block -> block == Blocks.JIGSAW) != 1) {
                problems.add(id + " has no door connector, or more than one");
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
        void check(Identifier id, int tier, StructureTemplate template);
    }

    /**
     * Runs a check on the template of the base variant and of each biome variant of each catalogue file of a job.
     *
     * @return the number of templates of the tier 1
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
                check.check(id, meta.tier(), template.orElseThrow());
                checked += meta.tier() == 1 ? 1 : 0;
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
