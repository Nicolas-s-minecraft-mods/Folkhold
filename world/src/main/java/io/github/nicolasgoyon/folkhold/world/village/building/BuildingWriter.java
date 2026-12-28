package io.github.nicolasgoyon.folkhold.world.village.building;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

/** Writes the metadata of a building in the format of {@link BuildingFiles}: the parser reads the same metadata. */
public final class BuildingWriter {
    private BuildingWriter() {
    }

    /**
     * The content of the metadata file of a building.
     *
     * @param meta the metadata
     * @return the content
     */
    public static JsonObject write(BuildingMeta meta) {
        JsonObject json = new JsonObject();
        json.addProperty("type", meta.type());
        meta.job().ifPresent(job -> json.addProperty("job", job));
        json.addProperty("tier", meta.tier());
        if (!meta.steps().isEmpty()) {
            JsonObject steps = new JsonObject();
            new TreeMap<>(meta.steps()).forEach((step, id) -> steps.addProperty(String.valueOf(step), id.toString()));
            json.add("steps", steps);
        }
        meta.cellar().ifPresent(id -> json.addProperty("cellar", id.toString()));
        if (!meta.styles().isEmpty()) {
            JsonArray styles = new JsonArray();
            meta.styles().forEach(styles::add);
            json.add("styles", styles);
        }
        meta.culture().ifPresent(culture -> json.addProperty("culture", culture));
        meta.replaces().ifPresent(id -> json.addProperty("replaces", id.toString()));
        json.addProperty("structure", meta.structure().toString());
        if (!meta.variants().isEmpty()) {
            JsonObject variants = new JsonObject();
            for (Map.Entry<String, Identifier> variant : new TreeMap<>(meta.variants()).entrySet()) {
                variants.addProperty(variant.getKey(), variant.getValue().toString());
            }
            json.add("variants", variants);
        }
        json.add("footprint", numbers(meta.width(), meta.depth()));
        json.addProperty("height", meta.height());
        meta.entrance().ifPresent(entrance -> {
            JsonObject door = new JsonObject();
            door.add("pos", position(entrance.pos()));
            door.addProperty("side", entrance.side().getSerializedName());
            json.add("entrance", door);
        });
        json.addProperty("ground_y", meta.groundY());
        meta.palette().ifPresent(palette -> json.addProperty("palette", palette.toString()));
        if (!meta.paletteKeep().isEmpty()) {
            JsonArray keep = new JsonArray();
            meta.paletteKeep().forEach(pos -> keep.add(position(pos)));
            json.add("palette_keep", keep);
        }
        json.addProperty("foundation", meta.foundation().name().toLowerCase(Locale.ROOT));
        json.add("markers", markers(meta));
        JsonObject pools = new JsonObject();
        new TreeMap<>(meta.pools()).forEach(pools::addProperty);
        json.add("pools", pools);
        json.addProperty("author", meta.author());
        json.addProperty("source", meta.source());
        json.addProperty("license", meta.license());
        return json;
    }

    private static JsonObject markers(BuildingMeta meta) {
        JsonObject markers = new JsonObject();
        Optional<BuildingMeta.Sign> sign = meta.sign();
        sign.ifPresent(value -> {
            JsonObject anchor = new JsonObject();
            anchor.add("pos", position(value.pos()));
            anchor.addProperty("facing", value.facing().getSerializedName());
            anchor.addProperty("form", value.form());
            anchor.addProperty("mount", value.mount());
            value.size().ifPresent(size -> anchor.addProperty("size", size));
            markers.add("sign", anchor);
        });
        markers.addProperty("beds", meta.beds());
        markers.addProperty("work_blocks", meta.workBlocks());
        return markers;
    }

    private static JsonArray position(BlockPos pos) {
        return numbers(pos.getX(), pos.getY(), pos.getZ());
    }

    private static JsonArray numbers(int... values) {
        JsonArray array = new JsonArray();
        for (int value : values) {
            array.add(value);
        }
        return array;
    }
}
