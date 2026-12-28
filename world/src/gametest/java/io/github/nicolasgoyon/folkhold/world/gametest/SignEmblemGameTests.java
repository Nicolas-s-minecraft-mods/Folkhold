package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlockEntity;
import io.github.nicolasgoyon.folkhold.blocks.block.SignForm;
import io.github.nicolasgoyon.folkhold.blocks.block.SignFrame;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * In-game tests of the sign emblems: the emblem of a job sign follows its job (the model data of the client model), a
 * saved sign with no form and no frame loads as a sign on the ground, and the pieces of a culture have its frame.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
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
        JobSignBlockEntity sign = (JobSignBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(SIGN));
        helper.assertTrue(sign.emblem().isEmpty(), "A sign with no job has no emblem: " + sign.emblem());
        sign.setJob("folkhold_world:baker", Identifier.withDefaultNamespace("bread"));
        expect(helper, sign, "folkhold_blocks:baker");
        sign.setJob("blacksmith", Identifier.withDefaultNamespace("anvil"));
        expect(helper, sign, "folkhold_blocks:blacksmith");
        sign.setEmblem(Identifier.fromNamespaceAndPath("folkhold_blocks", "herbalist"));
        expect(helper, sign, "folkhold_blocks:herbalist");
        CompoundTag saved = sign.saveWithoutMetadata(helper.getLevel().registryAccess());
        helper.assertTrue("folkhold_blocks:herbalist".equals(saved.getStringOr(JobSignBlockEntity.EMBLEM_KEY, "")),
                "The data keeps the emblem: " + saved);
        sign.setEmblem(null);
        expect(helper, sign, "folkhold_blocks:blacksmith");
        helper.succeed();
    }

    /**
     * A saved sign with only a facing (no form, no frame) loads as a post with the Ashmark frame. A saved sign with a
     * property that the block does not have, for example {@code size}, loads with its other properties.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void anOldSignLoadsAsAPost(GameTestHelper helper) {
        for (String block : new String[] {"folkhold_blocks:job_sign", "folkhold_blocks:building_sign_forge",
            "folkhold_blocks:building_sign_house"}) {
            CompoundTag tag = new CompoundTag();
            tag.putString("Name", block);
            CompoundTag properties = new CompoundTag();
            properties.putString("facing", "east");
            properties.putString("size", "large");
            tag.put("Properties", properties);
            BlockState state = NbtUtils.readBlockState(helper.getLevel().holderLookup(Registries.BLOCK), tag);
            helper.assertTrue(state.getBlock() instanceof BuildingSignBlock, block + " loads as " + state);
            helper.assertTrue(state.getValue(BuildingSignBlock.FACING) == Direction.EAST
                    && state.getValue(BuildingSignBlock.FORM) == SignForm.POST
                    && state.getValue(BuildingSignBlock.FRAME) == SignFrame.ASHMARK,
                    block + " loads as " + state);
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
     * A sign is small: a suspended sign stays in its block, and a sign on the ground is less than 1.5 blocks high in the
     * column of its block. The collision box of the post form is 1.5 blocks high.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void aSignStaysInItsBlock(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(SIGN);
        for (SignForm form : SignForm.values()) {
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                BlockState sign = ModBlocks.JOB_SIGN.get().defaultBlockState()
                        .setValue(BuildingSignBlock.FACING, facing).setValue(BuildingSignBlock.FORM, form);
                AABB box = sign.getShape(helper.getLevel(), pos).bounds();
                helper.assertTrue(box.minX >= 0.0 && box.maxX <= 1.0 && box.minZ >= 0.0 && box.maxZ <= 1.0
                        && box.minY >= 0.0 && box.maxY <= (form == SignForm.POST ? 1.5 : 1.0),
                        form + " to the " + facing + " has the outline " + box);
            }
        }
        AABB collision = ModBlocks.JOB_SIGN.get().defaultBlockState().getCollisionShape(helper.getLevel(), pos)
                .bounds();
        helper.assertTrue(collision.maxY == 1.5, "The collision box of a post: " + collision);
        helper.succeed();
    }

    /**
     * The church sign is flat on the wall over the door, and the sign of the large stables is flat on the wall over the
     * gateway: a view from straight in front of the building sees it.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void largeFacadesHaveTheirSignOverTheDoor(GameTestHelper helper) {
        frame(helper, "catalogue/ashmark/church/church_tower", ModBlocks.buildingSign(BuildingSignKind.CHURCH),
                SignFrame.ASHMARK, SignForm.BOARD);
        frame(helper, "catalogue/ashmark/stables/stables_yard", ModBlocks.JOB_SIGN.get(), SignFrame.ASHMARK,
                SignForm.BOARD);
        frame(helper, "catalogue/sunreach/stables/stables_court", ModBlocks.JOB_SIGN.get(), SignFrame.SUNREACH,
                SignForm.BOARD);
        helper.succeed();
    }

    /**
     * The signs of the pieces of a culture have the frame of the culture: the job sign of the baker in the base style
     * (Ashmark), in Valeholm and in Sunreach. The tavern sign hangs on a wall.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void piecesHaveTheFrameOfTheirCulture(GameTestHelper helper) {
        frame(helper, "village/job_baker", ModBlocks.JOB_SIGN.get(), SignFrame.ASHMARK, SignForm.WALL);
        frame(helper, "village/valeholm/job_baker", ModBlocks.JOB_SIGN.get(), SignFrame.VALEHOLM, SignForm.POST);
        frame(helper, "village/sunreach/job_baker", ModBlocks.JOB_SIGN.get(), SignFrame.SUNREACH, SignForm.WALL);
        frame(helper, "catalogue/ashmark/tavern/tavern_tall", ModBlocks.buildingSign(BuildingSignKind.TAVERN),
                SignFrame.ASHMARK, SignForm.WALL);
        helper.succeed();
    }

    /** The bar of a wall sign holds a lantern: the lantern on the bar of a street blade does not drop. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void theBarOfAWallSignHoldsALantern(GameTestHelper helper) {
        helper.setBlock(SIGN.south(), Blocks.STONE);
        helper.setBlock(SIGN, ModBlocks.JOB_SIGN.get().defaultBlockState().setValue(BuildingSignBlock.FACING,
                Direction.NORTH).setValue(BuildingSignBlock.FORM, SignForm.WALL));
        helper.assertTrue(Blocks.LANTERN.defaultBlockState().canSurvive(helper.getLevel(),
                helper.absolutePos(SIGN.above())), "The bar of a wall sign holds no lantern");
        helper.succeed();
    }

    /**
     * The job sign of each house-workshop of the base style hangs on a bar out of the front wall (a street blade): a
     * player who walks along the street sees its emblem. The middle of the emblem is 2.5 to 4 blocks over the street layer
     * (y = 1), and a lantern stands on the bar.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void jobSignsHangOverTheStreet(GameTestHelper helper) {
        for (String job : List.of("baker", "farmer", "butcher", "mason", "carpenter", "blacksmith")) {
            Identifier id = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "village/job_" + job);
            StructureTemplate template = helper.getLevel().getStructureManager().get(id).orElseThrow();
            List<StructureTemplate.StructureBlockInfo> signs = template.filterBlocks(BlockPos.ZERO,
                    new StructurePlaceSettings(), ModBlocks.JOB_SIGN.get());
            helper.assertTrue(signs.size() == 1, id + " has " + signs.size() + " job signs");
            StructureTemplate.StructureBlockInfo sign = signs.get(0);
            helper.assertTrue(sign.state().getValue(BuildingSignBlock.FORM) == SignForm.WALL
                    && sign.state().getValue(BuildingSignBlock.FACING) == Direction.NORTH,
                    id + " has the job sign " + sign.state());
            double middle = sign.pos().getY() + 7.0 / 16 - 1;
            helper.assertTrue(middle >= 2.5 && middle <= 4.0, id + ": the emblem is " + middle + " over the street");
            boolean lantern = template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), Blocks.LANTERN)
                    .stream().anyMatch(info -> info.pos().equals(sign.pos().above()));
            helper.assertTrue(lantern, id + " has no lantern on the bar of its job sign");
        }
        helper.succeed();
    }

    private static void frame(GameTestHelper helper, String path, Block block, SignFrame frame, SignForm form) {
        Identifier id = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, path);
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
        Identifier id = Identifier.parse(emblem);
        helper.assertTrue(sign.emblem().filter(id::equals).isPresent(), "Emblem " + sign.emblem() + ", not " + id);
        helper.assertTrue(id.equals(sign.getModelData().get(JobSignBlockEntity.EMBLEM)),
                "Model data " + sign.getModelData().get(JobSignBlockEntity.EMBLEM) + ", not " + id);
    }
}
