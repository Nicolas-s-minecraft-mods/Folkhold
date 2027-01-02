package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.village.PalisadeHeights;
import io.github.nicolasgoyon.folkhold.core.sim.village.WallLayout;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.StreetBlocks;
import io.github.nicolasgoyon.folkhold.world.village.VillageClearing;
import io.github.nicolasgoyon.folkhold.world.village.VillageHearts;
import io.github.nicolasgoyon.folkhold.world.village.VillageLayout;
import io.github.nicolasgoyon.folkhold.world.village.VillagePlots;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.VillageRepairData;
import io.github.nicolasgoyon.folkhold.world.village.VillageRepairs;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import io.github.nicolasgoyon.folkhold.world.village.structure.OptionalReplaceProcessor;
import io.github.nicolasgoyon.folkhold.world.village.structure.PalisadeBlocks;
import io.github.nicolasgoyon.folkhold.world.village.structure.PalisadePiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillagePathPiece;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * In-game tests for the village structure of the faction villages ({@code folkhold_world:village}): the pieces of the
 * pools in a closed wall. The tests generate the structure in chunks far from the other tests, on the flat terrain of
 * the GameTest world.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class FortifiedVillageGameTests {
    /** The first candidate chunk of the village: far from the spawn and from the areas of the other tests. */
    private static final int FIRST_CHUNK = 6000;
    /** The distance between 2 candidate chunks, in chunks. */
    private static final int CANDIDATE_STEP = 12;
    private static final int CANDIDATES = 8;
    private static final String TOWER = "tower";
    private static final String GATE = "gate";
    /** The folder of the templates of the catalogue buildings (see {@code tools/structures/village.py}). */
    private static final String CATALOGUE = "catalogue/";
    /**
     * The templates of the plots: the houses, the bank and the market. The house-workshops ({@code job_<id>}) and the
     * catalogue buildings also have plots.
     */
    private static final Set<String> HOUSES = Set.of("house_cottage", "house_barracks", "house_forge",
            "house_storehouse", "bank", "market");
    /** The walk on the ground falls this number of blocks at most. */
    private static final int MAX_FALL = 8;
    /** A walk of fewer positions did not start correctly. */
    private static final int MIN_WALK = 1000;
    /** The first candidate chunk on the Z axis of the village on powder snow: far from the other villages. */
    private static final int SNOW_FIRST_CHUNK = FIRST_CHUNK + 40;
    /** The first candidate chunk on the Z axis of the village of an earlier save. */
    private static final int OLD_SAVE_FIRST_CHUNK = SNOW_FIRST_CHUNK + 40;
    /** The first candidate chunk on the Z axis of the village of the area test. */
    private static final int AREA_FIRST_CHUNK = OLD_SAVE_FIRST_CHUNK + 40;
    /** The first candidate chunk on the Z axis of the village of the test of the trees. */
    private static final int TREES_FIRST_CHUNK = AREA_FIRST_CHUNK + 40;
    /** The first candidate chunk on the Z axis of the village of the test of the ice spikes. */
    private static final int SPIKES_FIRST_CHUNK = TREES_FIRST_CHUNK + 40;
    /**
     * The first candidate chunk of the tests of a village with a free outline: the other villages have another plan.
     */
    private static final int FREE_FIRST_CHUNK = SPIKES_FIRST_CHUNK + 40;
    /** A test ice spike goes this number of blocks above the ground. */
    private static final int SPIKE_HEIGHT = 20;
    /** A test ice spike goes this number of blocks around its middle column. */
    private static final int SPIKE_RADIUS = 3;
    /** The packed ice of a test ice spike goes this number of blocks under the ground. */
    private static final int SPIKE_ROOT = 3;
    /** The number of logs of the trunk of a test tree. */
    private static final int TRUNK = 5;
    /** The leaves of a test tree go this number of blocks around its trunk. */
    private static final int CROWN = 2;
    /** A tree that stays has its trunk farther than this number of blocks from a zone of the clearing. */
    private static final int FREE_DISTANCE = 8;
    /** A natural leaves block has a log at this number of steps or less (the distance of the leaves of the game). */
    private static final int LEAVES_REACH = 6;
    /** The powder snow goes this number of blocks around the box of the village: out of the band of the heart. */
    private static final int SNOW_MARGIN = VillageClearing.SNOW_BAND + 6;
    /** The depth of the powder snow on the terrain. */
    private static final int POWDER_DEPTH = 2;
    /** The flat terrain in front of a gate goes this number of blocks outside the line. */
    private static final int GATE_APPROACH = 6;

    private FortifiedVillageGameTests() {
    }

    /**
     * A generated village has its heart on the plaza, 4 towers or more, a gate on each side and a palisade with
     * no gap. From the heart, a walk on the ground does not go out while the gates stay closed. With the gates open,
     * the walk goes out.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "fortified_village_wall")
    public static void generatedVillageHasAClosedWall(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Village village = generate(helper, level);
        VillageReference reference = VillageReference.of(level, village.start().getPieces()).orElseThrow();
        BoundingBox area = reference.area().orElseThrow();

        helper.assertTrue(level.getBlockState(village.heart()).is(ModBlocks.VILLAGE_HEART.get()),
                "The heart must be in the middle of the plaza: " + village.heart());
        long towers = count(reference, TOWER);
        long gates = count(reference, GATE);
        helper.assertTrue(towers >= WallLayout.MIN_TOWERS, "A tower must be next to each gate: " + towers);
        helper.assertTrue(gates == 4, "A gate must be on each side: " + gates);
        helper.assertTrue(village.start().getPieces().stream().anyMatch(PalisadePiece.class::isInstance),
                "The wall must have a palisade");
        helper.assertTrue(village.start().getPieces().stream().anyMatch(VillagePathPiece.class::isInstance),
                "A path must go from a gate to the streets");
        // The heart records the surface of the streets: most columns of the streets in the area have a surface block.
        long columns = reference.streetColumns().stream().filter(reference::isInArea).count();
        int surface = StreetBlocks.record(level, reference).size();
        helper.assertTrue(columns > 0 && surface * 10L >= columns * 9L, "The streets must have their surface: "
                + surface + " of " + columns + " columns");

        Walk closed = walk(level, village.heart(), area);
        helper.assertTrue(closed.positions() >= MIN_WALK, "The walk must go through the village: "
                + closed.positions() + " positions");
        helper.assertTrue(closed.exit().isEmpty(), "The walk must not go out of the palisade "
                + area + ": out at " + closed.exit().orElse(null));

        List<BlockPos> fenceGates = wallFenceGates(level, reference);
        helper.assertTrue(fenceGates.size() == 4 * 3, "Each gate must have 3 fence gates: " + fenceGates.size());
        for (BlockPos gate : fenceGates) {
            level.setBlock(gate, level.getBlockState(gate).setValue(FenceGateBlock.OPEN, true), Block.UPDATE_CLIENTS);
        }
        Walk open = walk(level, village.heart(), area);
        helper.assertTrue(open.exit().isPresent(), "With the gates open, the walk must go out");
        BlockPos exit = open.exit().get();
        helper.assertTrue(fenceGates.stream().anyMatch(gate -> gate.distManhattan(exit.atY(gate.getY())) <= 2),
                "The walk must go out through a gate: " + exit);
        helper.succeed();
    }

    /**
     * The culture and the biome select the variant: first a variant of the culture with the biome, then the base
     * variant of the culture, then a variant of all the cultures with the biome, then the base variant. The test uses
     * the pools of the biome variants as the pools of the variants of a culture.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "fortified_village_variants")
    public static void cultureSelectsTheVariant(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure structure = (FortifiedVillageStructure) level.registryAccess()
                .lookupOrThrow(Registries.STRUCTURE).getOrThrow(Settlements.VILLAGE_STRUCTURE).value();
        Registry<Biome> biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        Registry<StructureTemplatePool> pools = level.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL);
        Holder<Biome> plains = biomes.getOrThrow(Biomes.PLAINS);
        Holder<Biome> desert = biomes.getOrThrow(Biomes.DESERT);
        FortifiedVillageStructure.Variant northPlains = new FortifiedVillageStructure.Variant(HolderSet.direct(plains),
                pool(pools, "village/birch/plaza"), structure.wall(), structure.homes(), Optional.of("valeholm"));
        FortifiedVillageStructure.Variant northBase = new FortifiedVillageStructure.Variant(HolderSet.direct(),
                pool(pools, "village/savanna/plaza"), structure.wall(), structure.homes(), Optional.of("valeholm"));
        FortifiedVillageStructure.Variant allPlains = new FortifiedVillageStructure.Variant(HolderSet.direct(plains),
                pool(pools, "village/plains/plaza"), structure.wall(), structure.homes(), Optional.empty());
        FortifiedVillageStructure cultures = new FortifiedVillageStructure(new Structure.StructureSettings(
                structure.biomes(), structure.spawnOverrides(), structure.step(), structure.terrainAdaptation()),
                structure.startPool(), structure.maxDistanceFromCenter(), structure.wall(),
                structure.homes(), List.of(allPlains, northBase, northPlains));

        helper.assertTrue(cultures.variantAt("valeholm", plains) == northPlains,
                "A variant of the culture with the biome comes first");
        helper.assertTrue(cultures.variantAt("valeholm", desert) == northBase,
                "With no variant of the culture for the biome, the base variant of the culture");
        helper.assertTrue(cultures.variantAt("ashmark", plains) == allPlains,
                "With no variant of the culture, a variant of all the cultures with the biome");
        helper.assertTrue(cultures.variantAt("ashmark", desert).startPool().equals(structure.startPool()),
                "With no other variant, the base variant of the structure");
        helper.succeed();
    }

    /**
     * A maritime site selects a maritime variant: the maritime variant of the biome, else the maritime base variant.
     * Another site never selects a maritime variant.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "fortified_village_variants")
    public static void maritimeSiteSelectsAMaritimeVariant(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure structure = (FortifiedVillageStructure) level.registryAccess()
                .lookupOrThrow(Registries.STRUCTURE).getOrThrow(Settlements.VILLAGE_STRUCTURE).value();
        Registry<Biome> biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        Map<ResourceKey<Biome>, String> expected = Map.of(Biomes.PLAINS, "village/maritime/plains/plaza",
                Biomes.DESERT, "village/maritime/desert/plaza", Biomes.TAIGA, "village/maritime/plaza",
                Biomes.BEACH, "village/maritime/plaza");
        for (String culture : List.of("valeholm", "ashmark", "sunreach")) {
            expected.forEach((biome, plaza) -> {
                Holder<Biome> holder = biomes.getOrThrow(biome);
                String found = structure.variantAt(culture, holder, true).startPool().unwrapKey()
                        .map(key -> key.identifier().getPath()).orElse("");
                helper.assertTrue(found.equals(plaza), "The maritime variant of " + biome.identifier() + " must start "
                        + "with " + plaza + ", not " + found);
                helper.assertFalse(structure.variantAt(culture, holder, false).maritime(),
                        "Another site must not select a maritime variant");
            });
        }
        helper.succeed();
    }

    /**
     * The optional replacement changes a block when the output block exists, and keeps the properties that the two
     * blocks have. With no output block (a mod that is not present), the block of the template stays.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "fortified_village_variants")
    public static void optionalReplaceNeedsTheOutputBlock(GameTestHelper helper) {
        OptionalReplaceProcessor processor = new OptionalReplaceProcessor(List.of(
                new OptionalReplaceProcessor.Replacement(Blocks.OAK_STAIRS,
                        Identifier.withDefaultNamespace("spruce_stairs")),
                new OptionalReplaceProcessor.Replacement(Blocks.STONE,
                        Identifier.fromNamespaceAndPath("folkhold_absent_mod", "mossy_stone"))));
        BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST);
        BlockState replaced = process(helper, processor, stairs);
        helper.assertTrue(replaced.is(Blocks.SPRUCE_STAIRS), "The output block must replace the input block");
        helper.assertTrue(replaced.getValue(StairBlock.FACING) == Direction.WEST, "The facing must stay");
        helper.assertTrue(process(helper, processor, Blocks.STONE.defaultBlockState()).is(Blocks.STONE),
                "With no output block, the input block must stay");
        helper.assertTrue(process(helper, processor, Blocks.DIRT.defaultBlockState()).is(Blocks.DIRT),
                "A block with no replacement must stay");
        helper.succeed();
    }

    private static BlockState process(GameTestHelper helper, OptionalReplaceProcessor processor, BlockState state) {
        StructureTemplate.StructureBlockInfo info = new StructureTemplate.StructureBlockInfo(BlockPos.ZERO, state,
                null);
        StructureTemplate.StructureBlockInfo result = processor.process(helper.getLevel(), BlockPos.ZERO,
                BlockPos.ZERO, info, info, new StructurePlaceSettings(), null);
        return result == null ? Blocks.AIR.defaultBlockState() : result.state();
    }

    private static Holder<StructureTemplatePool> pool(Registry<StructureTemplatePool> pools, String path) {
        return pools.getOrThrow(ResourceKey.create(Registries.TEMPLATE_POOL,
                Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, path)));
    }

    /**
     * The biome selects the variant of the village: oak in the plains, the meadow, the cherry grove and the forest,
     * birch in the birch forest, acacia in the savanna, sandstone in the desert, mangrove in the swamps, and the base
     * variant (spruce) in the taiga, the snowy biomes, the grove, the snowy slopes and the windswept hills. The
     * structure has all these biomes. A generated village in the plains of the test world has the pieces, the palisade
     * and the homes of the plains, and the layout of the base variant at the same place.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "fortified_village_variants")
    public static void biomeSelectsTheVariant(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure structure = (FortifiedVillageStructure) level.registryAccess()
                .lookupOrThrow(Registries.STRUCTURE).getOrThrow(Settlements.VILLAGE_STRUCTURE).value();
        Registry<Biome> biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        Map<ResourceKey<Biome>, String> expected = Map.ofEntries(Map.entry(Biomes.PLAINS, "village/plains/plaza"),
                Map.entry(Biomes.SUNFLOWER_PLAINS, "village/plains/plaza"),
                Map.entry(Biomes.MEADOW, "village/plains/plaza"), Map.entry(Biomes.FOREST, "village/plains/plaza"),
                Map.entry(Biomes.BIRCH_FOREST, "village/birch/plaza"),
                Map.entry(Biomes.SAVANNA, "village/savanna/plaza"), Map.entry(Biomes.DESERT, "village/desert/plaza"),
                Map.entry(Biomes.SWAMP, "village/swamp/plaza"), Map.entry(Biomes.MANGROVE_SWAMP, "village/swamp/plaza"),
                Map.entry(Biomes.TAIGA, "village/plaza"), Map.entry(Biomes.SNOWY_TAIGA, "village/plaza"),
                Map.entry(Biomes.SNOWY_PLAINS, "village/plaza"), Map.entry(Biomes.WINDSWEPT_HILLS, "village/plaza"),
                Map.entry(Biomes.WINDSWEPT_FOREST, "village/plaza"),
                Map.entry(Biomes.WINDSWEPT_GRAVELLY_HILLS, "village/plaza"),
                Map.entry(Biomes.GROVE, "village/plaza"), Map.entry(Biomes.SNOWY_SLOPES, "village/plaza"),
                Map.entry(Biomes.CHERRY_GROVE, "village/plains/plaza"));
        expected.forEach((biome, plaza) -> {
            Holder<Biome> holder = biomes.getOrThrow(biome);
            helper.assertTrue(structure.biomes().contains(holder), "The village must have the biome "
                    + biome.identifier());
            String found = structure.variantAt(holder).startPool().unwrapKey()
                    .map(key -> key.identifier().getPath()).orElse("");
            helper.assertTrue(found.equals(plaza), "The variant of " + biome.identifier() + " must start with "
                    + plaza + ", not " + found);
        });

        Village village = generate(helper, level, FREE_FIRST_CHUNK,
                level.getChunkSource().getGenerator().getBiomeSource(), box -> {
                });
        VillageReference reference = VillageReference.of(level, village.start().getPieces()).orElseThrow();
        helper.assertTrue(reference.pieces().stream().allMatch(piece -> ofVariant(piece.template(), "plains")),
                "The pieces must be the pieces of the plains: "
                + reference.pieces().stream().map(VillageReference.Piece::template).distinct().toList());
        helper.assertTrue(reference.palisades().stream().allMatch(palisade -> palisade.log().is(Blocks.OAK_LOG)),
                "The palisade of the plains must be of oak logs");
        Optional<Identifier> homes = structure.variantOf(level, village.start().getPieces()).homes().unwrapKey()
                .map(ResourceKey::identifier);
        helper.assertTrue(homes.map(pool -> pool.getPath().equals("village/plains/homes")).orElse(false),
                "The homes of the village must be the homes of the plains: " + homes);

        FortifiedVillageStructure baseOnly = new FortifiedVillageStructure(new Structure.StructureSettings(
                structure.biomes(), structure.spawnOverrides(), structure.step(), structure.terrainAdaptation()),
                structure.startPool(), structure.maxDistanceFromCenter(), structure.wall(),
                structure.homes(), List.of());
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        StructureStart base = baseOnly.generate(Holder.direct(baseOnly), level.dimension(), level.registryAccess(),
                generator, generator.getBiomeSource(),
                level.getChunkSource().randomState(), level.getServer().getStructureManager(), level.getSeed(),
                village.start().getChunkPos(), 0, level, biome -> true);
        List<String> layout = layout(level, village.start().getPieces());
        List<String> baseLayout = layout(level, base.getPieces());
        helper.assertTrue(layout.equals(baseLayout), "The village must have the layout of the base variant: "
                + layout.size() + " pieces, " + baseLayout.size() + " pieces in the base variant");
        helper.succeed();
    }

    /** The blocks of the spruce wood of a job (see job_material in tools/structures/village.py). */
    private static final Set<String> SPRUCE_JOB_WOOD = Set.of("minecraft:spruce_log", "minecraft:stripped_spruce_log",
            "minecraft:spruce_planks", "minecraft:spruce_slab", "minecraft:potted_spruce_sapling");

    /**
     * Each variant has all the pieces of the base variant (the style of a culture can have more pieces), with its
     * materials: no piece of a biome variant has a block of the spruce wood of the base variant. The base variant of a
     * culture keeps the spruce. The cave variant has other pieces (see {@link CaveTemplateGameTests}): the test skips
     * it.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "fortified_village_variants")
    public static void variantPiecesHaveTheirMaterials(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure structure = (FortifiedVillageStructure) level.registryAccess()
                .lookupOrThrow(Registries.STRUCTURE).getOrThrow(Settlements.VILLAGE_STRUCTURE).value();
        StructureTemplateManager templates = level.getStructureManager();
        // The compound of the GameTests is in the folder of the base variant. It is not a piece of the variants.
        Set<String> basePieces = new HashSet<>(pieceNames(templates, "village/"));
        basePieces.remove("center");
        helper.assertTrue(basePieces.contains("plaza") && basePieces.contains(TOWER),
                "The base variant must have its pieces: " + basePieces);
        helper.assertFalse(structure.variants().isEmpty(), "The village must have variants");
        for (FortifiedVillageStructure.Variant variant : structure.variants()) {
            if (variant.cave()) {
                continue;
            }
            String start = variant.startPool().unwrapKey().orElseThrow().identifier().getPath();
            String folder = start.substring(0, start.lastIndexOf('/') + 1);
            Set<String> pieces = pieceNames(templates, folder);
            helper.assertTrue(pieces.containsAll(basePieces), "The variant " + folder + " must have the pieces of the"
                    + " base variant: " + pieces);
            // The base variant of a culture and the maritime base variant keep the spruce of the base variant.
            boolean spruce = (variant.culture().isPresent() || variant.maritime()) && variant.biomes().size() == 0;
            for (String piece : spruce ? Set.<String>of() : pieces) {
                Identifier id = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, folder + piece);
                ListTag palette = templates.getOrCreate(id).save(new CompoundTag()).getListOrEmpty("palette");
                for (int i = 0; i < palette.size(); i++) {
                    String block = palette.getCompoundOrEmpty(i).getStringOr("Name", "");
                    // A job of the spruce wood keeps the spruce of its job in all the variants, also in the pieces of
                    // the steps of its home. The sign of this job has the name of the job.
                    String home = piece.replaceAll("_step\\d+$", "");
                    boolean jobWood = piece.startsWith("job_") && home.endsWith("_spruce")
                            && (SPRUCE_JOB_WOOD.contains(block)
                            || block.equals("folkhold_blocks:job_sign_" + home.substring("job_".length())));
                    helper.assertFalse(block.contains("spruce") && !jobWood, "The piece " + id + " must not have "
                            + block);
                }
            }
        }
        helper.succeed();
    }

    /** The names of the pieces of the village in a folder, with no subfolder. */
    private static Set<String> pieceNames(StructureTemplateManager templates, String folder) {
        return templates.listTemplates()
                .filter(id -> id.getNamespace().equals(FolkholdWorld.MOD_ID) && id.getPath().startsWith(folder)
                        && id.getPath().indexOf('/', folder.length()) < 0)
                .map(id -> id.getPath().substring(folder.length()))
                .collect(Collectors.toSet());
    }

    /**
     * The heart of a generated village scans the area of the structure. It finds a post in each tower and the fence
     * gates of the 4 gates. The reference of the repairs has the palisade, and it matches the blocks after the
     * generation: no block is damaged. A missing log of the palisade is damaged.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "fortified_village_heart")
    public static void heartScansTheStructureAndRepairsThePalisade(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Village village = generate(helper, level, FREE_FIRST_CHUNK,
                level.getChunkSource().getGenerator().getBiomeSource(), box -> {
                });
        VillageReference reference = VillageReference.of(level, village.start().getPieces()).orElseThrow();
        helper.assertTrue(level.getBlockEntity(village.heart()) instanceof VillageHeartBlockEntity,
                "The heart must have its block entity");
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) level.getBlockEntity(village.heart());
        heart.setRepairReference(reference);

        helper.assertTrue(heart.getLayout().scan(level, heart.scanArea(level)), "The heart must scan the village");
        VillageLayout layout = heart.getLayout();
        long towers = count(reference, TOWER);
        helper.assertTrue(layout.posts().size() == towers, "Each tower must have a post: " + layout.posts().size()
                + " posts, " + towers + " towers");
        helper.assertTrue(layout.gates().size() == 4 * 3, "The scan must find the 4 gates: " + layout.gates());
        helper.assertFalse(layout.bells().isEmpty(), "The scan must find the bell of the plaza");
        helper.assertTrue(layout.questBoards().size() == 1, "The scan must find the quest board");

        Set<BlockPos> damaged = VillageRepairs.damaged(level, heart, reference);
        helper.assertTrue(damaged.isEmpty(), "No block must be damaged after the generation: "
                + damaged.stream().limit(10).toList());
        VillageReference.Palisade palisade = reference.palisades().get(0);
        BlockPos log = palisade.start().above(PalisadeHeights.LOGS);
        helper.assertTrue(level.getBlockState(log).is(palisade.log().getBlock()), "A log of the palisade at " + log);
        level.setBlock(log, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        helper.assertTrue(VillageRepairs.damaged(level, heart, reference).contains(log),
                "A missing log of the palisade must be damaged: " + log);
        helper.succeed();
    }

    /**
     * The area of a generated village follows its structure. The test puts the structure start and its references in
     * the chunks of the village, as the world generation does. Then the heart registers as after a fresh load, with no
     * known structure area. At once, a position at a corner of the wall, farther than the village radius, is in the
     * village: the registry asks the heart for its structure (see {@link VillageHeartBlockEntity#repairReference}) and
     * keeps the area. The area of the heart contains the corner.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "fortified_village_area")
    public static void areaOfAGeneratedVillageFollowsItsStructure(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Village village = generate(helper, level, AREA_FIRST_CHUNK,
                level.getChunkSource().getGenerator().getBiomeSource(), box -> {
                });
        Structure structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(Settlements.VILLAGE_STRUCTURE).value();
        ChunkPos startChunk = village.start().getChunkPos();
        BoundingBox box = village.start().getBoundingBox();
        level.getChunk(startChunk.x(), startChunk.z()).setStartForStructure(structure, village.start());
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
            for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                level.getChunk(x, z).addReferenceForStructure(structure, startChunk.pack());
            }
        }
        BlockPos heartPos = village.heart();
        BoundingBox wall = VillageReference.of(level, village.start().getPieces()).orElseThrow().area().orElseThrow();
        BlockPos corner = new BlockPos(wall.minX() + 1, heartPos.getY(), wall.minZ() + 1);
        VillageHearts.register(level, heartPos);

        Optional<BlockPos> found = VillageHearts.findAt(level, corner);
        AABB area = VillageHearts.area(level, heartPos);
        double distance = Math.sqrt(heartPos.distSqr(corner));
        VillageHearts.unregister(level, heartPos);
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
            for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                level.getChunk(x, z).setAllReferences(Map.of());
                level.getChunk(x, z).setAllStarts(Map.of());
            }
        }

        helper.assertTrue(distance > WorldConfig.VILLAGE_RADIUS.get(),
                "The corner of the wall must be farther than the village radius: " + distance);
        helper.assertTrue(found.equals(Optional.of(heartPos)),
                "The corner of the wall " + corner + " must be in the village " + heartPos + ": " + found);
        helper.assertTrue(area.contains(corner.getCenter()), "The area " + area + " must contain " + corner);
        helper.succeed();
    }

    /**
     * The plots of the generated villages: a plot with a house has a junction, a free plot has none. The wall keeps
     * the space of each free plot of the plan (see {@link FortifiedVillageStructure.Layout#reserved}): the space is
     * inside the area of the village, and has no palisade.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "fortified_village_plots")
    public static void wallKeepsTheSpaceOfTheFreePlots(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure structure = (FortifiedVillageStructure) level.registryAccess()
                .lookupOrThrow(Registries.STRUCTURE).getOrThrow(Settlements.VILLAGE_STRUCTURE).value();
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        int free = 0;
        for (int i = 0; i < CANDIDATES; i++) {
            ChunkPos chunk = new ChunkPos(FIRST_CHUNK + i * CANDIDATE_STEP, FIRST_CHUNK + CANDIDATE_STEP);
            Optional<FortifiedVillageStructure.Layout> layout = structure.layout(new Structure.GenerationContext(
                    level.registryAccess(), generator, generator.getBiomeSource(),
                    level.getChunkSource().randomState(), level.getStructureManager(), level.getSeed(), chunk, level,
                    biome -> true));
            helper.assertTrue(layout.isPresent(), "The village must start in " + chunk);
            VillageReference reference = VillageReference.of(level, layout.get().allPieces()).orElseThrow();
            BoundingBox area = reference.area().orElseThrow();
            long houses = reference.pieces().stream().map(VillageReference.Piece::template)
                    .filter(FortifiedVillageGameTests::hasPlot).count();
            long built = reference.plots().stream().filter(VillagePlots.Plot::built).count();
            helper.assertTrue(built == houses && built == layout.get().built(), "Each house must have its plot: "
                    + houses + " houses, " + built + " built plots in " + chunk);
            List<BoundingBox> spaces = layout.get().reserved();
            helper.assertTrue(spaces.size() == layout.get().free(), "Each free plot must have a space: "
                    + layout.get().free() + " free plots, " + spaces.size() + " spaces in " + chunk);
            for (BoundingBox space : spaces) {
                free++;
                helper.assertTrue(space.minX() > area.minX() && space.maxX() < area.maxX()
                        && space.minZ() > area.minZ() && space.maxZ() < area.maxZ(),
                        "The space of a free plot must be inside the palisade: " + space + " in " + area);
                boolean palisade = reference.palisadeBlocks().keySet().stream()
                        .anyMatch(pos -> pos.getX() >= space.minX() && pos.getX() <= space.maxX()
                                && pos.getZ() >= space.minZ() && pos.getZ() <= space.maxZ());
                helper.assertFalse(palisade, "The space of a free plot must have no palisade: " + space);
            }
        }
        helper.assertTrue(free > 0, "The villages of the test must have a free plot");
        helper.succeed();
    }

    /**
     * The heart removes the trees in the zones of the clearing of its village: the leaves above the plaza, a mangrove
     * on the flat terrain in front of a gate (its log, its roots and its leaves) and a cactus there. Waterlogged leaves
     * leave their water. The heart keeps the blocks of the structure pieces, the columns of the palisade, the blocks of
     * the players and the trees out of the box of the clearing. It also keeps a stilt under a template piece and a post
     * of a pier, and it removes a tree next to the pier. A layer of snow on removed leaves goes away, and a layer of
     * snow on the ground stays.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "fortified_village_clearing")
    public static void heartClearsTheTreesOfTheVillage(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Village village = generate(helper, level);
        VillageReference generated = VillageReference.of(level, village.start().getPieces()).orElseThrow();
        BoundingBox generatedArea = generated.area().orElseThrow();
        BlockPos heartPos = village.heart();
        // The GameTest world has no water: the reference gets the box of a pier in the band around the area.
        BoundingBox pier = new BoundingBox(generatedArea.maxX() + 1, heartPos.getY() - 4, heartPos.getZ() + 8,
                generatedArea.maxX() + 5, heartPos.getY() + 1, heartPos.getZ() + 10);
        VillageReference reference = generated.withPiers(List.of(pier));
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) level.getBlockEntity(village.heart());
        heart.setRepairReference(reference);
        BoundingBox clearing = VillageClearing.box(reference).orElseThrow();
        for (int x = clearing.minX() >> 4; x <= (clearing.maxX() + 2) >> 4; x++) {
            for (int z = clearing.minZ() >> 4; z <= clearing.maxZ() >> 4; z++) {
                level.getChunk(x, z);
            }
        }
        BlockState log = Blocks.OAK_LOG.defaultBlockState();
        BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState();
        BlockPos aboveHeart = village.heart().above(5);
        BlockPos playerLog = village.heart().offset(2, 5, 2);
        BoundingBox area = reference.area().orElseThrow();
        BlockPos inBand = new BlockPos(area.maxX() + 3, village.heart().getY() + 3, village.heart().getZ());
        BlockPos outOfBand = new BlockPos(clearing.maxX() + 2, village.heart().getY() + 3, village.heart().getZ());
        BlockPos column = reference.palisades().get(0).start().above(12);
        Map.Entry<BlockPos, BlockState> templateLog = VillageRepairs.expectedBlocks(level, reference).entrySet()
                .stream().filter(entry -> entry.getValue().is(BlockTags.LOGS)).findFirst().orElseThrow();
        level.setBlock(aboveHeart, leaves, Block.UPDATE_CLIENTS);
        level.setBlock(playerLog, log, Block.UPDATE_CLIENTS);
        VillageRepairData.get(level).addPlayerBlock(village.heart(), playerLog);
        level.setBlock(inBand, log, Block.UPDATE_CLIENTS);
        BlockPos roots = inBand.above();
        BlockPos wetLeaves = inBand.above(2);
        BlockPos cactus = inBand.above(3);
        level.setBlock(roots, Blocks.MANGROVE_ROOTS.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(wetLeaves, Blocks.MANGROVE_LEAVES.defaultBlockState()
                .setValue(BlockStateProperties.WATERLOGGED, true), Block.UPDATE_CLIENTS);
        level.setBlock(cactus, Blocks.CACTUS.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(outOfBand, log, Block.UPDATE_CLIENTS);
        level.setBlock(column, log, Block.UPDATE_CLIENTS);
        BoundingBox plaza = village.start().getPieces().get(0).getBoundingBox();
        BlockPos stilt = new BlockPos(plaza.minX() + 1, plaza.minY() - 2, plaza.minZ() + 1);
        BlockPos post = new BlockPos(area.maxX() + 3, heartPos.getY() - 2, heartPos.getZ() + 9);
        BlockPos besidePier = post.south(3);
        level.setBlock(stilt, log, Block.UPDATE_CLIENTS);
        level.setBlock(post, log, Block.UPDATE_CLIENTS);
        level.setBlock(besidePier, log, Block.UPDATE_CLIENTS);
        // Natural leaves on the log: the log is a tree.
        BlockPos besidePierLeaves = besidePier.above();
        level.setBlock(besidePierLeaves, leaves, Block.UPDATE_CLIENTS);

        // Snow on the leaves of a tree, and snow on the ground out of the pieces.
        BlockPos snowOnLeaves = aboveHeart.above();
        BlockPos snowOnGround = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                new BlockPos(area.maxX() + 3, 0, village.heart().getZ() + 3));
        level.setBlock(snowOnLeaves, Blocks.SNOW.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(snowOnGround, Blocks.SNOW.defaultBlockState(), Block.UPDATE_CLIENTS);

        heart.clearTrees(level);

        helper.assertTrue(level.getBlockState(snowOnLeaves).isAir(), "The snow on removed leaves must go");
        helper.assertTrue(level.getBlockState(snowOnGround).is(Blocks.SNOW), "The snow on the ground must stay");
        helper.assertTrue(level.getBlockState(aboveHeart).isAir(), "The leaves above the plaza must go");
        helper.assertTrue(level.getBlockState(inBand).isAir(), "A log in front of a gate must go");
        helper.assertTrue(level.getBlockState(roots).isAir(), "The roots of a mangrove must go");
        helper.assertTrue(level.getBlockState(wetLeaves).is(Blocks.WATER), "Waterlogged leaves must leave water");
        helper.assertTrue(level.getBlockState(cactus).isAir(), "A cactus must go");
        helper.assertTrue(level.getBlockState(playerLog).is(Blocks.OAK_LOG), "The log of a player must stay");
        helper.assertTrue(level.getBlockState(outOfBand).is(Blocks.OAK_LOG), "A log out of the band must stay");
        helper.assertTrue(level.getBlockState(column).is(Blocks.OAK_LOG),
                "A log on a column of the palisade must stay");
        helper.assertTrue(level.getBlockState(templateLog.getKey()).equals(templateLog.getValue()),
                "A log of a template must stay: " + templateLog.getKey());
        helper.assertTrue(level.getBlockState(stilt).is(Blocks.OAK_LOG), "A stilt under a template piece must stay");
        helper.assertTrue(level.getBlockState(post).is(Blocks.OAK_LOG), "A post of a pier must stay");
        helper.assertTrue(level.getBlockState(besidePier).isAir(), "A tree next to a pier must go");
        helper.assertTrue(level.getBlockState(besidePierLeaves).isAir(), "The leaves of a tree next to a pier must go");
        helper.succeed();
    }

    /**
     * The heart removes only the trees that are in the way, and it removes them with their leaves. The test puts a tree
     * on a street, a tree against a house, a tree against the palisade, a tree on the approach of a gate, and a tree in
     * a free part of the village, far from the houses, the streets and the wall. After the clearing:
     *
     * <ul>
     *   <li>the tree in the free part stays, with all its leaves.</li>
     *   <li>the other trees go, with all their leaves.</li>
     *   <li>no natural leaves stay with no log at {@link #LEAVES_REACH} blocks or less.</li>
     *   <li>with the gates open, a walk on the ground from the heart goes to the approach of each gate.</li>
     * </ul>
     *
     * <p>The test does the same with giant mushrooms in these places. Then it generates a segment of palisade on a
     * giant mushroom that the game placed first: the column keeps its height.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "fortified_village_trees")
    public static void heartClearsOnlyTheTreesInTheWay(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Village village = generate(helper, level, TREES_FIRST_CHUNK,
                level.getChunkSource().getGenerator().getBiomeSource(), box -> {
                });
        VillageReference reference = VillageReference.of(level, village.start().getPieces()).orElseThrow();
        BoundingBox area = reference.area().orElseThrow();
        BoundingBox clearing = VillageClearing.box(reference).orElseThrow();
        for (int x = clearing.minX() >> 4; x <= clearing.maxX() >> 4; x++) {
            for (int z = clearing.minZ() >> 4; z <= clearing.maxZ() >> 4; z++) {
                level.getChunk(x, z);
            }
        }
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) level.getBlockEntity(village.heart());
        heart.setRepairReference(reference);
        List<BoundingBox> pieces = reference.pieces().stream().map(piece -> level.getStructureManager()
                .getOrCreate(piece.template()).getBoundingBox(new StructurePlaceSettings()
                        .setRotation(piece.rotation()), piece.origin())).toList();
        Set<Long> streets = new HashSet<>();
        reference.streetColumns().forEach(column -> streets.add(ChunkPos.pack(column.getX(), column.getZ())));
        for (BoundingBox path : reference.paths()) {
            addColumns(streets, path, 0);
        }
        Set<Long> palisade = new HashSet<>();
        reference.palisadeBlocks().keySet().forEach(pos -> palisade.add(ChunkPos.pack(pos.getX(), pos.getZ())));

        // The free part: far from the pieces, the streets, the palisade and the flat terrain of the gates.
        Set<Long> near = new HashSet<>();
        pieces.forEach(box -> addColumns(near, box, FREE_DISTANCE));
        reference.gateFronts().forEach(box -> addColumns(near, box, FREE_DISTANCE));
        for (Set<Long> columns : List.of(streets, palisade)) {
            for (long column : columns) {
                addColumns(near, new BoundingBox(ChunkPos.getX(column), 0, ChunkPos.getZ(column),
                        ChunkPos.getX(column), 0, ChunkPos.getZ(column)), FREE_DISTANCE);
            }
        }
        BlockPos free = findColumn(level, area, (x, z) -> !near.contains(ChunkPos.pack(x, z)))
                .orElseThrow(() -> new IllegalStateException("The village must have a free part"));
        // A street column, out of the pieces and far from the palisade.
        Set<Long> nearPieces = new HashSet<>();
        pieces.forEach(box -> addColumns(nearPieces, box, CROWN + 2));
        Set<Long> nearWall = new HashSet<>();
        palisade.forEach(column -> addColumns(nearWall, new BoundingBox(ChunkPos.getX(column), 0,
                ChunkPos.getZ(column), ChunkPos.getX(column), 0, ChunkPos.getZ(column)), CROWN + 4));
        BlockPos street = findColumn(level, area, (x, z) -> streets.contains(ChunkPos.pack(x, z))
                && !nearPieces.contains(ChunkPos.pack(x, z)) && !nearWall.contains(ChunkPos.pack(x, z)))
                .orElseThrow(() -> new IllegalStateException("The village must have a street out of the pieces"));
        // A column next to a house: out of the pieces, the streets and the palisade.
        Set<Long> nearStreets = new HashSet<>();
        for (long column : streets) {
            addColumns(nearStreets, new BoundingBox(ChunkPos.getX(column), 0, ChunkPos.getZ(column),
                    ChunkPos.getX(column), 0, ChunkPos.getZ(column)), 1);
        }
        BlockPos house = null;
        for (int i = 0; i < reference.pieces().size() && house == null; i++) {
            if (!hasPlot(reference.pieces().get(i).template())) {
                continue;
            }
            BoundingBox box = pieces.get(i);
            int midX = (box.minX() + box.maxX()) / 2;
            int midZ = (box.minZ() + box.maxZ()) / 2;
            for (BlockPos side : List.of(new BlockPos(box.minX() - 1, 0, midZ), new BlockPos(box.maxX() + 1, 0, midZ),
                    new BlockPos(midX, 0, box.minZ() - 1), new BlockPos(midX, 0, box.maxZ() + 1))) {
                long column = ChunkPos.pack(side.getX(), side.getZ());
                if (house == null && pieces.stream().noneMatch(other -> isInColumns(other, side))
                        && !nearStreets.contains(column) && !nearWall.contains(column)
                        && level.getBlockState(ground(level, side)).isAir()) {
                    house = ground(level, side);
                }
            }
        }
        helper.assertTrue(house != null, "A house must have a free column next to it");
        // A column 2 blocks out of the palisade, out of the pieces and of the flat terrain of the gates.
        Set<Long> fronts = new HashSet<>();
        reference.gateFronts().forEach(box -> addColumns(fronts, box, VillageClearing.GATE_MARGIN + CROWN));
        BlockPos wall = null;
        for (VillageReference.Palisade segment : reference.palisades()) {
            for (int i = 0; i < segment.bases().size() && wall == null; i++) {
                BlockPos column = segment.start().offset(segment.stepX() * i, 0, segment.stepZ() * i);
                BlockPos out = column.offset(segment.stepZ() * 2, 0, segment.stepX() * 2);
                if (out.distSqr(village.heart().atY(0)) < column.distSqr(village.heart().atY(0))) {
                    out = column.offset(-segment.stepZ() * 2, 0, -segment.stepX() * 2);
                }
                long key = ChunkPos.pack(out.getX(), out.getZ());
                BlockPos base = ground(level, out);
                if (!nearPieces.contains(key) && !fronts.contains(key) && level.getBlockState(base).isAir()) {
                    wall = base;
                }
            }
        }
        helper.assertTrue(wall != null, "The palisade must have a free column out of it");
        List<BlockPos> fenceGates = wallFenceGates(level, reference);
        helper.assertTrue(!fenceGates.isEmpty(), "The village must have gates");
        BlockPos approach = ground(level, approachOf(fenceGates.get(0), area));

        List<BlockPos> freeTree = tree(level, free);
        Map<String, List<BlockPos>> inTheWay = Map.of("street", tree(level, street), "house", tree(level, house),
                "palisade", tree(level, wall), "approach", tree(level, approach));

        heart.clearTrees(level);

        List<BlockPos> lost = freeTree.stream().filter(pos -> level.getBlockState(pos).isAir()).toList();
        helper.assertTrue(lost.isEmpty(), "The tree in the free part " + free + " must stay: " + lost);
        inTheWay.forEach((zone, blocks) -> {
            List<BlockPos> left = blocks.stream().filter(pos -> !level.getBlockState(pos).isAir()).toList();
            helper.assertTrue(left.isEmpty(), "The tree in the way (" + zone + ") must go with its leaves: " + left);
        });
        freeTree.forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
        List<BlockPos> freeMushroom = mushroom(level, free);
        Map<String, List<BlockPos>> mushrooms = Map.of("street", mushroom(level, street), "house",
                mushroom(level, house), "palisade", mushroom(level, wall), "approach", mushroom(level, approach));

        helper.assertTrue(VillageClearing.clear(level, village.heart(), reference).isPresent(),
                "The chunks of the village must be ready");

        List<BlockPos> lostMushroom = freeMushroom.stream().filter(pos -> level.getBlockState(pos).isAir()).toList();
        helper.assertTrue(!freeMushroom.isEmpty() && lostMushroom.isEmpty(),
                "The giant mushroom in the free part " + free + " must stay: " + lostMushroom);
        mushrooms.forEach((zone, blocks) -> {
            List<BlockPos> left = blocks.stream().filter(pos -> !level.getBlockState(pos).isAir()).toList();
            helper.assertTrue(!blocks.isEmpty() && left.isEmpty(),
                    "The giant mushroom in the way (" + zone + ") must go: " + left);
        });
        assertPalisadeStaysLow(helper, village, new BlockPos(clearing.maxX() + 2 * SPIKE_HEIGHT, 0,
                village.heart().getZ()));
        Map<BlockPos, BlockState> expected = VillageRepairs.expectedBlocks(level, reference);
        List<BlockPos> leaves = blocksIn(level, clearing, state -> state.is(BlockTags.LEAVES)
                && !state.getValue(LeavesBlock.PERSISTENT));
        List<BlockPos> alone = leaves.stream().filter(pos -> !expected.containsKey(pos) && !hasLogNear(level, pos))
                .toList();
        helper.assertTrue(alone.isEmpty(), "No leaves must stay with no log near them: " + alone);

        for (BlockPos gate : fenceGates) {
            level.setBlock(gate, level.getBlockState(gate).setValue(FenceGateBlock.OPEN, true), Block.UPDATE_CLIENTS);
        }
        Set<Long> reached = reachedColumns(level, village.heart(), clearing);
        for (BlockPos gate : fenceGates) {
            BlockPos point = approachOf(gate, area);
            helper.assertTrue(reached.contains(ChunkPos.pack(point.getX(), point.getZ())),
                    "A walk from the heart must go to the approach of the gate " + gate + ": " + point);
        }
        helper.succeed();
    }

    /**
     * The heart removes the ice spikes in the way. The test puts an ice spike across the line of the palisade and an
     * ice spike in a house, as the game puts them after the structures: packed ice in the positions with air, up to
     * {@link #SPIKE_HEIGHT} blocks above the ground, and in the dirt under the ground. After the clearing:
     *
     * <ul>
     *   <li>no packed ice stays above the base of the palisade, on the line and {@link VillageClearing#WALL_SIDE}
     *       blocks on each side of it.</li>
     *   <li>no packed ice stays above the lowest layer of the house, in its box and
     *       {@link VillageClearing#PIECE_MARGIN} blocks around it.</li>
     *   <li>the packed ice under the ground stays: the clearing makes no hole.</li>
     *   <li>the palisade has all its blocks in the spike: the wall has no gap.</li>
     * </ul>
     *
     * <p>Then the test generates a segment of palisade in an ice spike that the game placed first. The column keeps its
     * height: it does not go up to the top of the spike.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "fortified_village_spikes")
    public static void heartClearsTheIceSpikesInTheWay(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Village village = generate(helper, level, SPIKES_FIRST_CHUNK,
                level.getChunkSource().getGenerator().getBiomeSource(), box -> {
                });
        VillageReference reference = VillageReference.of(level, village.start().getPieces()).orElseThrow();
        BoundingBox clearing = VillageClearing.box(reference).orElseThrow();
        for (int x = clearing.minX() >> 4; x <= clearing.maxX() >> 4; x++) {
            for (int z = clearing.minZ() >> 4; z <= clearing.maxZ() >> 4; z++) {
                level.getChunk(x, z);
            }
        }
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) level.getBlockEntity(village.heart());
        heart.setRepairReference(reference);
        List<BoundingBox> pieces = reference.pieces().stream().map(piece -> level.getStructureManager()
                .getOrCreate(piece.template()).getBoundingBox(new StructurePlaceSettings()
                        .setRotation(piece.rotation()), piece.origin())).toList();

        // A column of the palisade far from the pieces and from the flat terrain of the gates.
        Set<Long> nearPieces = new HashSet<>();
        pieces.forEach(box -> addColumns(nearPieces, box, VillageClearing.PIECE_MARGIN + SPIKE_RADIUS + 1));
        Set<Long> fronts = new HashSet<>();
        reference.gateFronts().forEach(box -> addColumns(fronts, box, VillageClearing.GATE_MARGIN + SPIKE_RADIUS + 1));
        Map<Long, Integer> bases = new HashMap<>();
        for (VillageReference.Palisade segment : reference.palisades()) {
            for (int i = 0; i < segment.bases().size(); i++) {
                bases.merge(ChunkPos.pack(segment.start().getX() + segment.stepX() * i,
                        segment.start().getZ() + segment.stepZ() * i), segment.bases().get(i), Math::min);
            }
        }
        BlockPos wall = null;
        for (Map.Entry<Long, Integer> column : bases.entrySet()) {
            if (wall == null && !nearPieces.contains(column.getKey()) && !fronts.contains(column.getKey())) {
                wall = new BlockPos(ChunkPos.getX(column.getKey()), column.getValue(), ChunkPos.getZ(column.getKey()));
            }
        }
        helper.assertTrue(wall != null, "The palisade must have a column far from the pieces and the gates");
        BlockPos wallColumn = wall;
        // A house: the middle of its box.
        BoundingBox house = null;
        for (int i = 0; i < reference.pieces().size() && house == null; i++) {
            if (hasPlot(reference.pieces().get(i).template())) {
                house = pieces.get(i);
            }
        }
        helper.assertTrue(house != null, "The village must have a house");
        BoundingBox houseBox = house;

        Map<BlockPos, BlockState> palisade = new HashMap<>();
        reference.palisadeBlocks().forEach((pos, state) -> {
            if (Math.abs(pos.getX() - wallColumn.getX()) <= SPIKE_RADIUS + 1
                    && Math.abs(pos.getZ() - wallColumn.getZ()) <= SPIKE_RADIUS + 1) {
                palisade.put(pos, state);
            }
        });
        List<BlockPos> wallRoots = iceSpike(level, wallColumn.getX(), wallColumn.getZ(),
                ground(level, wallColumn.offset(SPIKE_RADIUS + 2, 0, SPIKE_RADIUS + 2)).getY() - 1);
        List<BlockPos> houseRoots = iceSpike(level, houseBox.getCenter().getX(), houseBox.getCenter().getZ(),
                houseBox.minY());
        BoundingBox houseZone = houseBox.inflatedBy(VillageClearing.PIECE_MARGIN);
        Predicate<BlockPos> inWallBand = pos -> {
            for (int dx = -VillageClearing.WALL_SIDE; dx <= VillageClearing.WALL_SIDE; dx++) {
                for (int dz = -VillageClearing.WALL_SIDE; dz <= VillageClearing.WALL_SIDE; dz++) {
                    if (bases.containsKey(ChunkPos.pack(pos.getX() + dx, pos.getZ() + dz))) {
                        return true;
                    }
                }
            }
            return false;
        };
        BoundingBox wallSpike = new BoundingBox(wallColumn.getX() - SPIKE_RADIUS, wallColumn.getY() + 1,
                wallColumn.getZ() - SPIKE_RADIUS, wallColumn.getX() + SPIKE_RADIUS,
                wallColumn.getY() + SPIKE_HEIGHT + PalisadeHeights.LOGS, wallColumn.getZ() + SPIKE_RADIUS);
        BoundingBox houseSpike = new BoundingBox(houseZone.minX(), houseBox.minY() + 1, houseZone.minZ(),
                houseZone.maxX(), houseBox.minY() + SPIKE_HEIGHT + houseBox.getYSpan(), houseZone.maxZ());
        Predicate<BlockState> ice = state -> state.is(Blocks.PACKED_ICE);
        List<BlockPos> wallIce = blocksIn(level, wallSpike, ice).stream().filter(inWallBand).toList();
        List<BlockPos> houseIce = blocksIn(level, houseSpike, ice).stream().filter(houseZone::isInside).toList();
        helper.assertTrue(wallIce.size() > SPIKE_HEIGHT && houseIce.size() > SPIKE_HEIGHT,
                "The test must put the spikes in the zones: " + wallIce.size() + " and " + houseIce.size());

        heart.clearTrees(level);

        wallIce = blocksIn(level, wallSpike, ice).stream().filter(inWallBand).toList();
        helper.assertTrue(wallIce.isEmpty(), "No packed ice must stay above the base of the palisade: "
                + summary(wallIce));
        houseIce = blocksIn(level, houseSpike, ice).stream().filter(houseZone::isInside).toList();
        helper.assertTrue(houseIce.isEmpty(), "No packed ice must stay in the house and its margin: "
                + summary(houseIce));
        List<BlockPos> holes = new ArrayList<>(wallRoots);
        holes.addAll(houseRoots);
        holes.removeIf(pos -> level.getBlockState(pos).is(Blocks.PACKED_ICE));
        helper.assertTrue(holes.isEmpty(), "The packed ice under the ground must stay: " + summary(holes));
        helper.assertTrue(!palisade.isEmpty(), "The spike must be on the palisade");
        palisade.forEach((pos, state) -> helper.assertTrue(level.getBlockState(pos).is(state.getBlock()),
                "The palisade must have no gap in the spike: " + pos + " " + level.getBlockState(pos)));

        // A segment of palisade in an ice spike that the game placed first.
        PalisadePiece segment = village.start().getPieces().stream().filter(PalisadePiece.class::isInstance)
                .map(PalisadePiece.class::cast).findFirst().orElseThrow();
        BlockPos aloneColumn = new BlockPos(clearing.maxX() + 2 * SPIKE_HEIGHT, 0, village.heart().getZ());
        for (int dz = -1; dz <= 1; dz++) {
            level.getChunk(aloneColumn.offset(SPIKE_RADIUS, 0, dz * SPIKE_RADIUS));
            level.getChunk(aloneColumn.offset(-SPIKE_RADIUS, 0, dz * SPIKE_RADIUS));
        }
        BlockPos alone = ground(level, aloneColumn);
        int base = alone.getY() - 1;
        iceSpike(level, alone.getX(), alone.getZ(), base);
        PalisadePiece inSpike = new PalisadePiece(alone.getX(), alone.getZ() - 1, 0, 1, new int[] {base, base, base},
                segment.blocks());
        inSpike.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(),
                inSpike.getBoundingBox(), ChunkPos.containing(alone), alone);
        helper.assertTrue(level.getBlockState(alone.atY(base + PalisadeHeights.LOGS)).is(segment.blocks().log()
                .getBlock()), "The column in the spike must have its logs");
        helper.assertTrue(!level.getBlockState(alone.atY(base + PalisadeHeights.LOGS + 2)).is(BlockTags.LOGS),
                "The column in the spike must keep its height: " + columnStates(level, alone, base));
        helper.succeed();
    }

    /** The number of positions of a list and its first 8 positions, for the message of a test. */
    private static String summary(List<BlockPos> positions) {
        return positions.size() + " " + positions.subList(0, Math.min(8, positions.size()));
    }

    /** The blocks of a column of palisade, from its base to 4 blocks above its logs, for the message of a test. */
    private static List<String> columnStates(ServerLevel level, BlockPos column, int base) {
        List<String> states = new ArrayList<>();
        for (int y = base - 1; y <= base + PalisadeHeights.LOGS + 4; y++) {
            states.add(y + " " + level.getBlockState(column.atY(y)).getBlock());
        }
        return states;
    }

    /**
     * Puts an ice spike on a column, as the game does: packed ice in the positions with air or a replaceable block, up
     * to {@link #SPIKE_HEIGHT} blocks above the ground and {@link #SPIKE_RADIUS} blocks around the column, smaller to
     * the top. Under the ground, the dirt of the middle column and of its 4 sides becomes packed ice, down to
     * {@link #SPIKE_ROOT} blocks.
     *
     * @return the positions of the packed ice under the ground
     */
    private static List<BlockPos> iceSpike(ServerLevel level, int x, int z, int ground) {
        BlockState ice = Blocks.PACKED_ICE.defaultBlockState();
        for (int dy = 1; dy <= SPIKE_HEIGHT; dy++) {
            int radius = SPIKE_RADIUS - (dy - 1) * SPIKE_RADIUS / SPIKE_HEIGHT;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    BlockPos pos = new BlockPos(x + dx, ground + dy, z + dz);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir() || (state.canBeReplaced() && state.getFluidState().isEmpty())) {
                        level.setBlock(pos, ice, Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
        List<BlockPos> roots = new ArrayList<>();
        for (BlockPos column : List.of(new BlockPos(x, 0, z), new BlockPos(x + 1, 0, z), new BlockPos(x - 1, 0, z),
                new BlockPos(x, 0, z + 1), new BlockPos(x, 0, z - 1))) {
            for (int dy = 0; dy < SPIKE_ROOT; dy++) {
                BlockPos pos = column.atY(ground - dy);
                if (level.getBlockState(pos).is(BlockTags.SUBSTRATE_OVERWORLD)) {
                    level.setBlock(pos, ice, Block.UPDATE_CLIENTS);
                    roots.add(pos);
                }
            }
        }
        return roots;
    }

    /** Adds the columns of a box, larger by a margin, as {@link ChunkPos#pack(int, int)} of their X and Z. */
    private static void addColumns(Set<Long> columns, BoundingBox box, int margin) {
        for (int x = box.minX() - margin; x <= box.maxX() + margin; x++) {
            for (int z = box.minZ() - margin; z <= box.maxZ() + margin; z++) {
                columns.add(ChunkPos.pack(x, z));
            }
        }
    }

    /** True if a column is in a box on the horizontal plane. */
    private static boolean isInColumns(BoundingBox box, BlockPos column) {
        return column.getX() >= box.minX() && column.getX() <= box.maxX() && column.getZ() >= box.minZ()
                && column.getZ() <= box.maxZ();
    }

    /** The first free position above the ground of a column. */
    private static BlockPos ground(ServerLevel level, BlockPos column) {
        return new BlockPos(column.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(),
                column.getZ()), column.getZ());
    }

    /** The first column of an area that passes a test, with air on its ground: the base of a tree. */
    private static Optional<BlockPos> findColumn(ServerLevel level, BoundingBox area,
            BiPredicate<Integer, Integer> test) {
        for (int x = area.minX(); x <= area.maxX(); x++) {
            for (int z = area.minZ(); z <= area.maxZ(); z++) {
                if (test.test(x, z)) {
                    BlockPos base = ground(level, new BlockPos(x, 0, z));
                    if (level.getBlockState(base).isAir()) {
                        return Optional.of(base);
                    }
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Puts a tree on a base: a trunk of {@link #TRUNK} logs, and natural leaves around its top. The tree takes only the
     * positions with air.
     *
     * @return the positions of the blocks of the tree
     */
    private static List<BlockPos> tree(ServerLevel level, BlockPos base) {
        return tree(level, base, Blocks.OAK_LOG.defaultBlockState(),
                Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1));
    }

    /** Puts a giant mushroom on a base, with the shape of {@link #tree(ServerLevel, BlockPos)}. */
    private static List<BlockPos> mushroom(ServerLevel level, BlockPos base) {
        return tree(level, base, Blocks.MUSHROOM_STEM.defaultBlockState(),
                Blocks.RED_MUSHROOM_BLOCK.defaultBlockState());
    }

    /** Generates a segment of palisade on a giant mushroom: the column must not go up on the mushroom. */
    private static void assertPalisadeStaysLow(GameTestHelper helper, Village village, BlockPos column) {
        ServerLevel level = helper.getLevel();
        for (int dz = -1; dz <= 1; dz++) {
            level.getChunk(column.offset(CROWN, 0, dz * CROWN));
            level.getChunk(column.offset(-CROWN, 0, dz * CROWN));
        }
        BlockPos alone = ground(level, column);
        int base = alone.getY() - 1;
        mushroom(level, alone);
        PalisadeBlocks blocks = village.start().getPieces().stream().filter(PalisadePiece.class::isInstance)
                .map(PalisadePiece.class::cast).findFirst().orElseThrow().blocks();
        PalisadePiece segment = new PalisadePiece(alone.getX(), alone.getZ() - 1, 0, 1, new int[] {base, base, base},
                blocks);
        segment.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(),
                segment.getBoundingBox(), ChunkPos.containing(alone), alone);
        helper.assertTrue(level.getBlockState(alone.atY(base + PalisadeHeights.LOGS)).is(blocks.log().getBlock())
                && !level.getBlockState(alone.atY(base + PalisadeHeights.LOGS + 2)).is(BlockTags.LOGS),
                "The column on the giant mushroom must keep its height: " + columnStates(level, alone, base));
    }

    /**
     * Puts a tree on a base, as {@link #tree(ServerLevel, BlockPos)}, with the blocks of its trunk and of its crown.
     */
    private static List<BlockPos> tree(ServerLevel level, BlockPos base, BlockState log, BlockState leaves) {
        List<BlockPos> blocks = new ArrayList<>();
        for (int y = 0; y < TRUNK; y++) {
            BlockPos pos = base.above(y);
            if (level.getBlockState(pos).isAir()) {
                level.setBlock(pos, log, Block.UPDATE_CLIENTS);
                blocks.add(pos);
            }
        }
        BlockPos top = base.above(TRUNK - 1);
        for (BlockPos pos : BlockPos.betweenClosed(top.offset(-CROWN, -1, -CROWN), top.offset(CROWN, 1, CROWN))) {
            if (level.getBlockState(pos).isAir()) {
                level.setBlock(pos, leaves, Block.UPDATE_CLIENTS);
                blocks.add(pos.immutable());
            }
        }
        BlockPos crest = top.above(2);
        if (level.getBlockState(crest).isAir()) {
            level.setBlock(crest, leaves, Block.UPDATE_CLIENTS);
            blocks.add(crest);
        }
        return blocks;
    }

    /** True if a log is at {@link #LEAVES_REACH} steps or less from a position. */
    private static boolean hasLogNear(ServerLevel level, BlockPos pos) {
        for (BlockPos near : BlockPos.withinManhattan(pos, LEAVES_REACH, LEAVES_REACH, LEAVES_REACH)) {
            if (near.distManhattan(pos) <= LEAVES_REACH && level.getBlockState(near).is(BlockTags.LOGS)) {
                return true;
            }
        }
        return false;
    }

    /**
     * A village in the grove has no powder snow on its terrain. The test puts a layer of powder snow on the flat
     * terrain, as the surface of the grove, and generates a village of the grove on it. Under the buildings, the
     * foundations replace the powder snow. Then the heart replaces the other powder snow of the area and of the band
     * around it with snow blocks: the streets, the terrain between the buildings, the flat terrain and the approaches
     * of the gates. A layer of snow stays, the powder snow of a player stays, and the powder snow out of the band
     * stays. With the gates open, a walk on the ground from the heart goes to the approach of each gate.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "fortified_village_snow")
    public static void groveVillageHasNoPowderSnow(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Holder<Biome> grove = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.GROVE);
        BlockState powder = Blocks.POWDER_SNOW.defaultBlockState();
        Village village = generate(helper, level, SNOW_FIRST_CHUNK, new FixedBiomeSource(grove), box -> {
            for (int x = box.minX() - SNOW_MARGIN; x <= box.maxX() + SNOW_MARGIN; x++) {
                for (int z = box.minZ() - SNOW_MARGIN; z <= box.maxZ() + SNOW_MARGIN; z++) {
                    int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                    for (int depth = 0; depth < POWDER_DEPTH; depth++) {
                        level.setBlock(new BlockPos(x, top - depth, z), powder, Block.UPDATE_CLIENTS);
                    }
                }
            }
        });
        VillageReference reference = VillageReference.of(level, village.start().getPieces()).orElseThrow();
        helper.assertTrue(reference.pieces().stream().noneMatch(piece -> ofVariant(piece.template(), "plains")),
                "The village of the grove must not use the pieces of the plains");
        BoundingBox area = reference.area().orElseThrow();
        BoundingBox snowBox = VillageClearing.snowBox(reference).orElseThrow();
        helper.assertTrue(!blocksIn(level, area, state -> state.is(Blocks.POWDER_SNOW)).isEmpty(),
                "Before the clearing, the area of the village must have powder snow");
        BoundingBox plaza = village.start().getPieces().get(0).getBoundingBox();
        BlockPos underPlaza = new BlockPos(plaza.minX() + 1, plaza.minY() - 1, plaza.minZ() + 1);
        helper.assertTrue(!level.getBlockState(underPlaza).is(Blocks.POWDER_SNOW),
                "The foundation of the plaza must replace the powder snow: " + level.getBlockState(underPlaza));

        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) level.getBlockEntity(village.heart());
        heart.setRepairReference(reference);
        int edgeZ = village.heart().getZ() + 1;
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, area.maxX() + 3, edgeZ) - 1;
        BlockPos layerBase = new BlockPos(area.maxX() + 3, top, edgeZ);
        BlockPos layer = layerBase.above();
        level.setBlock(layer, Blocks.SNOW.defaultBlockState(), Block.UPDATE_CLIENTS);
        BlockPos playerPowder = layerBase.south(4);
        VillageRepairData.get(level).addPlayerBlock(village.heart(), playerPowder);
        BlockPos outOfBand = new BlockPos(snowBox.maxX() + 2, top, edgeZ);
        helper.assertTrue(level.getBlockState(layerBase).is(Blocks.POWDER_SNOW)
                && level.getBlockState(playerPowder).is(Blocks.POWDER_SNOW)
                && level.getBlockState(outOfBand).is(Blocks.POWDER_SNOW), "The band must have powder snow");

        heart.clearTrees(level);
        helper.assertTrue(level.getBlockState(layerBase).is(Blocks.POWDER_SNOW),
                "The removal of the trees and the replacement of the powder snow must occur in 2 calls");
        heart.clearTrees(level);

        List<BlockPos> left = blocksIn(level, snowBox, state -> state.is(Blocks.POWDER_SNOW));
        helper.assertTrue(left.equals(List.of(playerPowder)), "Only the powder snow of the player must stay: " + left);
        helper.assertTrue(level.getBlockState(layerBase).is(Blocks.SNOW_BLOCK),
                "The powder snow must change to a snow block: " + level.getBlockState(layerBase));
        helper.assertTrue(level.getBlockState(layer).is(Blocks.SNOW), "The layer of snow must stay");
        helper.assertTrue(level.getBlockState(outOfBand).is(Blocks.POWDER_SNOW),
                "The powder snow out of the band must stay");

        List<BlockPos> fenceGates = wallFenceGates(level, reference);
        helper.assertTrue(fenceGates.size() == 4 * 3, "Each gate must have 3 fence gates: " + fenceGates.size());
        for (BlockPos gate : fenceGates) {
            level.setBlock(gate, level.getBlockState(gate).setValue(FenceGateBlock.OPEN, true), Block.UPDATE_CLIENTS);
        }
        Set<Long> reached = reachedColumns(level, village.heart(), snowBox);
        for (BlockPos gate : fenceGates) {
            BlockPos approach = approachOf(gate, area);
            helper.assertTrue(reached.contains(ChunkPos.pack(approach.getX(), approach.getZ())),
                    "A walk from the heart must go to the approach of the gate " + gate + ": " + approach);
        }
        helper.succeed();
    }

    /**
     * A heart of an earlier save removed its trees and has no flag of the powder snow. The next clearing replaces the
     * powder snow once and does not remove the trees again.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "fortified_village_old_save")
    public static void oldHeartReplacesThePowderSnowOnce(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Village village = generate(helper, level, OLD_SAVE_FIRST_CHUNK,
                level.getChunkSource().getGenerator().getBiomeSource(), box -> {
                });
        VillageReference reference = VillageReference.of(level, village.start().getPieces()).orElseThrow();
        BoundingBox area = reference.area().orElseThrow();
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) level.getBlockEntity(village.heart());
        CompoundTag tag = heart.saveWithoutMetadata(level.registryAccess());
        tag.putBoolean("Cleared", true);
        tag.remove("SnowCleared");
        heart.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        heart.setRepairReference(reference);
        int z = village.heart().getZ() + 1;
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, area.maxX() + 3, z) - 1;
        BlockPos powder = new BlockPos(area.maxX() + 3, top, z);
        BlockPos log = powder.above(3);
        level.setBlock(powder, Blocks.POWDER_SNOW.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(log, Blocks.OAK_LOG.defaultBlockState(), Block.UPDATE_CLIENTS);

        heart.clearTrees(level);
        helper.assertTrue(level.getBlockState(powder).is(Blocks.SNOW_BLOCK),
                "The heart must replace the powder snow: " + level.getBlockState(powder));
        helper.assertTrue(level.getBlockState(log).is(Blocks.OAK_LOG), "The heart must not remove the trees again");

        level.setBlock(powder, Blocks.POWDER_SNOW.defaultBlockState(), Block.UPDATE_CLIENTS);
        heart.clearTrees(level);
        helper.assertTrue(level.getBlockState(powder).is(Blocks.POWDER_SNOW),
                "The heart must replace the powder snow once");
        level.setBlock(powder, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.removeBlock(log, false);
        helper.succeed();
    }

    /** A generated village and the position of its heart. */
    private record Village(StructureStart start, BlockPos heart) {
    }

    /** The result of a walk: the number of positions, and a position out of the palisade, if any. */
    private record Walk(int positions, Optional<BlockPos> exit) {
    }

    /**
     * Generates a village and places it in the level. The village goes to the first candidate chunk where no other
     * structure is: the GameTest world generates the vanilla villages.
     */
    private static Village generate(GameTestHelper helper, ServerLevel level) {
        return generate(helper, level, FIRST_CHUNK, level.getChunkSource().getGenerator().getBiomeSource(), box -> {
        });
    }

    /**
     * Generates a village and places it in the level, from a first candidate chunk and with a source of biomes. The
     * action changes the terrain of the box of the village before the placement of its pieces.
     */
    private static Village generate(GameTestHelper helper, ServerLevel level, int firstChunkZ, BiomeSource biomes,
            Consumer<BoundingBox> beforePlacement) {
        Structure structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(Settlements.VILLAGE_STRUCTURE).value();
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        for (int i = 0; i < CANDIDATES; i++) {
            ChunkPos chunk = new ChunkPos(FIRST_CHUNK + i * CANDIDATE_STEP, firstChunkZ);
            StructureStart start = structure.generate(Holder.direct(structure), level.dimension(),
                    level.registryAccess(), generator, biomes,
                    level.getChunkSource().randomState(), level.getServer().getStructureManager(), level.getSeed(),
                    chunk, 0, level, biome -> true);
            helper.assertTrue(start.isValid(), "The village must start in " + chunk);
            BoundingBox box = start.getBoundingBox();
            if (hasOtherStructures(level, box)) {
                continue;
            }
            beforePlacement.accept(box);
            for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
                for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                    start.placeInChunk(level, level.structureManager(), generator, level.getRandom(),
                            new BoundingBox(x << 4, level.getMinY(), z << 4, (x << 4) + 15,
                                    (level.getMaxY() + 1), (z << 4) + 15),
                            new ChunkPos(x, z));
                }
            }
            BoundingBox plaza = start.getPieces().get(0).getBoundingBox();
            BlockPos heart = new BlockPos((plaza.minX() + plaza.maxX()) / 2, plaza.minY() + 1,
                    (plaza.minZ() + plaza.maxZ()) / 2);
            return new Village(start, heart);
        }
        throw new IllegalStateException("No candidate chunk is free of other structures");
    }

    /** The column in front of a gate, {@link #GATE_APPROACH} blocks out of the nearest side of the area. */
    private static BlockPos approachOf(BlockPos gate, BoundingBox area) {
        Map<Direction, Integer> distances = Map.of(Direction.WEST, gate.getX() - area.minX(), Direction.EAST,
                area.maxX() - gate.getX(), Direction.NORTH, gate.getZ() - area.minZ(), Direction.SOUTH,
                area.maxZ() - gate.getZ());
        Direction out = distances.entrySet().stream().min(Map.Entry.comparingByValue()).orElseThrow().getKey();
        int distance = distances.get(out) + GATE_APPROACH;
        return gate.relative(out, distance);
    }

    /**
     * The columns that a walk on the ground from a position next to the heart reaches in a box, as {@link
     * ChunkPos#pack(int, int)} of their X and Z. The steps are the steps of {@link #walk}.
     */
    static Set<Long> reachedColumns(ServerLevel level, BlockPos heart, BoundingBox box) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos start = heart.relative(direction);
            if (canStand(level, start) && seen.add(start)) {
                queue.add(start);
            }
        }
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos side = pos.relative(direction);
                if (side.getX() >= box.minX() && side.getX() <= box.maxX() && side.getZ() >= box.minZ()
                        && side.getZ() <= box.maxZ()) {
                    step(level, pos, side).filter(seen::add).ifPresent(queue::add);
                }
            }
        }
        Set<Long> columns = new HashSet<>();
        seen.forEach(pos -> columns.add(ChunkPos.pack(pos.getX(), pos.getZ())));
        return columns;
    }

    /** True if a chunk of a box has a structure, or a part of one. The method generates the chunks. */
    private static boolean hasOtherStructures(ServerLevel level, BoundingBox box) {
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
            for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                if (!level.getChunk(x, z).getAllReferences().isEmpty()) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * The layout of a village: for each piece, the name of its template (or the type of the piece for the wall), its
     * rotation and its box.
     */
    private static List<String> layout(ServerLevel level, List<StructurePiece> pieces) {
        return pieces.stream().map(piece -> (piece instanceof PoolElementStructurePiece element
                ? VillageReference.templateOf(level, element.getElement()).map(FortifiedVillageGameTests::name)
                        .orElse("")
                : piece.getClass().getSimpleName()) + " " + piece.getRotation() + " " + piece.getBoundingBox())
                .toList();
    }

    /**
     * The fence gates of the gates of the wall: the fence gates in the gate pieces of a reference. The pen of a job
     * building also has a fence gate, and it is not a gate of the wall.
     */
    private static List<BlockPos> wallFenceGates(ServerLevel level, VillageReference reference) {
        List<BlockPos> gates = new ArrayList<>();
        for (VillageReference.Piece piece : reference.pieces()) {
            if (name(piece.template()).equals(GATE)) {
                BoundingBox box = level.getStructureManager().getOrCreate(piece.template()).getBoundingBox(
                        new StructurePlaceSettings().setRotation(piece.rotation()), piece.origin());
                gates.addAll(blocksIn(level, box, state -> state.getBlock() instanceof FenceGateBlock));
            }
        }
        return gates;
    }

    /** The number of pieces of a template, in the folder of any variant. */
    private static long count(VillageReference reference, String template) {
        return reference.pieces().stream().filter(piece -> name(piece.template()).equals(template)).count();
    }

    /**
     * True if a template is a piece of a biome variant: a piece of the folder of the variant in the village, or a
     * catalogue building in the folder of the variant.
     */
    private static boolean ofVariant(Identifier template, String variant) {
        String path = template.getPath();
        return path.startsWith("village/" + variant + "/")
                || (path.startsWith(CATALOGUE) && path.contains("/" + variant + "/"));
    }

    /** True if a template has a plot: a house, a house-workshop or a catalogue building. */
    private static boolean hasPlot(Identifier template) {
        return HOUSES.contains(name(template)) || name(template).startsWith("job_")
                || template.getPath().startsWith(CATALOGUE);
    }

    /** The name of a template with no folder, for example {@code tower} for {@code village/plains/tower}. */
    private static String name(Identifier template) {
        String path = template.getPath();
        return path.substring(path.lastIndexOf('/') + 1);
    }

    /** The positions of the blocks of an area that pass a test. */
    static List<BlockPos> blocksIn(ServerLevel level, BoundingBox area, Predicate<BlockState> test) {
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(area.minX(), area.minY(), area.minZ(), area.maxX(), area.maxY(),
                area.maxZ())) {
            if (test.test(level.getBlockState(pos))) {
                found.add(pos.immutable());
            }
        }
        return found;
    }

    /**
     * A walk on the ground from a position next to the heart. A step goes to a block side by side: 1 block up at
     * most, or down by a fall of {@link #MAX_FALL} blocks at most. The walk does not go on stairs: the stairs of the
     * towers go to the top of the palisade. A walk on the ground does not use them. The walk stops at the first
     * position out of the area.
     */
    private static Walk walk(ServerLevel level, BlockPos heart, BoundingBox area) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos start = heart.relative(direction);
            if (canStand(level, start) && seen.add(start)) {
                queue.add(start);
            }
        }
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            if (pos.getX() < area.minX() || pos.getX() > area.maxX() || pos.getZ() < area.minZ()
                    || pos.getZ() > area.maxZ()) {
                return new Walk(seen.size(), Optional.of(pos));
            }
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                step(level, pos, pos.relative(direction)).filter(seen::add).ifPresent(queue::add);
            }
        }
        return new Walk(seen.size(), Optional.empty());
    }

    /** The position after a step from a position to the column of a block side by side, if the step can occur. */
    private static Optional<BlockPos> step(ServerLevel level, BlockPos from, BlockPos side) {
        BlockPos up = side.above();
        if (isFree(level, from.above(2)) && canStand(level, up)) {
            return Optional.of(up);
        }
        for (int fall = 0; fall <= MAX_FALL; fall++) {
            BlockPos target = side.below(fall);
            if (!isFree(level, target) || !isFree(level, target.above())) {
                return Optional.empty();
            }
            if (canStand(level, target)) {
                return Optional.of(target);
            }
        }
        return Optional.empty();
    }

    /** True if a mob can stand with its feet at a position: 2 free blocks on a support that is not a stair. */
    private static boolean canStand(ServerLevel level, BlockPos feet) {
        if (!isFree(level, feet) || !isFree(level, feet.above())) {
            return false;
        }
        BlockPos below = feet.below();
        BlockState support = level.getBlockState(below);
        VoxelShape shape = support.getCollisionShape(level, below);
        return !shape.isEmpty() && shape.max(Direction.Axis.Y) <= 1.0 && !(support.getBlock() instanceof StairBlock);
    }

    /**
     * True if a mob can be in a position: the block has no collision shape. Also, the block below it is not higher
     * than 1 block: a fence or a fence gate is 1.5 blocks high.
     */
    private static boolean isFree(ServerLevel level, BlockPos pos) {
        if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
            return false;
        }
        BlockPos below = pos.below();
        VoxelShape shape = level.getBlockState(below).getCollisionShape(level, below);
        return shape.isEmpty() || shape.max(Direction.Axis.Y) <= 1.0;
    }
}
