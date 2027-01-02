package io.github.nicolasgoyon.folkhold.world.village.building;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;

/**
 * The reader of the Litematica files ({@code .litematic}). It converts a file into a vanilla structure tag. The reader
 * is plain NBT code: it does not need the Litematica mod.
 *
 * <ul>
 *   <li>The root has {@code MinecraftDataVersion} and {@code Regions}. Each region has {@code Position},
 *       {@code Size}, {@code BlockStatePalette}, {@code BlockStates} and {@code TileEntities}.</li>
 *   <li>A size can be negative: then the region goes from its position in the negative direction. The minimum corner
 *       of a region is {@code position + size + 1} on an axis with a negative size.</li>
 *   <li>{@code BlockStates} is an array of longs with the palette index of each position, in the order
 *       {@code x + z * sizeX + y * sizeX * sizeZ}. Each index has {@code max(2, bits of (palette size - 1))} bits.
 *       An index can start in one long and end in the next long.</li>
 *   <li>The position of a block entity ({@code x}, {@code y}, {@code z}) is relative to the minimum corner of its
 *       region.</li>
 *   <li>The structure is the box around all the regions. It has each position of each region, with its block (air
 *       too), the data of the block entities and the data version of the file. A position in no region has no block.
 *       The entities of the file do not go into the structure.</li>
 * </ul>
 */
public final class LitematicReader {
    private LitematicReader() {
    }

    /** A region of the file, with its minimum corner and its size (positive). */
    private record Region(CompoundTag tag, int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ) {
    }

