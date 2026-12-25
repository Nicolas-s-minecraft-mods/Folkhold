package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.registry.ModProfessions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;

/**
 * Two villagers of a village that walk in opposite directions on a stair of 1 block of width. The stair goes up between
 * 2 walls, below a ceiling, as the inner stair of a house.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class VillagerCrossingGameTests {
    /** The size of the floor of the scene, in blocks. */
    private static final int ARENA = 20;
    /** The relative z of the lane of the stair. */
    private static final int LANE = 4;
    /** The relative x of the first step of the stair. */
    private static final int FIRST_STEP = 5;
    /** The number of steps of the stair. */
    private static final int STEPS = 4;
    /** The relative x of the last block of the upper floor. */
    private static final int UPPER_END = 14;
    /** The free height above the floor and the steps, in blocks. */
    private static final int HEADROOM = 3;
    /** The start of the villager that goes up, and the target of the villager that goes down. */
    private static final BlockPos BOTTOM = new BlockPos(1, 1, LANE);
    /** The start of the villager that goes down, and the target of the villager that goes up. */
    private static final BlockPos TOP = new BlockPos(UPPER_END - 1, STEPS + 1, LANE);
    /** The period of the walk targets, in ticks. */
    private static final int TARGET_TICKS = 20;
    /** The maximum distance from the target at the end of a walk, in blocks. */
    private static final double ARRIVAL = 1.5;
    /** The time limit of the walks, in ticks. */
    private static final int WALK_TICKS = 600;

    private VillagerCrossingGameTests() {
    }

    /**
     * A villager that goes up a stair of 1 block of width and a villager that goes down the same stair both get to the
     * end of their walk. They do not stop each other on the stair.
     */
    @GameTest(template = "arena_large", timeoutTicks = WALK_TICKS, batch = "villager_crossing", skyAccess = true)
    public static void villagersPassEachOtherOnANarrowStair(GameTestHelper helper) {
        TestSupport.buildFloor(helper, ARENA);
        buildStair(helper);
        helper.setBlock(new BlockPos(UPPER_END + 3, 1, UPPER_END + 3), ModBlocks.VILLAGE_HEART.get());
        BlockPos heart = helper.absolutePos(new BlockPos(UPPER_END + 3, 1, UPPER_END + 3));
        Villager up = villager(helper, BOTTOM, heart);
        Villager down = villager(helper, TOP, heart);
        long start = helper.getLevel().getGameTime();
        helper.onEachTick(() -> {
            if ((helper.getLevel().getGameTime() - start) % TARGET_TICKS == 0) {
                up.getBrain().setMemory(MemoryModuleType.WALK_TARGET,
                        new WalkTarget(helper.absolutePos(TOP), 0.5F, 0));
                down.getBrain().setMemory(MemoryModuleType.WALK_TARGET,
                        new WalkTarget(helper.absolutePos(BOTTOM), 0.5F, 0));
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(arrived(helper, up, TOP), "The villager that goes up must get to the top: at "
                    + up.blockPosition().toShortString() + ", the other villager at "
                    + down.blockPosition().toShortString());
            helper.assertTrue(arrived(helper, down, BOTTOM), "The villager that goes down must get to the bottom: at "
                    + down.blockPosition().toShortString() + ", the other villager at "
                    + up.blockPosition().toShortString());
        });
    }

    /**
     * Builds the stair: a lower floor, {@value #STEPS} oak stairs that go up to the east and an upper floor, between 2
     * walls and below a ceiling at {@value #HEADROOM} blocks above each place to walk.
     */
    private static void buildStair(GameTestHelper helper) {
        for (int x = 0; x <= UPPER_END + 1; x++) {
            int floor = x < FIRST_STEP ? 0 : Math.min(x - FIRST_STEP + 1, STEPS);
            for (int y = 1; y <= STEPS + HEADROOM + 2; y++) {
                helper.setBlock(new BlockPos(x, y, LANE - 1), Blocks.STONE_BRICKS);
                helper.setBlock(new BlockPos(x, y, LANE + 1), Blocks.STONE_BRICKS);
            }
            boolean end = x == 0 || x == UPPER_END + 1;
            for (int y = 1; y <= STEPS + HEADROOM + 2; y++) {
                BlockPos pos = new BlockPos(x, y, LANE);
                if (end || y < floor || y > floor + HEADROOM) {
                    helper.setBlock(pos, Blocks.STONE_BRICKS);
                } else if (y == floor && x < FIRST_STEP + STEPS) {
                    helper.setBlock(pos, Blocks.OAK_STAIRS.defaultBlockState()
                            .setValue(StairBlock.FACING, helper.testInfo.getRotation().rotate(Direction.EAST)));
                } else if (y == floor) {
                    helper.setBlock(pos, Blocks.STONE_BRICKS);
                } else {
                    helper.setBlock(pos, Blocks.AIR);
                }
            }
        }
    }

    /** True if the villager is at {@value #ARRIVAL} blocks from its target or nearer (horizontal distance). */
    private static boolean arrived(GameTestHelper helper, Villager villager, BlockPos target) {
        Vec3 center = Vec3.atBottomCenterOf(helper.absolutePos(target));
        double dx = villager.getX() - center.x;
        double dz = villager.getZ() - center.z;
        return dx * dx + dz * dz <= ARRIVAL * ARRIVAL && Math.abs(villager.getY() - center.y) < 1.0;
    }

    /** Adds a villager of the village of a heart at a relative position. */
    private static Villager villager(GameTestHelper helper, BlockPos pos, BlockPos heart) {
        ServerLevel level = helper.getLevel();
        Villager villager = EntityType.VILLAGER.create(level, EntitySpawnReason.EVENT);
        TestSupport.atTestEnd(helper, villager::discard);
        villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, heart.asLong());
        villager.setVillagerData(villager.getVillagerData()
                .withProfession(BuiltInRegistries.VILLAGER_PROFESSION.wrapAsHolder(ModProfessions.INHABITANT.get()))
                .withLevel(1));
        villager.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(pos)));
        level.addFreshEntity(villager);
        villager.refreshBrain(level);
        return villager;
    }
}
