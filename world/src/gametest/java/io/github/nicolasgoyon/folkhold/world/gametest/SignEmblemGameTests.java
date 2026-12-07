package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlockEntity;
import io.github.nicolasgoyon.folkhold.blocks.block.SignForm;
import io.github.nicolasgoyon.folkhold.blocks.block.SignFrame;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the sign emblems: the emblem of a job sign follows its job (the model data of the client model), a
 * saved sign with no form and no frame loads as a sign on the ground, and the pieces of a culture have its frame.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SignEmblemGameTests {
    private static final BlockPos SIGN = new BlockPos(1, 1, 1);

    private SignEmblemGameTests() {
    }

    /**
     * The emblem of a job sign is {@code folkhold_blocks:<job path>}, and the model data has it. An emblem of the data
     * replaces it, and the data keeps it.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void theEmblemFollowsTheJob(GameTestHelper helper) {
        helper.setBlock(SIGN, ModBlocks.JOB_SIGN.get().defaultBlockState());
        JobSignBlockEntity sign = helper.getBlockEntity(SIGN);
        helper.assertTrue(sign.emblem().isEmpty(), "A sign with no job has no emblem: " + sign.emblem());
        sign.setJob("folkhold_world:baker", ResourceLocation.withDefaultNamespace("bread"));
        expect(helper, sign, "folkhold_blocks:baker");
        sign.setJob("blacksmith", ResourceLocation.withDefaultNamespace("anvil"));
        expect(helper, sign, "folkhold_blocks:blacksmith");
        sign.setEmblem(ResourceLocation.fromNamespaceAndPath("folkhold_blocks", "herbalist"));
        expect(helper, sign, "folkhold_blocks:herbalist");
        CompoundTag saved = sign.saveWithoutMetadata(helper.getLevel().registryAccess());
        helper.assertTrue("folkhold_blocks:herbalist".equals(saved.getString(JobSignBlockEntity.EMBLEM_KEY)),
                "The data keeps the emblem: " + saved);
        sign.setEmblem(null);
        expect(helper, sign, "folkhold_blocks:blacksmith");
        helper.succeed();
    }

    /** A saved sign with only a facing (no form, no frame) loads as a post with the Ashmark frame. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void anOldSignLoadsAsAPost(GameTestHelper helper) {
        for (String block : new String[] {"folkhold_blocks:job_sign", "folkhold_blocks:building_sign_forge",
            "folkhold_blocks:building_sign_house"}) {
            CompoundTag tag = new CompoundTag();
            tag.putString("Name", block);
            CompoundTag properties = new CompoundTag();
            properties.putString("facing", "east");
            tag.put("Properties", properties);
            BlockState state = NbtUtils.readBlockState(helper.getLevel().holderLookup(Registries.BLOCK), tag);
            helper.assertTrue(state.getBlock() instanceof BuildingSignBlock, block + " loads as " + state);
            helper.assertTrue(state.getValue(BuildingSignBlock.FACING) == Direction.EAST
                    && state.getValue(BuildingSignBlock.FORM) == SignForm.POST
                    && state.getValue(BuildingSignBlock.FRAME) == SignFrame.ASHMARK, block + " loads as " + state);
        }
        helper.succeed();
    }

    /** The post form has a collision box. The wall and hanging forms have none: a player walks under them. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void onlyThePostFormHasACollisionBox(GameTestHelper helper) {
        BlockState post = ModBlocks.buildingSign(BuildingSignKind.TAVERN).defaultBlockState();
        for (SignForm form : SignForm.values()) {
            BlockState state = post.setValue(BuildingSignBlock.FORM, form);
            boolean empty = state.getCollisionShape(helper.getLevel(), helper.absolutePos(SIGN),
                    CollisionContext.empty()).isEmpty();
            helper.assertTrue(empty == (form != SignForm.POST), form + " has the wrong collision box");
        }
        helper.succeed();
    }

    /**
     * The signs of the pieces of a culture have the frame of the culture: the job sign of the baker in the base style
     * (Ashmark), in Valeholm and in Sunreach. The tavern sign hangs on a wall.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void piecesHaveTheFrameOfTheirCulture(GameTestHelper helper) {
        frame(helper, "village/job_baker", ModBlocks.JOB_SIGN.get(), SignFrame.ASHMARK, SignForm.POST);
        frame(helper, "village/valeholm/job_baker", ModBlocks.JOB_SIGN.get(), SignFrame.VALEHOLM, SignForm.POST);
        frame(helper, "village/sunreach/job_baker", ModBlocks.JOB_SIGN.get(), SignFrame.SUNREACH, SignForm.POST);
        frame(helper, "catalogue/ashmark/tavern/tavern_tall", ModBlocks.buildingSign(BuildingSignKind.TAVERN),
                SignFrame.ASHMARK, SignForm.WALL);
        helper.succeed();
    }

    private static void frame(GameTestHelper helper, String path, Block block, SignFrame frame, SignForm form) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(FolkholdWorld.MOD_ID, path);
        StructureTemplate template = helper.getLevel().getStructureManager().get(id).orElseThrow();
        List<StructureTemplate.StructureBlockInfo> signs = template.filterBlocks(BlockPos.ZERO,
                new StructurePlaceSettings(), block);
        helper.assertTrue(!signs.isEmpty(), id + " has no sign " + block);
        for (StructureTemplate.StructureBlockInfo sign : signs) {
            helper.assertTrue(sign.state().getValue(BuildingSignBlock.FRAME) == frame
                    && sign.state().getValue(BuildingSignBlock.FORM) == form, id + " has the sign " + sign.state());
        }
    }

    private static void expect(GameTestHelper helper, JobSignBlockEntity sign, String emblem) {
        ResourceLocation id = ResourceLocation.parse(emblem);
        helper.assertTrue(sign.emblem().filter(id::equals).isPresent(), "Emblem " + sign.emblem() + ", not " + id);
        helper.assertTrue(id.equals(sign.getModelData().get(JobSignBlockEntity.EMBLEM)),
                "Model data " + sign.getModelData().get(JobSignBlockEntity.EMBLEM) + ", not " + id);
    }
}
