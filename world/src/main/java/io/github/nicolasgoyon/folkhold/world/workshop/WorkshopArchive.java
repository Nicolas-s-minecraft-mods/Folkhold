package io.github.nicolasgoyon.folkhold.world.workshop;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackFormat;

/**
 * The export file of the building workshop: a ZIP file that is also a data pack.
 *
 * <ul>
 *   <li>{@code data/<namespace>/structure/<path>.nbt}: the structure templates of the buildings.</li>
 *   <li>{@code data/<namespace>/folkhold/buildings/<path>.json}: their metadata.</li>
 *   <li>{@code pack.mcmeta}: a world with this data pack uses the buildings.</li>
 *   <li>{@value #MANIFEST}: the list of the buildings with their size and their warnings.
 *       {@code scripts/buildings.py import} reads it and copies the buildings into the sources of the mod.</li>
 * </ul>
 */
public final class WorkshopArchive {
    /** The name of the list of the buildings in the ZIP file. */
    public static final String MANIFEST = "workshop.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private final Map<String, byte[]> files = new LinkedHashMap<>();
    private final JsonArray buildings = new JsonArray();

    /**
     * Adds a building.
     *
     * @param export   the files of the building
     * @param created  true for a building that the catalogue does not have
     * @param warnings the warnings of the plot
     */
    public void add(PlotExport export, boolean created, List<PlotStatus.Warning> warnings) throws IOException {
        for (Map.Entry<Identifier, CompoundTag> structure : export.structures().entrySet()) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            NbtIo.writeCompressed(structure.getValue(), bytes);
            files.put(path(structure.getKey(), "structure", ".nbt"), bytes.toByteArray());
        }
        files.put(path(export.meta().id(), BuildingCatalogue.DIRECTORY, ".json"),
                text(BuildingWriter.write(export.meta())));
        JsonObject entry = new JsonObject();
        entry.addProperty("id", export.meta().id().toString());
        entry.addProperty("new", created);
        JsonArray size = new JsonArray();
        size.add(export.meta().width());
        size.add(export.meta().depth());
        size.add(export.meta().height());
        entry.add("size", size);
        JsonArray notes = new JsonArray();
        warnings.forEach(warning -> notes.add(warning.serializedName()));
        entry.add("warnings", notes);
        buildings.add(entry);
    }

    /** The number of buildings. */
    public int count() {
        return buildings.size();
    }

    /**
     * Writes the ZIP file.
     *
     * @param file the file. Its folder can be missing.
     */
    public void write(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Path part = file.resolveSibling(file.getFileName() + ".part");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(part))) {
            put(zip, "pack.mcmeta", text(pack()));
            JsonObject manifest = new JsonObject();
            manifest.add("buildings", buildings);
            put(zip, MANIFEST, text(manifest));
            for (Map.Entry<String, byte[]> entry : files.entrySet()) {
                put(zip, entry.getKey(), entry.getValue());
            }
        }
        Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
    }

    private static JsonObject pack() {
        PackFormat format = SharedConstants.getCurrentVersion().packVersion(PackType.SERVER_DATA);
        JsonArray version = new JsonArray();
        version.add(format.major());
        version.add(format.minor());
        JsonObject pack = new JsonObject();
        pack.addProperty("description", "Folkhold building workshop");
        pack.add("min_format", version);
        pack.add("max_format", version.deepCopy());
        JsonObject json = new JsonObject();
        json.add("pack", pack);
        return json;
    }

    private static String path(Identifier id, String folder, String extension) {
        return "data/" + id.getNamespace() + "/" + folder + "/" + id.getPath() + extension;
    }

    private static byte[] text(JsonObject json) {
        return (GSON.toJson(json) + "\n").getBytes(StandardCharsets.UTF_8);
    }

    private static void put(ZipOutputStream zip, String name, byte[] content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content);
        zip.closeEntry();
    }
}
