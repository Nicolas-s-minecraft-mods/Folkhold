package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.TemplateSigns;
import io.github.nicolasgoyon.folkhold.world.village.VillageBeds;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingFiles;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the garrison buildings (see {@link VillageBeds#isGarrison}): a building with the type
 * {@value VillageBeds#GARRISON_TYPE} in its building file houses only the garrison. Its beds are not home beds, also
 * for a catalogue barracks with a name that does not end with {@code barracks}.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GarrisonBuildingGameTests {
    /** The start chunks of the layouts: far from the areas of the other tests and of the other plan tests. */
    private static final int FIRST_CHUNK = 20000;
    /** The row of the start chunks of these tests, after the rows of {@code VillagePlanGameTests}. */
    private static final int ROW = 6;
    /** The distance between 2 start chunks, in chunks. */
    private static final int STEP = 20;
    /** The top level of the town tier and of the capital tier: these tiers have a barracks. */
    private static final List<Integer> LEVELS = List.of(12, 20);

    private GarrisonBuildingGameTests() {
    }

    /**
     * Each building file of the mod with a garrison role has the garrison type: a building with {@code barracks} in its
     * id, or with a barracks sign in its template. Each template of a building with the garrison type (the base
     * template and each biome variant) is a garrison building, has no home beds, and the file gives 0 beds.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "garrison_building_files")
    public static void eachGarrisonBuildingFileHasTheGarrisonType(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> problems = new ArrayList<>();
        int garrisons = 0;
        int catalogue = 0;
        for (BuildingMeta meta : BuildingCatalogue.packs().values()) {
            if (!BuildingFiles.builtIn(meta.id())) {
                continue;
            }
            Optional<StructureTemplate> base = level.getStructureManager().get(meta.structure());
            boolean sign = base.map(template -> TemplateSigns.of(meta.structure(), template).kinds()
                    .containsKey(VillageBeds.GARRISON_TYPE)).orElse(false);
            boolean role = meta.id().getPath().contains(VillageBeds.GARRISON_TYPE) || sign;
            boolean garrison = meta.type().equals(VillageBeds.GARRISON_TYPE);
            if (role && !garrison) {
                problems.add(meta.id() + " has a garrison role and the type " + meta.type());
            }
            if (!garrison) {
                continue;
            }
            garrisons++;
            if (!meta.id().getPath().endsWith(VillageBeds.GARRISON_NAME_SUFFIX)) {
                catalogue++;
            }
            if (meta.beds() != 0) {
                problems.add(meta.id() + " gives " + meta.beds() + " home beds in its file");
            }
            List<ResourceLocation> templates = new ArrayList<>(List.of(meta.structure()));
            templates.addAll(meta.variants().values());
            for (ResourceLocation id : templates) {
                if (!VillageBeds.isGarrison(id)) {
                    problems.add(id + " of " + meta.id() + " is not a garrison building");
                }
                level.getStructureManager().get(id).map(template -> TemplateSigns.of(id, template).beds())
                        .filter(beds -> beds != 0)
                        .ifPresent(beds -> problems.add(id + " of " + meta.id() + " has " + beds + " home beds"));
            }
        }
        helper.assertTrue(garrisons >= 2 && catalogue >= 2, "The mod must have barracks files, and 2 catalogue "
                + "barracks with another name at least: " + garrisons + " barracks, " + catalogue + " catalogue");
        helper.assertTrue(problems.isEmpty(), "Problems of the garrison buildings: " + problems);
        helper.succeed();
    }

    /**
     * The home beds that the plan counts (see {@link TemplateSigns#ofPlan}) are the beds of the pieces with no
     * garrison type: a town and a capital of the base style and of the Valeholm style. The villages have a catalogue
     * barracks with beds and with a name that does not end with {@code barracks}.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "garrison_building_plan")
    public static void homeBedsOfThePlanDoNotCountTheGarrisonBeds(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure structure = (FortifiedVillageStructure) level.registryAccess()
                .registryOrThrow(Registries.STRUCTURE).getOrThrow(Settlements.VILLAGE_STRUCTURE);
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        List<FortifiedVillageStructure.Variant> variants = List.of(
                new FortifiedVillageStructure.Variant(HolderSet.direct(), structure.startPool(), structure.wall(),
                        structure.homes(), Optional.empty()),
                baseOf(structure, variant -> variant.culture().equals(Optional.of("valeholm"))));
        List<String> problems = new ArrayList<>();
        int catalogueBarracks = 0;
        int column = 0;
        for (FortifiedVillageStructure.Variant variant : variants) {
            for (int start : LEVELS) {
                ChunkPos chunk = new ChunkPos(FIRST_CHUNK + column * STEP, FIRST_CHUNK + ROW * STEP);
                column++;
                Structure.GenerationContext context = new Structure.GenerationContext(level.registryAccess(),
                        generator, generator.getBiomeSource(), level.getChunkSource().randomState(),
                        level.getStructureManager(), level.getSeed(), chunk, level, biome -> true);
                FortifiedVillageStructure.Layout layout = structure.layout(context, variant, false, start,
                        Optional.of(Rotation.NONE)).orElseThrow();
                int planBeds = 0;
                int homeBeds = 0;
                int garrisonBeds = 0;
                for (PoolElementStructurePiece piece : layout.buildings()) {
                    Optional<ResourceLocation> id = VillageReference.templateOf(level, piece.getElement());
                    Optional<StructureTemplate> template = id.flatMap(value -> level.getStructureManager().get(value));
                    if (template.isEmpty()) {
                        continue;
                    }
                    planBeds += TemplateSigns.ofPlan(level.registryAccess(), level.getStructureManager(),
                            piece.getElement()).beds();
                    int beds = bedHeads(template.get());
                    boolean garrison = BuildingCatalogue.typeOfTemplate(id.get())
                            .filter(VillageBeds.GARRISON_TYPE::equals).isPresent();
                    if (!garrison) {
                        homeBeds += beds;
                    } else {
                        garrisonBeds += beds;
                        if (beds > 0 && !id.get().getPath().endsWith(VillageBeds.GARRISON_NAME_SUFFIX)) {
                            catalogueBarracks++;
                        }
                    }
                }
                String name = layout.style().name() + " level " + start;
                FolkholdWorld.LOGGER.info("Garrison plan {}: plan home beds {}, beds out of the garrison buildings {}, "
                        + "garrison beds {}", name, planBeds, homeBeds, garrisonBeds);
                if (planBeds != homeBeds) {
                    problems.add(name + ": the plan counts " + planBeds + " home beds, the pieces with no garrison "
                            + "type have " + homeBeds + " beds (garrison beds " + garrisonBeds + ")");
                }
            }
        }
        helper.assertTrue(catalogueBarracks > 0, "The villages must have a catalogue barracks with beds");
        helper.assertTrue(problems.isEmpty(), "The plan must not count the garrison beds: " + problems);
        helper.succeed();
    }

    /** The variant of a style with no biome. */
    private static FortifiedVillageStructure.Variant baseOf(FortifiedVillageStructure structure,
            Predicate<FortifiedVillageStructure.Variant> style) {
        return structure.variants().stream().filter(style).filter(variant -> variant.biomes().size() == 0)
                .findFirst().orElseThrow();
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
}
