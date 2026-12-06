package io.github.nicolasgoyon.folkhold.world.village.building;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

class SpongeSchematicReaderTest {
    private static final int WIDTH = 3;
    private static final int HEIGHT = 2;
    private static final int LENGTH = 4;
    /** More than 128 states: the indexes of the last states take 2 bytes. */
    private static final int STATES = 140;

    /** The palette index of a position: each position gets another state. */
    private static int stateOf(int x, int y, int z) {
        return (x + z * WIDTH + y * WIDTH * LENGTH) * 5 % STATES;
    }

    private static String name(int index) {
        return index == 0 ? "minecraft:air" : "minecraft:test_block_" + index + "[facing=north,lit=true]";
    }

    /** A test schematic, written as WorldEdit writes it. */
    private static CompoundTag schematic(int version) {
        CompoundTag palette = new CompoundTag();
        for (int i = 0; i < STATES; i++) {
            palette.putInt(name(i), i);
        }
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        for (int y = 0; y < HEIGHT; y++) {
            for (int z = 0; z < LENGTH; z++) {
                for (int x = 0; x < WIDTH; x++) {
                    int value = stateOf(x, y, z);
                    while ((value & ~0x7F) != 0) {
                        data.write((value & 0x7F) | 0x80);
                        value >>>= 7;
                    }
                    data.write(value);
                }
            }
        }
        CompoundTag chest = new CompoundTag();
        chest.putIntArray("Pos", new int[] {2, 1, 3});
        chest.putString("Id", "minecraft:chest");
        CompoundTag items = new CompoundTag();
        items.putString("CustomName", "\"Box\"");
        ListTag entities = new ListTag();
        CompoundTag schematic = new CompoundTag();
        schematic.putInt("Version", version);
        schematic.putInt("DataVersion", 3700);
        schematic.putShort("Width", (short) WIDTH);
        schematic.putShort("Height", (short) HEIGHT);
        schematic.putShort("Length", (short) LENGTH);
        schematic.putIntArray("Offset", new int[] {0, 0, 0});
        if (version == 2) {
            chest.merge(items);
            entities.add(chest);
            schematic.put("Palette", palette);
            schematic.putInt("PaletteMax", STATES);
            schematic.putByteArray("BlockData", data.toByteArray());
            schematic.put("BlockEntities", entities);
            return schematic;
        }
        chest.put("Data", items);
        entities.add(chest);
        CompoundTag blocks = new CompoundTag();
        blocks.put("Palette", palette);
        blocks.putByteArray("Data", data.toByteArray());
        blocks.put("BlockEntities", entities);
        schematic.put("Blocks", blocks);
        CompoundTag root = new CompoundTag();
        root.put("Schematic", schematic);
        return root;
    }

    @Test
    void versions2And3GiveTheSameStructure() {
        for (int version : List.of(2, 3)) {
            CompoundTag structure = SpongeSchematicReader.read(schematic(version));

            assertEquals(3700, structure.getInt("DataVersion"));
            assertEquals(List.of(WIDTH, HEIGHT, LENGTH), List.of(TemplateTags.size(structure).getX(),
                    TemplateTags.size(structure).getY(), TemplateTags.size(structure).getZ()));
            assertEquals(WIDTH * HEIGHT * LENGTH, structure.getList("blocks", Tag.TAG_COMPOUND).size());
            for (int y = 0; y < HEIGHT; y++) {
                for (int z = 0; z < LENGTH; z++) {
                    for (int x = 0; x < WIDTH; x++) {
                        assertEquals(SpongeSchematicReader.stateTag(name(stateOf(x, y, z))),
                                TemplateTags.blockState(structure, new BlockPos(x, y, z)), "version " + version
                                        + " at " + x + " " + y + " " + z);
                    }
                }
            }
            CompoundTag nbt = blockNbt(structure, new BlockPos(2, 1, 3));
            assertEquals("minecraft:chest", nbt.getString("id"), "version " + version);
            assertEquals("\"Box\"", nbt.getString("CustomName"), "version " + version);
        }
    }

    @Test
    void stateTextGivesTheNameAndTheProperties() {
        assertEquals(TemplateTags.state("minecraft:oak_stairs", Map.of("facing", "north", "half", "top")),
                SpongeSchematicReader.stateTag("minecraft:oak_stairs[facing=north,half=top]"));
        assertEquals(TemplateTags.state("minecraft:stone", Map.of()), SpongeSchematicReader.stateTag("stone"));
    }

    @Test
    void badSchematicsGiveAnError() {
        CompoundTag unknown = schematic(2);
        unknown.putInt("Version", 1);
        assertThrows(BuildingFiles.BuildingFileException.class, () -> SpongeSchematicReader.read(unknown));
        CompoundTag shortData = schematic(2);
        shortData.putByteArray("BlockData", new byte[] {1, 2});
        assertThrows(BuildingFiles.BuildingFileException.class, () -> SpongeSchematicReader.read(shortData));
        CompoundTag badIndex = schematic(2);
        badIndex.put("Palette", new CompoundTag());
        assertThrows(BuildingFiles.BuildingFileException.class, () -> SpongeSchematicReader.read(badIndex));
    }

    private static CompoundTag blockNbt(CompoundTag structure, BlockPos pos) {
        ListTag blocks = structure.getList("blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < blocks.size(); i++) {
            ListTag at = blocks.getCompound(i).getList("pos", Tag.TAG_INT);
            if (at.getInt(0) == pos.getX() && at.getInt(1) == pos.getY() && at.getInt(2) == pos.getZ()) {
                return blocks.getCompound(i).getCompound("nbt");
            }
        }
        return new CompoundTag();
    }
}
