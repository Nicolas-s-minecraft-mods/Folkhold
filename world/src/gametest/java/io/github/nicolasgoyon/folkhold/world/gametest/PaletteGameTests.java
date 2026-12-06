package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingTemplates;
import io.github.nicolasgoyon.folkhold.world.village.building.PaletteProcessor;
import io.github.nicolasgoyon.folkhold.world.village.building.PaletteRules;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the palette processor (see {@link PaletteProcessor}) against the biome variants that
 * {@code tools/structures/village.py} writes.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PaletteGameTests {
    private PaletteGameTests() {
    }

    /**
     * Each building file of the structure script with a palette: its base template with the palette processor of each
     * biome variant gives the same blocks as the template of the variant. The fences, the walls and the panes have the
     * same shapes.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "palette")
    public static void paletteGivesThePrebakedVariants(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        HolderGetter<Block> blocks = level.registryAccess().lookupOrThrow(Registries.BLOCK);
        helper.assertTrue(!PaletteRules.all().isEmpty(), "The palette rule sets must load");
        List<String> problems = new ArrayList<>();
        int compared = 0;
        for (BuildingMeta meta : BuildingCatalogue.packs().values()) {
            if (!meta.source().equals(BuildingTemplates.SCRIPT_SOURCE) || meta.palette().isEmpty()) {
                continue;
            }
            StructureTemplate base = level.getStructureManager().get(meta.structure()).orElseThrow();
            for (Map.Entry<String, ResourceLocation> variant : meta.variants().entrySet()) {
                StructureTemplate prebaked = level.getStructureManager().get(variant.getValue()).orElseThrow();
                Map<BlockPos, BlockState> expected = states(level, blocks, prebaked, null);
                Map<BlockPos, BlockState> actual = states(level, blocks, base, new PaletteProcessor(
                        meta.palette().get(), variant.getKey(), meta.paletteKeep()));
                compared++;
                for (Map.Entry<BlockPos, BlockState> block : expected.entrySet()) {
                    BlockState state = actual.get(block.getKey());
                    if (!block.getValue().equals(state) && problems.size() < 20) {
                        problems.add(variant.getValue() + " at " + block.getKey().toShortString() + ": "
                                + block.getValue() + ", the palette gives " + state);
                    }
                }
            }
        }
        helper.assertTrue(compared > 1000, "Variants compared: " + compared);
        helper.assertTrue(problems.isEmpty(), "The palette must give the blocks of the variants: " + problems);
        helper.succeed();
    }

    /** The blocks of a template after the jigsaw replacement and an optional processor, by position. */
    private static Map<BlockPos, BlockState> states(ServerLevel level, HolderGetter<Block> blocks,
            StructureTemplate template, @Nullable PaletteProcessor palette) {
        CompoundTag tag = template.save(new CompoundTag());
        ListTag paletteTag = tag.getList("palette", Tag.TAG_COMPOUND);
        ListTag blockTags = tag.getList("blocks", Tag.TAG_COMPOUND);
        List<StructureTemplate.StructureBlockInfo> infos = new ArrayList<>();
        for (int i = 0; i < blockTags.size(); i++) {
            CompoundTag block = blockTags.getCompound(i);
            ListTag pos = block.getList("pos", Tag.TAG_INT);
            infos.add(new StructureTemplate.StructureBlockInfo(new BlockPos(pos.getInt(0), pos.getInt(1),
                    pos.getInt(2)), NbtUtils.readBlockState(blocks, paletteTag.getCompound(block.getInt("state"))),
                    block.contains("nbt", Tag.TAG_COMPOUND) ? block.getCompound("nbt") : null));
        }
        StructurePlaceSettings settings = new StructurePlaceSettings().addProcessor(
                JigsawReplacementProcessor.INSTANCE);
        if (palette != null) {
            settings.addProcessor(palette);
        }
        Map<BlockPos, BlockState> states = new HashMap<>();
        for (StructureTemplate.StructureBlockInfo info : StructureTemplate.processBlockInfos(level, BlockPos.ZERO,
                BlockPos.ZERO, settings, infos, template)) {
            states.put(info.pos(), info.state());
        }
        return states;
    }
}
