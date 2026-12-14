package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.registry.ModProfessions;
import io.github.nicolasgoyon.folkhold.world.village.FolkNavigation;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the way out of the water for the villagers of a faction village (see {@link FolkNavigation}). The
 * scene is a ground of stone, {@value #DEPTH} blocks above the floor of the arena, with water in it.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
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
    /** The target north of the channel. */
    private static final BlockPos NORTH_TARGET = new BlockPos(9, GROUND, 4);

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
        walkTo(helper, villager, new BlockPos(POND.getX() + POND_SIZE / 2, GROUND, 4));
    }

    /**
     * A channel of shallow flowing water, 1 block deep, with its sources at the west end. The current takes a villager
     * in the water to the east end. The ground is 1 block above the water at the north side, at the south side and at
     * the east end, with one bottom slab in the middle of the east end. A villager of the village stands in the water,
     * with a target on the ground north of the channel. In the water of the levels 1 to 4, the villager stands on the
     * bottom: it cannot jump or float over the bank of 1 block. Its path goes out over the slab, then around the
     * channel to the target. The slab is where the current takes the villager: the current is stronger than the swim
     * of a villager, so a way out against the current or across it to a corner does not work.
     */
    @GameTest(template = "arena_large", timeoutTicks = TICKS + 100, batch = "water_exit_shallow", skyAccess = true)
    public static void villagerLeavesShallowWaterOverASlab(GameTestHelper helper) {
        VillageHeartBlockEntity heart = ground(helper);
        // The water gets its final levels at once: a source at the west end, then 1 level more for each block.
        for (int x = CHANNEL_MIN_X; x <= CHANNEL_MAX_X; x++) {
            for (int z = CHANNEL_MIN_Z; z <= CHANNEL_MAX_Z; z++) {
                helper.setBlock(new BlockPos(x, DEPTH, z), Blocks.WATER.defaultBlockState()
                        .setValue(LiquidBlock.LEVEL, x - CHANNEL_MIN_X));
            }
        }
        helper.setBlock(new BlockPos(CHANNEL_MAX_X + 1, DEPTH, CHANNEL_MIN_Z + 1), Blocks.STONE_SLAB
                .defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM));
        Villager villager = villager(helper, heart, new BlockPos(CHANNEL_MIN_X + 2, DEPTH, CHANNEL_MIN_Z + 1));
        walkTo(helper, villager, NORTH_TARGET);
    }

    /** Gives a walk target to a villager again and again, and succeeds when the villager is at the target. */
    private static void walkTo(GameTestHelper helper, Villager villager, BlockPos relativeTarget) {
        BlockPos target = helper.absolutePos(relativeTarget);
        long start = helper.getLevel().getGameTime();
        helper.onEachTick(() -> {
            long time = helper.getLevel().getGameTime() - start;
            if (time % TARGET_TICKS == 0) {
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
        return helper.getBlockEntity(HEART);
    }

    /** Creates an adult inhabitant of the village at a relative position. */
    private static Villager villager(GameTestHelper helper, VillageHeartBlockEntity heart, BlockPos pos) {
        ServerLevel level = helper.getLevel();
        Villager villager = EntityType.VILLAGER.create(level);
        TestSupport.atTestEnd(helper, villager::discard);
        villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, heart.getBlockPos().asLong());
        villager.setVillagerData(villager.getVillagerData().setProfession(ModProfessions.INHABITANT.get())
                .setLevel(1));
        villager.moveTo(Vec3.atBottomCenterOf(helper.absolutePos(pos)));
        level.addFreshEntity(villager);
        villager.refreshBrain(level);
        return villager;
    }
}
