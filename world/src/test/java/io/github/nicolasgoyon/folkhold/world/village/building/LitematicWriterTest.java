package io.github.nicolasgoyon.folkhold.world.village.building;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;

/**
 * The Litematica reader reads the file of the Python writer of the schematics pack ({@code tools/structures/
 * litematic.py}). The script {@code tools/schematics/fixture.py} writes the file {@code /litematic/writer.litematic}.
 */
class LitematicWriterTest {
    private static final int STATES = 20;

    /** The state index of a position, as {@code state_of} in {@code tools/schematics/fixture.py}. */
    private static int stateOf(int x, int y, int z) {
        return (x * 3 + y * 5 + z * 11) % STATES;
    }

    private static CompoundTag read() throws IOException {
        try (InputStream stream = LitematicWriterTest.class.getResourceAsStream("/litematic/writer.litematic")) {
            assertNotNull(stream, "No resource /litematic/writer.litematic");
            return NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap());
        }
    }

    @Test
    void readerGetsTheBlocksOfTheWriter() throws IOException {
        CompoundTag root = read();
        assertEquals("Writer test", root.getCompoundOrEmpty("Metadata").getStringOr("Name", ""));
        CompoundTag structure = LitematicReader.read(root);

        assertEquals(List.of(5, 3, 4), List.of(TemplateTags.size(structure).getX(), TemplateTags.size(structure)
                .getY(), TemplateTags.size(structure).getZ()));
        for (int y = 0; y < 3; y++) {
            for (int z = 0; z < 4; z++) {
                for (int x = 0; x < 5; x++) {
                    CompoundTag expected;
                    int index = stateOf(x, y, z);
                    if (x == 1 && y == 0 && z == 1) {
                        expected = TemplateTags.state("minecraft:chest", Map.of("facing", "north", "type", "single",
                                "waterlogged", "false"));
                    } else if (index == 0) {
                        expected = TemplateTags.state("minecraft:air", Map.of());
                    } else {
                        expected = TemplateTags.state("minecraft:test_block_" + index,
                                Map.of("level", String.valueOf(index % 4)));
                    }
                    assertEquals(expected, TemplateTags.blockState(structure, new BlockPos(x, y, z)),
                            x + " " + y + " " + z);
                }
            }
        }
        ListTag blocks = structure.getListOrEmpty("blocks");
        int chests = 0;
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
}
