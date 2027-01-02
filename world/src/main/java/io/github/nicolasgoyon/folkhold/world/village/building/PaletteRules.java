package io.github.nicolasgoyon.folkhold.world.village.building;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;

/**
 * The palette rule sets of the buildings: the block swaps of each biome variant, as data.
 *
 * <ul>
 *   <li>Each file {@code data/<namespace>/folkhold/palettes/<path>.json} is one rule set with the id
 *       {@code <namespace>:<path>}. {@code tools/structures/village.py} writes the rule set
 *       {@code folkhold_world:village}: the swaps of the biome variants of the village pieces.</li>
 *   <li>Format: {@code {"variants": {"<variant>": {"<block>": "<new block>", "<block>": {"block": "<new block>",
 *       "properties": "drop"}}}}}. A new block gets the properties of the old block that it has. With
 *       {@code "properties": "drop"}, it gets its default state.</li>
 *   <li>The processor {@code folkhold_world:palette} applies a rule set (see {@link PaletteProcessor}).</li>
 * </ul>
 */
public final class PaletteRules extends SimpleJsonResourceReloadListener<JsonElement> {
    /** The folder of the rule sets in a data pack. */
    public static final String DIRECTORY = "folkhold/palettes";

    /** Volatile: the server thread replaces the rule sets at a reload, and the generation threads read them. */
    private static volatile Map<Identifier, Map<String, Map<String, Swap>>> palettes = Map.of();

    /**
     * The swap of a block.
     *
     * @param block          the id of the new block
     * @param dropProperties true if the new block gets its default state
     */
    public record Swap(String block, boolean dropProperties) {
    }

    public PaletteRules() {
        super(ExtraCodecs.JSON, FileToIdConverter.json(DIRECTORY));
    }

    public static void onAddReloadListener(AddServerReloadListenersEvent event) {
        event.addListener(Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "palette_rules"),
                new PaletteRules());
    }

    /**
     * The swaps of a rule set for a biome variant.
     *
     * @param palette the id of the rule set
     * @param variant the name of the biome variant
     * @return the new block of each block, by block id, or empty for an unknown rule set or variant
     */
    public static Optional<Map<String, Swap>> swaps(Identifier palette, String variant) {
        return Optional.ofNullable(palettes.getOrDefault(palette, Map.of()).get(variant));
    }

    /** All the rule sets, by id. */
    public static Map<Identifier, Map<String, Map<String, Swap>>> all() {
        return palettes;
    }

    @Override
    protected void apply(Map<Identifier, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<Identifier, Map<String, Map<String, Swap>>> loaded = new LinkedHashMap<>();
        files.keySet().stream().sorted().forEach(id -> {
            try {
                loaded.put(id, parse(files.get(id).getAsJsonObject()));
            } catch (RuntimeException e) {
                FolkholdWorld.LOGGER.error("[Folkhold] palette {}: error: {}", id, e.getMessage());
            }
        });
        palettes = Collections.unmodifiableMap(loaded);
        FolkholdWorld.LOGGER.info("Loaded {} palette rule sets", loaded.size());
    }

    /**
     * Reads a rule set.
     *
     * @param json the content of the file
     * @return the swaps of each variant
     */
    public static Map<String, Map<String, Swap>> parse(JsonObject json) {
        Map<String, Map<String, Swap>> variants = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> variant : json.getAsJsonObject("variants").entrySet()) {
            Map<String, Swap> swaps = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> swap : variant.getValue().getAsJsonObject().entrySet()) {
                JsonElement value = swap.getValue();
                if (value.isJsonObject()) {
                    JsonObject object = value.getAsJsonObject();
                    swaps.put(swap.getKey(), new Swap(object.get("block").getAsString(),
                            object.has("properties") && object.get("properties").getAsString().equals("drop")));
                } else {
                    swaps.put(swap.getKey(), new Swap(value.getAsString(), false));
                }
            }
            variants.put(variant.getKey(), Collections.unmodifiableMap(swaps));
        }
        return Collections.unmodifiableMap(variants);
    }

    /**
     * Replaces the rule sets, for the tests.
     *
     * @param loaded the rule sets, by id
     */
    public static void replaceAll(Map<Identifier, Map<String, Map<String, Swap>>> loaded) {
        palettes = Collections.unmodifiableMap(new LinkedHashMap<>(loaded));
    }
}
