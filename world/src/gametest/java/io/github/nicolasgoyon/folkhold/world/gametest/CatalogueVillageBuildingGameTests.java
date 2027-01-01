package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
import io.github.nicolasgoyon.folkhold.blocks.block.SignForm;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.VillageLayout;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingFiles;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import io.github.nicolasgoyon.folkhold.world.village.building.JobSigns;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * In-game tests of the village buildings of the catalogue with no job (folder {@code catalogue/} of the building files,
 * see {@code tools/structures/village.py}). Each test reads the template of the base variant and of each biome variant
 * of each file of the type.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class CatalogueVillageBuildingGameTests {
    /** The start of the ids of the catalogue buildings of the mod. */
    private static final String CATALOGUE = "catalogue/";
    /** The least number of templates of the catalogue homes: the files of the homes and their biome variants. */
    private static final int HOME_TEMPLATES = 15 * 6;
    private static final int BANK_CHESTS = 4;
    /** The least number of blocks of the vault of a bank: the walls and the ceiling of a hall of 9 x 7 blocks. */
    private static final int VAULT_BLOCKS = 200;

    private CatalogueVillageBuildingGameTests() {
    }

    /**
     * Each church has a bell, a door, the church sign flat on the wall over the door and no bed: a church gives no home
     * places.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "catalogue_village_buildings")
    public static void churchesHaveABellAndNoBed(GameTestHelper helper) {
        Block churchSign = ModBlocks.buildingSign(BuildingSignKind.CHURCH);
        List<String> problems = new ArrayList<>();
        int checked = check(helper, "church", (id, tier, template) -> {
            if (!hasSign(template, churchSign, SignForm.BOARD)) {
                problems.add(id + " has no church sign, or a church sign that is not flat on a wall");
            }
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
     * Each tavern has a tavern sign on a bar out of a wall (the form {@link SignForm#WALL}), 3 barrels or more and no
     * bed: the guest rooms have straw pallets, and a tavern gives no home places.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "catalogue_village_buildings")
    public static void tavernsHaveASignBarrelsAndNoBed(GameTestHelper helper) {
        Block tavernSign = ModBlocks.buildingSign(BuildingSignKind.TAVERN);
        List<String> problems = new ArrayList<>();
        int checked = check(helper, "tavern", (id, tier, template) -> {
            if (!hasWallSign(template, tavernSign)) {
                problems.add(id + " has no tavern sign, or a tavern sign that is not on a wall");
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

    /**
     * Each bank has the bank sign flat on a wall, the 4 bank chests, and a vault: the walls and the ceiling over the
     * hall are bank wall blocks, except the door and the iron bars of the windows.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "catalogue_village_buildings")
    public static void banksHaveAVaultAndFourChests(GameTestHelper helper) {
        Block sign = ModBlocks.buildingSign(BuildingSignKind.BANK);
        List<String> problems = new ArrayList<>();
        int checked = check(helper, "bank", (id, tier, template) -> {
            if (!hasSign(template, sign, SignForm.BOARD)) {
                problems.add(id + " has no bank sign, or a bank sign that is not flat on a wall");
            }
            int chests = count(template, block -> block == ModBlocks.BANK_CHEST.get());
            if (chests != BANK_CHESTS) {
                problems.add(id + " has " + chests + " bank chests");
            }
            int walls = count(template, block -> block == ModBlocks.BANK_WALL.get());
            int bars = count(template, block -> block == Blocks.IRON_BARS);
            if (walls + bars < VAULT_BLOCKS) {
                problems.add(id + " has only " + walls + " bank wall blocks and " + bars + " iron bars");
            }
        });
        helper.assertTrue(checked >= 3, "Bank templates: " + checked);
        helper.assertTrue(problems.isEmpty(), "Problems of the banks: " + problems);
        helper.succeed();
    }

    /** Each town hall has the town hall sign flat on a wall, a door, the lectern of the clerk and no bed. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "catalogue_village_buildings")
    public static void townHallsHaveASignALecternAndNoBed(GameTestHelper helper) {
        Block sign = ModBlocks.buildingSign(BuildingSignKind.TOWN_HALL);
        List<String> problems = new ArrayList<>();
        int checked = check(helper, "town_hall", (id, tier, template) -> {
            if (!hasSign(template, sign, SignForm.BOARD)) {
                problems.add(id + " has no town hall sign, or a town hall sign that is not flat on a wall");
            }
            if (count(template, block -> block.defaultBlockState().is(BlockTags.WOODEN_DOORS)) == 0) {
                problems.add(id + " has no door");
            }
            if (count(template, block -> block == Blocks.LECTERN) == 0) {
                problems.add(id + " has no lectern");
            }
            if (count(template, block -> block.defaultBlockState().is(BlockTags.BEDS)) > 0) {
                problems.add(id + " has a bed");
            }
        });
        helper.assertTrue(checked >= 3, "Town hall templates: " + checked);
        helper.assertTrue(problems.isEmpty(), "Problems of the town halls: " + problems);
        helper.succeed();
    }

    /**
     * Each market hall has one market sign with the market post behind it, as the market square, and no job sign.
     * The village plan does not place the market halls yet: their weight in the pool {@code market} is 0.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "catalogue_village_buildings")
    public static void marketHallsHaveTheMarketSignAndPost(GameTestHelper helper) {
        Block marketSign = ModBlocks.BUILDING_SIGNS.get(BuildingSignKind.MARKET).get();
        List<String> problems = new ArrayList<>();
        for (BuildingMeta meta : files("market")) {
            if (meta.pools().getOrDefault("market", -1) != 0) {
                problems.add(meta.id() + " has the pools " + meta.pools());
            }
        }
        int checked = check(helper, "market", (id, tier, template) -> {
            List<StructureTemplate.StructureBlockInfo> signs = template.filterBlocks(BlockPos.ZERO,
                    new StructurePlaceSettings(), marketSign);
            if (signs.size() != 1 || !hasPost(template, signs.get(0))) {
                problems.add(id + " has " + signs.size() + " market signs, or no market post behind the sign");
            }
            if (!JobSigns.of(template).isEmpty()) {
                problems.add(id + " has a job sign");
            }
        });
        helper.assertTrue(checked >= 3, "Market hall templates: " + checked);
        helper.assertTrue(problems.isEmpty(), "Problems of the market halls: " + problems);
        helper.succeed();
    }

    /** True if the template has signs of a block, and each of them has the wall form. */
    private static boolean hasWallSign(StructureTemplate template, Block sign) {
        return hasSign(template, sign, SignForm.WALL);
    }

    /** True if the template has the sign, and each sign of this block has the form. */
    private static boolean hasSign(StructureTemplate template, Block sign, SignForm form) {
        List<StructureTemplate.StructureBlockInfo> signs = template.filterBlocks(BlockPos.ZERO,
                new StructurePlaceSettings(), sign);
        return !signs.isEmpty()
                && signs.stream().allMatch(info -> info.state().getValue(BuildingSignBlock.FORM) == form);
    }

    /** The beds that each tier above the first adds to a home. */
    private static final int STOREY_BEDS = 2;
    /**
     * The beds of each family of the catalogue homes at the tier 1, by the start of the building name: the least and
     * the most beds.
     */
    private static final List<Family> HOME_FAMILIES = List.of(new Family("hut_", 1, 2), new Family("home_", 2, 4),
            new Family("cottage_", 2, 3),
            new Family("townhouse_", 4, 6), new Family("longhouse_", 3, 4), new Family("farmhouse_", 3, 4),
            new Family("courtyard_farm", 3, 4), new Family("manor_", 6, 8), new Family("villa_", 6, 8));

    /** A family of homes: the start of the names and the range of the beds. */
    private record Family(String prefix, int leastBeds, int mostBeds) {
    }

    /**
     * Each catalogue home belongs to a family and has the beds of its family, of its tier and of its cellar, the house
     * sign, a door and a lit campfire (the hearth or the smoke of the chimney).
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "catalogue_village_buildings")
    public static void homesHaveTheBedsOfTheirFamilyAndAFire(GameTestHelper helper) {
        Block houseSign = ModBlocks.BUILDING_SIGNS.get(BuildingSignKind.HOUSE).get();
        List<String> problems = new ArrayList<>();
        int checked = check(helper, "home", (id, tier, template) -> {
            String name = id.getPath().substring(id.getPath().lastIndexOf('/') + 1);
            Optional<Family> family = HOME_FAMILIES.stream().filter(f -> name.startsWith(f.prefix())).findFirst();
            if (family.isEmpty()) {
                problems.add(id + " is in no family of homes");
                return;
            }
            int beds = count(template, block -> block.defaultBlockState().is(BlockTags.BEDS)) / 2;
            int added = STOREY_BEDS * (tier - 1) + (name.endsWith("_cellar") ? STOREY_BEDS : 0);
            if (beds < family.get().leastBeds() + added || beds > family.get().mostBeds() + added) {
                problems.add(id + " has " + beds + " beds");
            }
            if (count(template, block -> block == houseSign) != 1) {
                problems.add(id + " has no house sign");
            }
            if (count(template, block -> block.defaultBlockState().is(BlockTags.WOODEN_DOORS)) == 0) {
                problems.add(id + " has no door");
            }
            if (count(template, block -> block == Blocks.CAMPFIRE) == 0) {
                problems.add(id + " has no fire");
            }
        });
        helper.assertTrue(checked >= HOME_TEMPLATES, "Home templates: " + checked);
        helper.assertTrue(problems.isEmpty(), "Problems of the homes: " + problems);
        helper.succeed();
    }

    /** A check of one template. */
    private interface TemplateCheck {
        void check(Identifier id, int tier, StructureTemplate template);
    }

    /**
     * The building files of the mod of a type in the folder of the catalogue, with no building of a fishing port (see
     * {@link FishingPortGameTests}).
     */
    private static List<BuildingMeta> files(String type) {
        return BuildingCatalogue.all().values().stream()
                .filter(meta -> BuildingFiles.builtIn(meta.id()) && meta.id().getPath().startsWith(CATALOGUE)
                        && !FishingPortGameTests.isFishingPort(meta.id().getPath()) && meta.type().equals(type))
                .toList();
    }

    /**
     * Runs a check on the template of the base variant and of each biome variant of each file of a type.
     *
     * @return the number of templates of the tier 1
     */
    private static int check(GameTestHelper helper, String type, TemplateCheck check) {
        StructureTemplateManager templates = helper.getLevel().getStructureManager();
        int checked = 0;
        for (BuildingMeta meta : files(type)) {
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

    /** True if a block of the tag of the market posts is behind a market sign. */
    private static boolean hasPost(StructureTemplate template, StructureTemplate.StructureBlockInfo sign) {
        Direction back = sign.state().getValue(HorizontalDirectionalBlock.FACING).getOpposite();
        return postAt(template, sign.pos().relative(back));
    }

    /** True if a block of the tag of the market posts is at a position of a template. */
    private static boolean postAt(StructureTemplate template, BlockPos pos) {
        StructurePlaceSettings settings = new StructurePlaceSettings();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block.defaultBlockState().is(VillageLayout.MARKET_POSTS)
                    && template.filterBlocks(BlockPos.ZERO, settings, block).stream()
                            .anyMatch(info -> info.pos().equals(pos))) {
                return true;
            }
        }
        return false;
    }
}
