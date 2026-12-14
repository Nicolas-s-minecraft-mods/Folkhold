package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.entity.FactionUnit;
import io.github.nicolasgoyon.folkhold.world.level.ReadyChunks;
import io.github.nicolasgoyon.folkhold.world.village.VillageClearing;
import io.github.nicolasgoyon.folkhold.world.village.VillageLayout;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.VillageTickets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests for the chunk tickets of a village (see {@link VillageTickets}): the heart of a large village works
 * when the game loads only a part of the village.
 *
 * <p>The tests use a far position: no other test and no player loads the chunks there. A forced chunk keeps the chunk
 * of the heart loaded, as a player near the heart does. The game then loads the chunks 2 chunks or less from the
 * chunk of the heart, and not the other chunks of the village.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class VillageTicketsGameTests {
    /** A far X: no other test and no player loads the chunks there. */
    private static final int FAR_X = 21_000_000;
    private static final int FAR_Z = 9_000;
    /** The Y of the floor of the village, over the ground of the flat test world. */
    private static final int FLOOR_Y = 99;
    /** The area of the village goes this number of blocks from the heart on the horizontal plane. */
    private static final int AREA_RADIUS = 70;
    /** The far bed and the far tree are this number of blocks from the heart: 4 chunks from the chunk of the heart. */
    private static final int FAR = 60;
    /** The height of the trunk of the far tree. */
    private static final int TRUNK = 4;
    /**
     * The flags of the placement of a structure piece: no update of the neighbors. An update of a neighbor reads its
     * state, and this read loads the chunk of the neighbor.
     */
    private static final int PLACE = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private VillageTicketsGameTests() {
    }

    /**
     * A village with an area of 141 × 141 blocks, a bed in a far chunk and a tree on a street in another far chunk. The
     * game loads only the chunks near the heart: the heart does not clear and does not scan. Then the heart keeps the chunks
     * of its village loaded with its tickets. The far chunks become ready, the clearing removes the far tree, the scan
     * finds the far bed and the heart makes its garrison.
     */
    @GameTest(template = "empty", timeoutTicks = TestSupport.WORKER_TICKS, batch = "village_tickets")
    public static void heartLoadsTheFarChunksOfItsVillage(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos heartChunk = new ChunkPos(FAR_X >> 4, FAR_Z >> 4);
        BlockPos heartPos = new BlockPos(heartChunk.getMiddleBlockX(), FLOOR_Y + 1, heartChunk.getMiddleBlockZ());
        BlockPos bedFoot = heartPos.offset(FAR, 0, 0);
        BlockPos bedHead = bedFoot.east();
        BlockPos treeRoot = heartPos.offset(0, 0, -FAR);
        BoundingBox area = new BoundingBox(heartPos.getX() - AREA_RADIUS, FLOOR_Y - 4, heartPos.getZ() - AREA_RADIUS,
                heartPos.getX() + AREA_RADIUS, FLOOR_Y + 20, heartPos.getZ() + AREA_RADIUS);
        VillageReference reference = new VillageReference(List.of(), List.of(), Optional.of(area), List.of(),
                Optional.empty(), List.of(), List.of(treeRoot), Map.of());
        BoundingBox box = VillageClearing.box(reference).orElseThrow();
        helper.assertTrue(!ReadyChunks.isReady(level, bedFoot) && !ReadyChunks.isReady(level, treeRoot),
                "The test needs far chunks that are not loaded");

        // The far bed and the far tree. The writes load their chunks for a short time.
        level.setBlock(bedFoot.below(), Blocks.STONE.defaultBlockState(), PLACE);
        level.setBlock(bedHead.below(), Blocks.STONE.defaultBlockState(), PLACE);
        BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST);
        level.setBlock(bedFoot, bed.setValue(BedBlock.PART, BedPart.FOOT), PLACE);
        level.setBlock(bedHead, bed.setValue(BedBlock.PART, BedPart.HEAD), PLACE);
        level.setBlock(treeRoot.below(), Blocks.STONE.defaultBlockState(), PLACE);
        for (int y = 0; y < TRUNK; y++) {
            level.setBlock(treeRoot.above(y), Blocks.OAK_LOG.defaultBlockState(), PLACE);
        }
        BlockPos top = treeRoot.above(TRUNK);
        BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
        level.setBlock(top, leaves, PLACE);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            level.setBlock(top.below().relative(side), leaves, PLACE);
        }
        // The heart on a floor, in a forced chunk.
        level.setChunkForced(heartChunk.x, heartChunk.z, true);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                level.setBlock(heartPos.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), PLACE);
            }
        }
        level.setBlock(heartPos, ModBlocks.VILLAGE_HEART.get().defaultBlockState(), Block.UPDATE_ALL);
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) level.getBlockEntity(heartPos);
        heart.setRepairReference(reference);
        TestSupport.setLevel(helper, heart, 1);

        TestSupport.thenWaitForWorker(helper, TestSupport.thenWaitForWorker(helper, helper.startSequence(),
                () -> !ReadyChunks.isReady(level, bedFoot) && !ReadyChunks.isReady(level, treeRoot),
                "The chunks of the far bed and of the far tree must unload after the writes")
                .thenExecute(() -> {
                    heart.clearTrees(level);
                    heart.clearTrees(level);
                    heart.ensureGarrison(level.getGameTime());
                    helper.assertTrue(!heart.isCleared() && !heart.getLayout().isScanned()
                                    && heart.getUnits().isEmpty(),
                            "With a part of the village only, the heart must not clear, scan or make its garrison");
                }),
                () -> {
                    // The heart refreshes its tickets while a player is near.
                    heart.holdArea(level);
                    return VillageLayout.isAreaReady(level, box);
                }, "The tickets of the heart must load all the chunks of the village")
                .thenExecute(() -> {
                    boolean ready = VillageLayout.isAreaReady(level, box);
                    heart.clearTrees(level);
                    heart.clearTrees(level);
                    heart.ensureGarrison(level.getGameTime());
                    boolean treeGone = level.getBlockState(treeRoot).isAir() && level.getBlockState(top).isAir();
                    boolean cleared = heart.isCleared();
                    boolean scanned = heart.getLayout().isScanned();
                    boolean bedFound = heart.getLayout().beds().contains(bedHead);
                    List<FactionUnit> units = heart.getUnits();
                    int unitCount = units.size();
                    units.forEach(Entity::discard);
                    level.setBlock(heartPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    level.setChunkForced(heartChunk.x, heartChunk.z, false);

                    // A failed wait does not stop the sequence: this check gives the cause of the failure.
                    helper.assertTrue(ready, "The tickets of the heart must load all the chunks of the village");
                    helper.assertTrue(cleared, "The heart must clear the village when its chunks are ready");
                    helper.assertTrue(treeGone, "The tree on the street in the far chunk must go: " + treeRoot);
                    helper.assertTrue(scanned, "The heart must scan the village when its chunks are ready");
                    helper.assertTrue(bedFound, "The scan must find the bed in the far chunk: " + bedHead);
                    helper.assertTrue(unitCount > 0, "The heart must make its garrison");
                    helper.succeed();
                });
    }
}
