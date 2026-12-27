package io.github.nicolasgoyon.folkhold.world.village.building;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class BuildingFilesTest {
    private static final Identifier BUILT_IN = Identifier.fromNamespaceAndPath("folkhold_world",
            "village/house_cottage");
    private static final Identifier PACK = Identifier.fromNamespaceAndPath("my_pack", "chapel");

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static String minimal(String extra) {
        return "{\"type\": \"home\", \"footprint\": [9, 9], \"height\": 10, \"author\": \"a\", \"source\": \"s\","
                + " \"license\": \"CC0-1.0\"" + extra + "}";
    }

    @Test
    void minimalFileGetsTheDefaults() {
        List<String> warnings = new ArrayList<>();
        BuildingMeta meta = BuildingFiles.parse(BUILT_IN, json(minimal("")), warnings::add);

        assertEquals(List.of(), warnings);
        assertEquals(BUILT_IN, meta.structure());
        assertEquals(1, meta.tier());
        assertEquals(1, meta.groundY());
        assertEquals(BuildingMeta.Foundation.FILL, meta.foundation());
        assertEquals(Map.of("houses", 1), meta.pools());
        assertTrue(meta.hasStyle("valeholm"));
        assertTrue(!meta.hasStyle(BuildingFiles.MARITIME));
    }

    @Test
    void fullFileKeepsEachValue() {
        BuildingMeta meta = BuildingFiles.parse(BUILT_IN, json(minimal(", \"job\": \"folkhold_world:baker\","
                + " \"tier\": 2, \"styles\": [\"maritime\"], \"structure\": \"folkhold_world:village/x\","
                + " \"variants\": {\"desert\": \"folkhold_world:village/desert/x\"},"
                + " \"entrance\": {\"pos\": [4, 2, 0], \"side\": \"north\"}, \"foundation\": \"stilts\","
                + " \"markers\": {\"sign\": {\"pos\": [1, 1, 0], \"facing\": \"north\", \"form\": \"job\"},"
                + " \"beds\": 2, \"work_blocks\": 4}, \"pools\": {\"houses\": 3, \"homes\": 1}")), warning -> {
                });

        assertEquals(Optional.of("folkhold_world:baker"), meta.job());
        assertEquals(2, meta.tier());
        assertEquals(2, meta.groundY());
        assertEquals(new BuildingMeta.Entrance(new BlockPos(4, 2, 0), Direction.NORTH), meta.entrance().get());
        assertEquals(new BuildingMeta.Sign(new BlockPos(1, 1, 0), Direction.NORTH, "job"), meta.sign().get());
        assertEquals(BuildingMeta.Foundation.STILTS, meta.foundation());
        assertEquals(2, meta.beds());
        assertEquals(4, meta.workBlocks());
        assertEquals(Map.of("houses", 3, "homes", 1), meta.pools());
        assertTrue(meta.hasStyle(BuildingFiles.MARITIME));
        assertEquals(Identifier.parse("folkhold_world:village/desert/x"), meta.structure(Optional.of("desert")));
        assertEquals(Identifier.parse("folkhold_world:village/x"), meta.structure(Optional.of("birch")));
    }

    @Test
    void cultureAndReplacedBuildingComeFromTheFile() {
        BuildingMeta all = BuildingFiles.parse(BUILT_IN, json(minimal("")), warning -> {
        });
        BuildingMeta port = BuildingFiles.parse(BUILT_IN, json(minimal(", \"styles\": [\"maritime\"],"
                + " \"culture\": \"sunreach\", \"replaces\": \"folkhold_world:village/maritime/house_x\"")),
                warning -> {
                });

        assertEquals(Optional.empty(), all.culture());
        assertEquals(Optional.empty(), all.replaces());
        assertTrue(all.isFor("base", Optional.empty()) && all.isFor("base", Optional.of("ashmark")));
        assertEquals(Optional.of(Identifier.parse("folkhold_world:village/maritime/house_x")), port.replaces());
        assertTrue(port.isFor(BuildingFiles.MARITIME, Optional.of("sunreach")));
        assertTrue(!port.isFor(BuildingFiles.MARITIME, Optional.of("valeholm")));
        assertTrue(!port.isFor(BuildingFiles.MARITIME, Optional.empty()));
        assertTrue(!port.isFor("sunreach", Optional.of("sunreach")));
    }

    @Test
    void signAnchorKeepsItsMount() {
        BuildingMeta meta = BuildingFiles.parse(PACK, json(minimal(", \"type\": \"tavern\", \"markers\": {\"sign\":"
                + " {\"pos\": [1, 4, 0], \"facing\": \"north\", \"mount\": \"wall\"}}").replace(
                "\"type\": \"home\", ", "")), warning -> {
                });

        assertEquals(new BuildingMeta.Sign(new BlockPos(1, 4, 0), Direction.NORTH, "building", "wall"),
                meta.sign().get());
        assertEquals(BuildingMeta.Sign.POST, BuildingFiles.parse(BUILT_IN, json(minimal(", \"markers\": {\"sign\":"
                + " {\"pos\": [1, 1, 0], \"facing\": \"north\"}}")), warning -> {
                }).sign().get().mount());
    }

    @Test
    void signAnchorKeepsItsSize() {
        BuildingMeta meta = BuildingFiles.parse(PACK, json(minimal(", \"markers\": {\"sign\": {\"pos\": [1, 1, 0],"
                + " \"facing\": \"north\", \"size\": \"large\"}}")), warning -> {
                });

        assertEquals(Optional.of("large"), meta.sign().get().size());
        assertEquals(Optional.empty(), BuildingFiles.parse(BUILT_IN, json(minimal(", \"markers\": {\"sign\":"
                + " {\"pos\": [1, 1, 0], \"facing\": \"north\"}}")), warning -> {
                }).sign().get().size());
        assertThrows(BuildingFiles.BuildingFileException.class, () -> BuildingFiles.parse(PACK, json(minimal(
                ", \"markers\": {\"sign\": {\"pos\": [1, 1, 0], \"facing\": \"north\", \"size\": \"huge\"}}")),
                warning -> {
                }));
    }

    @Test
    void signFrameComesFromTheOnlyStyle() {
        assertEquals("valeholm", BuildingTemplates.signFrame(List.of("valeholm")));
        assertEquals("sunreach", BuildingTemplates.signFrame(List.of("sunreach")));
        assertEquals("ashmark", BuildingTemplates.signFrame(List.of("base")));
        assertEquals("ashmark", BuildingTemplates.signFrame(List.of()));
        assertEquals("ashmark", BuildingTemplates.signFrame(List.of("valeholm", "sunreach")));
    }

    @Test
    void typeWithNoPlotOfThePlanGetsNoPool() {
        BuildingMeta meta = BuildingFiles.parse(PACK, json(minimal(", \"type\": \"church\"").replace(
                "\"type\": \"home\", ", "")), warning -> {
                });

        assertEquals(Map.of(), meta.pools());
    }

    @Test
    void eachErrorStopsTheFile() {
        List<String> errors = List.of(
                "{\"footprint\": [9, 9], \"height\": 10}",
                minimal(", \"type\": \"castle\"").replace("\"type\": \"home\", ", ""),
                minimal(", \"type\": \"job_post\"").replace("\"type\": \"home\", ", ""),
                minimal(", \"footprint\": [9]"),
                minimal(", \"footprint\": [65, 9]"),
                minimal(", \"height\": 0"),
                minimal(", \"entrance\": {\"pos\": [4, 1, 3], \"side\": \"north\"}"),
                minimal(", \"entrance\": {\"pos\": [4, 1, 0], \"side\": \"up\"}"),
                minimal(", \"markers\": {\"sign\": {\"pos\": [9, 1, 0], \"facing\": \"north\"}}"),
                minimal(", \"markers\": {\"sign\": {\"pos\": [1, 1, 0], \"facing\": \"north\", \"mount\": \"roof\"}}"),
                minimal(", \"foundation\": \"floating\""),
                minimal(", \"tier\": 0"),
                minimal(", \"pools\": {\"houses\": -1}"),
                minimal(", \"license\": \"CC-BY-SA-4.0\""),
                minimal(", \"license\": \"All rights reserved\""),
                minimal(", \"author\": \"\""));
        for (String text : errors) {
            assertThrows(BuildingFiles.BuildingFileException.class,
                    () -> BuildingFiles.parse(BUILT_IN, json(text), warning -> {
                    }), text);
        }
    }

    @Test
    void fileOfAnotherSourceWithNoLicenseGetsAWarning() {
        List<String> warnings = new ArrayList<>();
        BuildingFiles.parse(PACK, json("{\"type\": \"home\", \"footprint\": [9, 9], \"height\": 10, \"color\": 1}"),
                warnings::add);

        assertEquals(List.of("unknown field \"color\"", "no author, source or license"), warnings);
    }

    @Test
    void entranceIsOnTheEdgeOfItsSide() {
        assertTrue(BuildingFiles.onSide(new BlockPos(0, 5, 3), Direction.WEST, 9, 9));
        assertTrue(BuildingFiles.onSide(new BlockPos(8, 1, 3), Direction.EAST, 9, 9));
        assertTrue(BuildingFiles.onSide(new BlockPos(3, 1, 8), Direction.SOUTH, 9, 9));
        assertTrue(!BuildingFiles.onSide(new BlockPos(3, 1, 8), Direction.NORTH, 9, 9));
        assertTrue(!BuildingFiles.onSide(new BlockPos(9, 1, 0), Direction.NORTH, 9, 9));
    }

    @Test
    void catalogueKeepsTheGoodFilesAndReportsTheBadFiles() {
        Map<Identifier, JsonElement> files = new LinkedHashMap<>();
        files.put(PACK, json(minimal("")));
        files.put(Identifier.fromNamespaceAndPath("my_pack", "bad"), json("{\"type\": \"home\"}"));
        files.put(Identifier.fromNamespaceAndPath("my_pack", "list"), JsonParser.parseString("[]"));
        Map<Identifier, List<BuildingCatalogue.Problem>> problems = new LinkedHashMap<>();

        Map<Identifier, BuildingMeta> loaded = BuildingCatalogue.load(files, problems);

        assertEquals(List.of(PACK), List.copyOf(loaded.keySet()));
        assertEquals(2, problems.size());
        assertTrue(problems.values().stream().flatMap(List::stream).allMatch(BuildingCatalogue.Problem::error));
    }

    /** Each building file of the mod loads with no error and no warning. */
    @Test
    void eachFileOfTheModLoadsWithNoProblem() throws IOException, URISyntaxException {
        Path files = Path.of(Objects.requireNonNull(BuildingFilesTest.class.getResource(
                "/data/folkhold_world/folkhold/buildings/village/bank.json")).toURI()).getParent().getParent();
        List<Path> paths;
        try (Stream<Path> walk = Files.walk(files)) {
            paths = walk.filter(path -> path.toString().endsWith(".json")).sorted().toList();
        }
        assertTrue(paths.size() > 300, "files: " + paths.size());
        for (Path path : paths) {
            String relative = files.relativize(path).toString().replace('\\', '/');
            Identifier id = Identifier.fromNamespaceAndPath("folkhold_world",
                    relative.substring(0, relative.length() - ".json".length()));
            List<String> warnings = new ArrayList<>();
            BuildingMeta meta = BuildingFiles.parse(id, json(Files.readString(path, StandardCharsets.UTF_8)),
                    warnings::add);
            assertEquals(List.of(), warnings, id.toString());
            assertEquals(id, meta.structure(), id.toString());
            assertEquals(meta, BuildingFiles.parse(id, BuildingWriter.write(meta), warnings::add), id.toString());
        }
    }

    /** Each sign anchor of the mod has a size. The taverns and the churches have large signs. */
    @Test
    void eachSignOfTheModHasASize() throws IOException, URISyntaxException {
        Path files = Path.of(Objects.requireNonNull(BuildingFilesTest.class.getResource(
                "/data/folkhold_world/folkhold/buildings/village/bank.json")).toURI()).getParent().getParent();
        List<Path> paths;
        try (Stream<Path> walk = Files.walk(files)) {
            paths = walk.filter(path -> path.toString().endsWith(".json")).sorted().toList();
        }
        int signs = 0;
        for (Path path : paths) {
            BuildingMeta meta = BuildingFiles.parse(PACK, json(Files.readString(path, StandardCharsets.UTF_8)),
                    warning -> {
                    });
            if (meta.sign().isEmpty()) {
                continue;
            }
            signs++;
            Optional<String> size = meta.sign().get().size();
            assertTrue(size.isPresent(), path + " has a sign with no size");
            if (meta.type().equals("tavern") || meta.type().equals("church")) {
                assertEquals(Optional.of("large"), size, path.toString());
            }
        }
        assertTrue(signs > 300, "signs: " + signs);
    }

    @Test
    void largeFacadesGetALargeSignByDefault() {
        assertEquals("large", BuildingFiles.defaultSignSize("tavern"));
        assertEquals("large", BuildingFiles.defaultSignSize("church"));
        assertEquals("standard", BuildingFiles.defaultSignSize("job_post"));
        assertEquals("standard", BuildingFiles.defaultSignSize("home"));
    }
}
