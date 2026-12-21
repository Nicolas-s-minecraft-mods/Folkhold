package io.github.nicolasgoyon.folkhold.world.village.building;

import com.google.common.base.Splitter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;

/**
 * The reader of the Sponge schematic files ({@code .schem}, versions 2 and 3, the format of WorldEdit). It converts a
 * schematic into a vanilla structure tag.
 *
 * <ul>
 *   <li>Version 2: the root has {@code Width}, {@code Height}, {@code Length}, {@code Palette} (block state text to
 *       index), {@code BlockData} and {@code BlockEntities} ({@code Pos}, {@code Id} and the data of the block entity).
 *       </li>
 *   <li>Version 3: the root has the compound {@code Schematic}, with {@code Blocks}: {@code Palette}, {@code Data} and
 *       {@code BlockEntities} ({@code Pos}, {@code Id} and {@code Data}).</li>
 *   <li>The block data is an array of variable-length integers (7 bits in each byte), in the order
 *       {@code x + z * Width + y * Width * Length}.</li>
 *   <li>The structure has each position of the box, with its block (air too), the data of the block entities and the
 *       {@code DataVersion} of the schematic. The data fixer of the game updates it after the conversion (see
 *       {@link BuildingTemplates#read}). The entities of the schematic do not go into the structure.</li>
 * </ul>
 */
public final class SpongeSchematicReader {
    private SpongeSchematicReader() {
    }

    /**
     * Converts a schematic into a structure tag.
     *
     * @param root the root tag of the file
     * @return the structure tag
     * @throws BuildingFiles.BuildingFileException for a schematic that is not valid
     */
    public static CompoundTag read(CompoundTag root) {
        boolean v3 = root.contains("Schematic");
        CompoundTag schematic = v3 ? root.getCompoundOrEmpty("Schematic") : root;
        int version = schematic.getIntOr("Version", 0);
        if (version != 2 && version != 3) {
            throw new BuildingFiles.BuildingFileException("the Sponge schematic version " + version
                    + " is not supported: use the version 2 or 3");
        }
        int width = schematic.getShortOr("Width", (short) 0) & 0xFFFF;
        int height = schematic.getShortOr("Height", (short) 0) & 0xFFFF;
        int length = schematic.getShortOr("Length", (short) 0) & 0xFFFF;
        CompoundTag blocks = v3 ? schematic.getCompoundOrEmpty("Blocks") : schematic;
        CompoundTag palette = blocks.getCompoundOrEmpty("Palette");
        byte[] data = blocks.getByteArray(v3 ? "Data" : "BlockData").orElse(new byte[0]);
        ListTag entities = blocks.getListOrEmpty("BlockEntities");
        Map<Integer, CompoundTag> states = new HashMap<>();
        for (String key : palette.keySet()) {
            states.put(palette.getIntOr(key, 0), stateTag(key));
        }
        Map<Long, CompoundTag> blockEntities = new HashMap<>();
        for (int i = 0; i < entities.size(); i++) {
            CompoundTag entity = entities.getCompoundOrEmpty(i);
            int[] pos = entity.getIntArray("Pos").orElse(new int[0]);
            if (pos.length != 3) {
                continue;
            }
            CompoundTag nbt = v3 ? entity.getCompoundOrEmpty("Data").copy() : entity.copy();
            nbt.remove("Pos");
            nbt.remove("Id");
            nbt.putString("id", entity.getStringOr("Id", ""));
            blockEntities.put(key(pos[0], pos[1], pos[2]), nbt);
        }
        CompoundTag structure = TemplateTags.empty(width, height, length,
                schematic.getIntOr("DataVersion", 0));
        Map<Integer, Integer> paletteIndex = new LinkedHashMap<>();
        ListTag structurePalette = structure.getListOrEmpty("palette");
        ListTag structureBlocks = structure.getListOrEmpty("blocks");
        int offset = 0;
        int total = width * height * length;
        for (int index = 0; index < total; index++) {
            int value = 0;
            int shift = 0;
            while (true) {
                if (offset >= data.length) {
                    throw new BuildingFiles.BuildingFileException("the block data of the schematic is too short");
                }
                byte part = data[offset++];
                value |= (part & 0x7F) << shift;
                if ((part & 0x80) == 0) {
                    break;
                }
                shift += 7;
                if (shift > 28) {
                    throw new BuildingFiles.BuildingFileException("the block data has a number that is too large");
                }
            }
            CompoundTag state = states.get(value);
            if (state == null) {
                throw new BuildingFiles.BuildingFileException("the block data has the palette index " + value
                        + ", which is not in the palette");
            }
            int stateIndex = paletteIndex.computeIfAbsent(value, unused -> {
                structurePalette.add(state);
                return structurePalette.size() - 1;
            });
            int x = index % width;
            int z = (index / width) % length;
            int y = index / (width * length);
            CompoundTag block = new CompoundTag();
            ListTag pos = new ListTag();
            pos.add(IntTag.valueOf(x));
            pos.add(IntTag.valueOf(y));
            pos.add(IntTag.valueOf(z));
            block.put("pos", pos);
            block.putInt("state", stateIndex);
            CompoundTag nbt = blockEntities.get(key(x, y, z));
            if (nbt != null) {
                block.put("nbt", nbt);
            }
            structureBlocks.add(block);
        }
        return structure;
    }

    /**
     * The block state tag of a block state text, for example {@code minecraft:oak_stairs[facing=north,half=top]}.
     *
     * @param text the text
     * @return the tag, with {@code Name} and maybe {@code Properties}
     */
    public static CompoundTag stateTag(String text) {
        int open = text.indexOf('[');
        String name = open < 0 ? text : text.substring(0, open);
        Map<String, String> properties = new LinkedHashMap<>();
        if (open >= 0) {
            String inside = text.substring(open + 1, text.endsWith("]") ? text.length() - 1 : text.length());
            for (String pair : Splitter.on(',').split(inside)) {
                int equals = pair.indexOf('=');
                if (equals > 0) {
                    properties.put(pair.substring(0, equals).trim(), pair.substring(equals + 1).trim());
                }
            }
        }
        return TemplateTags.state(name.contains(":") ? name : "minecraft:" + name, properties);
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x1FFFFF) | (((long) y & 0x1FFFFF) << 21) | (((long) z & 0x1FFFFF) << 42);
    }
}
