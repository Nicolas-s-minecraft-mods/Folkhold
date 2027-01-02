package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.registry.ModProfessions;
import io.github.nicolasgoyon.folkhold.world.village.BlockedVillagers;
import io.github.nicolasgoyon.folkhold.world.village.FolkNavigation;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * In-game tests of the way out of the water for the villagers of a faction village (see {@link FolkNavigation}). The
 * scene is a ground of stone, {@value #DEPTH} blocks above the floor of the arena, with water in it.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class WaterExitGameTests {
    private static final int ARENA = 32;
    private static final int DEPTH = 2;
    /** The feet of a villager on the ground: on the top of the stone. */
    private static final int GROUND = DEPTH + 1;
    private static final BlockPos HEART = new BlockPos(3, GROUND, 3);
    /** The time of a test, in ticks. */
    private static final int TICKS = 900;
    /** The test gives the walk target again at this interval, in ticks. */
    private static final int TARGET_TICKS = 100;
    /** The villager is at its target at this distance or nearer, in blocks. */
    private static final double ARRIVED = 2.5;

    /** The pond of sources: 5 x 5 blocks, {@value #DEPTH} blocks deep. */
    private static final BlockPos POND = new BlockPos(12, 1, 12);
    private static final int POND_SIZE = 5;

    /**
     * The channel of shallow flowing water: 1 block deep, the sources at its west end. The water at its east end has
     * the level 3: a fluid height of 5 / 9 block, too deep for a jump from the bottom.
     */
    private static final int CHANNEL_MIN_X = 6;
    private static final int CHANNEL_MAX_X = 9;
    private static final int CHANNEL_MIN_Z = 10;
    private static final int CHANNEL_MAX_Z = 12;
    /** The shallow water test checks the way after this time, in ticks: the villager is in the water. */
    private static final int SETTLE_TICKS = 10;
    /** The villager of the deck test gets its walk target after this time, in ticks. */
    private static final int FLOAT_TICKS = 40;
    /** The test checks the blocked villagers at this interval, in ticks, as the heart. */
    private static final int CHECK_TICKS = 20;
    /** The target north of the channel. */
    private static final BlockPos NORTH_TARGET = new BlockPos(9, GROUND, 4);
    /** The bed of a villager far from the channel, on the ground. */
    private static final BlockPos FAR_BED = new BlockPos(24, GROUND, 24);

    private WaterExitGameTests() {
    }

    /**
     * A villager of the village in a pond of water sources, 2 blocks deep, with a bank of 1 block above the water
     * on each side, walks out to a target on the ground.
     */
    @GameTest(template = "arena_large", timeoutTicks = TICKS + 100, batch = "water_exit_deep", skyAccess = true)
    public static void villagerLeavesDeepWaterOverABankOfOneBlock(GameTestHelper helper) {
        VillageHeartBlockEntity heart = ground(helper);
        for (int x = 0; x < POND_SIZE; x++) {
            for (int z = 0; z < POND_SIZE; z++) {
                for (int y = 0; y < DEPTH; y++) {
                    helper.setBlock(POND.offset(x, y, z), Blocks.WATER);
                }
            }
        }
        Villager villager = villager(helper, heart, POND.offset(POND_SIZE / 2, 0, POND_SIZE / 2));
        walkTo(helper, villager, new BlockPos(POND.getX() + POND_SIZE / 2, GROUND, 4), 0);
    }

    /**
     * The pond of {@link #villagerLeavesDeepWaterOverABankOfOneBlock}, with a deck across it, 2 blocks above the top
     * block of the water. The deck has an opening at the east side of the pond. A villager that floats does not get
     * its head under the deck. The path of the villager must go by the opening, and the villager walks out to a target
     * on the ground.
     */
    @GameTest(template = "arena_large", timeoutTicks = TICKS + 100, batch = "water_exit_deck", skyAccess = true)
    public static void villagerInDeepWaterDoesNotSwimAgainstALowDeck(GameTestHelper helper) {
        VillageHeartBlockEntity heart = ground(helper);
        for (int x = 0; x < POND_SIZE; x++) {
            for (int z = 0; z < POND_SIZE; z++) {
                for (int y = 0; y < DEPTH; y++) {
                    helper.setBlock(POND.offset(x, y, z), Blocks.WATER);
                }
            }
            if (x < POND_SIZE - 1) {
                helper.setBlock(POND.offset(x, DEPTH + 1, 1), Blocks.STONE);
            }
            // A roof 1 block higher: the villager does not jump out of the water and dive under the deck.
            for (int z = 2; z < POND_SIZE; z++) {
                helper.setBlock(POND.offset(x, DEPTH + 2, z), Blocks.STONE);
            }
        }
        // The banks at the west and at the east are too high: the only way out is north, past the deck.
        for (int z = 1; z <= POND_SIZE; z++) {
            for (int y = GROUND; y <= GROUND + 1; y++) {
                helper.setBlock(POND.offset(-1, y - 1, z), Blocks.STONE);
                helper.setBlock(POND.offset(POND_SIZE, y - 1, z), Blocks.STONE);
            }
        }
        for (int x = -1; x <= POND_SIZE; x++) {
            for (int y = GROUND; y <= GROUND + 1; y++) {
                helper.setBlock(POND.offset(x, y - 1, POND_SIZE), Blocks.STONE);
            }
        }
        Villager villager = villager(helper, heart, POND.offset(0, DEPTH - 1, POND_SIZE - 1));
        // The villager floats before it swims.
        walkTo(helper, villager, new BlockPos(POND.getX(), GROUND, 4), FLOAT_TICKS);
    }

    /**
     * A channel of shallow flowing water, 1 block deep, with a bank of 1 block on each side. Its sources are at the
     * west end, under a roof. The water of the channel has the levels 1 to 3: a fluid height of 7/9 to
     * 5/9 block. A villager of the village in such water cannot get over a bank of 1 block: the channel has no way out
     * for it. The search of a way to a target on the ground (see {@link FolkNavigation#hasWay}) finds none. The vanilla
     * rule gives a path over the bank, and the villager stays against the bank with this path.
     */
    @GameTest(template = "arena_large", timeoutTicks = 100, batch = "water_exit_shallow", skyAccess = true)
    public static void villagerInShallowWaterHasNoWayOverABankOfOneBlock(GameTestHelper helper) {
        VillageHeartBlockEntity heart = ground(helper);
        // The water gets its final levels at once: the source at the west end, then 1 level more for each block.
        for (int x = CHANNEL_MIN_X; x <= CHANNEL_MAX_X; x++) {
            for (int z = CHANNEL_MIN_Z; z <= CHANNEL_MAX_Z; z++) {
                helper.setBlock(new BlockPos(x, DEPTH, z), Blocks.WATER.defaultBlockState()
                        .setValue(LiquidBlock.LEVEL, x - CHANNEL_MIN_X));
            }
        }
        // A roof over the sources: the villager cannot float in them.
        for (int z = CHANNEL_MIN_Z; z <= CHANNEL_MAX_Z; z++) {
            helper.setBlock(new BlockPos(CHANNEL_MIN_X, GROUND, z), Blocks.STONE);
        }
        Villager villager = villager(helper, heart, new BlockPos(CHANNEL_MAX_X, DEPTH, CHANNEL_MIN_Z + 1));
        BlockPos target = helper.absolutePos(NORTH_TARGET);
        helper.runAtTickTime(SETTLE_TICKS, () -> {
            helper.assertTrue(villager.isInWater(), "The villager must be in the water");
            helper.assertFalse(FolkNavigation.hasWay(villager, target, 1), "A villager in shallow flowing water "
                    + "must have no way over a bank of 1 block: " + describe(helper, villager));
            helper.succeed();
        });
    }

    /**
     * The channel of shallow flowing water with no roof over its sources. The villager starts at the east end and gets
     * a walk target north of the channel again and again. Its path goes up the current to the sources, but the
     * current is stronger than its swim and pins it against the bank. The check of the blocked villagers (see
     * {@link BlockedVillagers}) finds the villager still in flowing water, and the villager moves to a dry position
     * near it (see {@link FolkNavigation#leaveCurrent}).
     */
    @GameTest(template = "arena_large", timeoutTicks = TICKS + 100, batch = "water_exit_current", skyAccess = true)
    public static void villagerThatTheCurrentPinsMovesToDryGround(GameTestHelper helper) {
        VillageHeartBlockEntity heart = ground(helper);
        for (int x = CHANNEL_MIN_X; x <= CHANNEL_MAX_X; x++) {
            for (int z = CHANNEL_MIN_Z; z <= CHANNEL_MAX_Z; z++) {
                helper.setBlock(new BlockPos(x, DEPTH, z), Blocks.WATER.defaultBlockState()
                        .setValue(LiquidBlock.LEVEL, x - CHANNEL_MIN_X));
            }
        }
        Villager villager = villager(helper, heart, new BlockPos(CHANNEL_MAX_X, DEPTH, CHANNEL_MIN_Z + 1));
        BlockPos target = helper.absolutePos(NORTH_TARGET);
        BlockPos heartPos = heart.getBlockPos();
        BlockedVillagers blocked = new BlockedVillagers();
        int[] moves = {0};
        long start = helper.getLevel().getGameTime();
        helper.onEachTick(() -> {
            long time = helper.getLevel().getGameTime() - start;
            if (time % TARGET_TICKS == 0) {
                villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(target, 0.6F, 0));
            }
            if (time % CHECK_TICKS == 0) {
                blocked.update(heartPos, List.of(villager), helper.getLevel().getGameTime());
                if (blocked.pinned().contains(villager.getUUID())) {
                    moves[0] += FolkNavigation.leaveCurrent(helper.getLevel(), heartPos, List.of(villager));
                }
            }
        });
        helper.runAtTickTime(TICKS, () -> helper.assertTrue(false, "The villager that the current pins must move "
                + "out of the flowing water: moves " + moves[0] + ", " + describe(helper, villager)));
        helper.succeedWhen(() -> helper.assertTrue(moves[0] == 1 && !villager.isInWater() && villager.onGround(),
                "The villager must stand on dry ground after one move"));
    }

    /**
     * The scene of {@link #villagerThatTheCurrentPinsMovesToDryGround}. After the first move, the villager goes back
     * into the same water, as a villager whose path goes again through the water. The current pins it again near the
     * same place. The villager must not move again: no loop of moves.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2 * TICKS, batch = "water_exit_current_again",
            skyAccess = true)
    public static void villagerPinnedAgainInTheSameWaterDoesNotMoveAgain(GameTestHelper helper) {
        VillageHeartBlockEntity heart = ground(helper);
        for (int x = CHANNEL_MIN_X; x <= CHANNEL_MAX_X; x++) {
            for (int z = CHANNEL_MIN_Z; z <= CHANNEL_MAX_Z; z++) {
                helper.setBlock(new BlockPos(x, DEPTH, z), Blocks.WATER.defaultBlockState()
                        .setValue(LiquidBlock.LEVEL, x - CHANNEL_MIN_X));
            }
        }
        BlockPos start = new BlockPos(CHANNEL_MAX_X, DEPTH, CHANNEL_MIN_Z + 1);
        Villager villager = villager(helper, heart, start);
        BlockPos heartPos = heart.getBlockPos();
        BlockedVillagers blocked = new BlockedVillagers();
        int[] moves = {0};
        long[] firstMove = {-1};
        long begin = helper.getLevel().getGameTime();
        helper.onEachTick(() -> {
            long now = helper.getLevel().getGameTime();
            if ((now - begin) % CHECK_TICKS != 0) {
                return;
            }
            blocked.update(heartPos, List.of(villager), now);
            if (blocked.pinnedAgain().contains(villager.getUUID())) {
                moves[0] += FolkNavigation.leaveCurrentToPlace(helper.getLevel(), blocked, List.of(villager));
            }
            if (blocked.pinned().contains(villager.getUUID())) {
                moves[0] += FolkNavigation.leaveCurrent(helper.getLevel(), heartPos, List.of(villager));
                if (moves[0] == 1 && firstMove[0] < 0) {
                    firstMove[0] = now;
                    // The villager goes back into the same water.
                    villager.teleportTo(helper.absolutePos(start).getX() + 0.5, helper.absolutePos(start).getY(),
                            helper.absolutePos(start).getZ() + 0.5);
                }
            }
            helper.assertTrue(moves[0] <= 1, "The villager that goes back into the same water must not move again: "
                    + "moves " + moves[0] + ", " + describe(helper, villager));
            if (firstMove[0] >= 0 && now - firstMove[0] >= BlockedVillagers.STILL_TICKS + 2 * CHECK_TICKS) {
                helper.assertTrue(villager.isInWater(), "The villager must stay in the water of the test");
                helper.succeed();
            }
        });
        helper.runAtTickTime(2 * TICKS - 10, () -> helper.assertTrue(false, "The villager must move once: moves "
                + moves[0] + ", " + describe(helper, villager)));
    }

    /**
     * The scene of {@link #villagerThatTheCurrentPinsMovesToDryGround}, with a bed far from the channel. The villager
     * walks to its bed. After the first move, the villager goes back into the same water, as a villager whose walk
     * to its bed goes again across a flooded plaza. The current pins it again near the same place. The villager moves
     * to its bed (see {@link FolkNavigation#leaveCurrentToPlace}): it does not stay in the flowing water.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2 * TICKS + 100, batch = "water_exit_current_place",
            skyAccess = true)
    public static void villagerPinnedAgainOnItsWayToItsBedMovesToItsBed(GameTestHelper helper) {
        pinnedAgain(helper, FAR_BED, true);
    }

    /**
     * The scene of {@link #villagerPinnedAgainOnItsWayToItsBedMovesToItsBed}, with the bed in the same water as the
     * pins. A move to the bed puts the villager back near the same water: no move, and no loop of moves.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2 * TICKS + 100, batch = "water_exit_current_place_near",
            skyAccess = true)
    public static void villagerPinnedAgainWithItsBedInTheSameWaterDoesNotMoveAgain(GameTestHelper helper) {
        pinnedAgain(helper, new BlockPos(CHANNEL_MAX_X, GROUND, CHANNEL_MAX_Z + 2), false);
    }

    /**
     * Pins a villager in the channel, moves it back into the same water after the first move, and checks the move
     * to its bed after the second pin.
     *
     * @param bed       the relative position of the bed of the villager, its walk target
     * @param movesAway true if the villager must move to its bed, false if it must stay in the water
     */
    private static void pinnedAgain(GameTestHelper helper, BlockPos bed, boolean movesAway) {
        VillageHeartBlockEntity heart = ground(helper);
        for (int x = CHANNEL_MIN_X; x <= CHANNEL_MAX_X; x++) {
            for (int z = CHANNEL_MIN_Z; z <= CHANNEL_MAX_Z; z++) {
                helper.setBlock(new BlockPos(x, DEPTH, z), Blocks.WATER.defaultBlockState()
                        .setValue(LiquidBlock.LEVEL, x - CHANNEL_MIN_X));
            }
        }
        BlockPos start = new BlockPos(CHANNEL_MAX_X, DEPTH, CHANNEL_MIN_Z + 1);
        Villager villager = villager(helper, heart, start);
        BlockPos bedPos = helper.absolutePos(bed);
        villager.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(helper.getLevel().dimension(), bedPos));
        BlockPos heartPos = heart.getBlockPos();
        BlockedVillagers blocked = new BlockedVillagers();
        int[] moves = {0, 0};
        long[] firstMove = {-1};
        long begin = helper.getLevel().getGameTime();
        helper.onEachTick(() -> {
            long now = helper.getLevel().getGameTime();
            if ((now - begin) % TARGET_TICKS == 0) {
                villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(bedPos, 0.6F, 0));
            }
            if ((now - begin) % CHECK_TICKS != 0) {
                return;
            }
            blocked.update(heartPos, List.of(villager), now);
            if (blocked.pinnedAgain().contains(villager.getUUID())) {
                moves[1] += FolkNavigation.leaveCurrentToPlace(helper.getLevel(), blocked, List.of(villager));
            }
            if (blocked.pinned().contains(villager.getUUID())) {
                moves[0] += FolkNavigation.leaveCurrent(helper.getLevel(), heartPos, List.of(villager));
                if (moves[0] == 1 && firstMove[0] < 0) {
                    firstMove[0] = now;
                    // The villager goes back into the same water.
                    villager.teleportTo(helper.absolutePos(start).getX() + 0.5, helper.absolutePos(start).getY(),
                            helper.absolutePos(start).getZ() + 0.5);
                }
            }
            helper.assertTrue(moves[0] <= 1 && moves[1] <= (movesAway ? 1 : 0), "The villager must move one time "
                    + "out of the current, and " + (movesAway ? "one time" : "never") + " to its bed: moves "
                    + moves[0] + " and " + moves[1] + ", " + describe(helper, villager));
            if (movesAway && moves[1] == 1) {
                helper.assertTrue(helper.getLevel().getFluidState(villager.blockPosition()).isEmpty()
                        && villager.position().distanceTo(Vec3.atBottomCenterOf(
                        bedPos)) <= FolkNavigation.CURRENT_EXIT_RADIUS + 1, "The villager must stand on dry ground "
                        + "near its bed: " + describe(helper, villager));
                helper.succeed();
            }
            if (!movesAway && firstMove[0] >= 0 && now - firstMove[0] >= BlockedVillagers.STILL_TICKS
                    + 2 * CHECK_TICKS) {
                helper.assertTrue(villager.isInWater(), "The villager must stay in the water of the test");
                helper.succeed();
            }
        });
        helper.runAtTickTime(2 * TICKS, () -> helper.assertTrue(false, "The villager that the current pins again "
                + "must " + (movesAway ? "move to its bed" : "stay") + ": moves " + moves[0] + " and " + moves[1]
                + ", " + describe(helper, villager)));
    }

    /**
     * Gives a walk target to a villager again and again after a delay in ticks, and succeeds when the villager is at
     * the target.
     */
    private static void walkTo(GameTestHelper helper, Villager villager, BlockPos relativeTarget, int delay) {
        BlockPos target = helper.absolutePos(relativeTarget);
        long start = helper.getLevel().getGameTime() + delay;
        helper.onEachTick(() -> {
            long time = helper.getLevel().getGameTime() - start;
            if (time >= 0 && time % TARGET_TICKS == 0) {
                villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(target, 0.6F, 0));
            }
        });
        helper.runAtTickTime(TICKS, () -> helper.assertTrue(false, "The villager must walk out of the water to "
                + relativeTarget.toShortString() + ": " + describe(helper, villager)));
        helper.succeedWhen(() -> helper.assertTrue(villager.onGround() && !villager.isInWater()
                && villager.position().distanceTo(Vec3.atBottomCenterOf(target)) <= ARRIVED,
                "The villager must be at the target"));
    }

    /** The position and the path of a villager, for a failure message. */
    private static String describe(GameTestHelper helper, Villager villager) {
        Path path = villager.getNavigation().getPath();
        StringBuilder nodes = new StringBuilder();
        if (path != null) {
            for (int i = 0; i < path.getNodeCount(); i++) {
                nodes.append(helper.relativePos(path.getNode(i).asBlockPos()).toShortString())
                        .append(i == path.getNextNodeIndex() ? "*" : "").append("; ");
            }
        }
        Vec3 relative = villager.position().subtract(Vec3.atLowerCornerOf(helper.absolutePos(BlockPos.ZERO)));
        return String.format(Locale.ROOT, "%.2f %.2f %.2f in water %s path %s", relative.x, relative.y, relative.z,
                villager.isInWater(), path == null ? "-" : (path.canReach() ? "reach " : "no reach ") + nodes);
    }

    /** Builds the ground and the heart. The blocks go away at the end of the test. */
    private static VillageHeartBlockEntity ground(GameTestHelper helper) {
        TestSupport.buildFloor(helper, ARENA);
        for (int x = 0; x < ARENA; x++) {
            for (int z = 0; z < ARENA; z++) {
                for (int y = 1; y <= DEPTH; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                }
            }
        }
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        TestSupport.atTestEnd(helper, () -> {
            BlockPos first = helper.absolutePos(new BlockPos(0, 1, 0));
            BlockPos last = helper.absolutePos(new BlockPos(ARENA - 1, GROUND + 1, ARENA - 1));
            BlockPos.betweenClosedStream(first, last).forEach(pos -> helper.getLevel().setBlock(pos,
                    Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
        });
        return (VillageHeartBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(HEART));
    }

    /** Creates an adult inhabitant of the village at a relative position. */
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
