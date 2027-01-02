package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignKind;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.faction.CultureMap;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingPools;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * In-game tests of the fishing ports: the fishing hut, the fish market and the smokehouse of each culture in the
 * maritime villages (see {@link PlanVersion#FISHING_PORTS}).
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class FishingPortGameTests {
    private static final List<String> CULTURES = List.of("ashmark", "valeholm", "sunreach");
    private static final List<String> BUILDINGS = List.of("fishing_hut", "fish_market", "smokehouse");
    private static final List<String> VARIANTS = List.of("", "plains/", "birch/", "savanna/", "desert/", "swamp/");
    /** The first start chunk of the villages: far from the areas of the other tests. */
    private static final int FIRST_CHUNK = 24000;
    /** The distance between 2 start chunks, in chunks. */
    private static final int STEP = 24;
    /** The largest number of start chunks that the search of a culture reads. */
    private static final int SEARCH = 400;

    private FishingPortGameTests() {
    }

    /**
     * In each biome variant, the houses of a maritime village have the 3 buildings of its culture, with the weights of
     * the maritime pieces that they replace. They have no building of another culture and none of the replaced pieces.
     * With no culture, the houses have the maritime pieces only. A village on land has no building of a fishing port.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "fishing_port_pools")
    public static void eachCultureHasItsFishingPort(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> problems = new ArrayList<>();
        for (String variant : VARIANTS) {
            List<String> shared = houses(level, "village/maritime/" + variant, Optional.empty());
            for (String building : BUILDINGS) {
                String piece = "village/maritime/" + variant + "house_" + building;
                if (!shared.contains(piece)) {
                    problems.add(piece + " is not in the houses with no culture");
                }
            }
            for (String culture : CULTURES) {
                List<String> expected = shared.stream().map(path -> replacement(path, variant, culture)).sorted()
                        .toList();
                List<String> found = houses(level, "village/maritime/" + variant, Optional.of(culture));
                if (!found.equals(expected)) {
                    problems.add(culture + " " + variant + ": " + found + ", not " + expected);
                }
            }
        }
        for (String style : List.of("", "valeholm/", "sunreach/")) {
            for (String culture : CULTURES) {
                if (houses(level, "village/" + style, Optional.of(culture)).stream()
                        .anyMatch(FishingPortGameTests::isFishingPort)) {
                    problems.add("a village on land of the style \"" + style + "\" has a building of a fishing port");
                }
            }
        }
        helper.assertTrue(problems.isEmpty(), "Problems of the fishing ports: " + problems);
        helper.succeed();
    }

    /**
     * The maritime villages of each culture have the fish market and the smokehouse of their culture, and no building
     * of another culture. In a world of an earlier plan version, the same villages have no building of a culture.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "fishing_port_villages")
    public static void maritimeVillageHasThePortOfItsCulture(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        CultureMap map = CultureMap.of(level);
        List<String> problems = new ArrayList<>();
        for (String culture : CULTURES) {
            ChunkPos chunk = null;
            for (int i = 0; i < SEARCH && chunk == null; i++) {
                ChunkPos candidate = new ChunkPos(FIRST_CHUNK + i * STEP, FIRST_CHUNK);
                boolean inside = map.cultureAt(candidate.getMinBlockX() - 64, candidate.getMinBlockZ()).equals(culture)
                        && map.cultureAt(candidate.getMinBlockX() + 64, candidate.getMinBlockZ()).equals(culture);
                chunk = inside ? candidate : null;
            }
            helper.assertTrue(chunk != null, "No region of the culture " + culture);
            ChunkPos start = chunk;
            Set<String> placed = BuildingPlanGameTests.atVersion(PlanVersion.FISHING_PORTS,
                    () -> fishingPort(level, start));
            Set<String> names = new HashSet<>();
            for (String path : placed) {
                if (!path.startsWith("catalogue/" + culture + "/")) {
                    problems.add(culture + ": the building " + path + " of another culture");
                }
                names.add(path.substring(path.lastIndexOf('/') + 1));
            }
            if (!names.contains("fish_market_" + culture) || !names.contains("smokehouse_" + culture)) {
                problems.add(culture + ": the fishing port has only " + placed);
            }
            Set<String> earlier = BuildingPlanGameTests.atVersion(PlanVersion.FISHING_PORTS - 1,
                    () -> fishingPort(level, start));
            if (!earlier.isEmpty()) {
                problems.add(culture + ": an earlier plan version has " + earlier);
            }
        }
        helper.assertTrue(problems.isEmpty(), "Problems of the maritime villages: " + problems);
        helper.succeed();
    }

    /**
     * Each template of a fishing hut has 2 nets or more, a barrel, a smoker, 2 beds and the job sign. Each template of
     * a fish market has the market sign, a barrel and no bed. Each template of a smokehouse has the storehouse
     * sign, a smoker, a barrel, the fire of its chimney and no bed.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "fishing_port_pools")
    public static void eachBuildingHasItsSignature(GameTestHelper helper) {
        Map<String, Map<Block, Integer>> needs = Map.of(
                "fishing_hut", Map.of(Blocks.COBWEB, 2, Blocks.BARREL, 1, Blocks.SMOKER, 1,
                        ModBlocks.jobSign(JobSignKind.FISHER), 1),
                "fish_market", Map.of(ModBlocks.buildingSign(BuildingSignKind.MARKET), 1, Blocks.BARREL, 1),
                "smokehouse", Map.of(ModBlocks.buildingSign(BuildingSignKind.STOREHOUSE), 1, Blocks.SMOKER, 1,
                        Blocks.BARREL, 1, Blocks.CAMPFIRE, 1));
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (String variant : VARIANTS) {
            for (String culture : CULTURES) {
                for (String building : BUILDINGS) {
                    Identifier id = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "catalogue/" + culture
                            + "/fishing_port/" + variant + building + "_" + culture);
                    StructureTemplate template = helper.getLevel().getStructureManager().get(id).orElseThrow();
                    needs.get(building).forEach((block, least) -> {
                        int count = count(template, block);
                        if (count < least) {
                            problems.add(id + " has " + count + " " + block + ", expected " + least);
                        }
                    });
                    int beds = BuildingCatalogue.all().get(id.withPath("catalogue/" + culture + "/fishing_port/"
                            + building + "_" + culture)).beds();
                    if (beds != (building.equals("fishing_hut") ? 2 : 0)) {
                        problems.add(id + " has " + beds + " beds");
                    }
                    checked++;
                }
            }
        }
        helper.assertTrue(checked == 54, "Templates of the fishing ports: " + checked);
        helper.assertTrue(problems.isEmpty(), "Problems of the buildings: " + problems);
        helper.succeed();
    }

    private static int count(StructureTemplate template, Block block) {
        return template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), block).size();
    }

    /** The buildings of the fishing ports in the maritime villages of all the levels at a start chunk. */
    private static Set<String> fishingPort(ServerLevel level, ChunkPos chunk) {
        FortifiedVillageStructure structure = (FortifiedVillageStructure) level.registryAccess()
                .lookupOrThrow(Registries.STRUCTURE).getOrThrow(Settlements.VILLAGE_STRUCTURE).value();
        FortifiedVillageStructure.Variant variant = structure.variants().stream()
                .filter(FortifiedVillageStructure.Variant::maritime)
                .filter(candidate -> candidate.biomes().size() == 0).findFirst().orElseThrow();
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        Set<String> placed = new TreeSet<>();
        LevelTables.get().tiers().forEach(tier -> {
            Structure.GenerationContext context = new Structure.GenerationContext(level.registryAccess(), generator,
                    generator.getBiomeSource(), level.getChunkSource().randomState(), level.getStructureManager(),
                    level.getSeed(), chunk, level, biome -> true);
            structure.layout(context, variant, true, tier.maxLevel()).orElseThrow().buildings()
                    .forEach(piece -> VillageReference.templateOf(level, piece.getElement()).map(Identifier::getPath)
                            .filter(FishingPortGameTests::isFishingPort).ifPresent(placed::add));
        });
        return placed;
    }

    /** True for the path of a building or of a template of a fishing port. */
    static boolean isFishingPort(String path) {
        return path.contains("/fishing_port/");
    }

    /** The template that a culture has in place of a template of the maritime houses. */
    private static String replacement(String path, String variant, String culture) {
        return BUILDINGS.stream().filter(building -> path.equals("village/maritime/" + variant + "house_" + building))
                .map(building -> "catalogue/" + culture + "/fishing_port/" + variant + building + "_" + culture)
                .findFirst().orElse(path);
    }

    /** The templates of the houses of a village variant from the catalogue, with their weights, in order. */
    private static List<String> houses(ServerLevel level, String folder, Optional<String> culture) {
        Identifier homes = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, folder + "homes");
        return BuildingPools.of(level.registryAccess(), homes, culture).orElseThrow()
                .shuffled("houses", RandomSource.create(0L)).stream()
                .map(element -> VillageReference.templateOf(level, element).orElseThrow().getPath()).sorted().toList();
    }
}
