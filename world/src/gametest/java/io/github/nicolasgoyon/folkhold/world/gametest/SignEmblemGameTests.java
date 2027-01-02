package io.github.nicolasgoyon.folkhold.world.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignKind;
import io.github.nicolasgoyon.folkhold.blocks.block.SignForm;
import io.github.nicolasgoyon.folkhold.blocks.block.SignFrame;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.economy.EconomyData;
import io.github.nicolasgoyon.folkhold.world.registry.ModPoiTypes;
import io.github.nicolasgoyon.folkhold.world.village.RepairRules;
import io.github.nicolasgoyon.folkhold.world.village.building.JobSigns;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;

/**
 * In-game tests of the signs: each job has its sign block, a blank sign changes to the sign of its job, a saved sign
 * with no form and no frame loads as a sign on the ground, and the pieces of a culture have its frame.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class SignEmblemGameTests {
    private static final BlockPos SIGN = new BlockPos(1, 1, 1);

    /** A job file of the test resources: a job with no sign block of its own. */
    private static final String TEST_JOB = "folkhold_world:test_smith";

    private SignEmblemGameTests() {
    }

    /**
     * Each job file of the mod has a job sign block of its own, and the block gives the job. A job of a data pack has
     * the blank sign, also when its path is the name of a job of the mod.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void eachJobHasItsSign(GameTestHelper helper) {
        List<String> jobs = EconomyData.jobs().keySet().stream()
                .filter(job -> job.startsWith(FolkholdWorld.MOD_ID + ":") && !job.equals(TEST_JOB)).toList();
        helper.assertTrue(jobs.size() >= 34, "The jobs of the mod: " + jobs);
        for (String job : jobs) {
            helper.assertTrue(ModBlocks.jobSign(job) instanceof JobSignBlock, "No sign block for the job " + job);
            helper.assertTrue(JobSigns.job(JobSigns.blockId(job), null).equals(job), "The sign block of " + job
                    + " gives the job " + JobSigns.job(JobSigns.blockId(job), null));
        }
        for (JobSignKind kind : JobSignKind.values()) {
            helper.assertTrue(jobs.contains(FolkholdWorld.MOD_ID + ":" + kind.job()), kind + " has no job file");
        }
        for (String job : List.of("test_pack:potter", "test_pack:baker", TEST_JOB)) {
            helper.assertTrue(ModBlocks.jobSign(job) == ModBlocks.JOB_SIGN.get(),
                    "The sign of " + job + " is not blank");
        }
        helper.succeed();
    }

    /**
     * A blank sign with a job of the mod in its data changes to the sign block of this job. The facing, the form and
     * the frame stay, and the point of interest stays. The key {@code emblem} selects the sign of stables. A blank
     * sign with a job of a data pack or with no job stays blank.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "sign_emblems")
    public static void aBlankSignChangesToTheSignOfItsJob(GameTestHelper helper) {
        BlockState blank = ModBlocks.JOB_SIGN.get().defaultBlockState()
                .setValue(BuildingSignBlock.FACING, Direction.EAST)
                .setValue(BuildingSignBlock.FORM, SignForm.HANGING)
                .setValue(BuildingSignBlock.FRAME, SignFrame.VALEHOLM);
        Map<BlockPos, Block> expected = new LinkedHashMap<>();
        placeSaved(helper, expected, blank, "{job: \"blacksmith\", icon: \"minecraft:anvil\"}",
                ModBlocks.jobSign(JobSignKind.BLACKSMITH));
        placeSaved(helper, expected, blank, "{job: \"folkhold_world:baker\"}", ModBlocks.jobSign(JobSignKind.BAKER));
        placeSaved(helper, expected, blank, "{job: \"rancher\", emblem: \"folkhold_blocks:stables\"}",
                ModBlocks.jobSign(JobSignKind.STABLES));
        placeSaved(helper, expected, blank, "{job: \"test_pack:potter\"}", ModBlocks.JOB_SIGN.get());
        placeSaved(helper, expected, blank, "{}", ModBlocks.JOB_SIGN.get());
        helper.runAfterDelay(5, () -> {
            expected.forEach((pos, block) -> {
                BlockState state = helper.getBlockState(pos);
                helper.assertTrue(state.equals(block.withPropertiesOf(blank)),
                        "Expected " + block + ", found " + state);
                helper.assertTrue(helper.getLevel().getPoiManager().exists(helper.absolutePos(pos),
                        type -> type.is(ModPoiTypes.JOB_SIGN_KEY)), "No point of interest for " + state);
                boolean data = helper.getLevel().getBlockEntity(helper.absolutePos(pos)) != null;
                helper.assertTrue(data == (block == ModBlocks.JOB_SIGN.get()), state + " has a block entity: " + data);
            });
            helper.assertTrue(JobSigns.jobAt(helper.getLevel(), helper.absolutePos(SIGN.east(3)))
                    .equals(Optional.of("test_pack:potter")), "The blank sign must keep the job of the data pack");
            expected.keySet().forEach(pos -> helper.setBlock(pos, Blocks.AIR));
            helper.succeed();
        });
    }

    /** Puts a blank sign with saved data at the next position to the east of {@link #SIGN}. */
    private static void placeSaved(GameTestHelper helper, Map<BlockPos, Block> expected, BlockState blank, String data,
            Block block) {
        BlockPos pos = SIGN.east(expected.size());
        expected.put(pos, block);
        helper.setBlock(pos, blank);
        try (ProblemReporter.ScopedCollector problems = new ProblemReporter.ScopedCollector(FolkholdWorld.LOGGER)) {
            helper.getLevel().getBlockEntity(helper.absolutePos(pos)).loadWithComponents(TagValueInput.create(problems,
                    helper.getLevel().registryAccess(), TagParser.parseCompoundFully(data)));
        } catch (CommandSyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The village heart gives another job to a post: the sign becomes the block of the job, or a blank sign. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void aSignGetsAnotherJob(GameTestHelper helper) {
        BlockState baker = ModBlocks.jobSign(JobSignKind.BAKER).defaultBlockState()
                .setValue(BuildingSignBlock.FORM, SignForm.WALL).setValue(BuildingSignBlock.FACING, Direction.SOUTH);
        helper.setBlock(SIGN, baker);
        BlockPos pos = helper.absolutePos(SIGN);
        for (String job : List.of("folkhold_world:mason", "test_pack:potter", "folkhold_world:weaver")) {
            BlockState before = helper.getBlockState(SIGN);
            helper.assertTrue(JobSignBlock.setJob(helper.getLevel(), pos, job), "No job sign for " + job);
            BlockState after = helper.getBlockState(SIGN);
            helper.assertTrue(after.equals(ModBlocks.jobSign(job).withPropertiesOf(baker)), job + ": " + after);
            helper.assertTrue(JobSigns.jobAt(helper.getLevel(), pos).equals(Optional.of(job)), "The sign has the job "
                    + JobSigns.jobAt(helper.getLevel(), pos) + ", not " + job);
            helper.assertFalse(RepairRules.isDamaged(after, before), "Another job is not damage: " + after);
        }
        helper.setBlock(SIGN, Blocks.STONE);
        helper.assertFalse(JobSignBlock.setJob(helper.getLevel(), pos, "mason"), "A stone is not a job sign");
        helper.setBlock(SIGN, Blocks.AIR);
        helper.succeed();
    }

    /**
     * A saved sign with only a facing (no form, no frame) loads as a post with the Ashmark frame. A saved sign with a
     * property that the block does not have, for example {@code size}, loads with its other properties.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void anOldSignLoadsAsAPost(GameTestHelper helper) {
        for (String block : new String[] {"folkhold_blocks:job_sign", "folkhold_blocks:job_sign_baker",
                "folkhold_blocks:building_sign_forge", "folkhold_blocks:building_sign_house"}) {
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
     * A sign is small: a suspended sign stays in its block, and a sign on the ground is less than 1.5 blocks high in
     * the column of its block. The collision box of the post form is 1.5 blocks high.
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
        frame(helper, "catalogue/ashmark/stables/stables_yard", ModBlocks.jobSign(JobSignKind.STABLES),
                SignFrame.ASHMARK, SignForm.BOARD);
        frame(helper, "catalogue/sunreach/stables/stables_court", ModBlocks.jobSign(JobSignKind.STABLES),
                SignFrame.SUNREACH, SignForm.BOARD);
        helper.succeed();
    }

    /**
     * The signs of the pieces of a culture have the frame of the culture: the job sign of the baker in the base style
     * (Ashmark), in Valeholm and in Sunreach. The tavern sign hangs on a wall.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void piecesHaveTheFrameOfTheirCulture(GameTestHelper helper) {
        frame(helper, "village/job_baker", ModBlocks.jobSign(JobSignKind.BAKER), SignFrame.ASHMARK, SignForm.WALL);
        frame(helper, "village/valeholm/job_baker", ModBlocks.jobSign(JobSignKind.BAKER), SignFrame.VALEHOLM,
                SignForm.POST);
        frame(helper, "village/sunreach/job_baker", ModBlocks.jobSign(JobSignKind.BAKER), SignFrame.SUNREACH,
                SignForm.POST);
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
     * player who walks along the street sees its emblem. The middle of the emblem is 2.5 to 4 blocks over the street
     * layer (y = 1), and a lantern stands on the bar.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "sign_emblems")
    public static void jobSignsHangOverTheStreet(GameTestHelper helper) {
        for (String job : List.of("baker", "farmer", "butcher", "mason", "carpenter", "blacksmith")) {
            Identifier id = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "village/job_" + job);
            StructureTemplate template = helper.getLevel().getStructureManager().get(id).orElseThrow();
            List<StructureTemplate.StructureBlockInfo> signs = JobSigns.of(template);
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
}
