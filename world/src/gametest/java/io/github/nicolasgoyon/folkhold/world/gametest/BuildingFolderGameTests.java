package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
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
