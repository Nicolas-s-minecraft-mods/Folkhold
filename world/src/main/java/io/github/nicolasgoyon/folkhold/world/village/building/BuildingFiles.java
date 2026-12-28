package io.github.nicolasgoyon.folkhold.world.village.building;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

/**
 * The parser of the metadata files of the buildings (see {@link BuildingMeta}).
 *
 * <p>Format (the fields with a default value are optional):
 * <pre>
 * {
 *   "type": "job_post",
 *   "job": "folkhold_world:baker",
 *   "tier": 1,
 *   "steps": {"2": "folkhold_world:village/job_baker_step2"},
 *   "cellar": "folkhold_world:village/job_baker_cellar",
 *   "styles": ["base"],
 *   "structure": "folkhold_world:village/job_baker",
 *   "variants": {"plains": "folkhold_world:village/plains/job_baker"},
 *   "footprint": [9, 9],
 *   "height": 10,
 *   "entrance": {"pos": [4, 1, 0], "side": "north"},
 *   "ground_y": 1,
 *   "palette": "folkhold_world:village",
 *   "palette_keep": [[2, 1, 6]],
 *   "foundation": "fill",
 *   "markers": {"sign": {"pos": [1, 1, 0], "facing": "north", "form": "job", "mount": "post"}, "beds": 2,
 *       "work_blocks": 4},
 *   "pools": {"jobs": 1},
 *   "weight": 1,
 *   "author": "nicolas-goyon",
 *   "source": "tools/structures/village.py",
 *   "license": "CC-BY-4.0"
 * }
 * </pre>
 *
 * <ul>
 *   <li>{@code type}, {@code footprint} and {@code height} are necessary.</li>
 *   <li>{@code structure}: by default, the id of the metadata file.</li>
 *   <li>{@code palette}: the palette rule set of the biome variants with no template in {@code variants}. No
 *       palette, or {@code none}: the building keeps its blocks in all the biomes. {@code palette_keep}: the
 *       positions that keep their blocks.</li>
 *   <li>{@code cellar}: the template of the building with a cellar. It has its own metadata file. Its {@code ground_y}
 *       is higher: the layers of the cellar are below the building. By default, no cellar.</li>
 *   <li>{@code tier}: 1 by default. {@code styles}: all the land styles by default. {@code ground_y}: the Y of the
 *       entrance, else 1. {@code foundation}: {@code fill} by default.</li>
 *   <li>{@code culture}: the culture of the villages that use the building, for example {@code sunreach} for a
 *       maritime building of the Sunreach villages. By default, all the cultures of the styles. {@code replaces}: the
 *       id of the building that this building replaces in the villages that use it.</li>
 *   <li>{@code pools}: by default, the pool of the type (see {@link #defaultPool}) with the weight {@code weight} (1 by
 *       default). A type with no pool gives no pool: the village plan does not place the building yet.</li>
 *   <li>{@code author}, {@code source} and {@code license}: necessary for a building of the mod, with a license of
 *       {@link #LICENSES}. A building of another source with no author, source or license gets a warning.</li>
 *   <li>{@code markers.sign.mount}: the form of the frame of the sign, {@code post} (the default), {@code wall},
 *       {@code hanging} or {@code board} (see {@link #MOUNTS}).</li>
 *   <li>{@code markers.sign.size}: the size of the sign, {@code small}, {@code standard} or {@code large} (see
 *       {@link #SIGN_SIZES}). The size goes on the sign of the template. With no size, the sign of the template keeps
 *       its size, and a new sign at the anchor gets the size of the type (see {@link #defaultSignSize}).</li>
 *   <li>A field that this version of the mod does not use gives a warning.</li>
 * </ul>
 */
