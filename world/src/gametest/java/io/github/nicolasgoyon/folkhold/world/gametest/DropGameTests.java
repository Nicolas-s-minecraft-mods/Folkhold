package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.registry.ModProfessions;
import io.github.nicolasgoyon.folkhold.world.village.FolkNavigation;
import io.github.nicolasgoyon.folkhold.world.village.Pits;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javax.annotation.Nullable;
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
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * In-game tests of the drops and the pits for the path finder of the villagers (see {@link Pits} and
 * {@link FolkNavigation}).
 *
 * <p>The scene is a ground of stone, {@value #DEPTH} blocks above the floor of the arena, with a pit of 3 x 3 blocks
 * and {@value #DEPTH} blocks deep in the middle. The trench test has a trench across the ground in place of the pit.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class DropGameTests {
    private static final int ARENA = 32;
    private static final int DEPTH = 3;
    /** The lower corner of the pit, on the floor of the arena. */
    private static final BlockPos PIT = new BlockPos(14, 1, 14);
    private static final int PIT_SIZE = 3;
    /** The ground: the top of the stone. */
    private static final int GROUND = DEPTH + 1;
    private static final BlockPos HEART = new BlockPos(4, GROUND, 4);
    /** The time of the wander test, in ticks. */
    private static final int WANDER_TICKS = 2400;
    /** The wander test gives a new walk target in the pit at this interval, in ticks. */
    private static final int TARGET_TICKS = 60;
    /** The first row of the trench across the arena, on the Z axis. */
    private static final int TRENCH_Z = 14;
    /** The width of the trench, in blocks. */
    private static final int TRENCH_WIDTH = 3;
    /**
     * The walk target in the trench test: a closed room of 2 blocks in the stone, behind the far wall of the trench.
     */
    private static final BlockPos TRENCH_TARGET = new BlockPos(15, 1, TRENCH_Z + TRENCH_WIDTH + 1);
    /** The time of the trench test, in ticks. */
    private static final int TRENCH_TICKS = 600;
    /** The start of the villager in the test of the way around the trench. */
    private static final BlockPos AROUND_START = new BlockPos(5, GROUND, TRENCH_Z - 2);
    /** The bridge of the trench in the test of the way around: only the steps in the trench go up to it. */
    private static final int AROUND_BRIDGE = 25;
    /** The cobblestone walls along the trench leave these first positions free: the villager can fall there. */
    private static final int AROUND_WALLS = 7;
    /** The walk target in the test of the way around: on the ground on the other side of the trench. */
    private static final BlockPos AROUND_TARGET = new BlockPos(AROUND_BRIDGE, GROUND, TRENCH_Z + TRENCH_WIDTH + 2);
    /** The time of the test of the way around, in ticks. */
    private static final int AROUND_TICKS = 1200;

    private DropGameTests() {
    }

    /**
     * The pit is a pit, and the ground next to it is at its edge. A villager of the village finds no path into the
     * pit. A vanilla villager finds a path: it drops into the pit.
     */
    @GameTest(template = "arena_large", timeoutTicks = 200, batch = "drops_paths", skyAccess = true)
    public static void villagerFindsNoPathIntoAPit(GameTestHelper helper) {
        VillageHeartBlockEntity heart = scene(helper);
        ServerLevel level = helper.getLevel();
        BlockPos inside = helper.absolutePos(PIT.offset(1, 0, 1));
        BlockPos edge = helper.absolutePos(new BlockPos(PIT.getX() - 1, GROUND, PIT.getZ() + 1));
        helper.assertTrue(Pits.isPit(level, inside), "The middle of the pit must be a pit");
        helper.assertTrue(Pits.isPitEdge(level, edge), "The ground next to the pit must be at its edge");
        helper.assertFalse(Pits.isPit(level, edge), "The ground must not be a pit");
        Villager folk = villager(helper, heart, new BlockPos(8, GROUND, 15), ModProfessions.INHABITANT.get());
        Villager vanilla = villager(helper, null, new BlockPos(8, GROUND, 17),
                BuiltInRegistries.VILLAGER_PROFESSION.getValue(VillagerProfession.NONE));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(folk.onGround() && vanilla.onGround(),
                        "The villagers must land"))
                .thenExecute(() -> {
                    Path folkPath = folk.getNavigation().createPath(inside, 0);
                    helper.assertTrue(folkPath == null || !folkPath.canReach(), "A villager of the village must "
                            + "find no path into the pit: " + folkPath);
                    Path vanillaPath = vanilla.getNavigation().createPath(inside, 0);
                    helper.assertTrue(vanillaPath != null && vanillaPath.canReach(), "A vanilla villager must find a "
                            + "path into the pit");
                })
                .thenSucceed();
    }

    /**
     * A column of ladders on a wall of the pit does not change the pit: the bottom of the column is in the pit, and a
     * villager of the village on the ground finds no path to it. The path finder of the villagers does not climb a
     * ladder.
     */
    @GameTest(template = "arena_large", timeoutTicks = 200, batch = "drops_ladder", skyAccess = true)
    public static void villagerFindsNoPathIntoAPitWithALadder(GameTestHelper helper) {
        VillageHeartBlockEntity heart = scene(helper);
        ServerLevel level = helper.getLevel();
        BlockPos base = PIT.offset(0, 0, 1);
        for (int y = 0; y < DEPTH; y++) {
            helper.setBlock(base.above(y), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING,
                    Direction.EAST));
        }
        BlockPos bottom = helper.absolutePos(base);
        helper.assertTrue(Pits.isPit(level, bottom), "The bottom of the ladders must be in the pit");
        helper.assertTrue(Pits.isPit(level, helper.absolutePos(PIT.offset(1, 0, 1))),
                "The middle of the pit must be a pit");
        Villager folk = villager(helper, heart, new BlockPos(8, GROUND, 15), ModProfessions.INHABITANT.get());
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(folk.onGround(), "The villager must land"))
                .thenExecute(() -> {
                    Path path = folk.getNavigation().createPath(bottom, 0);
                    helper.assertTrue(path == null || !path.canReach(), "A villager of the village must find no "
                            + "path to the bottom of the ladders: " + path);
                })
                .thenSucceed();
    }

    /**
     * Villagers of the village wander near a pit of 3 blocks for a long time, and get walk targets in the pit. No
     * villager falls into it.
     */
    @GameTest(template = "arena_large", timeoutTicks = WANDER_TICKS + 100, batch = "drops_wander",
            skyAccess = true)
    public static void wanderingVillagersDoNotFallIntoAPit(GameTestHelper helper) {
        VillageHeartBlockEntity heart = scene(helper);
        List<VillagerProfession> professions = List.of(ModProfessions.INHABITANT.get(), ModProfessions.BUILDER.get(),
                ModProfessions.HANDYMAN.get(), VillageFolk.professionOf("folkhold_world:farmer"),
                VillageFolk.professionOf("folkhold_world:mason"),
                        BuiltInRegistries.VILLAGER_PROFESSION.getValue(VillagerProfession.NONE));
        List<Villager> villagers = new ArrayList<>();
        for (int i = 0; i < professions.size(); i++) {
            BlockPos pos = new BlockPos(PIT.getX() - 2 + 2 * (i % 3), GROUND, PIT.getZ() - 3 + (i / 3) * 9);
            villagers.add(villager(helper, heart, pos, professions.get(i)));
        }
        Random random = new Random(928L);
        long start = helper.getLevel().getGameTime();
        List<String> problems = new ArrayList<>();
        helper.onEachTick(() -> {
            long time = helper.getLevel().getGameTime() - start;
            if (time % TARGET_TICKS == 0) {
                for (Villager villager : villagers) {
                    BlockPos target = helper.absolutePos(PIT.offset(random.nextInt(PIT_SIZE), 0,
                            random.nextInt(PIT_SIZE)));
                    villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(target, 0.6F, 0));
                }
            }
            for (Villager villager : villagers) {
                if (inPit(helper, villager) && problems.size() < 10) {
                    problems.add(villager.getVillagerData().profession().value() + " at " + villager.blockPosition()
                            + " (tick " + time + ")");
                }
            }
        });
        helper.runAtTickTime(WANDER_TICKS, () -> {
            helper.assertTrue(problems.isEmpty(), "No villager must fall into the pit: " + problems);
            helper.succeed();
        });
    }

    /**
     * A trench across the arena is a trap, not a pit: a walk in it goes far, but does not get back up. At its east end,
     * steps of 1 block go up to the ground, but a cobblestone wall stands on the last step. Cobblestone walls also
     * stand on the ground along the steps. The path finder of the villagers does not walk on the top of a wall: the
     * steps are not a way out. A villager of the village on one side
     * has a walk target in a closed room behind the far wall of the trench. Its searches find
     * no complete path, and the node nearest to the target is at the bottom of the trench. The villager stays on the
     * ground: a path of a villager of the village does not fall into a trap. A villager of the village also finds no
     * path to the bottom of the trench. A vanilla villager finds a path: it drops into the trench.
     *
     * <p>The path of the vanilla villager comes from its first tick on the ground, at its start position. The vanilla
     * brain then lets it walk at random, and it can fall into the trench. In the trench, it is in the air during a
     * fall or a jump. The navigation gives no path to an entity in the air.
     */
    @GameTest(template = "arena_large", timeoutTicks = TRENCH_TICKS + 100, batch = "drops_trench",
            skyAccess = true)
    public static void villagerWithNoWayDoesNotFallIntoATrench(GameTestHelper helper) {
        VillageHeartBlockEntity heart = trenchScene(helper);
        ServerLevel level = helper.getLevel();
        BlockPos bottom = helper.absolutePos(new BlockPos(TRENCH_TARGET.getX(), 1, TRENCH_Z + TRENCH_WIDTH - 1));
        BlockPos top = helper.absolutePos(new BlockPos(TRENCH_TARGET.getX(), GROUND, TRENCH_Z - 1));
        helper.assertTrue(Pits.isTrap(level, bottom, top), "The bottom of the trench must be a trap");
        helper.assertFalse(Pits.isPit(level, bottom), "The trench must be too large for a pit");
        Villager folk = villager(helper, heart, new BlockPos(TRENCH_TARGET.getX(), GROUND, TRENCH_Z - 4),
                ModProfessions.INHABITANT.get());
        Villager vanilla = villager(helper, null, new BlockPos(TRENCH_TARGET.getX() + 6, GROUND, TRENCH_Z - 6),
                BuiltInRegistries.VILLAGER_PROFESSION.getValue(VillagerProfession.NONE));
        BlockPos target = helper.absolutePos(TRENCH_TARGET);
        long start = helper.getLevel().getGameTime();
        List<String> problems = new ArrayList<>();
        String[] last = {"-"};
        String[] vanillaStart = {null};
        Path[] vanillaPath = {null};
        helper.onEachTick(() -> {
            long time = helper.getLevel().getGameTime() - start;
            if (vanillaStart[0] == null && vanilla.onGround()) {
                vanillaStart[0] = vanilla.blockPosition().toShortString();
                vanillaPath[0] = vanilla.getNavigation().createPath(bottom, 0);
            }
            if (time % TARGET_TICKS == 0) {
                folk.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(target, 0.6F, 0));
            }
            if (folk.getY() < helper.absolutePos(BlockPos.ZERO).getY() + GROUND - 0.5) {
                if (problems.size() < 3) {
                    problems.add(folk.blockPosition() + " (tick " + time + ", before: " + last[0] + ")");
                }
            } else {
                last[0] = describe(folk);
            }
        });
        helper.runAtTickTime(TRENCH_TICKS, () -> {
            helper.assertTrue(problems.isEmpty(), "The villager must not fall into the trench: " + problems);
            Path path = folk.getNavigation().createPath(bottom, 0);
            helper.assertTrue(path == null || !path.canReach(), "A villager of the village must find no path into "
                    + "the trench: " + path + " " + nodes(path) + " at " + folk.position());
            helper.assertTrue(vanillaStart[0] != null, "The vanilla villager must land");
            helper.assertTrue(vanillaPath[0] != null && vanillaPath[0].canReach(), "A vanilla villager must find a "
                    + "path into the trench from " + vanillaStart[0] + ": " + vanillaPath[0]);
            helper.succeed();
        });
    }

    /**
     * A villager of the village on one side of a trench is on a walk along the trench. A search to the bottom of the
     * trench finds no way. It does not give the current path as a path to the bottom: this path goes to another place.
     * A second search gives the same result.
     */
    @GameTest(template = "arena_large", timeoutTicks = 100, batch = "drops_current_path", skyAccess = true)
    public static void searchWithNoWayDoesNotGiveTheCurrentPath(GameTestHelper helper) {
        VillageHeartBlockEntity heart = trenchScene(helper);
        BlockPos start = new BlockPos(TRENCH_TARGET.getX(), GROUND, TRENCH_Z - 4);
        Villager folk = villager(helper, heart, start, ModProfessions.INHABITANT.get());
        folk.getBrain().removeAllBehaviors();
        BlockPos bottom = helper.absolutePos(new BlockPos(TRENCH_TARGET.getX(), 1, TRENCH_Z + TRENCH_WIDTH - 1));
        BlockPos walk = helper.absolutePos(start.west(8));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(folk.onGround(), "The villager must stand on the ground"))
                .thenExecute(() -> {
                    Path current = folk.getNavigation().createPath(walk, 0);
                    helper.assertTrue(current != null && current.canReach(), "The villager must find its walk");
                    folk.getNavigation().moveTo(current, 0.5);
                    for (int search = 1; search <= 2; search++) {
                        Path path = folk.getNavigation().createPath(bottom, 0);
                        helper.assertTrue(path == null || !path.canReach(), "The search " + search + " must find no "
                                + "path into the trench: " + path + " " + nodes(path));
                    }
                    helper.assertTrue(folk.getNavigation().getPath() == current, "The searches must keep the walk");
                })
                .thenSucceed();
    }

    /**
     * A trench is between a villager of the village and its walk target. The shortest walk falls into the trench and
     * goes up steps to a bridge, far from the fall: the trench is a trap at the fall, and the villager does not go
     * there. A longer walk goes around the end of the trench. The villager takes the longer walk and gets to its
     * target. It does not stay at the edge of the trench, and it does not fall.
     */
    @GameTest(template = "arena_large", timeoutTicks = AROUND_TICKS + 100, batch = "drops_around",
            skyAccess = true)
    public static void villagerWalksAroundATrench(GameTestHelper helper) {
        VillageHeartBlockEntity heart = trenchScene(helper);
        for (int x = AROUND_BRIDGE + 1; x < ARENA - 1; x++) {
            for (int z = TRENCH_Z; z < TRENCH_Z + TRENCH_WIDTH; z++) {
                for (int y = 1; y <= DEPTH; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
        for (int step = 1; step <= DEPTH; step++) {
            for (int z = TRENCH_Z; z < TRENCH_Z + TRENCH_WIDTH; z++) {
                for (int y = 1; y <= step; y++) {
                    helper.setBlock(new BlockPos(AROUND_BRIDGE - DEPTH + step, y, z), Blocks.STONE);
                }
            }
        }
        for (int x = 0; x < ARENA; x++) {
            helper.setBlock(new BlockPos(x, GROUND, TRENCH_Z + TRENCH_WIDTH), Blocks.AIR);
            helper.setBlock(new BlockPos(x, GROUND, TRENCH_Z - 1),
                    x >= AROUND_WALLS && x < ARENA - 1 ? Blocks.COBBLESTONE_WALL : Blocks.AIR);
        }
        ServerLevel level = helper.getLevel();
        BlockPos bottom = helper.absolutePos(new BlockPos(AROUND_START.getX(), 1, TRENCH_Z));
        BlockPos top = helper.absolutePos(new BlockPos(AROUND_START.getX(), GROUND, TRENCH_Z - 1));
        helper.assertTrue(Pits.isTrap(level, bottom, top), "The bottom of the trench must be a trap at the fall");
        Villager folk = villager(helper, heart, AROUND_START, ModProfessions.INHABITANT.get());
        BlockPos target = helper.absolutePos(AROUND_TARGET);
        int ground = target.getY();
        long start = level.getGameTime();
        helper.onEachTick(() -> {
            if ((level.getGameTime() - start) % TARGET_TICKS == 0) {
                folk.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(target, 0.6F, 0));
            }
            helper.assertTrue(folk.getY() > ground - 0.5, "The villager must not fall into the trench: "
                    + describe(folk));
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(folk.onGround(), "The villager must land"))
                .thenExecute(() -> {
                    Path path = folk.getNavigation().createPath(target, 0);
                    helper.assertTrue(path != null && path.canReach(), "The villager must find the way around the"
                            + " trench: " + path);
                    helper.assertTrue(FolkNavigation.hasWay(folk, target, 1), "The way around the trench must count");
                })
                .thenWaitUntil(() -> helper.assertTrue(folk.blockPosition().closerThan(target, 2.0),
                        "The villager must get to its target: " + describe(folk)))
                .thenSucceed();
    }

    /** The exact position, the walk target and the path of a villager, for a failure message. */
    private static String describe(Villager villager) {
        Path path = villager.getNavigation().getPath();
        StringBuilder nodes = new StringBuilder();
        if (path != null) {
            for (int i = 0; i < path.getNodeCount(); i++) {
                nodes.append(path.getNode(i).asBlockPos().toShortString())
                        .append(i == path.getNextNodeIndex() ? "*" : "")
                        .append("; ");
            }
        }
        return String.format(java.util.Locale.ROOT, "%.2f %.2f %.2f walk %s path %s", villager.getX(), villager.getY(),
                villager.getZ(), villager.getBrain().getMemory(MemoryModuleType.WALK_TARGET)
                        .map(walk -> walk.getTarget().currentBlockPosition().toShortString()).orElse("-"),
                path == null ? "-" : (path.canReach() ? "reach " : "no reach ") + nodes);
    }

    /**
     * Builds the ground with a trench across the arena, a closed room behind the far wall of the trench, and the
     * heart. The blocks go away at the end of the test.
     */
    private static VillageHeartBlockEntity trenchScene(GameTestHelper helper) {
        TestSupport.buildFloor(helper, ARENA);
        for (int x = 0; x < ARENA; x++) {
            for (int z = 0; z < ARENA; z++) {
                boolean trench = x >= 1 && x < ARENA - 1 && z >= TRENCH_Z && z < TRENCH_Z + TRENCH_WIDTH;
                if (!trench) {
                    for (int y = 1; y <= DEPTH; y++) {
                        helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                    }
                }
            }
        }
        for (int step = 1; step <= DEPTH; step++) {
            int x = ARENA - 2 - DEPTH + step;
            for (int z = TRENCH_Z; z < TRENCH_Z + TRENCH_WIDTH; z++) {
                for (int y = 1; y <= step; y++) {
                    helper.setBlock(new BlockPos(x, y, z), y == DEPTH ? Blocks.COBBLESTONE_WALL : Blocks.STONE);
                }
            }
            helper.setBlock(new BlockPos(x, GROUND, TRENCH_Z - 1), Blocks.COBBLESTONE_WALL);
            helper.setBlock(new BlockPos(x, GROUND, TRENCH_Z + TRENCH_WIDTH), Blocks.COBBLESTONE_WALL);
        }
        helper.setBlock(TRENCH_TARGET, Blocks.AIR);
        helper.setBlock(TRENCH_TARGET.above(), Blocks.AIR);
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        TestSupport.atTestEnd(helper, () -> {
            BlockPos first = helper.absolutePos(new BlockPos(0, 1, 0));
            BlockPos last = helper.absolutePos(new BlockPos(ARENA - 1, GROUND + 1, ARENA - 1));
            BlockPos.betweenClosedStream(first, last).forEach(pos -> helper.getLevel().setBlock(pos,
                    Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
        });
        return (VillageHeartBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(HEART));
    }

    /** The nodes of a path, for a failure message. */
    private static String nodes(@Nullable Path path) {
        StringBuilder nodes = new StringBuilder();
        for (int i = 0; path != null && i < path.getNodeCount(); i++) {
            nodes.append(path.getNodePos(i).toShortString()).append("; ");
        }
        return nodes.toString();
    }

    /** True if a villager is in the pit: in its square, below the ground. */
    private static boolean inPit(GameTestHelper helper, Villager villager) {
        BlockPos pos = villager.blockPosition();
        BlockPos corner = helper.absolutePos(PIT);
        return pos.getX() >= corner.getX() && pos.getX() < corner.getX() + PIT_SIZE && pos.getZ() >= corner.getZ()
                && pos.getZ() < corner.getZ() + PIT_SIZE && pos.getY() < helper.absolutePos(BlockPos.ZERO).getY()
                        + GROUND;
    }

    /** Builds the ground with the pit, and the heart. The blocks go away at the end of the test. */
    private static VillageHeartBlockEntity scene(GameTestHelper helper) {
        TestSupport.buildFloor(helper, ARENA);
        for (int x = 0; x < ARENA; x++) {
            for (int z = 0; z < ARENA; z++) {
                boolean pit = x >= PIT.getX() && x < PIT.getX() + PIT_SIZE && z >= PIT.getZ()
                        && z < PIT.getZ() + PIT_SIZE;
                if (!pit) {
                    for (int y = 1; y <= DEPTH; y++) {
                        helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                    }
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

    /**
     * Creates an adult villager at a relative position.
     *
     * @param heart the heart of the village of the villager, or null for a vanilla villager
     */
    private static Villager villager(GameTestHelper helper, @Nullable VillageHeartBlockEntity heart, BlockPos pos,
            VillagerProfession profession) {
        ServerLevel level = helper.getLevel();
        Villager villager = EntityType.VILLAGER.create(level, EntitySpawnReason.EVENT);
        TestSupport.atTestEnd(helper, villager::discard);
        if (heart != null) {
            villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, heart.getBlockPos().asLong());
        }
        villager.setVillagerData(villager.getVillagerData()
                .withProfession(BuiltInRegistries.VILLAGER_PROFESSION.wrapAsHolder(profession)).withLevel(1));
        villager.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(pos)));
        level.addFreshEntity(villager);
        villager.refreshBrain(level);
        return villager;
    }
}
