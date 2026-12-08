package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarvedPumpkinBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests for the golem check of a carved pumpkin (see the mixin {@code CarvedPumpkinBlockMixin}). A building
 * can put a carved pumpkin near a chunk that is not loaded: the training dummies of the barracks have a carved pumpkin
 * head, and a village goes into the level chunk by chunk.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GolemCheckGameTests {
    /** A far X: no other test and no player loads the chunks there. */
    private static final int FAR_X = 23_000_000;
    private static final int FAR_Z = 7_000;
    /** The Y of the post of the dummy, over the ground of the flat test world. */
    private static final int POST_Y = 100;
    /**
     * The flags of the placement of a structure piece: no update of the neighbors. An update of a neighbor reads its
     * state, and this read loads the chunk of the neighbor.
     */
    private static final int PLACE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private GolemCheckGameTests() {
    }

    /**
     * A training dummy of the barracks (a fence post, a hay bale and a carved pumpkin head) on the last column of a
     * loaded chunk, next to a chunk that is not loaded. The blocks go into the level with the flags of a structure
     * piece. The placement of the head does not stop with an exception, the head stays, and no golem comes from the
     * dummy.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "golem_check")
    public static void aDummyHeadNextToAChunkThatIsNotLoadedGoesIntoTheLevel(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos chunk = new ChunkPos(FAR_X >> 4, FAR_Z >> 4);
        BlockPos post = new BlockPos(chunk.getMaxBlockX(), POST_Y, chunk.getMiddleBlockZ());
        BlockPos head = post.above(2);
        helper.assertTrue(!level.hasChunk(chunk.x + 1, chunk.z),
                "The test needs a chunk that is not loaded east of the dummy");

        level.setBlock(post, Blocks.SPRUCE_FENCE.defaultBlockState(), PLACE);
        level.setBlock(post.above(), Blocks.HAY_BLOCK.defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y), PLACE);
        level.setBlock(head, Blocks.CARVED_PUMPKIN.defaultBlockState()
                .setValue(CarvedPumpkinBlock.FACING, Direction.EAST), PLACE);

        helper.assertTrue(!level.hasChunk(chunk.x + 1, chunk.z), "The chunk east of the dummy must stay not loaded");
        helper.assertTrue(level.getBlockState(head).is(Blocks.CARVED_PUMPKIN),
                "The head of the dummy must stay at " + head);
        helper.assertTrue(level.getBlockState(post.above()).is(Blocks.HAY_BLOCK),
                "The body of the dummy must stay at " + post.above());
        AABB around = new AABB(head).inflate(4.0);
        helper.assertTrue(level.getEntities(EntityType.IRON_GOLEM, around, golem -> true).isEmpty()
                        && level.getEntities(EntityType.SNOW_GOLEM, around, golem -> true).isEmpty(),
                "No golem must come from the dummy");
        helper.succeed();
    }

    /** In loaded chunks, a carved pumpkin on a T of iron blocks makes an iron golem. */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "golem_check")
    public static void aPumpkinOnIronBlocksInLoadedChunksMakesAnIronGolem(GameTestHelper helper) {
        BlockState iron = Blocks.IRON_BLOCK.defaultBlockState();
        helper.setBlock(new BlockPos(2, 1, 2), iron);
        helper.setBlock(new BlockPos(1, 2, 2), iron);
        helper.setBlock(new BlockPos(2, 2, 2), iron);
        helper.setBlock(new BlockPos(3, 2, 2), iron);

        helper.setBlock(new BlockPos(2, 3, 2), Blocks.CARVED_PUMPKIN.defaultBlockState());

        helper.assertEntityPresent(EntityType.IRON_GOLEM);
        helper.assertBlockNotPresent(Blocks.CARVED_PUMPKIN, new BlockPos(2, 3, 2));
        helper.assertBlockNotPresent(Blocks.IRON_BLOCK, new BlockPos(2, 2, 2));
        helper.succeed();
    }
}
