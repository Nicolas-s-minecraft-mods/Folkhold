package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlockEntity;
import io.github.nicolasgoyon.folkhold.blocks.block.SignForm;
import io.github.nicolasgoyon.folkhold.blocks.block.SignFrame;
import io.github.nicolasgoyon.folkhold.blocks.block.SignSize;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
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

    /**
     * A saved sign with only a facing (no form, no frame, no size) loads as a small post with the Ashmark frame, with
     * no light.
     */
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
                    && state.getValue(BuildingSignBlock.FRAME) == SignFrame.ASHMARK
                    && state.getValue(BuildingSignBlock.SIZE) == SignSize.SMALL
                    && state.getLightEmission(helper.getLevel(), helper.absolutePos(SIGN)) == 0,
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
     * A large sign gives the light of its lantern. Its outline goes out of its block: a large wall sign goes 2 blocks
     * out of the wall. The post form keeps its collision box in its own block for each size, 1.5 blocks high.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void largeSignsGiveLightAndKeepTheirCollisionBox(GameTestHelper helper) {
        BlockState sign = ModBlocks.JOB_SIGN.get().defaultBlockState().setValue(BuildingSignBlock.FACING,
                Direction.NORTH);
        BlockPos pos = helper.absolutePos(SIGN);
        int large = sign.setValue(BuildingSignBlock.SIZE, SignSize.LARGE).getLightEmission(helper.getLevel(), pos);
        int standard = sign.setValue(BuildingSignBlock.SIZE, SignSize.STANDARD).getLightEmission(helper.getLevel(),
                pos);
        helper.assertTrue(large > 10 && standard == 0, "Only a large sign gives light: " + large + ", " + standard);
        AABB wall = sign.setValue(BuildingSignBlock.FORM, SignForm.WALL).setValue(BuildingSignBlock.SIZE,
                SignSize.LARGE).getShape(helper.getLevel(), pos).bounds();
        helper.assertTrue(wall.minZ < -2.0 && wall.maxZ <= 1.0 && wall.minY < -1.5,
                "A large wall sign that faces north goes 2 blocks north and 1.5 blocks down: " + wall);
        AABB board = sign.setValue(BuildingSignBlock.FORM, SignForm.BOARD).setValue(BuildingSignBlock.SIZE,
                SignSize.LARGE).getShape(helper.getLevel(), pos).bounds();
        helper.assertTrue(board.maxZ <= 1.0 && board.minZ > 0.3 && board.minY >= 0.0 && board.maxY > 2.4
                && board.minX < -0.7 && board.maxX > 1.7, "A large board that faces north is flat on its wall: " + board);
        for (SignSize size : SignSize.values()) {
            AABB collision = sign.setValue(BuildingSignBlock.SIZE, size).getCollisionShape(helper.getLevel(), pos)
                    .bounds();
            helper.assertTrue(collision.minX >= 0.0 && collision.maxX <= 1.0 && collision.minZ >= 0.0
                    && collision.maxZ <= 1.0 && collision.maxY == 1.5, size + " post: collision box " + collision);
        }
        helper.succeed();
    }

    /**
     * The signs of the large facades are large: the taverns, the churches and the large stables of the catalogue. The
     * church sign is a board over the door, and the sign of the large stables is a board over the gateway: a view from
     * straight in front of the building sees it.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void largeFacadesHaveLargeSigns(GameTestHelper helper) {
        for (String path : List.of("catalogue/ashmark/tavern/tavern_tall", "catalogue/ashmark/church/church_tower")) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(FolkholdWorld.MOD_ID, path);
            StructureTemplate template = helper.getLevel().getStructureManager().get(id).orElseThrow();
            boolean large = template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(),
                    path.contains("tavern") ? ModBlocks.buildingSign(BuildingSignKind.TAVERN)
                            : ModBlocks.buildingSign(BuildingSignKind.CHURCH)).stream()
                    .allMatch(info -> info.state().getValue(BuildingSignBlock.SIZE) == SignSize.LARGE);
            helper.assertTrue(large, id + " has a sign that is not large");
        }
        frame(helper, "catalogue/ashmark/church/church_tower", ModBlocks.buildingSign(BuildingSignKind.CHURCH),
                SignFrame.ASHMARK, SignForm.BOARD);
        for (String path : List.of("catalogue/ashmark/stables/stables_yard",
                "catalogue/sunreach/stables/stables_court")) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(FolkholdWorld.MOD_ID, path);
            StructureTemplate template = helper.getLevel().getStructureManager().get(id).orElseThrow();
            boolean large = template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(),
                    ModBlocks.JOB_SIGN.get()).stream()
                    .allMatch(info -> info.state().getValue(BuildingSignBlock.SIZE) == SignSize.LARGE);
            helper.assertTrue(large, id + " has a job sign that is not large");
            frame(helper, path, ModBlocks.JOB_SIGN.get(),
                    path.contains("sunreach") ? SignFrame.SUNREACH : SignFrame.ASHMARK, SignForm.BOARD);
        }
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
        frame(helper, "village/sunreach/job_baker", ModBlocks.JOB_SIGN.get(), SignFrame.SUNREACH, SignForm.POST);
        frame(helper, "catalogue/ashmark/tavern/tavern_tall", ModBlocks.buildingSign(BuildingSignKind.TAVERN),
                SignFrame.ASHMARK, SignForm.WALL);
        helper.succeed();
    }

    /**
     * The arm of a wall sign holds a lantern for each size: the lantern on the arm of a street blade does not drop.
     * The post form does not hold a lantern on the block above its foot.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void theArmOfAWallSignHoldsALantern(GameTestHelper helper) {
        BlockPos wall = SIGN.south();
        helper.setBlock(wall, Blocks.STONE);
        for (SignSize size : SignSize.values()) {
            helper.setBlock(SIGN, ModBlocks.JOB_SIGN.get().defaultBlockState().setValue(BuildingSignBlock.FACING,
                    Direction.NORTH).setValue(BuildingSignBlock.FORM, SignForm.WALL).setValue(BuildingSignBlock.SIZE,
                    size));
            helper.assertTrue(Blocks.LANTERN.defaultBlockState().canSurvive(helper.getLevel(),
                    helper.absolutePos(SIGN.above())), "The arm of a " + size + " wall sign holds no lantern");
        }
        helper.setBlock(SIGN, ModBlocks.JOB_SIGN.get().defaultBlockState());
        helper.assertFalse(Blocks.LANTERN.defaultBlockState().canSurvive(helper.getLevel(),
                helper.absolutePos(SIGN.above())), "A post sign holds a lantern");
        helper.succeed();
    }

    /**
     * The job sign of each house-workshop of the base style hangs on an arm out of the front wall (a street blade): a
     * player who walks along the street sees its emblem. The emblem is 2.5 to 4 blocks over the street layer (y = 1),
     * and a lantern stands on the arm.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void jobSignsHangOverTheStreet(GameTestHelper helper) {
        for (String job : List.of("baker", "farmer", "butcher", "mason", "carpenter", "blacksmith")) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "village/job_" + job);
            StructureTemplate template = helper.getLevel().getStructureManager().get(id).orElseThrow();
            List<StructureTemplate.StructureBlockInfo> signs = template.filterBlocks(BlockPos.ZERO,
                    new StructurePlaceSettings(), ModBlocks.JOB_SIGN.get());
            helper.assertTrue(signs.size() == 1, id + " has " + signs.size() + " job signs");
            StructureTemplate.StructureBlockInfo sign = signs.get(0);
            helper.assertTrue(sign.state().getValue(BuildingSignBlock.FORM) == SignForm.WALL
                    && sign.state().getValue(BuildingSignBlock.FACING) == Direction.NORTH
                    && sign.state().getValue(BuildingSignBlock.SIZE) == SignSize.STANDARD,
                    id + " has the job sign " + sign.state());
            double middle = sign.pos().getY() - 0.2 - 1;
            helper.assertTrue(middle >= 2.5 && middle <= 4.0, id + ": the emblem is " + middle + " over the street");
            boolean lantern = template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), Blocks.LANTERN)
                    .stream().anyMatch(info -> info.pos().equals(sign.pos().above()));
            helper.assertTrue(lantern, id + " has no lantern on the arm of its job sign");
        }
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
