package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.construction.BuildBlock;
import io.github.nicolasgoyon.folkhold.core.sim.construction.ConstructionPlanner;
import io.github.nicolasgoyon.folkhold.core.sim.construction.LevelView;
import io.github.nicolasgoyon.folkhold.core.sim.construction.Plan;
import io.github.nicolasgoyon.folkhold.core.sim.construction.PlanWarning;
import io.github.nicolasgoyon.folkhold.core.sim.construction.Reach;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.construction.ConstructionTargets;
import io.github.nicolasgoyon.folkhold.world.village.VillageBeds;
import io.github.nicolasgoyon.folkhold.world.village.VillageLayout;
import io.github.nicolasgoyon.folkhold.world.village.VillagePens;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingFiles;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import io.github.nicolasgoyon.folkhold.world.village.structure.HoleFillPiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageWall;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

/**
 * In-game tests of the catalogue of the building files (see {@link BuildingCatalogue}).
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class BuildingCatalogueGameTests {
    /** The pools of the buildings on the plots, as {@code tools/structures/village.py} names them. */
    private static final Set<String> BUILDING_POOLS = Set.of("houses", "homes", "bank", "jobs", "jobs_step2",
            "jobs_step3", "homes_step2", "homes_step3", "market", "cliff_houses", "fields", "mills");

    /** The folder of the catalogue buildings of the mod, in the ids of the building files. */
    private static final String CATALOGUE_FOLDER = "catalogue/";
    /** The size of the floor of the test of the catalogue buildings: the largest building and a margin. */
    private static final int CATALOGUE_FLOOR = 33;
    /** The origin of the templates of the test of the catalogue buildings. */
    private static final BlockPos CATALOGUE_ORIGIN = new BlockPos(3, 1, 3);
    /** The folder of the type stables in the ids of the catalogue buildings. */
    private static final String STABLES = "/stables/";
    /** The work blocks of the metadata, as {@code tools/structures/village.py} counts them (REACH_WORK_BLOCKS). */
    private static final Set<Block> WORK_BLOCKS = Set.of(Blocks.BARREL, Blocks.CHEST, Blocks.TRAPPED_CHEST,
            Blocks.CRAFTING_TABLE, Blocks.FURNACE, Blocks.BLAST_FURNACE, Blocks.SMOKER, Blocks.SMITHING_TABLE,
            Blocks.GRINDSTONE, Blocks.LOOM, Blocks.LECTERN, Blocks.FLETCHING_TABLE, Blocks.STONECUTTER,
            Blocks.COMPOSTER, Blocks.CARTOGRAPHY_TABLE, Blocks.BREWING_STAND, Blocks.CAULDRON, Blocks.WATER_CAULDRON,
            Blocks.LAVA_CAULDRON, Blocks.POWDER_SNOW_CAULDRON, Blocks.ANVIL, Blocks.CHIPPED_ANVIL,
            Blocks.DAMAGED_ANVIL);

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
        Map<Identifier, BuildingMeta> buildings = BuildingCatalogue.all();
        Set<Identifier> covered = new HashSet<>();
        for (BuildingMeta meta : buildings.values()) {
            covered.add(meta.structure());
            covered.addAll(meta.variants().values());
        }
        List<String> missing = new ArrayList<>();
        int templates = 0;
        var pools = level.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL);
        for (ResourceKey<StructureTemplatePool> key : pools.registryKeySet()) {
            Identifier id = key.identifier();
            String path = id.getPath();
            String name = path.substring(path.lastIndexOf('/') + 1);
            if (!id.getNamespace().equals(FolkholdWorld.MOD_ID) || !path.startsWith("village/")
                    || path.contains("/cave/") || path.startsWith("village/cave/") || path.contains("/test/")
                    || !BUILDING_POOLS.contains(name)) {
                continue;
            }
            for (StructurePoolElement element : pools.getOrThrow(key).value()
                    .getShuffledTemplates(RandomSource.create(0L))) {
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

    /**
     * In each template of each catalogue building of the mod (the building files in the folder {@code catalogue/}),
     * in each biome variant, a villager can go from the street to each work block and to each bed. The walk does not
     * go on a bed (see {@link TemplateReach#unreachable}).
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "building_catalogue")
    public static void eachCatalogueWorkBlockAndBedCanBeReached(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> problems = new ArrayList<>();
        int checked = 0;
        List<BuildingMeta> buildings = BuildingCatalogue.all().values().stream()
                .filter(meta -> meta.id().getNamespace().equals(FolkholdWorld.MOD_ID)
                        && meta.id().getPath().startsWith(CATALOGUE_FOLDER))
                .sorted((a, b) -> a.id().compareTo(b.id())).toList();
        for (BuildingMeta meta : buildings) {
            List<Identifier> templates = new ArrayList<>(List.of(meta.structure()));
            templates.addAll(meta.variants().values().stream().sorted().toList());
            for (Identifier id : templates) {
                Optional<StructureTemplate> template = level.getStructureManager().get(id);
                if (template.isEmpty()) {
                    problems.add("no template " + id);
                    continue;
                }
                checked++;
                List<String> blocks = TemplateReach.unreachable(level, template.get());
                if (!blocks.isEmpty()) {
                    problems.add(id + ": " + blocks);
                }
            }
        }
        helper.assertTrue(checked > 0, "No catalogue building to check");
        helper.assertTrue(problems.isEmpty(), "Work blocks and beds that a villager cannot reach from the street: "
                + problems);
        helper.succeed();
    }

    /**
     * In each template of each catalogue building of the mod (the building files in the folder {@code catalogue/}), in
     * each biome variant, a villager that gets into the building can always walk out of it: no place that a walk, a
     * fall or a climb reaches is a trap, and no climb ends with no way off (see {@link TemplateExits#traps}).
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "building_catalogue")
    public static void eachCatalogueBuildingHasAWalkOutOfEachPlace(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> problems = new ArrayList<>();
        int checked = 0;
        List<BuildingMeta> buildings = BuildingCatalogue.all().values().stream()
                .filter(meta -> meta.id().getNamespace().equals(FolkholdWorld.MOD_ID)
                        && meta.id().getPath().startsWith(CATALOGUE_FOLDER))
                .sorted((a, b) -> a.id().compareTo(b.id())).toList();
        for (BuildingMeta meta : buildings) {
            List<Identifier> templates = new ArrayList<>(List.of(meta.structure()));
            templates.addAll(meta.variants().values().stream().sorted().toList());
            for (Identifier id : templates) {
                Optional<StructureTemplate> template = level.getStructureManager().get(id);
                if (template.isEmpty()) {
                    problems.add("no template " + id);
                    continue;
                }
                checked++;
                List<String> traps = TemplateExits.traps(level, template.get());
                if (!traps.isEmpty()) {
                    problems.add(id + ": " + traps);
                }
            }
        }
        helper.assertTrue(checked > 0, "No catalogue building to check");
        helper.assertTrue(problems.isEmpty(), "Places with no walk out of the building: " + problems);
        helper.succeed();
    }

    /**
     * The hole fill piece of each template of each catalogue building of the mod (the building files in the folder
     * {@code catalogue/}), in each biome variant, starts from the ground of the building where it stands, and cuts the
     * high terrain next to it (see {@link HoleFillPiece}). The village makes the piece, then the ramp profile of the
     * streets moves the building up or down. The test moves the building 1 block down and 2 blocks up: after each move,
     * the pieces follow their buildings (see {@link VillageWall#followHouses}). With a piece at the ground before the
     * move, a building that goes down gets a bank of 2 blocks in front of its door (see
     * {@link HouseHoleFillGameTests}).
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "building_catalogue")
    public static void eachCatalogueBuildingHoleFillFollowsTheBuilding(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> problems = new ArrayList<>();
        int checked = 0;
        List<BuildingMeta> buildings = BuildingCatalogue.all().values().stream()
                .filter(meta -> meta.id().getNamespace().equals(FolkholdWorld.MOD_ID)
                        && meta.id().getPath().startsWith(CATALOGUE_FOLDER))
                .sorted((a, b) -> a.id().compareTo(b.id())).toList();
        for (BuildingMeta meta : buildings) {
            List<Identifier> templates = new ArrayList<>(List.of(meta.structure()));
            templates.addAll(meta.variants().values().stream().sorted().toList());
            for (Identifier id : templates) {
                if (level.getStructureManager().get(id).isEmpty()) {
                    problems.add("no template " + id);
                    continue;
                }
                checked++;
                PoolElementStructurePiece building = HouseHoleFillGameTests.piece(level.getStructureManager(),
                        id.toString(), helper.absolutePos(BlockPos.ZERO));
                List<StructurePiece> pieces = new ArrayList<>(VillageWall.holeFills(List.of(building),
                        new ArrayList<>()));
                for (int move : new int[] {-1, 2}) {
                    building.move(0, move, 0);
                    VillageWall.followHouses(List.of(building), pieces);
                    HoleFillPiece fill = (HoleFillPiece) pieces.get(0);
                    int ground = building.getBoundingBox().minY() + building.getGroundLevelDelta() - 1;
                    if (fill.ground() != ground || !fill.cuts()) {
                        problems.add(id + " after a move of " + move + ": ground " + fill.ground() + " of " + ground
                                + ", cut " + fill.cuts());
                    }
                }
            }
        }
        helper.assertTrue(checked > 0, "No catalogue building to check");
        helper.assertTrue(problems.isEmpty(), problems.size() + " hole fill pieces do not start from the ground of "
                + "their building, the first ones: " + problems.subList(0, Math.min(problems.size(), 8)));
        helper.succeed();
    }

    /**
     * The building files give the tier of each template and the template of its next tier, in the same biome variant.
     * The name of a template has no effect: a building with another name than {@code job_<id>} has a next tier when its
     * file has the field {@code steps}.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "building_catalogue")
    public static void buildingFilesGiveTheNextTier(GameTestHelper helper) {
        Map<Identifier, BuildingMeta> catalogue = BuildingCatalogue.packs();
        for (String variant : List.of("village/", "village/desert/", "village/valeholm/swamp/", "village/maritime/")) {
            Identifier first = id(variant + "job_baker");
            Identifier second = id(variant + "job_baker_step2");
            Identifier third = id(variant + "job_baker_step3");
            assertTier(helper, first, 1, Optional.of(second));
            assertTier(helper, second, 2, Optional.of(third));
            assertTier(helper, third, 3, Optional.empty());
        }
        Identifier cottage = id("village/house_cottage");
        BuildingMeta meta = catalogue.get(cottage);
        Map<Identifier, BuildingMeta> test = new LinkedHashMap<>(catalogue);
        test.put(cottage, new BuildingMeta(cottage, meta.type(), meta.job(), 1,
                Map.of(2, id("village/job_baker_step2")), meta.cellar(), meta.styles(), meta.culture(),
                meta.replaces(),
                meta.structure(), meta.variants(), meta.width(), meta.depth(), meta.height(), meta.entrance(),
                meta.groundY(), meta.palette(), meta.paletteKeep(), meta.foundation(), meta.sign(), meta.beds(),
                meta.workBlocks(), meta.pools(), meta.author(), meta.source(), meta.license()));
        try {
            BuildingCatalogue.replaceAll(test, Map.of());
            assertTier(helper, cottage, 1, Optional.of(id("village/job_baker_step2")));
            assertTier(helper, id("village/desert/house_cottage"), 1,
                    Optional.of(id("village/desert/job_baker_step2")));
        } finally {
            BuildingCatalogue.replaceAll(catalogue, Map.of());
        }
        helper.succeed();
    }

    private static void assertTier(GameTestHelper helper, Identifier template, int tier, Optional<Identifier> next) {
        BuildingCatalogue.TemplateTier expected = new BuildingCatalogue.TemplateTier(tier, next);
        Optional<BuildingCatalogue.TemplateTier> found = BuildingCatalogue.tierOfTemplate(template);
        helper.assertTrue(found.equals(Optional.of(expected)), template + " must be " + expected + ": " + found);
    }

    /**
     * Each tier of a home and of a house-workshop of the catalogue has 2 beds more than the tier below, the same
     * footprint and the same entrance, in each biome variant. Each new storey of a house-workshop has a job sign.
     * And each job of a village has a house-workshop with 3 tiers in the base style and in the style of each culture:
     * a town and a city can make a house of the job larger.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "building_catalogue")
    public static void eachTierOfACatalogueHomeAddsAStorey(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Map<Identifier, BuildingMeta> all = BuildingCatalogue.packs();
        Map<Identifier, BuildingMeta> byStructure = new LinkedHashMap<>();
        all.values().forEach(meta -> byStructure.put(meta.structure(), meta));
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (BuildingMeta first : all.values()) {
            if (!first.id().getPath().startsWith(CATALOGUE_FOLDER) || first.tier() != 1) {
                continue;
            }
            BuildingMeta below = first;
            for (int tier = 2; first.steps().containsKey(tier); tier++) {
                BuildingMeta next = byStructure.get(first.steps().get(tier));
                checked++;
                if (next.tier() != tier || next.beds() != below.beds() + 2 || next.width() != first.width()
                        || next.depth() != first.depth() || !next.entrance().equals(first.entrance())
                        || !next.job().equals(first.job())
                        || !next.variants().keySet().equals(first.variants().keySet())) {
                    problems.add(next.id() + " is not a tier of " + below.id());
                }
                int signs = first.job().isPresent() ? tier : 0;
                List<Identifier> templates = new ArrayList<>(List.of(next.structure()));
                templates.addAll(next.variants().values());
                for (Identifier id : templates) {
                    int found = level.getStructureManager().get(id).orElseThrow().filterBlocks(BlockPos.ZERO,
                            new StructurePlaceSettings(), ModBlocks.JOB_SIGN.get()).size();
                    if (found != signs) {
                        problems.add(id + " has " + found + " job signs");
                    }
                }
                below = next;
            }
        }
        for (String style : List.of("base", "valeholm", "sunreach")) {
            Map<String, Integer> highest = new LinkedHashMap<>();
            all.values().stream().filter(meta -> meta.tier() == 1 && meta.styles().contains(style)
                    && meta.pools().getOrDefault("jobs", 0) > 0).forEach(meta -> meta.job().ifPresent(job -> highest
                            .merge(job, 1 + meta.steps().size(), Math::max)));
            highest.forEach((job, tiers) -> {
                if (tiers < 3) {
                    problems.add(style + ": the largest house of the job " + job + " has the tier " + tiers);
                }
            });
            helper.assertTrue(!highest.isEmpty(), "No house-workshop of the style " + style);
        }
        helper.assertTrue(checked > 0, "No tier of a catalogue building to check");
        helper.assertTrue(problems.isEmpty(), "Problems of the tiers of the catalogue: " + problems);
        helper.succeed();
    }

    /** True if a pool of the building has a weight above 0. */
    private static boolean inPool(BuildingMeta meta) {
        return meta.pools().values().stream().anyMatch(weight -> weight > 0);
    }

    /**
     * Each catalogue building of the mod that the village plan places (the building files in the folder
     * {@code catalogue/} with a pool of a weight above 0), and each large home (weight 0) places with its markers.
     *
     * <ul>
     *   <li>The builders can build each template of the building, in each biome variant: the construction plan on a
     *       flat ground has no warning. The layers of a cellar are in the ground. The builders can have no position to
     *       stand for some blocks of the roof of a large home.</li>
     *   <li>After the placement of the template of the base variant, the entrance is free (the door connector becomes
     *       air), the sign anchor has the job sign or the building sign of the metadata, and the box has the beds and
     *       the work blocks of the metadata. The metadata of a garrison building gives 0 home beds, and its box has
     *       the beds of its template.</li>
     * </ul>
     */
    @GameTest(template = "arena_huge", timeoutTicks = 200, batch = "building_catalogue_place", skyAccess = true)
    public static void catalogueBuildingsPlaceWithTheirMarkers(GameTestHelper helper) {
        TestSupport.buildFloor(helper, CATALOGUE_FLOOR);
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(CATALOGUE_ORIGIN);
        List<String> problems = new ArrayList<>();
        List<BuildingMeta> buildings = BuildingCatalogue.all().values().stream()
                .filter(meta -> meta.id().getNamespace().equals(FolkholdWorld.MOD_ID)
                        && meta.id().getPath().startsWith(CATALOGUE_FOLDER)
                        && (inPool(meta) || meta.beds() > 0))
                .sorted((a, b) -> a.id().compareTo(b.id())).toList();
        for (BuildingMeta meta : buildings) {
            List<Identifier> templates = new ArrayList<>(List.of(meta.structure()));
            templates.addAll(meta.variants().values().stream().sorted().toList());
            for (Identifier id : templates) {
                Optional<StructureTemplate> template = level.getStructureManager().get(id);
                if (template.isEmpty()) {
                    problems.add("no template " + id);
                    continue;
                }
                Plan plan = ConstructionPlanner.plan(ConstructionTargets.fromTemplate(level, template.get(), origin,
                        new StructurePlaceSettings()), groundView(level, origin.getY() + meta.groundY() - 1),
                        Reach.DEFAULT);
                List<PlanWarning> warnings = plan.warnings().stream()
                        .filter(warning -> inPool(meta) || warning.problem() != PlanWarning.Problem.NO_STAND).toList();
                if (!warnings.isEmpty()) {
                    var first = warnings.get(0);
                    problems.add(id + ": " + warnings.size() + " warnings, first " + first.problem() + " at "
                            + (first.pos().x() - origin.getX()) + " " + (first.pos().y() - origin.getY()) + " "
                            + (first.pos().z() - origin.getZ()));
                }
            }
            level.getStructureManager().get(meta.structure())
                    .ifPresent(template -> checkPlaced(level, origin, meta, template, problems));
        }
        helper.assertTrue(!buildings.isEmpty(), "The catalogue must have buildings in the folder " + CATALOGUE_FOLDER);
        helper.assertTrue(problems.isEmpty(), "Problems of the catalogue buildings: " + problems);
        helper.succeed();
    }

    /** A view of the level with ground below a height. */
    private static LevelView groundView(ServerLevel level, int top) {
        LevelView view = ConstructionTargets.view(level);
        BuildBlock ground = BuildBlock.solid("minecraft:dirt");
        return pos -> pos.y() < top ? ground : view.blockAt(pos);
    }

    /** Places the template of a building, checks its markers, and removes it. */
    private static void checkPlaced(ServerLevel level, BlockPos origin, BuildingMeta meta, StructureTemplate template,
            List<String> problems) {
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .addProcessor(JigsawReplacementProcessor.INSTANCE).setKnownShape(true);
        template.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS);
        BoundingBox box = template.getBoundingBox(settings, origin);
        try {
            meta.entrance().ifPresent(entrance -> {
                BlockState state = level.getBlockState(origin.offset(entrance.pos()));
                if (!state.getCollisionShape(level, origin.offset(entrance.pos())).isEmpty()) {
                    problems.add(meta.id() + ": the entrance is not free: " + state);
                }
            });
            meta.sign().ifPresent(sign -> {
                Block block = level.getBlockState(origin.offset(sign.pos())).getBlock();
                boolean job = sign.form().equals("job");
                if (job ? !(block instanceof JobSignBlock)
                        : !(block instanceof BuildingSignBlock) || block instanceof JobSignBlock) {
                    problems.add(meta.id() + ": no " + sign.form() + " sign at the anchor, found " + block);
                }
            });
            int[] counts = new int[2];
            BlockPos.betweenClosedStream(box).forEach(pos -> {
                BlockState state = level.getBlockState(pos);
                if (state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.HEAD) {
                    counts[0]++;
                } else if (WORK_BLOCKS.contains(state.getBlock())) {
                    counts[1]++;
                }
            });
            // The metadata gives the home beds: 0 for a garrison building. The box of a garrison building has the beds
            // of its template (see CatalogueJobBuildingGameTests for the 4 beds of each barracks).
            boolean garrison = VillageBeds.isGarrison(meta.structure());
            int beds = garrison ? bedHeads(template) : meta.beds();
            if (counts[0] != beds || counts[1] != meta.workBlocks() || (garrison && meta.beds() != 0)) {
                problems.add(meta.id() + ": beds " + counts[0] + " and work blocks " + counts[1] + ", expected "
                        + beds + " and " + meta.workBlocks() + " (home beds of the metadata " + meta.beds() + ")");
            }
        } finally {
            BlockPos.betweenClosedStream(box).forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_CLIENTS));
        }
    }

    /**
     * The paddock of each catalogue stable of the mod is the pen of the rancher: a hay block under the open sky in a
     * closed yard. The first check of the pens gives it its cows.
     */
    @GameTest(template = "arena_huge", timeoutTicks = 100, batch = "building_catalogue_pens", skyAccess = true)
    public static void catalogueStablesHaveAPenWithCows(GameTestHelper helper) {
        TestSupport.buildFloor(helper, CATALOGUE_FLOOR);
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(CATALOGUE_ORIGIN);
        List<String> problems = new ArrayList<>();
        List<BuildingMeta> stables = BuildingCatalogue.all().values().stream()
                .filter(meta -> meta.id().getNamespace().equals(FolkholdWorld.MOD_ID)
                        && meta.id().getPath().startsWith(CATALOGUE_FOLDER) && meta.id().getPath().contains(STABLES))
                .sorted((a, b) -> a.id().compareTo(b.id())).toList();
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .addProcessor(JigsawReplacementProcessor.INSTANCE).setKnownShape(true);
        for (BuildingMeta meta : stables) {
            StructureTemplate template = level.getStructureManager().get(meta.structure()).orElseThrow();
            template.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS);
            BoundingBox box = template.getBoundingBox(settings, origin);
            AABB area = AABB.of(box).inflate(2.0);
            try {
                boolean pen = BlockPos.betweenClosedStream(box).anyMatch(pos -> level.getBlockState(pos)
                        .is(Blocks.HAY_BLOCK) && !VillagePens.find(level, pos.immutable()).isEmpty());
                if (!pen) {
                    problems.add(meta.id() + ": no closed pen with a hay block");
                    continue;
                }
                BlockPos sign = origin.offset(meta.sign().orElseThrow().pos());
                new VillagePens().check(level, List.of(new VillageLayout.JobSign(sign, meta.job().orElseThrow())),
                        0L);
                int cows = level.getEntities(EntityType.COW, area, Animal::isAlive).size();
                if (cows != WorldConfig.PEN_ANIMALS.get()) {
                    problems.add(meta.id() + ": " + cows + " cows in the pen");
                }
            } finally {
                level.getEntitiesOfClass(Animal.class, area.inflate(8.0)).forEach(Animal::discard);
                BlockPos.betweenClosedStream(box).forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(),
                        Block.UPDATE_CLIENTS));
            }
        }
        helper.assertTrue(stables.size() >= 3, "The catalogue must have the stables: " + stables.size());
        helper.assertTrue(problems.isEmpty(), "Problems of the pens of the stables: " + problems);
        helper.succeed();
    }

    /** The number of beds of a template: the head part of each bed. */
    private static int bedHeads(StructureTemplate template) {
        StructurePlaceSettings settings = new StructurePlaceSettings();
        int beds = 0;
        for (Holder<Block> bed : BuiltInRegistries.BLOCK.getTagOrEmpty(BlockTags.BEDS)) {
            if (bed.value() instanceof BedBlock block) {
                beds += (int) template.filterBlocks(BlockPos.ZERO, settings, block).stream()
                        .filter(info -> info.state().getValue(BedBlock.PART) == BedPart.HEAD).count();
            }
        }
        return beds;
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, path);
    }
}