public final class BuildingFiles {
    /** The style of the maritime villages. A building has this style only when its file says it. */
    public static final String MARITIME = "maritime";
    /** The style of the cultures with no style of their own. */
    public static final String BASE = "base";
    /** The building types. */
    public static final Set<String> TYPES = Set.of("home", "job_post", "storehouse", "barracks", "forge", "market",
            "bank", "field", "mill", "church", "tavern", "town_hall", "stables");
    /** The licenses that a building of the mod can have: the licenses that allow the distribution and the changes. */
    public static final Set<String> LICENSES = Set.of("CC0-1.0", "CC-BY-4.0");
    /** The largest building, in blocks, on each axis. */
    public static final int MAX_SIZE = 64;
    private static final Set<String> FIELDS = Set.of("type", "job", "tier", "steps", "cellar", "styles",
            "culture", "replaces", "structure", "variants", "footprint", "height", "entrance", "ground_y", "palette",
            "palette_keep", "foundation",
            "markers", "pools", "weight", "author", "source", "license");
    private static final Set<String> MARKER_FIELDS = Set.of("sign", "beds", "work_blocks");
    /** The mounts of a sign anchor: the forms of the frame of the sign. */
    public static final Set<String> MOUNTS = Set.of(BuildingMeta.Sign.POST, "wall", "hanging", "board");
    /** The sizes of a sign anchor (see {@code SignSize} of the blocks library). */
    public static final Set<String> SIGN_SIZES = Set.of("small", "standard", "large");
    /** The building types with a large facade: their sign is large by default. */
    public static final Set<String> LARGE_SIGN_TYPES = Set.of("tavern", "church", "market", "barracks", "stables",
            "town_hall");

    private BuildingFiles() {
    }

    /**
     * The size of a new sign of a building type with no size in its anchor: {@code large} for the types of
     * {@link #LARGE_SIGN_TYPES}, else {@code standard}.
     *
     * @param type the building type
     */
    public static String defaultSignSize(String type) {
        return LARGE_SIGN_TYPES.contains(type) ? "large" : "standard";
    }

