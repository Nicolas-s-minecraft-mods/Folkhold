package io.github.nicolasgoyon.folkhold.blocks.registry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignKind;
import io.github.nicolasgoyon.folkhold.blocks.block.SignForm;
import io.github.nicolasgoyon.folkhold.blocks.block.SignFrame;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;

/** The resources of the signs: the frame models, the emblem models and the block states. */
class SignResourcesTest {
    private static final String ASSETS = "/assets/folkhold_blocks/";
    private static final List<String> FACINGS = List.of("north", "east", "south", "west");

    /** Each sign has a frame for each facing, form and frame. */
    @Test
    void eachStateHasAFrame() throws IOException {
        for (String block : signs().keySet()) {
            Map<String, String> frames = parts(block, true);
            for (String facing : FACINGS) {
                for (SignForm form : SignForm.values()) {
                    for (SignFrame frame : SignFrame.values()) {
                        String key = "facing=" + facing + ",form=" + form.getSerializedName() + ",frame="
                                + frame.getSerializedName();
                        assertTrue(frames.containsKey(key), block + " has no frame " + key);
                    }
                }
            }
        }
    }

    /** Each sign has its own emblem for each facing and form. */
    @Test
    void eachStateHasItsEmblem() throws IOException {
        for (Map.Entry<String, String> sign : signs().entrySet()) {
            Map<String, String> emblems = parts(sign.getKey(), false);
            for (String facing : FACINGS) {
                for (SignForm form : SignForm.values()) {
                    String model = emblems.get("facing=" + facing + ",form=" + form.getSerializedName());
                    assertTrue(model != null && model.startsWith("folkhold_blocks:emblem/" + sign.getValue() + "/"),
                            sign.getKey() + " " + facing + " " + form + " has the emblem " + model);
                }
            }
        }
    }

    /** Each model of the block states of the signs exists. */
    @Test
    void eachModelOfTheSignStatesExists() throws IOException {
        for (String block : signs().keySet()) {
            List<String> models = new ArrayList<>(parts(block, true).values());
            models.addAll(parts(block, false).values());
            for (String model : models) {
                String path = ASSETS + "models/" + model.substring(model.indexOf(':') + 1) + ".json";
                assertNotNull(SignResourcesTest.class.getResource(path), block + " uses the missing model " + model);
            }
        }
    }

    /** Each sign has an item, an item model, a loot table and an English and a French name. */
    @Test
    void eachSignHasItsOtherResources() throws IOException {
        JsonObject english = json(ASSETS + "lang/en_us.json");
        JsonObject french = json(ASSETS + "lang/fr_fr.json");
        for (String block : signs().keySet()) {
            assertNotNull(json(ASSETS + "items/" + block + ".json"));
            assertNotNull(json(ASSETS + "models/item/" + block + ".json"));
            assertNotNull(json("/data/folkhold_blocks/loot_table/blocks/" + block + ".json"));
            assertTrue(english.has("block.folkhold_blocks." + block) && french.has("block.folkhold_blocks." + block),
                    block + " has no name");
        }
    }

    /** The tags have the block of each sign. */
    @Test
    void theTagsHaveEachSign() throws IOException {
        List<String> values = new ArrayList<>();
        for (String tag : List.of("building_signs", "job_signs")) {
            json("/data/folkhold_blocks/tags/block/" + tag + ".json").getAsJsonArray("values")
                    .forEach(value -> values.add(value.getAsString()));
        }
        assertEquals(signs().keySet().stream().map(block -> "folkhold_blocks:" + block).sorted().toList(),
                values.stream().sorted().toList());
    }

    /** The default state of a sign is the post form with the Ashmark frame: a saved sign with no form stays a post. */
    @Test
    void theDefaultStateIsAPostWithTheAshmarkFrame() {
        List<Block> blocks = new ArrayList<>(List.of(ModBlocks.JOB_SIGN.get()));
        ModBlocks.BUILDING_SIGNS.values().forEach(block -> blocks.add(block.get()));
        ModBlocks.JOB_SIGNS.values().forEach(block -> blocks.add(block.get()));
        for (Block block : blocks) {
            BlockState state = block.defaultBlockState();
            assertTrue(state.getValue(BuildingSignBlock.FORM) == SignForm.POST
                    && state.getValue(BuildingSignBlock.FRAME) == SignFrame.ASHMARK, state.toString());
        }
    }

    /** The emblem of each sign block. */
    private static Map<String, String> signs() {
        Map<String, String> signs = new TreeMap<>(Map.of("job_sign", "generic"));
        for (BuildingSignKind kind : BuildingSignKind.values()) {
            signs.put(kind.blockId(), kind.serializedName());
        }
        for (JobSignKind kind : JobSignKind.values()) {
            signs.put(kind.blockId(), kind.getSerializedName());
        }
        return signs;
    }

    /** The models of the parts of a sign: the parts with a frame, or the emblems. */
    private static Map<String, String> parts(String block, boolean withFrame) throws IOException {
        Map<String, String> parts = new TreeMap<>();
        for (JsonElement element : json(ASSETS + "blockstates/" + block + ".json").getAsJsonArray("multipart")) {
            JsonObject part = element.getAsJsonObject();
            JsonObject when = part.getAsJsonObject("when");
            if (when.has("frame") == withFrame) {
                String key = when.entrySet().stream().map(entry -> entry.getKey() + "="
                        + entry.getValue().getAsString()).collect(Collectors.joining(","));
                parts.put(key, part.getAsJsonObject("apply").get("model").getAsString());
            }
        }
        return parts;
    }

    private static JsonObject json(String path) throws IOException {
        try (InputStream stream = SignResourcesTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, "No file " + path);
            try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
    }
}
