package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.command.DebugBuildings;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingChecks;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingTemplates;
import io.github.nicolasgoyon.folkhold.world.village.building.TemplateTags;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the player folder of the buildings (see {@link BuildingTemplates}). The tests use a test folder in
 * the folder of the server, then read the real player folder again.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BuildingFolderGameTests {
    private static final ResourceLocation COTTAGE = ResourceLocation.fromNamespaceAndPath(FolkholdWorld.MOD_ID,
            "village/house_cottage");
    private static final ResourceLocation HUT = ResourceLocation.fromNamespaceAndPath(BuildingTemplates.LOCAL,
            "test_hut");

    private BuildingFolderGameTests() {
    }

    /**
     * A test folder has a good building made with a structure block (no door connector, a marker of the entrance, a
     * command block) and 3 bad files. The good building loads with its entrance from the marker, its door connector and
     * no command block. Each bad file gives an error and no building, with no crash. A village of the version
     * {@link PlanVersion#CATALOGUE} gets the good building on its plots when its weight is large.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "building_folder")
    public static void playerFolderLoadsTheGoodFilesAndReportsTheBadFiles(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Path folder = server.getServerDirectory().resolve("folkhold-building-test");
        BlockPos entrance;
        List<BuildingCatalogue.Problem> problems;
        List<ResourceLocation> buildings;
        try {
            delete(folder);
            Files.createDirectories(folder);
            CompoundTag tag = server.getStructureManager().get(COTTAGE).orElseThrow().save(new CompoundTag());
            entrance = TemplateTags.find(tag, "minecraft:jigsaw").get(0);
            CompoundTag marker = new CompoundTag();
            marker.putString("mode", "DATA");
            marker.putString("metadata", "folkhold:entrance");
            TemplateTags.setBlock(tag, entrance, TemplateTags.state("minecraft:structure_block",
                    Map.of("mode", "data")), marker);
            TemplateTags.setBlock(tag, new BlockPos(0, 0, 0), TemplateTags.state("minecraft:command_block",
                    Map.of()), new CompoundTag());
            try (OutputStream out = Files.newOutputStream(folder.resolve("test_hut.nbt"))) {
                NbtIo.writeCompressed(tag, out);
            }
            int width = TemplateTags.size(tag).getX();
            int height = TemplateTags.size(tag).getY();
            int depth = TemplateTags.size(tag).getZ();
            String good = "{\"type\": \"home\", \"styles\": [\"base\"], \"footprint\": [" + width + ", " + depth
                    + "], \"height\": " + height + ", \"weight\": 1000, \"markers\": {\"beds\": 3},"
                    + " \"author\": \"test\", \"source\": \"test\", \"license\": \"CC0-1.0\"}";
            Files.writeString(folder.resolve("test_hut.json"), good, StandardCharsets.UTF_8);
            Files.writeString(folder.resolve("bad_type.json"), good.replace("\"home\"", "\"castle\""),
                    StandardCharsets.UTF_8);
            Files.writeString(folder.resolve("broken.json"), good, StandardCharsets.UTF_8);
            Files.writeString(folder.resolve("broken.nbt"), "not a structure", StandardCharsets.UTF_8);
            Files.writeString(folder.resolve("lonely.json"), good, StandardCharsets.UTF_8);
            problems = BuildingTemplates.prepare(server, folder);
            buildings = BuildingPlanGameTests.atVersion(PlanVersion.CATALOGUE, () -> BuildingPlanGameTests
                    .buildings(helper.getLevel(), BuildingPlanGameTests.layout(helper).village()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            delete(folder);
        }
        try {
            BuildingMeta hut = BuildingCatalogue.local().get(HUT);
            helper.assertTrue(hut != null, "The good file must load: " + problems);
            helper.assertTrue(hut.entrance().equals(Optional.of(new BuildingMeta.Entrance(entrance,
                    Direction.NORTH))), "The entrance must come from the marker: " + hut.entrance());
            for (String bad : List.of("bad_type", "broken", "lonely")) {
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath(BuildingTemplates.LOCAL, bad);
                helper.assertTrue(!BuildingCatalogue.local().containsKey(id), "A bad file must not load: " + id);
                helper.assertTrue(problems.stream().anyMatch(problem -> problem.id().equals(id) && problem.error()),
                        "A bad file must give an error: " + id + " " + problems);
            }
            helper.assertTrue(problems.stream().anyMatch(problem -> problem.id().equals(HUT)
                    && problem.message().contains("minecraft:command_block")), "The command block must go: "
                    + problems);
            StructureTemplate template = server.getStructureManager().get(HUT).orElseThrow();
            helper.assertTrue(template.getSize().getX() == hut.width(), "The template must be in the server");
            List<BuildingCatalogue.Problem> checks = BuildingChecks.check(hut, server.getStructureManager());
            helper.assertTrue(checks.isEmpty(), "The prepared template must pass the checks: " + checks);
            helper.assertTrue(buildings.contains(HUT), "A new village must get the building of the player folder: "
                    + buildings);
        } finally {
            BuildingTemplates.prepare(server, BuildingTemplates.folder());
        }
        helper.succeed();
    }

    /**
     * The test building of the GameTest data pack ({@code folkhold_world:test/catalogue_test_hut}) has no door
     * connector and no sign, and 2 markers. The server prepares it: the prepared template has the connector at the
     * marker of the entrance and the sign at the marker of the sign, and the template of the pack does not change. The
     * grid of the building files shows the prepared template, and a new village gets it when its style allows it.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "building_pack")
    public static void packBuildingIsPreparedAndGoesIntoTheGridAndTheVillage(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "test/catalogue_test_hut");
        BuildingMeta meta = BuildingCatalogue.all().get(id);
        helper.assertTrue(meta != null, "The test building must load");
        helper.assertTrue(meta.entrance().equals(Optional.of(new BuildingMeta.Entrance(new BlockPos(3, 1, 0),
                Direction.NORTH))), "The entrance must come from the marker: " + meta.entrance());
        ResourceLocation prepared = BuildingCatalogue.template(meta.structure());
        helper.assertTrue(prepared.getNamespace().equals(BuildingTemplates.LOCAL), "The template must be prepared: "
                + prepared);
        CompoundTag tag = server.getStructureManager().get(prepared).orElseThrow().save(new CompoundTag());
        helper.assertTrue(TemplateTags.hasConnector(tag, BuildingChecks.HOUSE_FRONT.toString()),
                "The prepared template must have the door connector");
        helper.assertTrue(TemplateTags.isBlock(tag, new BlockPos(5, 2, 0), "folkhold_blocks:building_sign_house"),
                "The prepared template must have the building sign at the marker");
        helper.assertTrue(TemplateTags.find(tag, "minecraft:structure_block").isEmpty(),
                "The prepared template must have no marker");
        CompoundTag original = server.getStructureManager().get(meta.structure()).orElseThrow()
                .save(new CompoundTag());
        helper.assertTrue(TemplateTags.find(original, "minecraft:structure_block").size() == 2,
                "The template of the pack must not change");
        helper.assertTrue(BuildingChecks.check(meta, server.getStructureManager()).isEmpty(),
                "The test building must pass the checks: " + BuildingChecks.check(meta, server.getStructureManager()));
        DebugBuildings.CatalogueGrid grid = DebugBuildings.catalogueRows(BuildingCatalogue.all().values(),
                "folkhold_world:test/", Optional.empty());
        helper.assertTrue(grid.rows().equals(List.of(Map.of(0, prepared)))
                && grid.labels().get(prepared).equals("test/catalogue_test_hut"), "The grid must show the test"
                        + " building: " + grid);
        Map<ResourceLocation, BuildingMeta> catalogue = BuildingCatalogue.all();
        Map<ResourceLocation, BuildingMeta> test = new LinkedHashMap<>(catalogue);
        test.put(id, new BuildingMeta(id, meta.type(), meta.job(), meta.tier(), meta.steps(), List.of("base"),
                meta.structure(), meta.variants(), meta.width(), meta.depth(), meta.height(), meta.entrance(),
                meta.groundY(), meta.foundation(), meta.sign(), meta.beds(), meta.workBlocks(), Map.of("houses", 1000),
                meta.author(), meta.source(), meta.license()));
        List<ResourceLocation> buildings;
        Map<ResourceLocation, BuildingMeta> packs = BuildingCatalogue.packs();
        try {
            BuildingCatalogue.replaceLocal(BuildingCatalogue.local(), Map.of(id, test.get(id)),
                    Map.of(meta.structure(), prepared), Map.of());
            buildings = BuildingPlanGameTests.atVersion(PlanVersion.CATALOGUE, () -> BuildingPlanGameTests
                    .buildings(helper.getLevel(), BuildingPlanGameTests.layout(helper).village()));
        } finally {
            BuildingTemplates.prepare(server, BuildingTemplates.folder());
        }
        helper.assertTrue(buildings.contains(prepared), "A new village must get the test building: " + buildings);
        helper.assertTrue(BuildingCatalogue.packs() == packs, "The packs must not change");
        helper.succeed();
    }

    private static void delete(Path folder) {
        if (!Files.exists(folder)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(folder)) {
            for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