    /** An error in a metadata file: the file gives no building. */
    public static final class BuildingFileException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public BuildingFileException(String message) {
            super(message);
        }
    }

    /**
     * The pool of the village plan for a building type, or empty for a type that the plan does not place yet.
     *
     * @param type the building type
     */
    public static Optional<String> defaultPool(String type) {
        return Optional.ofNullable(switch (type) {
            case "home", "storehouse", "barracks", "forge" -> "houses";
            case "job_post" -> "jobs";
            case "market" -> "market";
            case "bank" -> "bank";
            case "field" -> "fields";
            case "mill" -> "mills";
            default -> null;
        });
    }

    /**
     * True if a building id is a building of the mod: its namespace is the namespace of the world mod.
     *
     * @param id the id of the building
     */
    public static boolean builtIn(Identifier id) {
        return id.getNamespace().equals(FolkholdWorld.MOD_ID);
    }

    /**
     * Reads a metadata file.
     *
     * @param id       the id of the building
     * @param json     the content of the file
     * @param warnings receives each warning: the building loads
     * @return the metadata
     * @throws BuildingFileException for an error: the building does not load
     */
    public static BuildingMeta parse(Identifier id, JsonObject json, Consumer<String> warnings) {
        for (String key : json.keySet()) {
            if (!FIELDS.contains(key)) {
                warnings.accept("unknown field \"" + key + "\"");
            }
        }
        String type = string(json, "type").orElseThrow(() -> error("no field \"type\""));
        if (!TYPES.contains(type)) {
            throw error("unknown type \"" + type + "\"");
        }
        Optional<String> job = string(json, "job");
        if (type.equals("job_post") && job.isEmpty()) {
            throw error("the type \"job_post\" needs a field \"job\"");
        }
        int tier = integer(json, "tier", 1);
        if (tier < 1) {
            throw error("the tier must be 1 or more");
        }
        Map<Integer, Identifier> steps = new LinkedHashMap<>();
        if (json.has("steps")) {
            for (Map.Entry<String, JsonElement> entry : object(json, "steps").entrySet()) {
                try {
                    steps.put(Integer.parseInt(entry.getKey()), location(entry.getValue(), "steps"));
                } catch (NumberFormatException e) {
                    throw error("the step \"" + entry.getKey() + "\" is not a number");
                }
            }
        }
        Optional<Identifier> cellar = json.has("cellar")
                ? Optional.of(location(json.get("cellar"), "cellar")) : Optional.empty();
        List<String> styles = new ArrayList<>();
        if (json.has("styles")) {
            for (JsonElement style : array(json, "styles")) {
                styles.add(style.getAsString());
            }
        }
        Optional<Identifier> replaces = json.has("replaces")
                ? Optional.of(location(json.get("replaces"), "replaces")) : Optional.empty();
        Identifier structure = json.has("structure") ? location(json.get("structure"), "structure") : id;
        Map<String, Identifier> variants = new LinkedHashMap<>();
        if (json.has("variants")) {
            for (Map.Entry<String, JsonElement> entry : object(json, "variants").entrySet()) {
                variants.put(entry.getKey(), location(entry.getValue(), "variants"));
            }
        }
        JsonArray footprint = array(json, "footprint");
        if (footprint.size() != 2) {
            throw error("the field \"footprint\" must have 2 numbers: the width and the depth");
        }
        int width = footprint.get(0).getAsInt();
        int depth = footprint.get(1).getAsInt();
        int height = integer(json, "height", 0);
        if (width < 1 || depth < 1 || height < 1 || width > MAX_SIZE || depth > MAX_SIZE || height > MAX_SIZE) {
            throw error("the size " + width + " x " + height + " x " + depth + " is not in the range 1 to "
                    + MAX_SIZE);
        }
        Optional<BuildingMeta.Entrance> entrance = Optional.empty();
        if (json.has("entrance")) {
            JsonObject value = object(json, "entrance");
            BlockPos pos = pos(value, "pos");
            Direction side = horizontal(value, "side");
            if (!onSide(pos, side, width, depth)) {
                throw error("the entrance " + pos.toShortString() + " is not on the " + side.getName()
                        + " edge of the box");
            }
            entrance = Optional.of(new BuildingMeta.Entrance(pos, side));
        }
        int groundY = integer(json, "ground_y", entrance.map(value -> value.pos().getY()).orElse(1));
        Optional<Identifier> palette = Optional.empty();
        if (json.has("palette") && !string(json, "palette").orElse("").equals("none")) {
            palette = Optional.of(location(json.get("palette"), "palette"));
        }
        List<BlockPos> paletteKeep = new ArrayList<>();
        if (json.has("palette_keep")) {
            for (JsonElement element : array(json, "palette_keep")) {
                JsonObject wrapper = new JsonObject();
                wrapper.add("pos", element);
                paletteKeep.add(pos(wrapper, "pos"));
            }
        }
        BuildingMeta.Foundation foundation = enumValue(BuildingMeta.Foundation.class,
                string(json, "foundation").orElse("fill"), "foundation");
        Optional<BuildingMeta.Sign> sign = Optional.empty();
        int beds = 0;
        int workBlocks = 0;
        if (json.has("markers")) {
            JsonObject markers = object(json, "markers");
            for (String key : markers.keySet()) {
                if (!MARKER_FIELDS.contains(key)) {
                    warnings.accept("unknown field \"markers." + key + "\"");
                }
            }
            if (markers.has("sign")) {
                JsonObject value = object(markers, "sign");
                BlockPos pos = pos(value, "pos");
                if (!inside(pos, width, height, depth)) {
                    throw error("the sign " + pos.toShortString() + " is not in the box");
                }
                String mount = string(value, "mount").orElse(BuildingMeta.Sign.POST);
                if (!MOUNTS.contains(mount)) {
                    throw error("the sign mount \"" + mount + "\" is not one of " + MOUNTS);
                }
                Optional<String> size = string(value, "size");
                if (size.isPresent() && !SIGN_SIZES.contains(size.get())) {
                    throw error("the sign size \"" + size.get() + "\" is not one of " + SIGN_SIZES);
                }
                sign = Optional.of(new BuildingMeta.Sign(pos, horizontal(value, "facing"),
                        string(value, "form").orElse("building"), mount, size));
            }
            beds = integer(markers, "beds", 0);
            workBlocks = integer(markers, "work_blocks", 0);
        }
        Map<String, Integer> pools = new LinkedHashMap<>();
        if (json.has("pools")) {
            for (Map.Entry<String, JsonElement> entry : object(json, "pools").entrySet()) {
                pools.put(entry.getKey(), entry.getValue().getAsInt());
            }
        } else {
            int weight = integer(json, "weight", 1);
            defaultPool(type).ifPresent(pool -> pools.put(pool, weight));
        }
        if (pools.values().stream().anyMatch(weight -> weight < 0)) {
            throw error("a weight is less than 0");
        }
        String author = string(json, "author").orElse("");
        String source = string(json, "source").orElse("");
        String license = string(json, "license").orElse("");
        if (builtIn(id)) {
            if (author.isEmpty() || source.isEmpty()) {
                throw error("a building of the mod needs the fields \"author\" and \"source\"");
            }
            if (!LICENSES.contains(license)) {
                throw error("the license \"" + license + "\" is not one of " + String.join(", ",
                        LICENSES.stream().sorted().toList()));
            }
        } else if (author.isEmpty() || source.isEmpty() || license.isEmpty()) {
            warnings.accept("no author, source or license");
        }
        return new BuildingMeta(id, type, job, tier, steps, cellar, styles, string(json, "culture"),
                replaces, structure, variants,
                width, depth, height, entrance, groundY, palette, paletteKeep, foundation, sign, beds, workBlocks,
                pools, author, source,
                license);
    }

    /** True if a position is on a side of the box of a footprint, at any height. */
    static boolean onSide(BlockPos pos, Direction side, int width, int depth) {
        boolean inX = pos.getX() >= 0 && pos.getX() < width;
        boolean inZ = pos.getZ() >= 0 && pos.getZ() < depth;
        return switch (side) {
            case NORTH -> inX && pos.getZ() == 0;
            case SOUTH -> inX && pos.getZ() == depth - 1;
            case WEST -> inZ && pos.getX() == 0;
            case EAST -> inZ && pos.getX() == width - 1;
            default -> false;
        };
    }

    private static boolean inside(BlockPos pos, int width, int height, int depth) {
        return pos.getX() >= 0 && pos.getX() < width && pos.getY() >= 0 && pos.getY() < height && pos.getZ() >= 0
                && pos.getZ() < depth;
    }

    private static BuildingFileException error(String message) {
        return new BuildingFileException(message);
    }

    private static Optional<String> string(JsonObject json, String key) {
        if (!json.has(key)) {
            return Optional.empty();
        }
        JsonElement value = json.get(key);
        if (!value.isJsonPrimitive()) {
            throw error("the field \"" + key + "\" is not a text");
        }
        return Optional.of(value.getAsString());
    }

    private static int integer(JsonObject json, String key, int fallback) {
        if (!json.has(key)) {
            return fallback;
        }
        try {
            return json.get(key).getAsInt();
        } catch (RuntimeException e) {
            throw error("the field \"" + key + "\" is not a number");
        }
    }

    private static JsonObject object(JsonObject json, String key) {
        JsonElement value = json.get(key);
        if (value == null || !value.isJsonObject()) {
            throw error("the field \"" + key + "\" is not an object");
        }
        return value.getAsJsonObject();
    }

    private static JsonArray array(JsonObject json, String key) {
        JsonElement value = json.get(key);
        if (value == null || !value.isJsonArray()) {
            throw error("the field \"" + key + "\" is not a list");
        }
        return value.getAsJsonArray();
    }

    private static Identifier location(JsonElement value, String key) {
        Identifier id = value.isJsonPrimitive() ? Identifier.tryParse(value.getAsString()) : null;
        if (id == null) {
            throw error("the field \"" + key + "\" has an id that is not valid: " + value);
        }
        return id;
    }

    private static BlockPos pos(JsonObject json, String key) {
        JsonArray value = array(json, key);
        if (value.size() != 3) {
            throw error("the field \"" + key + "\" must have 3 numbers");
        }
        return new BlockPos(value.get(0).getAsInt(), value.get(1).getAsInt(), value.get(2).getAsInt());
    }

    private static Direction horizontal(JsonObject json, String key) {
        Direction direction = Direction.byName(string(json, key).orElse(""));
        if (direction == null || direction.getAxis().isVertical()) {
            throw error("the field \"" + key + "\" must be north, south, west or east");
        }
        return direction;
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, String value, String key) {
        try {
            return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw error("the field \"" + key + "\" has an unknown value \"" + value + "\"");
        }
    }
}
