package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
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
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * In-game tests for the chunk tickets of a village (see {@link VillageTickets}): the heart of a large village works
 * when the game loads only a part of the village.
 *
 * <p>The tests use a far position: no other test and no player loads the chunks there. A forced chunk keeps the chunk
 * of the heart loaded, as a player near the heart does. The game then loads the chunks 2 chunks or less from the
 * chunk of the heart, and not the other chunks of the village. The entities tick only in the chunk of the heart, as
 * out of the simulation distance of a player.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class VillageTicketsGameTests {
    /** A far X: no other test and no player loads the chunks there. */
    private static final int FAR_X = 21_000_000;
    private static final int FAR_Z = 9_000;
    /** The Z of the heart of the test of the entity ticks: its village does not touch the village of the other test. */
    private static final int LIFE_Z = 12_000;
    /** The Z of the heart of the test of the limit of the ticking chunks. */
    private static final int LIMIT_Z = 15_000;
    /** The test of the limit checks the far chunk during this number of ticks after its load. */
    private static final int LIMIT_TICKS = 60;
    /** The day time of the test of the entity ticks: the villagers sleep. */
    private static final long MIDNIGHT = 18_000L;
    /** The heart refreshes its tickets at this interval in the test of the entity ticks, in ticks. */
    private static final int REFRESH_TICKS = 20;
    /** The villager in the far chunk must sleep in its bed in this number of ticks. */
    private static final int SLEEP_TICKS = 600;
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
     * game loads only the chunks near the heart: the heart does not clear and does not scan. Then the heart keeps the
     * chunks of its village loaded with its tickets. The far chunks become ready, the clearing removes the far tree,
     * the scan finds the far bed and the heart makes its garrison.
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
        level.setChunkForced(heartChunk.x(), heartChunk.z(), true);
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
                    // The 3 steps of the clearing: the trees, the powder snow and the ground traps.
                    heart.clearTrees(level);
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
                    // The 3 steps of the clearing: the trees, the powder snow and the ground traps.
                    heart.clearTrees(level);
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
                    level.setChunkForced(heartChunk.x(), heartChunk.z(), false);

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

    /**
     * A village with an area of 141 × 141 blocks, and a bed and a villager in a far chunk. With the forced chunk of the
     * heart only, the entities of the far chunk do not tick, as in the outer band of a capital out of the simulation
     * distance of the player. The tickets of the heart load the far chunk and tick its entities: the villager ticks on
     * each tick, and at midnight it walks to its bed and sleeps in it.
     */
    @GameTest(template = "empty", timeoutTicks = TestSupport.WORKER_TICKS, batch = "village_tickets_life")
    public static void heartTicksTheEntitiesOfItsFarChunks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos heartChunk = new ChunkPos(FAR_X >> 4, LIFE_Z >> 4);
        BlockPos heartPos = new BlockPos(heartChunk.getMiddleBlockX(), FLOOR_Y + 1, heartChunk.getMiddleBlockZ());
        BlockPos bedFoot = heartPos.offset(FAR, 0, 0);
        BlockPos bedHead = bedFoot.east();
        BlockPos start = bedFoot.west(3);
        BoundingBox area = new BoundingBox(heartPos.getX() - AREA_RADIUS, FLOOR_Y - 4, heartPos.getZ() - AREA_RADIUS,
                heartPos.getX() + AREA_RADIUS, FLOOR_Y + 20, heartPos.getZ() + AREA_RADIUS);
        VillageReference reference = new VillageReference(List.of(), List.of(), Optional.of(area), List.of(),
                Optional.empty(), List.of(), List.of(), Map.of());
        helper.assertTrue(!ReadyChunks.isReady(level, bedFoot), "The test needs a far chunk that is not loaded");

        // The heart on a floor, in a forced chunk.
        level.setChunkForced(heartChunk.x(), heartChunk.z(), true);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                level.setBlock(heartPos.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), PLACE);
            }
        }
        level.setBlock(heartPos, ModBlocks.VILLAGE_HEART.get().defaultBlockState(), Block.UPDATE_ALL);
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) level.getBlockEntity(heartPos);
        heart.setRepairReference(reference);
        TestSupport.setLevel(helper, heart, 1);
        Villager[] villager = {null};
        long[] added = {0L};
        TestSupport.atTestEnd(helper, () -> {
            if (villager[0] != null) {
                villager[0].discard();
            }
            level.setBlock(heartPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.setChunkForced(heartChunk.x(), heartChunk.z(), false);
        });

        TestSupport.thenWaitForWorker(helper, helper.startSequence(), () -> {
            // The heart refreshes its tickets while a player is near.
            heart.holdArea(level);
            return ReadyChunks.isReady(level, bedFoot) && level.isPositionEntityTicking(start)
                    && level.isPositionEntityTicking(bedFoot);
        }, "The tickets of the heart must load the far chunk of the bed and tick its entities")
                .thenExecute(() -> {
                    // A failed wait does not stop the sequence: this check gives the cause of the failure.
                    helper.assertTrue(ReadyChunks.isReady(level, bedFoot) && level.isPositionEntityTicking(bedFoot),
                            "The tickets of the heart must load the far chunk of the bed and tick its entities: "
                                    + bedFoot.toShortString());
                    // The bed and the floor in the far chunk.
                    for (int dx = -4; dx <= 2; dx++) {
                        for (int dz = -2; dz <= 2; dz++) {
                            level.setBlock(bedFoot.offset(dx, -1, dz), Blocks.STONE.defaultBlockState(), PLACE);
                        }
                    }
                    BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST);
                    level.setBlock(bedFoot, bed.setValue(BedBlock.PART, BedPart.FOOT), PLACE);
                    level.setBlock(bedHead, bed.setValue(BedBlock.PART, BedPart.HEAD), PLACE);
                    TestSupport.setDayTimeForTest(helper, MIDNIGHT);
                    Villager inhabitant = EntityType.VILLAGER.create(level, EntitySpawnReason.EVENT);
                    inhabitant.snapTo(start.getX() + 0.5, start.getY(), start.getZ() + 0.5, 0.0F, 0.0F);
                    inhabitant.getPersistentData().putLong(Merchants.VILLAGE_TAG, heartPos.asLong());
                    level.addFreshEntity(inhabitant);
                    villager[0] = inhabitant;
                    added[0] = level.getGameTime();
                    BlockPos taken = level.getPoiManager()
                            .take(type -> type.is(PoiTypes.HOME), (type, pos) -> pos.equals(bedHead), bedHead, 1)
                            .orElseThrow(() -> helper.assertionException(Component.literal("The bed at "
                                    + bedHead.toShortString() + " must have a free ticket")));
                    inhabitant.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), taken));
                })
                .thenWaitUntil(() -> {
                    if (villager[0] == null) {
                        throw helper.assertionException(Component.literal(
                                "The test must add the villager in the far chunk"));
                    }
                    long elapsed = level.getGameTime() - added[0];
                    if (elapsed % REFRESH_TICKS == 0) {
                        heart.holdArea(level);
                    }
                    if (!villager[0].isSleeping() && elapsed < SLEEP_TICKS) {
                        throw helper.assertionException(Component.literal(
                                "Waiting for the sleep of the villager in the far chunk"));
                    }
                })
                .thenExecute(() -> {
                    Villager inhabitant = villager[0];
                    helper.assertTrue(inhabitant != null, "The test must add the villager in the far chunk");
                    helper.assertTrue(level.isPositionEntityTicking(bedFoot),
                            "The entities of the far chunk must tick with the tickets of the heart: " + bedFoot);
                    TestSupport.assertTicks(helper, inhabitant, added[0]);
                    helper.assertTrue(inhabitant.isSleeping() && inhabitant.getSleepingPos().filter(bedHead::equals)
                                    .isPresent(), "The villager in the far chunk must sleep in its bed at "
                                    + bedHead.toShortString() + ": "
                                    + VillagerSleepGameTests.describe(level, inhabitant));
                    helper.succeed();
                });
    }

    /**
     * With the server option {@code villageTickingChunks} at 0, the tickets of the heart load the far chunks of the
     * village, but the entities of these chunks do not tick: only the simulation distance of the players applies.
     */
    @GameTest(template = "empty", timeoutTicks = TestSupport.WORKER_TICKS, batch = "village_tickets_limit")
    public static void heartWithNoTickingChunksOnlyLoadsTheFarChunks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TestSupport.setConfigForTest(helper, WorldConfig.VILLAGE_TICKING_CHUNKS, 0);
        ChunkPos heartChunk = new ChunkPos(FAR_X >> 4, LIMIT_Z >> 4);
        BlockPos heartPos = new BlockPos(heartChunk.getMiddleBlockX(), FLOOR_Y + 1, heartChunk.getMiddleBlockZ());
        BlockPos far = heartPos.offset(FAR, 0, 0);
        BoundingBox area = new BoundingBox(heartPos.getX() - AREA_RADIUS, FLOOR_Y - 4, heartPos.getZ() - AREA_RADIUS,
                heartPos.getX() + AREA_RADIUS, FLOOR_Y + 20, heartPos.getZ() + AREA_RADIUS);
        VillageReference reference = new VillageReference(List.of(), List.of(), Optional.of(area), List.of(),
                Optional.empty(), List.of(), List.of(), Map.of());
        helper.assertTrue(!ReadyChunks.isReady(level, far), "The test needs a far chunk that is not loaded");
        level.setChunkForced(heartChunk.x(), heartChunk.z(), true);
        level.setBlock(heartPos.below(), Blocks.STONE.defaultBlockState(), PLACE);
        level.setBlock(heartPos, ModBlocks.VILLAGE_HEART.get().defaultBlockState(), Block.UPDATE_ALL);
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) level.getBlockEntity(heartPos);
        heart.setRepairReference(reference);
        TestSupport.setLevel(helper, heart, 1);
        TestSupport.atTestEnd(helper, () -> {
            level.setBlock(heartPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.setChunkForced(heartChunk.x(), heartChunk.z(), false);
        });
        long[] loaded = {0L};
        boolean[] ticked = {false};

        TestSupport.thenWaitForWorker(helper, helper.startSequence(), () -> {
            heart.holdArea(level);
            return ReadyChunks.isReady(level, far);
        }, "The tickets of the heart must load the far chunk")
                .thenExecute(() -> loaded[0] = level.getGameTime())
                .thenWaitUntil(() -> {
                    heart.holdArea(level);
                    ticked[0] |= level.isPositionEntityTicking(far);
                    if (level.getGameTime() - loaded[0] < LIMIT_TICKS) {
                        throw helper.assertionException(Component.literal(
                                "Waiting: the far chunk must stay loaded with no ticks"));
                    }
                })
                .thenExecute(() -> {
                    helper.assertTrue(ReadyChunks.isReady(level, far), "The tickets of the heart must load the far "
                            + "chunk: " + far.toShortString());
                    helper.assertFalse(ticked[0], "With villageTickingChunks 0, the entities of the far chunk must "
                            + "not tick: " + far.toShortString());
                    helper.succeed();
                });
    }
}
