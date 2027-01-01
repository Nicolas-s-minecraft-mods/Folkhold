package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;

/**
 * In-game tests for the blocks of the structure files. The game puts air in the place of an unknown block, with no
 * error. See {@link TestSupport}.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class TemplateBlocksGameTests {
    private TemplateBlocksGameTests() {
    }

    /**
     * Each block of the palettes of the structure files is in the block registry of the current version of the game.
     */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "template_blocks")
    public static void structureFilesHaveOnlyKnownBlocks(GameTestHelper helper) {
        Map<Identifier, Resource> files = helper.getLevel().getServer().getResourceManager().listResources("structure",
                id -> id.getNamespace().equals(FolkholdWorld.MOD_ID) && id.getPath().endsWith(".nbt"));
        helper.assertFalse(files.isEmpty(), "The mod must have structure files");
        Map<String, Identifier> unknown = new TreeMap<>();
        files.forEach((file, resource) -> {
            ListTag palette = palette(resource);
            for (int i = 0; i < palette.size(); i++) {
                String name = palette.getCompoundOrEmpty(i).getStringOr("Name", "");
                Identifier id = Identifier.tryParse(name);
                if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) {
                    unknown.putIfAbsent(name, file);
                }
            }
        });
        helper.assertTrue(unknown.isEmpty(), "Unknown blocks, with the first file of each block: " + unknown);
        helper.succeed();
    }

    /** The palette of a structure file, updated to the current version of the game as the template manager does. */
    private static ListTag palette(Resource resource) {
        try (InputStream stream = resource.open()) {
            CompoundTag tag = NbtIo.readCompressed(stream, NbtAccounter.unlimitedHeap());
            CompoundTag blocks = new CompoundTag();
            blocks.put("palette", tag.getListOrEmpty("palette"));
            return DataFixTypes.STRUCTURE.updateToCurrentVersion(DataFixers.getDataFixer(), blocks,
                    NbtUtils.getDataVersion(tag, 500)).getListOrEmpty("palette");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
