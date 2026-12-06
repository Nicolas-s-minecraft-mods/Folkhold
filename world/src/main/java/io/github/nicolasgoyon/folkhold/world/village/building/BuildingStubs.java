package io.github.nicolasgoyon.folkhold.world.village.building;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * The metadata stub of a structure file of the player folder: the command {@code /folkhold buildings stub <name>}.
 *
 * <ul>
 *   <li>The stub gets the type {@code home}, the size of the structure, the home beds (the heads of the beds) and the
 *       entrance. The entrance is the marker {@code folkhold:entrance}, else the middle of the north edge at the layer
 *       1.</li>
 *   <li>The fields {@code author}, {@code source} and {@code license} are empty: the player writes them.</li>
 *   <li>The command does not replace a metadata file that exists.</li>
 * </ul>
 */
public final class BuildingStubs {
    private BuildingStubs() {
    }

    /**
     * Writes the stub of a structure file.
     *
     * @param folder the player folder
     * @param name   the name of the structure file, with no extension
     * @return the metadata file
     * @throws IOException for a file that the server cannot read or write
     */
    public static Path write(Path folder, String name) throws IOException {
        Path json = folder.resolve(name + ".json");
        if (Files.exists(json)) {
            throw new BuildingFiles.BuildingFileException("the file " + json.getFileName() + " exists");
        }
        CompoundTag tag = BuildingTemplates.read(BuildingTemplates.structureFile(folder, name));
        Files.writeString(json, new GsonBuilder().setPrettyPrinting().create().toJson(stub(tag)) + "\n",
                StandardCharsets.UTF_8);
        return json;
    }

    /**
     * The metadata stub of a structure.
     *
     * @param tag the structure tag
     * @return the metadata
     */
    public static JsonObject stub(CompoundTag tag) {
        Vec3i size = TemplateTags.size(tag);
        Map<String, BlockPos> markers = TemplateTags.markers(tag.copy());
        BlockPos entrance = markers.getOrDefault("entrance", new BlockPos(size.getX() / 2, Math.min(1,
                size.getY() - 1), 0));
        Direction side = TemplateTags.edge(entrance, size).orElse(Direction.NORTH);
        JsonObject json = new JsonObject();
        json.addProperty("type", "home");
        json.add("footprint", numbers(size.getX(), size.getZ()));
        json.addProperty("height", size.getY());
        JsonObject door = new JsonObject();
        door.add("pos", numbers(entrance.getX(), entrance.getY(), entrance.getZ()));
        door.addProperty("side", side.getSerializedName());
        json.add("entrance", door);
        JsonObject marks = new JsonObject();
        Optional.ofNullable(markers.get("sign")).ifPresent(pos -> {
            JsonObject sign = new JsonObject();
            sign.add("pos", numbers(pos.getX(), pos.getY(), pos.getZ()));
            sign.addProperty("facing", side.getSerializedName());
            marks.add("sign", sign);
        });
        marks.addProperty("beds", beds(tag));
        json.add("markers", marks);
        json.addProperty("weight", 1);
        json.addProperty("author", "");
        json.addProperty("source", "");
        json.addProperty("license", "");
        return json;
    }

    /** The number of bed heads of a structure. */
    static int beds(CompoundTag tag) {
        ListTag palette = tag.contains("palettes", Tag.TAG_LIST) ? tag.getList("palettes", Tag.TAG_LIST).getList(0)
                : tag.getList("palette", Tag.TAG_COMPOUND);
        ListTag blocks = tag.getList("blocks", Tag.TAG_COMPOUND);
        int beds = 0;
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag state = palette.getCompound(blocks.getCompound(i).getInt("state"));
            if (state.getString("Name").endsWith("_bed")
                    && state.getCompound("Properties").getString("part").equals("head")) {
                beds++;
            }
        }
        return beds;
    }

    private static JsonArray numbers(int... values) {
        JsonArray array = new JsonArray();
        for (int value : values) {
            array.add(value);
        }
        return array;
    }
}
