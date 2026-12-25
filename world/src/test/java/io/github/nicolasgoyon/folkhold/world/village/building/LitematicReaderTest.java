package io.github.nicolasgoyon.folkhold.world.village.building;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

class LitematicReaderTest {
    /** 20 states: 5 bits for each index, so some indexes start in one long and end in the next long. */
    private static final int STATES = 20;

    private static CompoundTag state(int index) {
        return index == 0 ? TemplateTags.state("minecraft:air", Map.of())
                : TemplateTags.state("minecraft:test_block_" + index, Map.of("level", String.valueOf(index % 4)));
    }

    /** The state index of a position of a region. */
    private static int stateOf(int region, int x, int y, int z) {
        return (region * 7 + x * 3 + y * 5 + z * 11) % STATES;
    }

    /** Packs the values with the bit layout of Litematica. */
    private static long[] pack(int[] values, int bits) {
        long[] data = new long[(values.length * bits + 63) / 64];
        for (int i = 0; i < values.length; i++) {
            long start = (long) i * bits;
            int first = (int) (start >> 6);
            int offset = (int) (start & 0x3F);
            data[first] |= ((long) values[i]) << offset;
            if (offset + bits > 64) {
                data[first + 1] |= ((long) values[i]) >>> (64 - offset);
            }
        }
        return data;
    }

    private static CompoundTag xyz(int x, int y, int z) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("x", x);
        tag.putInt("y", y);
        tag.putInt("z", z);
        return tag;
    }

    /** A region at a position, with a size that can be negative. */
    private static CompoundTag region(int number, int[] position, int[] size) {
        int sx = Math.abs(size[0]);
        int sy = Math.abs(size[1]);
        int sz = Math.abs(size[2]);
        int[] values = new int[sx * sy * sz];
        for (int y = 0; y < sy; y++) {
            for (int z = 0; z < sz; z++) {
                for (int x = 0; x < sx; x++) {
                    values[y * sx * sz + z * sx + x] = stateOf(number, x, y, z);
                }
            }
        }
        ListTag palette = new ListTag();
        for (int i = 0; i < STATES; i++) {
            palette.add(state(i));
        }
        CompoundTag region = new CompoundTag();
        region.put("Position", xyz(position[0], position[1], position[2]));
        region.put("Size", xyz(size[0], size[1], size[2]));
        region.put("BlockStatePalette", palette);
        region.putLongArray("BlockStates", pack(values, 5));
        ListTag tiles = new ListTag();
        if (number == 0) {
            CompoundTag chest = xyz(1, 0, 1);
            chest.putString("id", "minecraft:chest");
            tiles.add(chest);
        }
        region.put("TileEntities", tiles);
        region.put("Entities", new ListTag());
        return region;
    }

    /** A file with 2 regions: A at 0 0 0 with the size 3 2 4, B at 5 1 3 with the size -2 3 -3. */
    private static CompoundTag file() {
        CompoundTag regions = new CompoundTag();
        regions.put("A", region(0, new int[] {0, 0, 0}, new int[] {3, 2, 4}));
        regions.put("B", region(1, new int[] {5, 1, 3}, new int[] {-2, 3, -3}));
        CompoundTag root = new CompoundTag();
        root.putInt("Version", 6);
        root.putInt("MinecraftDataVersion", 3955);
        root.put("Regions", regions);
        return root;
    }

    @Test
    void regionsGoIntoOneBox() {
        CompoundTag structure = LitematicReader.read(file());

        assertEquals(3955, structure.getIntOr("DataVersion", 0));
        // A: x 0..2, y 0..1, z 0..3. B: x 4..5, y 1..3, z 1..3. The box: 6 x 4 x 4.
        assertEquals(List.of(6, 4, 4), List.of(TemplateTags.size(structure).getX(), TemplateTags.size(structure)
                .getY(), TemplateTags.size(structure).getZ()));
        assertEquals(3 * 2 * 4 + 2 * 3 * 3, structure.getListOrEmpty("blocks").size());
        for (int y = 0; y < 2; y++) {
            for (int z = 0; z < 4; z++) {
                for (int x = 0; x < 3; x++) {
                    assertEquals(state(stateOf(0, x, y, z)), TemplateTags.blockState(structure,
                            new BlockPos(x, y, z)), "A " + x + " " + y + " " + z);
                }
            }
        }
        for (int y = 0; y < 3; y++) {
            for (int z = 0; z < 3; z++) {
                for (int x = 0; x < 2; x++) {
                    assertEquals(state(stateOf(1, x, y, z)), TemplateTags.blockState(structure,
                            new BlockPos(4 + x, 1 + y, 1 + z)), "B " + x + " " + y + " " + z);
                }
            }
        }
        ListTag blocks = structure.getListOrEmpty("blocks");
        long chests = 0;
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag block = blocks.getCompoundOrEmpty(i);
            if (block.getCompoundOrEmpty("nbt").getStringOr("id", "").equals("minecraft:chest")) {
                ListTag pos = block.getListOrEmpty("pos");
                assertEquals(List.of(1, 0, 1), List.of(pos.getIntOr(0, 0), pos.getIntOr(1, 0), pos.getIntOr(2, 0)));
                chests++;
            }
        }
        assertEquals(1, chests);
    }

    @Test
    void valueCanSpanTwoLongs() {
        int[] values = new int[40];
        for (int i = 0; i < values.length; i++) {
            values[i] = (i * 7) % 32;
        }
        long[] data = pack(values, 5);
        for (int i = 0; i < values.length; i++) {
            assertEquals(values[i], LitematicReader.value(data, i, 5), "index " + i);
        }
    }

    @Test
    void badFilesGiveAnError() {
        assertThrows(BuildingFiles.BuildingFileException.class, () -> LitematicReader.read(new CompoundTag()));
        CompoundTag shortStates = file();
        shortStates.getCompoundOrEmpty("Regions").getCompoundOrEmpty("A").putLongArray("BlockStates", new long[] {0L});
        assertThrows(BuildingFiles.BuildingFileException.class, () -> LitematicReader.read(shortStates));
        CompoundTag large = file();
        large.getCompoundOrEmpty("Regions").getCompoundOrEmpty("A").put("Size", xyz(100, 2, 4));
        assertThrows(BuildingFiles.BuildingFileException.class, () -> LitematicReader.read(large));
    }
}
