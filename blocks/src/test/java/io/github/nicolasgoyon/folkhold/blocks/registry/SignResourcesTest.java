package io.github.nicolasgoyon.folkhold.blocks.registry;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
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
import org.junit.jupiter.api.Test;

/** The resources of the signs: the frame models, the emblem models and the block states. */
class SignResourcesTest {
    private static final String ASSETS = "/assets/folkhold_blocks/";

    /** The job sign and each building sign with a frame have a variant for each facing, form and frame. */
    @Test
    void framedSignsHaveAVariantForEachState() throws IOException {
        List<String> blocks = new ArrayList<>(List.of("job_sign"));
        for (BuildingSignKind kind : BuildingSignKind.values()) {
            if (hasEmblem(kind)) {
                blocks.add(kind.blockId());
            }
        }
        for (String block : blocks) {
            JsonObject variants = json(ASSETS + "blockstates/" + block + ".json").getAsJsonObject("variants");
            for (String facing : List.of("north", "east", "south", "west")) {
                for (SignForm form : SignForm.values()) {
                    for (SignFrame frame : SignFrame.values()) {
                        String key = "facing=" + facing + ",form=" + form.getSerializedName() + ",frame="
                                + frame.getSerializedName();
                        assertTrue(variants.has(key), block + " has no variant " + key);
                    }
                }
            }
        }
    }

    /** Each model of the block states of the signs exists. */
    @Test
    void eachModelOfTheSignStatesExists() throws IOException {
        List<String> blocks = new ArrayList<>(List.of("job_sign"));
        for (BuildingSignKind kind : BuildingSignKind.values()) {
            blocks.add(kind.blockId());
        }
        for (String block : blocks) {
            for (Map.Entry<String, JsonElement> variant : json(ASSETS + "blockstates/" + block + ".json")
                    .getAsJsonObject("variants").entrySet()) {
                String model = variant.getValue().getAsJsonObject().get("model").getAsString();
                String path = ASSETS + "models/" + model.substring(model.indexOf(':') + 1) + ".json";
                assertNotNull(SignResourcesTest.class.getResource(path), block + " uses the missing model " + model);
            }
        }
    }

    /** The generic emblem exists: a job with no emblem model shows it. The tavern and the forge have emblems. */
    @Test
    void theGenericTavernAndForgeEmblemsExist() {
        for (String emblem : List.of("generic", "tavern", "forge", "blacksmith", "herbalist")) {
            assertNotNull(SignResourcesTest.class.getResource(ASSETS + "models/emblem/" + emblem + ".json"),
                    "No emblem " + emblem);
        }
    }

    /** The default state of a sign is the post form with the Ashmark frame: a saved sign with no form stays a post. */
    @Test
    void theDefaultStateIsAPostWithTheAshmarkFrame() {
        for (BuildingSignKind kind : BuildingSignKind.values()) {
            var state = ModBlocks.buildingSign(kind).defaultBlockState();
            assertTrue(state.getValue(BuildingSignBlock.FORM) == SignForm.POST
                    && state.getValue(BuildingSignBlock.FRAME) == SignFrame.ASHMARK, kind + ": " + state);
        }
        var job = ModBlocks.JOB_SIGN.get().defaultBlockState();
        assertTrue(job.getValue(BuildingSignBlock.FORM) == SignForm.POST
                && job.getValue(BuildingSignBlock.FRAME) == SignFrame.ASHMARK, "job sign: " + job);
    }

    private static boolean hasEmblem(BuildingSignKind kind) {
        return SignResourcesTest.class.getResource(ASSETS + "models/emblem/" + kind.serializedName() + ".json")
                != null;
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