    /**
     * Converts a Litematica file into a structure tag.
     *
     * @param root the root tag of the file
     * @return the structure tag
     * @throws BuildingFiles.BuildingFileException for a file that is not valid
     */
    public static CompoundTag read(CompoundTag root) {
        CompoundTag regions = root.getCompoundOrEmpty("Regions");
        if (regions.isEmpty()) {
            throw new BuildingFiles.BuildingFileException("the Litematica file has no region");
        }
        List<Region> list = new ArrayList<>();
        for (String name : regions.keySet().stream().sorted().toList()) {
            CompoundTag region = regions.getCompoundOrEmpty(name);
            CompoundTag position = region.getCompoundOrEmpty("Position");
            CompoundTag size = region.getCompoundOrEmpty("Size");
            int[] min = new int[3];
            int[] length = new int[3];
            String[] axes = {"x", "y", "z"};
            for (int i = 0; i < 3; i++) {
                int pos = position.getIntOr(axes[i], 0);
                int value = size.getIntOr(axes[i], 0);
                if (value == 0) {
                    throw new BuildingFiles.BuildingFileException("the region " + name + " has a size of 0");
                }
                min[i] = value < 0 ? pos + value + 1 : pos;
                length[i] = Math.abs(value);
            }
            list.add(new Region(region, min[0], min[1], min[2], length[0], length[1], length[2]));
        }
        int minX = list.stream().mapToInt(Region::minX).min().orElse(0);
        int minY = list.stream().mapToInt(Region::minY).min().orElse(0);
        int minZ = list.stream().mapToInt(Region::minZ).min().orElse(0);
        int maxX = list.stream().mapToInt(region -> region.minX() + region.sizeX()).max().orElse(0);
        int maxY = list.stream().mapToInt(region -> region.minY() + region.sizeY()).max().orElse(0);
        int maxZ = list.stream().mapToInt(region -> region.minZ() + region.sizeZ()).max().orElse(0);
        long volume = (long) (maxX - minX) * (maxY - minY) * (maxZ - minZ);
        if (maxX - minX > BuildingFiles.MAX_SIZE || maxY - minY > BuildingFiles.MAX_SIZE
                || maxZ - minZ > BuildingFiles.MAX_SIZE || volume <= 0) {
            throw new BuildingFiles.BuildingFileException("the box of the regions is " + (maxX - minX) + " x "
                    + (maxY - minY) + " x " + (maxZ - minZ) + ": the limit is " + BuildingFiles.MAX_SIZE);
        }
        CompoundTag structure = TemplateTags.empty(maxX - minX, maxY - minY, maxZ - minZ,
                root.getIntOr("MinecraftDataVersion", 0));
        ListTag palette = structure.getListOrEmpty("palette");
        ListTag blocks = structure.getListOrEmpty("blocks");
        Map<CompoundTag, Integer> indexes = new HashMap<>();
        for (Region region : list) {
            ListTag states = region.tag().getListOrEmpty("BlockStatePalette");
            if (states.isEmpty()) {
                throw new BuildingFiles.BuildingFileException("a region has no block state palette");
            }
            int[] toStructure = new int[states.size()];
            for (int i = 0; i < states.size(); i++) {
                CompoundTag state = states.getCompoundOrEmpty(i);
                toStructure[i] = indexes.computeIfAbsent(state, key -> {
                    palette.add(key.copy());
                    return palette.size() - 1;
                });
            }
            Map<Long, CompoundTag> entities = new HashMap<>();
            ListTag tiles = region.tag().getListOrEmpty("TileEntities");
            for (int i = 0; i < tiles.size(); i++) {
                CompoundTag tile = tiles.getCompoundOrEmpty(i).copy();
                long key = key(tile.getIntOr("x", 0), tile.getIntOr("y", 0), tile.getIntOr("z", 0));
                tile.remove("x");
                tile.remove("y");
                tile.remove("z");
                entities.put(key, tile);
            }
            long[] data = region.tag().getLongArray("BlockStates").orElse(new long[0]);
            int bits = Math.max(2, Integer.SIZE - Integer.numberOfLeadingZeros(states.size() - 1));
            long needed = ((long) region.sizeX() * region.sizeY() * region.sizeZ() * bits + 63) / 64;
            if (data.length < needed) {
                throw new BuildingFiles.BuildingFileException("the block states of a region are too short: "
                        + data.length + " longs, " + needed + " needed");
            }
            for (int y = 0; y < region.sizeY(); y++) {
                for (int z = 0; z < region.sizeZ(); z++) {
                    for (int x = 0; x < region.sizeX(); x++) {
                        long index = (long) y * region.sizeX() * region.sizeZ() + (long) z * region.sizeX() + x;
                        int value = value(data, index, bits);
                        if (value >= states.size()) {
                            throw new BuildingFiles.BuildingFileException("the block states have the palette index "
                                    + value + ", which is not in the palette");
                        }
                        CompoundTag block = new CompoundTag();
                        ListTag pos = new ListTag();
                        pos.add(IntTag.valueOf(region.minX() - minX + x));
                        pos.add(IntTag.valueOf(region.minY() - minY + y));
                        pos.add(IntTag.valueOf(region.minZ() - minZ + z));
                        block.put("pos", pos);
                        block.putInt("state", toStructure[value]);
                        CompoundTag nbt = entities.get(key(x, y, z));
                        if (nbt != null) {
                            block.put("nbt", nbt);
                        }
                        blocks.add(block);
                    }
                }
            }
        }
        return structure;
    }

    /**
     * The value of an index in a bit-packed array of longs. A value can start in one long and end in the next long.
     *
     * @param data  the array
     * @param index the index of the value
     * @param bits  the bits of each value
     * @return the value
     */
    static int value(long[] data, long index, int bits) {
        long mask = (1L << bits) - 1;
        long start = index * bits;
        int first = (int) (start >> 6);
        int last = (int) (((index + 1) * bits - 1) >> 6);
        int offset = (int) (start & 0x3F);
        if (first == last) {
            return (int) ((data[first] >>> offset) & mask);
        }
        return (int) (((data[first] >>> offset) | (data[last] << (64 - offset))) & mask);
    }

    private static long key(int x, int y, int z) {
        return ((long) x & 0x1FFFFF) | (((long) y & 0x1FFFFF) << 21) | (((long) z & 0x1FFFFF) << 42);
    }
}
