package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.registry.ModProfessions;
import io.github.nicolasgoyon.folkhold.world.village.BlockedVillagers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/**
 * In-game tests of the blocked villagers of a village (see {@link BlockedVillagers}). The tests give the game times of
 * the updates: they do not wait for the delays.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class BlockedVillagerGameTests {
    private static final BlockPos HEART = new BlockPos(12, 1, 12);
    /** The pit: a square of 2 x 2 blocks in walls of stone, 3 blocks high, with this lower corner. */
    private static final BlockPos PIT = new BlockPos(3, 1, 3);
    private static final int PIT_SIZE = 2;
    private static final int PIT_DEPTH = 3;
    /** A position on the floor, out of the pit. */
    private static final BlockPos FREE = new BlockPos(10, 1, 4);
    /** The day time of dusk: the villagers go to their beds. */
    private static final long DUSK = 12500L;

    private BlockedVillagerGameTests() {
    }

    /**
     * A villager in a pit of 3 blocks is blocked after the delay of a still villager, and a villager on the floor is
     * not. Before the delay, no villager is blocked. When the pit opens, the villager in the pit is not blocked at the
     * next search.
     */
    @GameTest(template = "arena", timeoutTicks = 200, batch = "blocked_villagers", skyAccess = true)
    public static void villagerInAPitIsBlocked(GameTestHelper helper) {
        VillageHeartBlockEntity heart = scene(helper);
        Villager penned = villager(helper, heart, PIT);
        Villager free = villager(helper, heart, FREE);
        BlockedVillagers blocked = heart.blockedVillagers();
        BlockPos heartPos = heart.getBlockPos();
        List<Villager> villagers = List.of(penned, free);
        long start = helper.getLevel().getGameTime();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(penned.onGround() && free.onGround(),
                        "The villagers must land"))
                .thenExecute(() -> {
                    blocked.update(heartPos, villagers, start);
                    blocked.update(heartPos, villagers, start + BlockedVillagers.STILL_TICKS - 1);
                    helper.assertTrue(blocked.count() == 0, "No villager must be blocked before the delay: "
                            + blocked.blocked());
                    blocked.update(heartPos, villagers, start + BlockedVillagers.STILL_TICKS);
                    helper.assertTrue(blocked.isBlocked(penned.getUUID()), "The villager in the pit must be blocked");
                    helper.assertFalse(blocked.isBlocked(free.getUUID()), "The villager on the floor must not be "
                            + "blocked");
                    helper.assertTrue(blocked.count() == 1, "One villager must be blocked: " + blocked.blocked());
                    // A side of the pit opens: the villager walks out.
                    for (int y = 0; y < PIT_DEPTH; y++) {
                        helper.setBlock(PIT.offset(PIT_SIZE, y, 0), Blocks.AIR);
                    }
                    blocked.update(heartPos, villagers, start + BlockedVillagers.STILL_TICKS
                            + BlockedVillagers.SEARCH_TICKS - 1);
                    helper.assertTrue(blocked.isBlocked(penned.getUUID()), "The villager must stay blocked before "
                            + "the next search");
                    blocked.update(heartPos, villagers, start + BlockedVillagers.STILL_TICKS
                            + BlockedVillagers.SEARCH_TICKS);
                    helper.assertTrue(blocked.count() == 0, "The villager of the open pit must not be blocked: "
                            + blocked.blocked());
                })
                .thenSucceed();
    }

    /**
     * A villager that goes out of its cube is not blocked: the next update forgets the state, with no search of a
     * way.
     */
    @GameTest(template = "arena", timeoutTicks = 200, batch = "blocked_villagers_move", skyAccess = true)
    public static void villagerThatMovesIsNotBlocked(GameTestHelper helper) {
        VillageHeartBlockEntity heart = scene(helper);
        Villager penned = villager(helper, heart, PIT);
        BlockedVillagers blocked = heart.blockedVillagers();
        BlockPos heartPos = heart.getBlockPos();
        List<Villager> villagers = List.of(penned);
        long start = helper.getLevel().getGameTime();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(penned.onGround(), "The villager must land"))
                .thenExecute(() -> {
                    blocked.update(heartPos, villagers, start);
                    blocked.update(heartPos, villagers, start + BlockedVillagers.STILL_TICKS);
                    helper.assertTrue(blocked.isBlocked(penned.getUUID()), "The villager in the pit must be blocked");
                    penned.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(FREE)));
                    blocked.update(heartPos, villagers, start + BlockedVillagers.STILL_TICKS + 1);
                    helper.assertTrue(blocked.count() == 0, "A villager out of its cube must not be blocked: "
                            + blocked.blocked());
                })
                .thenSucceed();
    }

    /** The size of the arena of the test of a long walk, in blocks (the template {@code arena_huge}). */
    private static final int LONG_ARENA = 56;
    /** The heart of the test of a long walk, on the other side of the long wall. */
    private static final BlockPos LONG_HEART = new BlockPos(4, 1, 50);
    /** The line of the long wall: a wall of stone along the X axis at this Z, with a gap. */
    private static final int LONG_WALL_Z = 28;
    /** The first X of the gap of the long wall. */
    private static final int LONG_GAP_X = 24;
    /** The width of the gap of the long wall, in blocks. */
    private static final int LONG_GAP_WIDTH = 4;
    /** The home: a room of 3 x 3 blocks inside walls of stone, with its door on the south side. */
    private static final BlockPos HOME = new BlockPos(3, 1, 3);
    /** A work block on the floor, next to the home. */
    private static final BlockPos WORK = new BlockPos(10, 1, 6);

    /**
     * A villager with a long walk to the heart is not blocked. A long wall stands between the villagers and the heart,
     * with a gap 20 blocks to the side: the walk is longer than the distance and 16 blocks. One villager stays in its
     * home, behind a closed door, next to its bed. One villager stays at its work block. The time is dusk. The 2
     * villagers have a way to the heart and to their beds: no search makes them blocked.
     */
    @GameTest(template = "arena_huge", timeoutTicks = 200, batch = "blocked_villagers_long", skyAccess = true)
    public static void villagerWithALongWalkToTheHeartIsNotBlocked(GameTestHelper helper) {
        TestSupport.buildFloor(helper, LONG_ARENA);
        for (int y = 1; y <= PIT_DEPTH; y++) {
            for (int x = 0; x < LONG_ARENA; x++) {
                helper.setBlock(new BlockPos(x, y, 0), Blocks.STONE);
                if (x < LONG_GAP_X || x >= LONG_GAP_X + LONG_GAP_WIDTH) {
                    helper.setBlock(new BlockPos(x, y, LONG_WALL_Z), Blocks.STONE);
                }
            }
            for (int z = 0; z < LONG_WALL_Z; z++) {
                helper.setBlock(new BlockPos(0, y, z), Blocks.STONE);
                helper.setBlock(new BlockPos(LONG_ARENA - 1, y, z), Blocks.STONE);
            }
            for (int i = -1; i <= 3; i++) {
                helper.setBlock(HOME.offset(i, y - 1, -1), Blocks.STONE);
                helper.setBlock(HOME.offset(i, y - 1, 3), Blocks.STONE);
                helper.setBlock(HOME.offset(-1, y - 1, i), Blocks.STONE);
                helper.setBlock(HOME.offset(3, y - 1, i), Blocks.STONE);
            }
        }
        BlockPos door = HOME.offset(1, 0, 3);
        BlockState lower = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH)
                .setValue(DoorBlock.OPEN, false);
        helper.setBlock(door, lower.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        helper.setBlock(door.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        TestSupport.placeBed(helper, HOME.offset(2, 0, 0), Direction.SOUTH);
        helper.setBlock(WORK, Blocks.COMPOSTER);
        helper.setBlock(LONG_HEART, ModBlocks.VILLAGE_HEART.get());
        TestSupport.atTestEnd(helper, () -> helper.setBlock(LONG_HEART, Blocks.AIR));
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) helper.getLevel()
                .getBlockEntity(helper.absolutePos(LONG_HEART));
        Villager home = villager(helper, heart, HOME);
        Villager worker = villager(helper, heart, WORK.east());
        ServerLevel level = helper.getLevel();
        home.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(),
                helper.absolutePos(HOME.offset(2, 0, 1))));
        TestSupport.setDayTime(level, DUSK);
        BlockedVillagers blocked = heart.blockedVillagers();
        BlockPos heartPos = heart.getBlockPos();
        List<Villager> villagers = List.of(home, worker);
        long start = level.getGameTime();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(home.onGround() && worker.onGround(),
                        "The villagers must land"))
                .thenExecute(() -> {
                    blocked.update(heartPos, villagers, start);
                    blocked.update(heartPos, villagers, start + BlockedVillagers.STILL_TICKS);
                    helper.assertTrue(blocked.count() == 0, "A villager with a long walk to the heart must not be "
                            + "blocked: " + blocked.blocked());
                    blocked.update(heartPos, villagers, start + BlockedVillagers.STILL_TICKS * 2);
                    helper.assertTrue(blocked.count() == 0, "A villager with a long walk to the heart must not be "
                            + "blocked at the next search: " + blocked.blocked());
                })
                .thenSucceed();
    }

    /** Builds the floor, the pit and the heart. The heart goes away at the end of the test. */
    private static VillageHeartBlockEntity scene(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        for (int x = -1; x <= PIT_SIZE; x++) {
            for (int z = -1; z <= PIT_SIZE; z++) {
                if (x < 0 || z < 0 || x == PIT_SIZE || z == PIT_SIZE) {
                    for (int y = 0; y < PIT_DEPTH; y++) {
                        helper.setBlock(PIT.offset(x, y, z), Blocks.STONE);
                    }
                }
            }
        }
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        TestSupport.atTestEnd(helper, () -> helper.setBlock(HEART, Blocks.AIR));
        return (VillageHeartBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(HEART));
    }

    /** Creates an adult villager of the village of a heart, at a relative position. */
    private static Villager villager(GameTestHelper helper, VillageHeartBlockEntity heart, BlockPos pos) {
        ServerLevel level = helper.getLevel();
        Villager villager = EntityType.VILLAGER.create(level, EntitySpawnReason.EVENT);
        TestSupport.atTestEnd(helper, villager::discard);
        villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, heart.getBlockPos().asLong());
        villager.setVillagerData(villager.getVillagerData()
                .withProfession(BuiltInRegistries.VILLAGER_PROFESSION.wrapAsHolder(ModProfessions.INHABITANT.get()))
                .withLevel(1));
        villager.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(pos)));
        level.addFreshEntity(villager);
        villager.refreshBrain(level);
        return villager;
    }
}
