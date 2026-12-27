package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlockEntity;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.construction.BlockKind;
import io.github.nicolasgoyon.folkhold.core.sim.construction.BuildBlock;
import io.github.nicolasgoyon.folkhold.core.sim.construction.BuildPos;
import io.github.nicolasgoyon.folkhold.core.sim.construction.ConstructionPlanner;
import io.github.nicolasgoyon.folkhold.core.sim.construction.Plan;
import io.github.nicolasgoyon.folkhold.core.sim.construction.Reach;
import io.github.nicolasgoyon.folkhold.core.sim.construction.Step;
import io.github.nicolasgoyon.folkhold.core.sim.construction.StepType;
import io.github.nicolasgoyon.folkhold.core.sim.construction.Target;
import io.github.nicolasgoyon.folkhold.core.sim.construction.WorkZone;
import io.github.nicolasgoyon.folkhold.core.sim.economy.Stock;
import io.github.nicolasgoyon.folkhold.core.sim.quest.Quest;
import io.github.nicolasgoyon.folkhold.core.sim.quest.QuestKind;
import io.github.nicolasgoyon.folkhold.core.sim.quest.QuestState;
import io.github.nicolasgoyon.folkhold.core.sim.quest.Quests;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.construction.BlockKinds;
import io.github.nicolasgoyon.folkhold.world.construction.BuilderMaterials;
import io.github.nicolasgoyon.folkhold.world.construction.BuilderNavigation;
import io.github.nicolasgoyon.folkhold.world.construction.BuilderSite;
import io.github.nicolasgoyon.folkhold.world.construction.BuilderSites;
import io.github.nicolasgoyon.folkhold.world.construction.ConstructionPlacement;
import io.github.nicolasgoyon.folkhold.world.construction.ConstructionTargets;
import io.github.nicolasgoyon.folkhold.world.level.ReadyChunks;
import io.github.nicolasgoyon.folkhold.world.quest.QuestData;
import io.github.nicolasgoyon.folkhold.world.registry.ModProfessions;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import io.github.nicolasgoyon.folkhold.world.village.VillageHearts;
import io.github.nicolasgoyon.folkhold.world.village.VillageRepairData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * In-game tests for the construction sites of the builders. The tests check the fences of the work zone, and the work
 * of the builders on the ground and on the scaffolding. They also check the pauses: a player in the zone, the night, a
 * stop.
 *
 * <p>Each test builds a small structure, captures it as a template, removes it, then the builders of a test village
 * build it again. The builders work 1 tick on each step.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class BuilderSiteGameTests {
    private static final BlockPos HEART = new BlockPos(2, 1, 2);
    private static final int ARENA = 32;
    private static final int HUGE = 56;
    private static final int BUILDERS = 2;
    private static final int COTTAGE_BUILDERS = 3;
    private static final Identifier COTTAGE =
            Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "village/house_cottage");
    private static final String PLANKS = "minecraft:oak_planks";
    private static final String CALCITE = "minecraft:calcite";
    /** The job of the job sign of the tests. */
    private static final String JOB = "blacksmith";
    /** The number of blocks of the wall of the tests: 4 × 2. */
    private static final int WALL_BLOCKS = 8;
    private static final int CALCITE_BLOCKS = 4;
    /** The number of blocks of the pillar of the tests. */
    private static final int PILLAR_BLOCKS = 6;
    /** The night time of the test of the night. */
    private static final long MIDNIGHT = 18000L;
    /** The test waits this number of ticks to see that a site does not progress. */
    private static final int PAUSE_TICKS = 60;
    /** The radius of the garrison of the heart during the test of a player in the zone: the minimum of the setting. */
    private static final int PLAYER_ACTIVATION_RADIUS = 16;
    /** The site of the test of the chunks that are not loaded is this far from the test, on the X axis, in blocks. */
    private static final int FAR = 4096;
    /** The limit of the steps for each tick after the load of the chunks, in the test of the chunks. */
    private static final int CATCH_UP_STEPS = 4;
    /** The work of the builders while the chunks are not loaded, in steps: more than the steps of the site. */
    private static final double PENDING_STEPS = 200.0;
    /** The failure message of a test with builders shows this number of losses of health at most. */
    private static final int MAX_HURT_RECORDS = 20;
    /** The failure message of the test of the cottage shows this number of positions on a wall at most. */
    private static final int MAX_WALL_RECORDS = 20;
    /** The walls of the cottage go from this layer of the template to {@link #COTTAGE_WALL_TOP}. */
    private static final int COTTAGE_WALL_BOTTOM = 1;
    private static final int COTTAGE_WALL_TOP = 4;
    /** In the test of a direct move to a column, the glass ring is at this distance from the block of the site. */
    private static final int RING = 2;
    /** In the test of a direct move into a closed place, the glass ring is at this distance from the block. */
    private static final int PIT_RING = 6;
    /** The height of the glass ring of the test of a direct move into a closed place. */
    private static final int PIT_RING_HEIGHT = 3;
    /**
     * The village radius of the test of a position out of the area of the village: the ring of glass of
     * {@link #PIT_RING} is out of the area, and the heart is in it.
     */
    private static final int OUT_OF_AREA_RADIUS = 8;
    /** The lowest corner of the two rooms of {@link #twoRoomsPlan}. */
    private static final BlockPos ROOMS = new BlockPos(12, 1, 12);
    /**
     * In the test of a direct move to a column, the builder jumps when it has no path for this number of ticks. The
     * builder goes to its position directly after 100 ticks with no path.
     */
    private static final int JUMP_BEFORE_DIRECT = 95;
    /**
     * In the test of a direct move to a column, the horizontal speed of the jump on each axis that goes out from the
     * block of the site, in blocks for each tick.
     */
    private static final double JUMP_SPEED = 0.4;
    /** In the test of a direct move to a column, the vertical speed of the jump, in blocks for each tick. */
    private static final double JUMP_UP = 0.25;
    /** In the test of a direct move to a column, the last jump is this number of ticks before the move or fewer. */
    private static final int JUMP_TO_MOVE_TICKS = 2;

    private BuilderSiteGameTests() {
    }

    /** A village heart, its builders near it, and a fast work of the builders. */
    private static List<Villager> village(GameTestHelper helper) {
        return village(helper, ARENA, BUILDERS);
    }

    /** As {@link #village(GameTestHelper)}, for an arena of a size and a number of builders. */
    private static List<Villager> village(GameTestHelper helper, int arena, int count) {
        TestSupport.buildFloor(helper, arena);
        ServerLevel level = helper.getLevel();
        BuilderSites.stop(level);
        TestSupport.setConfigForTest(helper, WorldConfig.CONSTRUCTION_BUILDER_TICKS, 1);
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        BlockPos heart = helper.absolutePos(HEART);
        // A new heart registers at its first tick: the test registers it now for the search of the village.
        VillageHearts.register(level, heart);
        List<Villager> builders = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Villager villager = VillageFolk.spawn(level, heart, ModProfessions.BUILDER.get());
            helper.assertTrue(villager != null, "The builder must spawn");
            villager.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(5 + i, 1, 5))));
            builders.add(villager);
        }
        return builders;
    }

    /**
     * Puts blocks in the level, keeps them as a template, then removes them. The template has the box of the blocks,
     * with its air.
     *
     * @return the id of the template
     */
    private static Identifier template(GameTestHelper helper, String name, BlockPos from, BlockPos to,
            Block block) {
        ServerLevel level = helper.getLevel();
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            helper.setBlock(pos, block);
        }
        Identifier id = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "test/" + name);
        StructureTemplate template = level.getStructureManager().getOrCreate(id);
        BlockPos min = helper.absolutePos(from);
        Vec3i size = to.subtract(from).offset(1, 1, 1);
        template.fillFromWorld(level, min, size, false, List.of());
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            helper.setBlock(pos, Blocks.AIR);
        }
        return id;
    }

    /** The job sign at a position of the test. */
    private static JobSignBlockEntity jobSign(GameTestHelper helper, BlockPos pos) {
        if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof JobSignBlockEntity sign) {
            return sign;
        }
        throw helper.assertionException(Component.literal("No job sign at " + helper.absolutePos(pos)));
    }

    /** Checks the block, the job id and the icon of the job sign at a position of the test. */
    private static void checkJobSign(GameTestHelper helper, BlockPos pos, Identifier icon, String when) {
        helper.assertTrue(helper.getBlockState(pos).getValue(JobSignBlock.FACING) == Direction.EAST,
                "The job sign must face east " + when);
        JobSignBlockEntity sign = jobSign(helper, pos);
        helper.assertTrue(sign.job().equals(JOB), "The job sign must keep its job " + when + ": " + sign.job());
        helper.assertTrue(sign.icon().equals(Optional.of(icon)),
                "The job sign must keep its icon " + when + ": " + sign.icon());
        helper.assertTrue(sign.iconStack().is(BuiltInRegistries.ITEM.getValue(icon)),
                "The job sign must give the icon item " + when + ": " + sign.iconStack());
        // The data for the clients.
        CompoundTag update = sign.getUpdateTag(helper.getLevel().registryAccess());
        helper.assertTrue(update.getStringOr(JobSignBlockEntity.JOB, "").equals(JOB)
                && update.getStringOr(JobSignBlockEntity.ICON, "").equals(icon.toString()),
                "The update of the clients must have the job and the icon " + when + ": " + update);
    }

    /**
     * The end of a test: no site, no builders, no structure. The listener of {@link #village} sets the normal work time
     * again when the test ends.
     */
    private static void cleanUp(GameTestHelper helper, List<Villager> builders, BlockPos from, BlockPos to) {
        ServerLevel level = helper.getLevel();
        BuilderSites.stop(level);
        builders.forEach(Entity::discard);
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            helper.setBlock(pos, Blocks.AIR);
        }
        helper.setBlock(HEART, Blocks.AIR);
    }

    /** The site of the test, at an origin. A failed earlier test can leave a site in a chunk that is not loaded. */
    private static BuilderSite siteAt(GameTestHelper helper, BlockPos origin) {
        return BuilderSites.all(helper.getLevel()).stream().filter(site -> site.origin().equals(origin)).findFirst()
                .orElseThrow(() -> helper.assertionException(Component.literal("No site at " + origin)));
    }

    /** True if a site at an origin ended. */
    private static boolean ended(GameTestHelper helper, BlockPos origin) {
        return BuilderSites.all(helper.getLevel()).stream().noneMatch(site -> site.origin().equals(origin));
    }

    /**
     * The fences around a box and the scaffolding blocks in the work zone of the box. The fences of the structure, in
     * the box, do not count.
     */
    private static List<BlockPos> leftovers(ServerLevel level, BoundingBox box) {
        List<BlockPos> found = new ArrayList<>();
        int margin = WorldConfig.constructionReach().horizontal() + 1;
        for (BlockPos pos : BlockPos.betweenClosed(box.minX() - margin, box.minY() - WorkZone.BELOW,
                box.minZ() - margin, box.maxX() + margin, box.maxY() + WorkZone.ABOVE, box.maxZ() + margin)) {
            boolean fence = level.getBlockState(pos).is(BuilderSite.FENCE) && !box.isInside(pos);
            if (fence || level.getBlockState(pos).is(Blocks.SCAFFOLDING)) {
                found.add(pos.immutable());
            }
        }
        return found;
    }

    /** The blocks of a box that are not a block. */
    private static List<BlockPos> missing(GameTestHelper helper, BlockPos from, BlockPos to, Block block) {
        List<BlockPos> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            if (!helper.getLevel().getBlockState(helper.absolutePos(pos)).is(block)) {
                found.add(pos.immutable());
            }
        }
        return found;
    }

    /**
     * The builders of the village build a wall that they reach from the ground. They put the fences of the work zone
     * first, and remove them at the end.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2400, batch = "builder_site_wall", skyAccess = true)
    public static void buildersBuildAWallInsideTheirFences(GameTestHelper helper) {
        List<Villager> builders = village(helper);
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(14, 1, 16);
        BlockPos to = new BlockPos(17, 2, 16);
        Identifier id = template(helper, "builder_wall", from, to, Blocks.OAK_PLANKS);
        BlockPos origin = helper.absolutePos(from);
        BoundingBox box = BoundingBox.fromCorners(origin, helper.absolutePos(to));

        ConstructionPlacement.BuildersAnswer answer = ConstructionPlacement.startBuilders(level, id, origin,
                Rotation.NONE, Mirror.NONE, box, null);
        helper.assertTrue(answer.started(), "The builders of the village must start the site: " + answer.message());
        BuilderSite site = siteAt(helper, origin);
        helper.assertTrue(site.heart().equals(helper.absolutePos(HEART)), "The site must belong to the test village");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(site.phase() == BuilderSite.Phase.BUILD,
                        "The builders must put the fences first: " + site.phase() + " " + site.status() + " "
                                + site.appliedSteps() + "/" + site.totalSteps()))
                .thenExecute(() -> {
                    helper.assertTrue(site.fences().size() > 10, "The work zone must have its fences: "
                            + site.fences().size());
                    for (BlockPos fence : site.fences()) {
                        helper.assertTrue(level.getBlockState(fence).is(BuilderSite.FENCE), "No fence at " + fence);
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin),
                        "The site must end: " + site.phase() + " " + site.status() + " " + site.appliedSteps() + "/"
                                + site.totalSteps()))
                .thenExecute(() -> {
                    List<BlockPos> missing = missing(helper, from, to, Blocks.OAK_PLANKS);
                    List<BlockPos> leftovers = leftovers(level, box);
                    boolean alive = builders.stream().allMatch(Entity::isAlive);
                    cleanUp(helper, builders, from, to);
                    helper.assertTrue(missing.isEmpty(), "Blocks of the wall not in place: " + missing);
                    helper.assertTrue(leftovers.isEmpty(), "Fences or scaffolding after the end: " + leftovers);
                    helper.assertTrue(alive, "The builders must stay alive");
                })
                .thenSucceed();
    }

    /**
     * A player placed a block on a position of a wall: the builders build the wall around it, and the block of the
     * player stays.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2400, batch = "builder_site_player_block", skyAccess = true)
    public static void buildersKeepTheBlockOfAPlayer(GameTestHelper helper) {
        List<Villager> builders = village(helper);
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(14, 1, 16);
        BlockPos to = new BlockPos(17, 2, 16);
        Identifier id = template(helper, "builder_player_block", from, to, Blocks.OAK_PLANKS);
        BlockPos origin = helper.absolutePos(from);
        BoundingBox box = BoundingBox.fromCorners(origin, helper.absolutePos(to));
        BlockPos playerBlock = new BlockPos(15, 1, 16);
        helper.setBlock(playerBlock, Blocks.GLASS);
        VillageRepairData.get(level).addPlayerBlock(helper.absolutePos(HEART), helper.absolutePos(playerBlock));

        ConstructionPlacement.BuildersAnswer answer = ConstructionPlacement.startBuilders(level, id, origin,
                Rotation.NONE, Mirror.NONE, box, null);
        helper.assertTrue(answer.started(), "The builders of the village must start the site: " + answer.message());
        BuilderSite site = siteAt(helper, origin);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin),
                        "The site must end: " + site.phase() + " " + site.status() + " " + site.appliedSteps() + "/"
                                + site.totalSteps()))
                .thenExecute(() -> {
                    List<BlockPos> missing = missing(helper, from, to, Blocks.OAK_PLANKS);
                    boolean kept = helper.getBlockState(playerBlock).is(Blocks.GLASS);
                    VillageRepairData.get(level).forget(helper.absolutePos(HEART));
                    cleanUp(helper, builders, from, to);
                    helper.assertTrue(kept, "The block of the player must stay");
                    helper.assertTrue(missing.equals(List.of(playerBlock)),
                            "Only the block of the player must not be a plank: " + missing);
                })
                .thenSucceed();
    }

    /**
     * A job sign keeps its job id and its icon in a structure template. The test captures a job sign as a template.
     * The placement of the template gives the data, and the builders of the village build the sign with its data.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2400, batch = "builder_site_job_sign", skyAccess = true)
    public static void jobSignKeepsItsDataInATemplate(GameTestHelper helper) {
        List<Villager> builders = village(helper);
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(14, 1, 16);
        BlockPos placed = new BlockPos(14, 1, 24);
        Identifier icon = Identifier.withDefaultNamespace("anvil");
        helper.setBlock(from, ModBlocks.JOB_SIGN.get().defaultBlockState().setValue(JobSignBlock.FACING,
                Direction.EAST));
        jobSign(helper, from).setJob(JOB, icon);
        Identifier id = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "test/job_sign");
        StructureTemplate template = level.getStructureManager().getOrCreate(id);
        BlockPos origin = helper.absolutePos(from);
        template.fillFromWorld(level, origin, new Vec3i(1, 1, 1), false, List.of());
        helper.setBlock(from, Blocks.AIR);

        BlockPos placedOrigin = helper.absolutePos(placed);
        template.placeInWorld(level, placedOrigin, placedOrigin, new StructurePlaceSettings(), level.getRandom(),
                Block.UPDATE_CLIENTS);
        checkJobSign(helper, placed, icon, "after the placement of the template");
        helper.setBlock(placed, Blocks.AIR);

        BoundingBox box = BoundingBox.fromCorners(origin, origin);
        ConstructionPlacement.BuildersAnswer answer = ConstructionPlacement.startBuilders(level, id, origin,
                Rotation.NONE, Mirror.NONE, box, null);
        helper.assertTrue(answer.started(), "The builders of the village must start the site: " + answer.message());
        BuilderSite site = siteAt(helper, origin);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin),
                        "The site must end: " + site.phase() + " " + site.status() + " " + site.appliedSteps() + "/"
                                + site.totalSteps()))
                .thenExecute(() -> {
                    checkJobSign(helper, from, icon, "after the construction of the builders");
                    cleanUp(helper, builders, from, from);
                })
                .thenSucceed();
    }

    /**
     * A site goes on while its chunks are not loaded. The test starts a site far from the test, in a village with no
     * builders, then lets its chunks unload during the day. When the chunks load again, the site applies the steps of
     * the work of this time, at most {@link #CATCH_UP_STEPS} steps in each tick. The site ends with no builders.
     */
    @GameTest(template = "arena_large", timeoutTicks = 3000, batch = "builder_site_abstract", skyAccess = true)
    public static void sitesGoOnWhileTheirChunksAreNotLoaded(GameTestHelper helper) {
        TestSupport.buildFloor(helper, ARENA);
        ServerLevel level = helper.getLevel();
        BuilderSites.stop(level);
        TestSupport.setConfigForTest(helper, WorldConfig.CONSTRUCTION_BUILDER_TICKS, 1);
        TestSupport.setConfigForTest(helper, WorldConfig.CONSTRUCTION_CATCH_UP_STEPS, CATCH_UP_STEPS);
        BlockPos from = new BlockPos(14, 1, 16);
        BlockPos to = new BlockPos(17, 2, 16);
        Identifier id = template(helper, "abstract_wall", from, to, Blocks.OAK_PLANKS);
        BlockPos center = helper.absolutePos(new BlockPos(ARENA / 2, 1, ARENA / 2)).offset(FAR, 0, 0);
        List<ChunkPos> chunks = new ArrayList<>();
        ChunkPos middle = ChunkPos.containing(center);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                chunks.add(new ChunkPos(middle.x() + dx, middle.z() + dz));
            }
        }
        long[] time = {TestSupport.NOON};
        helper.onEachTick(() -> TestSupport.setDayTimeForTest(helper, time[0]));
        BlockPos[] heart = new BlockPos[1];
        BuilderSite[] site = new BuilderSite[1];
        // The largest number of steps in one tick of the catch-up, and the phase and the steps of the last tick.
        int[] largest = {0};
        BuilderSite.Phase[] lastPhase = {null};
        int[] lastApplied = {0};
        helper.onEachTick(() -> {
            BuilderSite current = site[0];
            if (current == null) {
                return;
            }
            if (current.phase() == lastPhase[0] && current.status() == BuilderSite.Status.CATCHING_UP) {
                largest[0] = Math.max(largest[0], current.appliedSteps() - lastApplied[0]);
            }
            lastPhase[0] = current.phase();
            lastApplied[0] = current.appliedSteps();
        });

        helper.startSequence()
                .thenExecute(() -> chunks.forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), true)))
                .thenWaitUntil(() -> helper.assertTrue(ReadyChunks.isAreaReady(level, center.getX() - 24,
                        center.getZ() - 24, center.getX() + 24, center.getZ() + 24), "The far chunks must load"))
                .thenExecute(() -> {
                    int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, center.getX(), center.getZ());
                    heart[0] = new BlockPos(center.getX(), ground, center.getZ());
                    level.setBlock(heart[0], ModBlocks.VILLAGE_HEART.get().defaultBlockState(), Block.UPDATE_ALL);
                    VillageHearts.register(level, heart[0]);
                    site[0] = BuilderSites.start(level, id, heart[0].offset(5, 0, 0), Rotation.NONE, Mirror.NONE,
                            heart[0], null);
                    chunks.forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), false));
                })
                .thenWaitUntil(() -> helper.assertTrue(site[0].status() == BuilderSite.Status.NOT_LOADED,
                        "The chunks of the site must unload: " + site[0].status()))
                .thenWaitUntil(() -> helper.assertTrue(site[0].pendingSteps() >= PENDING_STEPS,
                        "The site must count the work of the builders: " + site[0].pendingSteps()))
                .thenExecute(() -> chunks.forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), true)))
                .thenWaitUntil(() -> helper.assertTrue(BuilderSites.all(level).stream().noneMatch(found ->
                        found == site[0]), "The site must end with no builders: " + site[0].phase() + " "
                        + site[0].status() + " " + site[0].appliedSteps() + "/" + site[0].totalSteps()))
                .thenExecute(() -> {
                    BlockPos origin = heart[0].offset(5, 0, 0);
                    BoundingBox box = BoundingBox.fromCorners(origin, origin.offset(to.subtract(from)));
                    List<BlockPos> missing = new ArrayList<>();
                    BlockPos.betweenClosedStream(box).filter(pos -> !level.getBlockState(pos).is(Blocks.OAK_PLANKS))
                            .forEach(pos -> missing.add(pos.immutable()));
                    List<BlockPos> leftovers = leftovers(level, box);
                    BlockPos.betweenClosedStream(box).forEach(pos -> level.setBlock(pos,
                            Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL));
                    level.setBlock(heart[0], Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                    chunks.forEach(chunk -> level.setChunkForced(chunk.x(), chunk.z(), false));
                    helper.assertTrue(missing.isEmpty(), "Blocks of the wall not in place: " + missing);
                    helper.assertTrue(leftovers.isEmpty(), "Fences or scaffolding after the end: " + leftovers);
                    helper.assertTrue(largest[0] > 0 && largest[0] <= CATCH_UP_STEPS,
                            "The site must apply " + CATCH_UP_STEPS + " steps at most in each tick: " + largest[0]);
                })
                .thenSucceed();
    }

    /**
     * The builders build a pillar that is higher than their reach: they put a scaffolding column, climb it, and
     * remove it at the end. The scaffolding uses no materials and gives no items: the stock has no items at the end.
     */
    @GameTest(template = "arena_large", timeoutTicks = 3000, batch = "builder_site_pillar", skyAccess = true)
    public static void buildersClimbTheScaffolding(GameTestHelper helper) {
        EconomyVillage village = economyVillage(helper);
        List<Villager> builders = village.builders();
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(16, 1, 16);
        BlockPos to = new BlockPos(16, 6, 16);
        Identifier id = template(helper, "builder_pillar", from, to, Blocks.OAK_PLANKS);
        BlockPos origin = helper.absolutePos(from);
        village.stock().set(PLANKS, PILLAR_BLOCKS);
        BoundingBox box = BoundingBox.fromCorners(origin, helper.absolutePos(to));
        List<Boolean> climbed = new ArrayList<>();

        BuilderSite site = BuilderSites.start(level, id, origin, Rotation.NONE, Mirror.NONE,
                helper.absolutePos(HEART), null);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    if (builders.stream().anyMatch(builder -> builder.getY() >= origin.getY() + 2.0)) {
                        climbed.add(true);
                    }
                    helper.assertTrue(ended(helper, origin), "The site must end: " + site.phase() + " "
                            + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps());
                })
                .thenExecute(() -> {
                    List<BlockPos> missing = missing(helper, from, to, Blocks.OAK_PLANKS);
                    List<BlockPos> leftovers = leftovers(level, box);
                    boolean alive = builders.stream().allMatch(Entity::isAlive);
                    boolean grounded = builders.stream().allMatch(builder -> builder.getY() < origin.getY() + 1.0);
                    Map<String, Integer> stock = Map.copyOf(village.stock().asMap());
                    cleanUp(helper, builders, from, to);
                    helper.assertTrue(missing.isEmpty(), "Blocks of the pillar not in place: " + missing);
                    helper.assertTrue(leftovers.isEmpty(), "Fences or scaffolding after the end: " + leftovers);
                    helper.assertTrue(!climbed.isEmpty(), "A builder must climb the scaffolding");
                    helper.assertTrue(alive && grounded, "The builders must be alive and on the ground");
                    helper.assertTrue(stock.isEmpty(), "The scaffolding must give no items: " + stock);
                })
                .thenSucceed();
    }

    /**
     * A builder that goes directly to the top of a scaffolding column stays on the top. This is also true when the
     * builder jumps at that time.
     *
     * <p>The block of the site is 7 blocks above the floor. A glass ring is around the block, at 2 blocks from it. The
     * ring is 2 blocks high, and the builders cannot go over it. The plan puts a scaffolding column of 3 blocks on the
     * ring. The top of the column is 5 blocks above the floor. The builder cannot walk to the bottom of the column.
     * Thus it goes directly to the top of the column.
     *
     * <p>A builder that has no path often jumps. In the last ticks before the direct move, the test makes the builder
     * jump. The jump goes out from the block, on the axes where the column is on the ring. The test records each loss
     * of health with the data of the builder (see {@link #recordHurts}).
     */
    @GameTest(template = "arena_large", timeoutTicks = 2400, batch = "builder_site_direct", skyAccess = true)
    public static void builderThatGoesDirectlyStaysOnTheColumn(GameTestHelper helper) {
        List<Villager> builders = village(helper, ARENA, 1);
        Villager builder = builders.get(0);
        ServerLevel level = helper.getLevel();
        BlockPos block = new BlockPos(16, 7, 16);
        Identifier id = template(helper, "builder_direct", block, block, Blocks.OAK_PLANKS);
        for (BlockPos pos : BlockPos.betweenClosed(block.getX() - RING, 1, block.getZ() - RING, block.getX() + RING,
                2, block.getZ() + RING)) {
            if (Math.max(Math.abs(pos.getX() - block.getX()), Math.abs(pos.getZ() - block.getZ())) == RING) {
                helper.setBlock(pos, Blocks.GLASS);
            }
        }
        BlockPos origin = helper.absolutePos(block);
        BoundingBox box = BoundingBox.fromCorners(origin, origin);
        BuilderSite site = BuilderSites.start(level, id, origin, Rotation.NONE, Mirror.NONE, helper.absolutePos(HEART),
                null);
        List<String> hurts = new ArrayList<>();
        recordHurts(helper, site, builders, hurts);
        double[] highest = {0.0};
        // The tick of the last jump, and the first tick on the top of the column.
        long[] lastJump = {-1L};
        long[] arrival = {-1L};
        int floorY = helper.absolutePos(BlockPos.ZERO).getY();
        helper.onEachTick(() -> {
            double feet = builder.getY() - floorY;
            highest[0] = Math.max(highest[0], feet);
            if (arrival[0] < 0 && feet >= block.getY() - 2) {
                arrival[0] = level.getGameTime();
            }
            Optional<Long> since = builder.getBrain().getMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
            boolean stuck = since.isPresent() && level.getGameTime() - since.get() >= JUMP_BEFORE_DIRECT;
            Optional<BlockPos> column = columnOnRing(helper, block);
            if (arrival[0] < 0 && stuck && column.isPresent()) {
                // The jump goes out from the block, on the axes where the column is on the ring.
                int outX = Integer.signum(column.get().getX() - block.getX());
                int outZ = Integer.signum(column.get().getZ() - block.getZ());
                boolean onX = Math.abs(column.get().getX() - block.getX()) == RING;
                boolean onZ = Math.abs(column.get().getZ() - block.getZ()) == RING;
                builder.setDeltaMovement(onX ? outX * JUMP_SPEED : 0.0, JUMP_UP, onZ ? outZ * JUMP_SPEED : 0.0);
                lastJump[0] = level.getGameTime();
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin), "The site must end: " + site.phase()
                        + " " + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps()))
                .thenExecute(() -> {
                    List<BlockPos> missing = missing(helper, block, block, Blocks.OAK_PLANKS);
                    List<BlockPos> leftovers = leftovers(level, box);
                    boolean alive = builder.isAlive();
                    float health = builder.getHealth();
                    boolean healthy = health >= builder.getMaxHealth();
                    cleanUp(helper, builders, block, block);
                    for (BlockPos pos : BlockPos.betweenClosed(block.getX() - RING, 1, block.getZ() - RING,
                            block.getX() + RING, 2, block.getZ() + RING)) {
                        helper.setBlock(pos, Blocks.AIR);
                    }
                    helper.assertTrue(missing.isEmpty(), "The block of the site must be in place: " + missing);
                    helper.assertTrue(leftovers.isEmpty(), "Fences or scaffolding after the end: " + leftovers);
                    helper.assertTrue(highest[0] >= block.getY() - 1, "The builder must go to the top of the column: "
                            + highest[0]);
                    helper.assertTrue(lastJump[0] >= 0 && arrival[0] >= 0
                            && arrival[0] - lastJump[0] <= JUMP_TO_MOVE_TICKS, "The builder must jump just before it"
                            + " goes directly to the column: last jump at " + lastJump[0] + ", arrival at "
                            + arrival[0]);
                    helper.assertTrue(alive, "The builder must stay alive, damage: " + hurts);
                    helper.assertTrue(healthy, "The builder must not fall: its health is " + health + ", damage: "
                            + hurts);
                })
                .thenSucceed();
    }

    /**
     * A builder that goes directly into a closed place for a step goes back out when it leaves the site (issue
     * #1501). In a capital, the position of a step was at the bottom of a deep hollow with a pond. The builder went
     * there directly, stayed in the hollow after the work, and lost its bed at night.
     *
     * <p>The block of the site is on the floor, in the middle of a closed ring of glass {@value #PIT_RING} blocks from
     * it. The ring is 3 blocks high: no builder walks or jumps over it, and no position out of the ring has the block
     * in its reach. Thus the builder goes directly to a position in the ring. After the end of the site, the builder
     * must be out of the ring again, alive and on the floor.
     */
    @GameTest(template = "arena_large", timeoutTicks = 1200, batch = "builder_site_pit", skyAccess = true)
    public static void builderThatGoesDirectlyIntoAClosedPlaceGoesBackOut(GameTestHelper helper) {
        List<Villager> builders = village(helper, ARENA, 1);
        Villager builder = builders.get(0);
        ServerLevel level = helper.getLevel();
        BlockPos block = new BlockPos(16, 1, 16);
        Identifier id = template(helper, "builder_pit", block, block, Blocks.OAK_PLANKS);
        List<BlockPos> ring = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(block.getX() - PIT_RING, 1, block.getZ() - PIT_RING,
                block.getX() + PIT_RING, PIT_RING_HEIGHT, block.getZ() + PIT_RING)) {
            if (Math.max(Math.abs(pos.getX() - block.getX()), Math.abs(pos.getZ() - block.getZ())) == PIT_RING) {
                helper.setBlock(pos, Blocks.GLASS);
                ring.add(pos.immutable());
            }
        }
        BlockPos origin = helper.absolutePos(block);
        BuilderSite site = BuilderSites.start(level, id, origin, Rotation.NONE, Mirror.NONE, helper.absolutePos(HEART),
                null);
        boolean[] inRing = {false};
        helper.onEachTick(() -> {
            if (isInRing(helper, builder, block)) {
                inRing[0] = true;
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin), "The site must end: " + site.phase()
                        + " " + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps()))
                .thenExecute(() -> {
                    boolean out = !isInRing(helper, builder, block);
                    String where = builder.blockPosition().subtract(helper.absolutePos(BlockPos.ZERO)).toShortString();
                    boolean alive = builder.isAlive();
                    List<BlockPos> missing = missing(helper, block, block, Blocks.OAK_PLANKS);
                    cleanUp(helper, builders, block, block);
                    ring.forEach(pos -> helper.setBlock(pos, Blocks.AIR));
                    helper.assertTrue(missing.isEmpty(), "The block of the site must be in place: " + missing);
                    helper.assertTrue(inRing[0], "The builder must go directly into the ring: the test needs this");
                    helper.assertTrue(alive, "The builder must stay alive");
                    helper.assertTrue(out, "The builder must go back out of the ring when it leaves the site: it is"
                            + " at " + where);
                })
                .thenSucceed();
    }

    /**
     * A builder on a position of the work zone stays a builder of the site when the position is out of the area of the
     * village, for example on the outer side of the wall of the village (issue #1522).
     *
     * <p>The layout is the layout of {@link #builderThatGoesDirectlyIntoAClosedPlaceGoesBackOut}, with the smallest
     * village radius. Thus the ring of glass is out of the area of the village, and the heart is in it. The builder
     * must go into the ring directly only once, and the site must end. A builder that leaves the site in the ring goes
     * back directly to its place near the heart, then into the ring again.
     */
    @GameTest(template = "arena_large", timeoutTicks = 1200, batch = "builder_site_out_of_area", skyAccess = true)
    public static void builderOnAPositionOutOfTheVillageAreaStaysOnTheSite(GameTestHelper helper) {
        List<Villager> builders = village(helper, ARENA, 1);
        TestSupport.setConfigForTest(helper, WorldConfig.VILLAGE_RADIUS, OUT_OF_AREA_RADIUS);
        Villager builder = builders.get(0);
        ServerLevel level = helper.getLevel();
        BlockPos block = new BlockPos(16, 1, 16);
        Identifier id = template(helper, "builder_out_of_area", block, block, Blocks.OAK_PLANKS);
        List<BlockPos> ring = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(block.getX() - PIT_RING, 1, block.getZ() - PIT_RING,
                block.getX() + PIT_RING, PIT_RING_HEIGHT, block.getZ() + PIT_RING)) {
            if (Math.max(Math.abs(pos.getX() - block.getX()), Math.abs(pos.getZ() - block.getZ())) == PIT_RING) {
                helper.setBlock(pos, Blocks.GLASS);
                ring.add(pos.immutable());
            }
        }
        BlockPos heart = helper.absolutePos(HEART);
        AABB area = VillageHearts.area(level, heart);
        BlockPos inner = helper.absolutePos(block.offset(-PIT_RING + 1, 0, -PIT_RING + 1));
        helper.assertFalse(area.intersects(new AABB(inner)), "The ring must be out of the area of the village: the test"
                + " needs this. Area " + area + ", ring " + inner.toShortString());
        BlockPos origin = helper.absolutePos(block);
        BuilderSite site = BuilderSites.start(level, id, origin, Rotation.NONE, Mirror.NONE, heart, null);
        int[] entries = {0};
        boolean[] inRing = {false};
        helper.onEachTick(() -> {
            boolean now = isInRing(helper, builder, block);
            if (now && !inRing[0]) {
                entries[0]++;
            }
            inRing[0] = now;
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin), "The site must end: " + site.phase()
                        + " " + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps()
                        + ", moves into the ring " + entries[0]))
                .thenExecute(() -> {
                    List<BlockPos> missing = missing(helper, block, block, Blocks.OAK_PLANKS);
                    cleanUp(helper, builders, block, block);
                    ring.forEach(pos -> helper.setBlock(pos, Blocks.AIR));
                    helper.assertTrue(missing.isEmpty(), "The block of the site must be in place: " + missing);
                    helper.assertTrue(entries[0] >= 1, "The builder must go directly into the ring: the test needs"
                            + " this");
                    helper.assertTrue(entries[0] == 1, "The builder must go into the ring only once: it went into"
                            + " the ring " + entries[0] + " times");
                })
                .thenSucceed();
    }

    /** True if a builder is in the ring of glass of the test of a closed place. */
    private static boolean isInRing(GameTestHelper helper, Villager builder, BlockPos block) {
        BlockPos pos = builder.blockPosition().subtract(helper.absolutePos(BlockPos.ZERO));
        return Math.max(Math.abs(pos.getX() - block.getX()), Math.abs(pos.getZ() - block.getZ())) < PIT_RING;
    }

    /**
     * The top block of the scaffolding column on the glass ring of the test of a direct move, or empty before the plan
     * puts the column.
     */
    private static Optional<BlockPos> columnOnRing(GameTestHelper helper, BlockPos block) {
        for (BlockPos pos : BlockPos.betweenClosed(block.getX() - RING, block.getY() - 2, block.getZ() - RING,
                block.getX() + RING, block.getY() - 2, block.getZ() + RING)) {
            if (helper.getBlockState(pos).is(Blocks.SCAFFOLDING)) {
                return Optional.of(pos.immutable());
            }
        }
        return Optional.empty();
    }

    /**
     * A builder stands on a block of the target that is in the level before the site, when the plan selects it. The
     * plan does not place this block, thus the block is not the top of a new wall (see {@link BuilderSite}).
     *
     * <p>A stone pillar of 2 blocks is in the level and in the template. A cobblestone block next to the pillar is a
     * step from the ground to the top of the pillar. The block of the site is 3 blocks above the pillar, next to it.
     * The plan selects the top of the pillar as the position to stand: no other floor has the block in its reach
     * zone.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2400, batch = "builder_site_level_floor", skyAccess = true)
    public static void builderStandsOnATargetBlockOfTheLevel(GameTestHelper helper) {
        List<Villager> builders = village(helper, ARENA, 1);
        ServerLevel level = helper.getLevel();
        BlockPos pillar = new BlockPos(16, 1, 16);
        BlockPos block = pillar.offset(1, 4, 0);
        BlockPos step = pillar.west();
        BlockPos stand = pillar.above(2);
        helper.setBlock(pillar, Blocks.STONE);
        helper.setBlock(pillar.above(), Blocks.STONE);
        helper.setBlock(block, Blocks.OAK_PLANKS);
        BlockPos min = helper.absolutePos(pillar);
        Identifier id = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "test/builder_level_floor");
        StructureTemplate template = level.getStructureManager().getOrCreate(id);
        template.fillFromWorld(level, min, block.subtract(pillar).offset(1, 1, 1), false, List.of());
        helper.setBlock(block, Blocks.AIR);
        helper.setBlock(step, Blocks.COBBLESTONE);
        BuilderSite site = BuilderSites.start(level, id, min, Rotation.NONE, Mirror.NONE, helper.absolutePos(HEART),
                null);
        String planned = "stand " + helper.absolutePos(stand);
        boolean[] onPillar = {false};
        helper.onEachTick(() -> {
            if (site.phase() == BuilderSite.Phase.BUILD && site.describeBuilder(builders.get(0).getUUID())
                    .contains(planned)) {
                onPillar[0] = true;
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, min), "The site must end: " + site.phase()
                        + " " + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps()))
                .thenExecute(() -> {
                    List<BlockPos> missing = missing(helper, block, block, Blocks.OAK_PLANKS);
                    cleanUp(helper, builders, pillar, block);
                    helper.setBlock(step, Blocks.AIR);
                    helper.assertTrue(missing.isEmpty(), "The block of the site must be in place: " + missing);
                    helper.assertTrue(onPillar[0], "The builder must take the position of the plan on the pillar: "
                            + helper.absolutePos(stand));
                })
                .thenSucceed();
    }

    /**
     * A site keeps the blocks of its plan in its saved data: after a load, the top of a wall that the builders built
     * before the save is still the top of a new wall (see {@link BuilderSite#isWallTop}).
     *
     * <p>The builders build a wall of 4 × 2 blocks on the ground. When a block of the upper layer is in place, the
     * test saves the site and loads a copy of it. The block of the upper layer is on a block of the plan: it is the
     * top of a new wall for the site and for its copy.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2400, batch = "builder_site_saved_wall", skyAccess = true)
    public static void siteKeepsTheTopsOfItsWallsAfterALoad(GameTestHelper helper) {
        List<Villager> builders = village(helper);
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(14, 1, 16);
        BlockPos to = new BlockPos(17, 2, 16);
        Identifier id = template(helper, "builder_saved_wall", from, to, Blocks.OAK_PLANKS);
        BlockPos origin = helper.absolutePos(from);
        BuilderSite site = BuilderSites.start(level, id, origin, Rotation.NONE, Mirror.NONE, helper.absolutePos(HEART),
                null);
        // The first block of the upper layer in place, the result for the site, and the result for its copy.
        BlockPos[] top = {null};
        boolean[] results = new boolean[2];
        helper.onEachTick(() -> {
            if (top[0] != null || site.phase() != BuilderSite.Phase.BUILD) {
                return;
            }
            for (BlockPos pos : BlockPos.betweenClosed(from.atY(to.getY()), to)) {
                BlockPos block = helper.absolutePos(pos);
                if (level.getBlockState(block).is(Blocks.OAK_PLANKS)) {
                    top[0] = block.immutable();
                    results[0] = site.isWallTop(level, top[0]);
                    results[1] = BuilderSite.load(site.save()).map(copy -> copy.isWallTop(level, top[0]))
                            .orElse(false);
                    return;
                }
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin), "The site must end: " + site.phase()
                        + " " + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps()))
                .thenExecute(() -> {
                    List<BlockPos> missing = missing(helper, from, to, Blocks.OAK_PLANKS);
                    cleanUp(helper, builders, from, to);
                    helper.assertTrue(missing.isEmpty(), "The wall must be in place: " + missing);
                    helper.assertTrue(top[0] != null, "A block of the upper layer must go in place during the build");
                    helper.assertTrue(results[0], "The block at " + top[0] + " must be the top of a new wall");
                    helper.assertTrue(results[1], "After a load, the block at " + top[0]
                            + " must stay the top of a new wall");
                })
                .thenSucceed();
    }

    /**
     * The plan selects a position to stand with a way through a door before a position with a way over the top of a
     * new wall (see {@link #twoRoomsPlan}). The block above the wall between the rooms has a position to stand in each
     * room at the same distance. The builder stands in the east room, with the way through its door.
     */
    @GameTest(template = "arena_large", timeoutTicks = 20, batch = "builder_plan_ways")
    public static void planUsesTheWayThroughTheDoor(GameTestHelper helper) {
        Plan plan = twoRoomsPlan(helper, "builder_plan_door", true);
        helper.assertTrue(plan.warnings().isEmpty(), "The plan must have no warnings: " + plan.warnings());
        BlockPos east = helper.absolutePos(ROOMS.offset(5, 0, 2));
        Optional<BlockPos> stand = twoRoomsStand(helper, plan);
        helper.assertTrue(stand.equals(Optional.of(east)), "The builder must stand in the room with the door at "
                + east + ": " + stand);
        helper.succeed();
    }

    /**
     * With no clear way, the plan keeps a position to stand with a way over the top of a new wall (see
     * {@link #twoRoomsPlan}). The two rooms have no door: only the west room has a way, over its wall. The plan adds
     * no scaffolding and has no warning.
     */
    @GameTest(template = "arena_large", timeoutTicks = 20, batch = "builder_plan_ways")
    public static void planKeepsAWayOverAWall(GameTestHelper helper) {
        Plan plan = twoRoomsPlan(helper, "builder_plan_wall", false);
        helper.assertTrue(plan.warnings().isEmpty(), "The plan must have no warnings: " + plan.warnings());
        BlockPos west = helper.absolutePos(ROOMS.offset(3, 0, 2));
        Optional<BlockPos> stand = twoRoomsStand(helper, plan);
        helper.assertTrue(stand.equals(Optional.of(west)), "The builder must stand in the west room at " + west + ": "
                + stand);
        helper.assertTrue(plan.steps().stream().noneMatch(step -> step.type() == StepType.PLACE_SCAFFOLDING),
                "The plan must add no scaffolding");
        helper.succeed();
    }

    /**
     * The plan of two rooms with walls of 2 blocks, from a template. The rooms are side by side, with a wall between
     * them. The west room has no door: a cobblestone step of the level, out of the template, gives a way over its west
     * wall. The east room has an oak door in its east wall, or a wall with no door. An oak planks block is above the
     * wall between the rooms. The plan starts on the floor of the arena.
     */
    private static Plan twoRoomsPlan(GameTestHelper helper, String name, boolean door) {
        TestSupport.buildFloor(helper, ARENA);
        ServerLevel level = helper.getLevel();
        BlockPos to = ROOMS.offset(8, 2, 4);
        for (BlockPos pos : BlockPos.betweenClosed(ROOMS, ROOMS.offset(8, 1, 4))) {
            int x = pos.getX() - ROOMS.getX();
            int z = pos.getZ() - ROOMS.getZ();
            if (x == 0 || x == 4 || x == 8 || z == 0 || z == 4) {
                helper.setBlock(pos, Blocks.STONE);
            }
        }
        if (door) {
            BlockState lower = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.WEST)
                    .setValue(DoorBlock.OPEN, false);
            BlockPos gap = ROOMS.offset(8, 0, 2);
            helper.setBlock(gap, lower.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
            helper.setBlock(gap.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        }
        helper.setBlock(ROOMS.offset(4, 2, 2), Blocks.OAK_PLANKS);
        Identifier id = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "test/" + name);
        StructureTemplate template = level.getStructureManager().getOrCreate(id);
        BlockPos origin = helper.absolutePos(ROOMS);
        template.fillFromWorld(level, origin, to.subtract(ROOMS).offset(1, 1, 1), false, List.of());
        // The upper part of the door first: else the lower part drops an item.
        for (int y = to.getY(); y >= ROOMS.getY(); y--) {
            for (BlockPos pos : BlockPos.betweenClosed(ROOMS.atY(y), to.atY(y))) {
                helper.setBlock(pos, Blocks.AIR);
            }
        }
        BlockPos step = ROOMS.offset(-1, 0, 2);
        helper.setBlock(step, Blocks.COBBLESTONE);
        try {
            return ConstructionPlanner.plan(ConstructionTargets.fromTemplate(level, template, origin,
                    new StructurePlaceSettings()), ConstructionTargets.view(level), Reach.DEFAULT);
        } finally {
            helper.setBlock(step, Blocks.AIR);
        }
    }

    /** The position to stand of the plan of {@link #twoRoomsPlan} for the oak planks block above the rooms. */
    private static Optional<BlockPos> twoRoomsStand(GameTestHelper helper, Plan plan) {
        BuildPos block = BlockKinds.toBuildPos(helper.absolutePos(ROOMS.offset(4, 2, 2)));
        return plan.steps().stream().filter(step -> step.type() == StepType.PLACE && step.pos().equals(block))
                .findFirst().flatMap(Step::stand).map(BlockKinds::toBlockPos);
    }

    /**
     * After a load in the middle of a build, the new plan of the site does not put a builder on the top of a wall that
     * the builders built before the save (see {@link BuilderSite#plan}).
     *
     * <p>The template is a wall of 5 × 2 blocks on the ground and an oak planks block above the wall, at the side of
     * it. A cobblestone step of the level, out of the template, at the end of the wall gives a way on the top of the
     * wall. The builder on the ground does not reach the planks block. When the wall is in place and the planks block
     * is not, the test saves the site, loads a copy of it and gets the plan of the copy. The planks block of this plan
     * has a position to stand that is not on the wall.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2400, batch = "builder_site_saved_plan", skyAccess = true)
    public static void planAfterALoadKeepsTheBuildersOffTheWalls(GameTestHelper helper) {
        List<Villager> builders = village(helper, ARENA, 1);
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(14, 1, 16);
        BlockPos wallTo = new BlockPos(18, 2, 16);
        BlockPos block = new BlockPos(16, 4, 17);
        BlockPos to = new BlockPos(18, 4, 17);
        for (BlockPos pos : BlockPos.betweenClosed(from, wallTo)) {
            helper.setBlock(pos, Blocks.STONE);
        }
        helper.setBlock(block, Blocks.OAK_PLANKS);
        Identifier id = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "test/builder_saved_plan");
        StructureTemplate template = level.getStructureManager().getOrCreate(id);
        BlockPos origin = helper.absolutePos(from);
        template.fillFromWorld(level, origin, to.subtract(from).offset(1, 1, 1), false, List.of());
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            helper.setBlock(pos, Blocks.AIR);
        }
        BlockPos step = from.west();
        helper.setBlock(step, Blocks.COBBLESTONE);
        BuilderSite site = BuilderSites.start(level, id, origin, Rotation.NONE, Mirror.NONE, helper.absolutePos(HEART),
                null);
        Set<BlockPos> wall = new HashSet<>();
        BlockPos.betweenClosed(from, wallTo).forEach(pos -> wall.add(helper.absolutePos(pos)));
        BuildPos planks = BlockKinds.toBuildPos(helper.absolutePos(block));
        // The plan of the copy, once.
        List<Plan> plans = new ArrayList<>();
        helper.onEachTick(() -> {
            if (!plans.isEmpty() || site.phase() != BuilderSite.Phase.BUILD
                    || !wall.stream().allMatch(pos -> level.getBlockState(pos).is(Blocks.STONE))
                    || !level.getBlockState(helper.absolutePos(block)).isAir()) {
                return;
            }
            BuilderSite.load(site.save()).flatMap(copy -> copy.plan(level)).ifPresent(plans::add);
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin), "The site must end: " + site.phase()
                        + " " + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps()))
                .thenExecute(() -> {
                    List<BlockPos> missing = missing(helper, block, block, Blocks.OAK_PLANKS);
                    cleanUp(helper, builders, from, to);
                    helper.setBlock(step, Blocks.AIR);
                    helper.assertTrue(missing.isEmpty(), "The planks block must be in place: " + missing);
                    helper.assertTrue(plans.size() == 1, "The test must get the plan of the copy");
                    Plan plan = plans.get(0);
                    helper.assertTrue(plan.warnings().isEmpty(), "The plan must have no warnings: " + plan.warnings());
                    Optional<BlockPos> stand = plan.steps().stream()
                            .filter(next -> next.type() == StepType.PLACE && next.pos().equals(planks)).findFirst()
                            .flatMap(Step::stand).map(BlockKinds::toBlockPos);
                    helper.assertTrue(stand.isPresent(), "The planks block must have a position to stand");
                    helper.assertFalse(wall.contains(stand.get().below()), "After a load, the builder must not stand"
                            + " on the top of the wall at " + stand.get().below());
                })
                .thenSucceed();
    }

    /**
     * The navigation of a builder goes around the scaffolding: the path to a position behind a row of columns does not
     * go through the columns. The path goes into the bottom of the column that the builder climbs. At the end, the
     * villager gets its own navigation back.
     */
    @GameTest(template = "arena", timeoutTicks = 40, batch = "builder_navigation")
    public static void builderNavigationGoesAroundTheScaffolding(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        // A row of scaffolding columns of 2 blocks, from x = 0 to x = 11: the way goes around it, at x = 12 or more.
        for (int x = 0; x <= 11; x++) {
            helper.setBlock(new BlockPos(x, 1, 7), Blocks.SCAFFOLDING);
            helper.setBlock(new BlockPos(x, 2, 7), Blocks.SCAFFOLDING);
        }
        Villager villager = helper.spawn(EntityType.VILLAGER, new BlockPos(4, 1, 4));
        PathNavigation own = villager.getNavigation();
        BlockPos behind = helper.absolutePos(new BlockPos(4, 1, 10));
        BlockPos base = helper.absolutePos(new BlockPos(4, 1, 7));
        helper.startSequence()
                // The villager lands on the floor: a villager in the air has no path.
                .thenIdle(5)
                .thenExecute(() -> {
                    BuilderNavigation.equip(villager);
                    Path around = villager.getNavigation().createPath(behind, 0);
                    helper.assertTrue(around != null && around.canReach(), "The builder must have a path to " + behind);
                    for (int i = 0; i < around.getNodeCount(); i++) {
                        BlockPos node = around.getNodePos(i);
                        helper.assertFalse(helper.getLevel().getBlockState(node).is(Blocks.SCAFFOLDING),
                                "The path of the builder goes through the scaffolding at " + node);
                    }
                    BuilderNavigation.climb(villager, base);
                    Path climb = villager.getNavigation().createPath(base, 0);
                    helper.assertTrue(climb != null && climb.canReach() && base.equals(climb.getTarget()),
                            "The builder must walk into the bottom of the column that it climbs");
                    BuilderNavigation.restore(villager);
                    helper.assertTrue(villager.getNavigation() == own, "The villager must get its own navigation back");
                    villager.discard();
                })
                .thenSucceed();
    }

    /**
     * The builders build the cottage of the villages: the walls, the roof, the door and the windows, with scaffolding
     * for the high blocks. The blocks of the level are the blocks of the template at the end. No builder falls: a
     * scaffolding block goes only when no builder is on its column. No builder stands on the top block of a wall: the
     * test records the position of each builder at each tick (see {@link #recordWallSteps}).
     */
    @GameTest(template = "arena_huge", timeoutTicks = 24000, batch = "builder_site_cottage", skyAccess = true)
    public static void buildersBuildTheCottage(GameTestHelper helper) {
        List<Villager> builders = village(helper, HUGE, COTTAGE_BUILDERS);
        ServerLevel level = helper.getLevel();
        StructureTemplate template = level.getStructureManager().get(COTTAGE).orElseThrow();
        BlockPos from = new BlockPos(24, 1, 24);
        BlockPos origin = helper.absolutePos(from);
        StructurePlaceSettings settings = new StructurePlaceSettings();
        BoundingBox box = template.getBoundingBox(settings, origin);
        Target expected = ConstructionTargets.fromTemplate(level, template, origin, settings);
        BlockPos to = from.offset(box.getXSpan() - 1, box.getYSpan() - 1, box.getZSpan() - 1);

        // The construction is longer than a day: the test stops the cycle of the day, else the builders stop at night.
        TestSupport.setGameRuleForTest(helper, GameRules.ADVANCE_TIME, false);

        BuilderSite site = BuilderSites.start(level, COTTAGE, origin, Rotation.NONE, Mirror.NONE,
                helper.absolutePos(HEART), null);
        List<String> hurts = new ArrayList<>();
        recordHurts(helper, site, builders, hurts);
        List<String> onWalls = new ArrayList<>();
        recordWallSteps(helper, site, builders, cottageWalls(helper, expected, box), onWalls);
        long start = level.getGameTime();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin), "The site must end: " + site.phase()
                        + " " + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps()))
                .thenExecute(() -> {
                    FolkholdWorld.LOGGER.debug("The builders build the cottage in {} ticks",
                            level.getGameTime() - start);
                    List<String> differences = differences(expected, ConstructionTargets.fromLevel(level,
                            new BlockPos(box.minX(), box.minY(), box.minZ()),
                            new BlockPos(box.maxX(), box.maxY(), box.maxZ())));
                    List<BlockPos> leftovers = leftovers(level, box);
                    boolean alive = builders.stream().allMatch(Entity::isAlive);
                    List<Float> health = builders.stream().map(Villager::getHealth).toList();
                    boolean healthy = builders.stream()
                            .allMatch(builder -> builder.getHealth() >= builder.getMaxHealth());
                    cleanUp(helper, builders, from, to);
                    helper.assertTrue(differences.isEmpty(), "Blocks different from the template: " + differences);
                    helper.assertTrue(leftovers.isEmpty(), "Fences or scaffolding after the end: " + leftovers);
                    helper.assertTrue(alive, "The builders must stay alive, damage: " + hurts);
                    helper.assertTrue(healthy, "The builders must not fall: their health is " + health
                            + ", damage: " + hurts);
                    helper.assertTrue(onWalls.isEmpty(), "The builders must not stand on the top of a wall: "
                            + onWalls);
                })
                .thenSucceed();
    }

    /**
     * The positions of the blocks of the walls of the cottage: the sides of the body of the house (the template
     * without the porch, at the north side), from the layer {@value #COTTAGE_WALL_BOTTOM} to the layer
     * {@value #COTTAGE_WALL_TOP}. Each of these positions has a block in the template.
     */
    private static Set<BlockPos> cottageWalls(GameTestHelper helper, Target expected, BoundingBox box) {
        Set<BlockPos> walls = new HashSet<>();
        int north = box.minZ() + 1;
        for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY() + COTTAGE_WALL_BOTTOM, north, box.maxX(),
                box.minY() + COTTAGE_WALL_TOP, box.maxZ())) {
            if (pos.getX() == box.minX() || pos.getX() == box.maxX() || pos.getZ() == north
                    || pos.getZ() == box.maxZ()) {
                BuildBlock block = expected.at(new BuildPos(pos.getX(), pos.getY(), pos.getZ()));
                helper.assertTrue(block.kind() != BlockKind.AIR, "The wall of the cottage must have a block at " + pos);
                walls.add(pos.immutable());
            }
        }
        return walls;
    }

    /**
     * Records each tick where a builder stands on the top block of a wall: the block that holds the builder (see
     * {@link Entity#getOnPos}) is a block of a wall in the level, and the position above it has no collision. The
     * failure message of the test shows the first {@value #MAX_WALL_RECORDS} records, and the number of the other
     * records.
     */
    private static void recordWallSteps(GameTestHelper helper, BuilderSite site, List<Villager> builders,
            Set<BlockPos> walls, List<String> records) {
        int[] more = {0};
        helper.onEachTick(() -> {
            ServerLevel level = helper.getLevel();
            for (Villager builder : builders) {
                BlockPos on = builder.getOnPos();
                BlockPos above = on.above();
                boolean onWall = walls.contains(on) && !level.getBlockState(on).isAir()
                        && level.getBlockState(above).getCollisionShape(level, above).isEmpty();
                if (!onWall) {
                    continue;
                }
                if (records.size() < MAX_WALL_RECORDS) {
                    records.add(String.format(Locale.ROOT, "{builder %d, tick %d, position %s, %s}", builder.getId(),
                            helper.getTick(), helper.relativeVec(builder.position()),
                            site.describeBuilder(builder.getUUID())));
                } else {
                    more[0]++;
                    String note = "{" + more[0] + " other ticks on a wall}";
                    if (more[0] == 1) {
                        records.add(note);
                    } else {
                        records.set(records.size() - 1, note);
                    }
                }
            }
        });
    }

    /**
     * Records each loss of health of the builders: the damage source and the type of the entity that caused it, the
     * position relative to the test, the block below, the fall distance of the tick before, and the work of the
     * builder on the site. The failure message of the test shows these records: the first
     * {@value #MAX_HURT_RECORDS} records, and the number of the other losses of health.
     */
    private static void recordHurts(GameTestHelper helper, BuilderSite site, List<Villager> builders,
            List<String> hurts) {
        Map<Villager, Float> health = new HashMap<>();
        Map<Villager, Float> falls = new HashMap<>();
        int[] more = {0};
        helper.onEachTick(() -> {
            ServerLevel level = helper.getLevel();
            for (Villager builder : builders) {
                float before = health.getOrDefault(builder, builder.getMaxHealth());
                if (builder.getHealth() < before) {
                    if (hurts.size() < MAX_HURT_RECORDS) {
                        DamageSource source = builder.getLastDamageSource();
                        Entity cause = source == null ? null : source.getEntity();
                        BlockPos below = builder.blockPosition().below();
                        hurts.add(String.format(Locale.ROOT, "{builder %d, health %.1f to %.1f, source %s%s, position"
                                + " %s, block below %s, fall %.2f, %s}", builder.getId(), before, builder.getHealth(),
                                source == null ? "none" : source.getMsgId(),
                                cause == null ? "" : " by " + EntityType.getKey(cause.getType()),
                                helper.relativeVec(builder.position()),
                                BuiltInRegistries.BLOCK.getKey(level.getBlockState(below).getBlock()),
                                falls.getOrDefault(builder, 0.0F), site.describeBuilder(builder.getUUID())));
                    } else {
                        more[0]++;
                        String note = "{" + more[0] + " other losses of health}";
                        if (more[0] == 1) {
                            hurts.add(note);
                        } else {
                            hurts.set(hurts.size() - 1, note);
                        }
                    }
                }
                health.put(builder, builder.getHealth());
                falls.put(builder, (float) builder.fallDistance);
            }
        });
    }

    /**
     * The positions of the target where the level has a different block. A connected block only needs the same
     * block: it takes its shape from its neighbors. The villagers open and close the doors on their way: the state
     * {@code open} does not count.
     */
    private static List<String> differences(Target expected, Target actual) {
        List<String> differences = new ArrayList<>();
        for (Map.Entry<BuildPos, BuildBlock> entry : expected.blocks().entrySet()) {
            BuildBlock found = actual.at(entry.getKey());
            boolean same = entry.getValue().kind() == BlockKind.CONNECTED
                    ? blockName(found.state()).equals(blockName(entry.getValue().state()))
                    : found.sameBlock(entry.getValue())
                            || closed(found.state()).equals(closed(entry.getValue().state()));
            if (!same) {
                differences.add(entry.getKey() + ": " + found.state() + " instead of " + entry.getValue().state());
            }
        }
        return differences;
    }

    /** A state as text, with a closed door. */
    private static String closed(String state) {
        return state.replace("open=true", "open=false");
    }

    /** The block of a state as text, with no properties. */
    private static String blockName(String state) {
        int properties = state.indexOf('[');
        return properties < 0 ? state : state.substring(0, properties);
    }

    /** The village with an economy of a test: its heart, its settlement with an empty stock, and its builders. */
    private record EconomyVillage(Settlement settlement, List<Villager> builders) {
        Stock stock() {
            return settlement.economy().stock();
        }
    }

    /** A village heart with its settlement and an empty stock, and the builders of the village. */
    private static EconomyVillage economyVillage(GameTestHelper helper) {
        List<Villager> builders = village(helper);
        MinecraftServer server = helper.getLevel().getServer();
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) helper.getLevel()
                .getBlockEntity(helper.absolutePos(HEART));
        heart.ensureSettlement();
        Settlement settlement = Settlements.of(server, heart).orElseThrow();
        Settlements.startEconomy(server, settlement);
        TestSupport.emptyStock(settlement);
        return new EconomyVillage(settlement, builders);
    }

    /**
     * The material of a block: a common block costs items of the economy, through the recipes. A rare block (no recipe
     * from the items of the economy) and a valuable block come as they are from the stock.
     */
    @GameTest(template = "empty", batch = "builder_materials")
    public static void materialsOfTheBlocks(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        helper.assertFalse(BuilderMaterials.areFree(), "The builders of the tests use the materials of the stock");

        BuilderMaterials.Material planks = BuilderMaterials.of(server, Items.OAK_PLANKS);
        BuilderMaterials.Material stairs = BuilderMaterials.of(server, Items.OAK_STAIRS);
        BuilderMaterials.Material stripped = BuilderMaterials.of(server, Items.STRIPPED_SPRUCE_LOG);
        BuilderMaterials.Material calcite = BuilderMaterials.of(server, Items.CALCITE);
        BuilderMaterials.Material gold = BuilderMaterials.of(server, Items.GOLD_BLOCK);

        helper.assertTrue(planks.kind() == BuilderMaterials.Kind.COMMON
                && planks.cost().equals(Map.of("minecraft:oak_planks", 1.0)), "Planks cost planks: " + planks);
        helper.assertTrue(stairs.kind() == BuilderMaterials.Kind.COMMON
                && Math.abs(stairs.cost().getOrDefault("minecraft:oak_planks", 0.0) - 1.5) < 1.0E-9,
                "6 planks make 4 stairs: " + stairs);
        helper.assertTrue(stripped.kind() == BuilderMaterials.Kind.COMMON
                && stripped.cost().equals(Map.of("minecraft:spruce_log", 1.0)), "An axe strips a log: " + stripped);
        helper.assertTrue(calcite.kind() == BuilderMaterials.Kind.RARE, "Calcite is rare: " + calcite);
        helper.assertTrue(gold.kind() == BuilderMaterials.Kind.RARE && gold.price() >= 9.0,
                "A gold block is valuable: " + gold);
        helper.assertTrue(BuilderMaterials.of(server, Items.AIR).kind() == BuilderMaterials.Kind.FREE,
                "A block with no item is free");
        helper.succeed();
    }

    /** The builders take the materials of the blocks from the stock of the village. */
    @GameTest(template = "arena_large", timeoutTicks = 2400, batch = "builder_materials_stock", skyAccess = true)
    public static void buildersTakeTheMaterialsFromTheStock(GameTestHelper helper) {
        EconomyVillage village = economyVillage(helper);
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(14, 1, 16);
        BlockPos to = new BlockPos(17, 2, 16);
        Identifier id = template(helper, "builder_wall_stock", from, to, Blocks.OAK_PLANKS);
        BlockPos origin = helper.absolutePos(from);
        village.stock().set(PLANKS, WALL_BLOCKS);

        BuilderSite site = BuilderSites.start(level, id, origin, Rotation.NONE, Mirror.NONE,
                helper.absolutePos(HEART), null);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin), "The site must end: " + site.phase()
                        + " " + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps()))
                .thenExecute(() -> {
                    List<BlockPos> missing = missing(helper, from, to, Blocks.OAK_PLANKS);
                    int left = village.stock().count(PLANKS);
                    cleanUp(helper, village.builders(), from, to);
                    helper.assertTrue(missing.isEmpty(), "Blocks of the wall not in place: " + missing);
                    helper.assertTrue(left == 0, "The builders must take the planks of the stock: " + left + " left");
                })
                .thenSucceed();
    }

    /**
     * The builders remove the blocks on the ground of a wall, and the village keeps them in its stock as items of the
     * economy, with the vanilla drops: stone gives cobblestone, a grass block gives dirt, a log gives its log. Oak
     * stairs give 1.5 oak planks: 1 plank goes into the stock at once, and the half plank stays with the site and is
     * lost at the end of the site.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2400, batch = "builder_materials_removed", skyAccess = true)
    public static void buildersKeepTheBlocksThatTheyRemove(GameTestHelper helper) {
        EconomyVillage village = economyVillage(helper);
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(14, 1, 16);
        BlockPos to = new BlockPos(18, 2, 16);
        // The template: a row of planks, with air above it.
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            helper.setBlock(pos, pos.getY() == from.getY() ? Blocks.OAK_PLANKS : Blocks.AIR);
        }
        Identifier id = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "test/builder_removed");
        level.getStructureManager().getOrCreate(id).fillFromWorld(level, helper.absolutePos(from),
                to.subtract(from).offset(1, 1, 1), false, List.of());
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            helper.setBlock(pos, Blocks.AIR);
        }
        // The obstacles: blocks where the template has air.
        List<Block> obstacles = List.of(Blocks.STONE, Blocks.STONE, Blocks.GRASS_BLOCK, Blocks.OAK_LOG,
                Blocks.OAK_STAIRS);
        for (int i = 0; i < obstacles.size(); i++) {
            helper.setBlock(new BlockPos(from.getX() + i, to.getY(), from.getZ()), obstacles.get(i));
        }
        BlockPos origin = helper.absolutePos(from);
        village.stock().set(PLANKS, obstacles.size());

        BuilderSite site = BuilderSites.start(level, id, origin, Rotation.NONE, Mirror.NONE,
                helper.absolutePos(HEART), null);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin), "The site must end: " + site.phase()
                        + " " + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps()))
                .thenExecute(() -> {
                    List<BlockPos> missing = missing(helper, from, new BlockPos(to.getX(), from.getY(), to.getZ()),
                            Blocks.OAK_PLANKS);
                    List<BlockPos> left = new ArrayList<>();
                    for (BlockPos pos : BlockPos.betweenClosed(from.above(), to)) {
                        if (!helper.getBlockState(pos).isAir()) {
                            left.add(pos.immutable());
                        }
                    }
                    Map<String, Integer> stock = Map.copyOf(village.stock().asMap());
                    cleanUp(helper, village.builders(), from, to);
                    helper.assertTrue(missing.isEmpty(), "Blocks of the wall not in place: " + missing);
                    helper.assertTrue(left.isEmpty(), "The builders must remove the obstacles: " + left);
                    // 5 planks + 1 plank from the stairs, less 5 planks for the row. The last half plank is lost.
                    Map<String, Integer> expected = Map.of("minecraft:cobblestone", 2, "minecraft:dirt", 1,
                            "minecraft:oak_log", 1, PLANKS, 1);
                    helper.assertTrue(stock.equals(expected), "The stock must keep the removed blocks: " + stock
                            + " instead of " + expected);
                })
                .thenSucceed();
    }

    /**
     * A template of blocks in a row along x from a position, with air above the row up to {@code height}. The method
     * puts the states in the level, saves the template, and makes the level empty again.
     */
    private static Identifier stateTemplate(GameTestHelper helper, String name, BlockPos from, int height,
            List<BlockState> states) {
        ServerLevel level = helper.getLevel();
        BlockPos to = from.offset(states.size() - 1, height, 0);
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            helper.setBlock(pos, Blocks.AIR);
        }
        for (int i = 0; i < states.size(); i++) {
            helper.setBlock(from.offset(i, 0, 0), states.get(i));
        }
        Identifier id = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "test/" + name);
        level.getStructureManager().getOrCreate(id).fillFromWorld(level, helper.absolutePos(from),
                to.subtract(from).offset(1, 1, 1), false, List.of());
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            helper.setBlock(pos, Blocks.AIR);
        }
        return id;
    }

    /** The sum of the costs of materials, in items of the economy. */
    private static Map<String, Double> costOf(List<BuilderMaterials.Material> materials) {
        Map<String, Double> cost = new TreeMap<>();
        materials.forEach(material -> material.cost().forEach((item, quantity) -> cost.merge(item, quantity,
                Double::sum)));
        return cost;
    }

    /** True if two quantities of items are equal. */
    private static boolean sameQuantities(Map<String, Double> first, Map<String, Double> second) {
        Set<String> items = new HashSet<>(first.keySet());
        items.addAll(second.keySet());
        return items.stream().allMatch(item -> Math.abs(first.getOrDefault(item, 0.0)
                - second.getOrDefault(item, 0.0)) < 1.0E-6);
    }

    /**
     * The items of a block state come from its loot table with no tool: a double slab has 2 slabs, {@code candles=4}
     * has 4 candles, a pot with a poppy has a pot and a poppy, a cake with a candle has a cake and a candle. A block
     * with another drop has its item. On the same block, a placement costs only the items that the block in place
     * does not have. The removal of a block gives the cost of its placement: no gain.
     */
    @GameTest(template = "arena_large", timeoutTicks = 200, batch = "builder_materials_states", skyAccess = true)
    public static void placementCostsTheItemsOfTheState(GameTestHelper helper) {
        EconomyVillage village = economyVillage(helper);
        ServerLevel level = helper.getLevel();
        BlockPos relative = new BlockPos(16, 1, 16);
        BlockPos pos = helper.absolutePos(relative);
        BlockState doubleSlab = Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE);
        BlockState candles = Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 4);
        BlockState pickles = Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.PICKLES, 3);
        Map<BlockState, Map<Item, Integer>> expected = Map.of(doubleSlab, Map.of(Items.OAK_SLAB, 2),
                candles, Map.of(Items.CANDLE, 4), pickles, Map.of(Items.SEA_PICKLE, 3),
                Blocks.POTTED_POPPY.defaultBlockState(), Map.of(Items.FLOWER_POT, 1, Items.POPPY, 1),
                Blocks.CANDLE_CAKE.defaultBlockState(), Map.of(Items.CAKE, 1, Items.CANDLE, 1),
                Blocks.STONE.defaultBlockState(), Map.of(Items.STONE, 1));
        List<String> wrong = new ArrayList<>();
        expected.forEach((state, items) -> {
            Map<Item, Integer> found = BuilderMaterials.itemsOf(level, pos, state);
            if (!found.equals(items)) {
                wrong.add(state + ": " + found);
            }
        });
        helper.setBlock(relative, Blocks.AIR);
        int doubleSlabMaterials = BuilderMaterials.placement(level, pos, doubleSlab, Blocks.AIR.defaultBlockState())
                .size();
        Map<String, Double> placed = new TreeMap<>();
        Map<String, Double> removed = new TreeMap<>();
        for (BlockState state : List.of(doubleSlab, candles, Blocks.POTTED_POPPY.defaultBlockState())) {
            helper.setBlock(relative, Blocks.AIR);
            costOf(BuilderMaterials.placement(level, pos, state, level.getBlockState(pos))).forEach((item,
                    quantity) -> placed.merge(item, quantity, Double::sum));
            helper.setBlock(relative, state);
            BuilderMaterials.removedItems(level, List.of(pos), true).items().forEach((item, quantity) ->
                    removed.merge(item, quantity, Double::sum));
        }
        helper.setBlock(relative, Blocks.OAK_SLAB);
        int onBottomSlab = BuilderMaterials.placement(level, pos, doubleSlab, level.getBlockState(pos)).size();
        helper.setBlock(relative, doubleSlab);
        Map<String, Double> lost = BuilderMaterials.surplus(level, pos, Blocks.OAK_SLAB.defaultBlockState());
        helper.setBlock(relative, Blocks.CANDLE);
        int onOneCandle = BuilderMaterials.placement(level, pos, candles, level.getBlockState(pos)).size();
        helper.setBlock(relative, Blocks.OAK_STAIRS);
        int turnedStairs = BuilderMaterials.placement(level, pos,
                Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST),
                level.getBlockState(pos)).size();
        cleanUp(helper, village.builders(), relative, relative);
        helper.assertTrue(wrong.isEmpty(), "The items of the states must come from their drops: " + wrong);
        helper.assertTrue(doubleSlabMaterials == 2, "A double slab must cost 2 slabs: " + doubleSlabMaterials);
        helper.assertTrue(onBottomSlab == 1, "A bottom slab must need 1 slab more: " + onBottomSlab);
        helper.assertTrue(sameQuantities(lost, costOf(BuilderMaterials.placement(level, pos,
                Blocks.OAK_SLAB.defaultBlockState(), Blocks.AIR.defaultBlockState()))),
                "A double slab that becomes a bottom slab must give 1 slab: " + lost);
        helper.assertTrue(onOneCandle == 3, "1 candle must need 3 candles more: " + onOneCandle);
        helper.assertTrue(turnedStairs == 0, "Stairs that turn must cost nothing: " + turnedStairs);
        helper.assertTrue(!placed.isEmpty() && sameQuantities(placed, removed),
                "The removal must give the cost of the placement: " + removed + " instead of " + placed);
        helper.succeed();
    }

    /**
     * The plan puts a poppy in an empty flower pot of the level, and a pot with a poppy where the level has air. The
     * placements take a pot and a poppy from the stock, and the removal of the empty pot gives a pot: the stock is
     * empty at the end. The plan also puts a bell, a free block, in the place of stone: this placement costs
     * nothing, thus the removal of the stone gives nothing. The builder sites and the repairs use the same
     * materials: a repair of a pot with a plant also takes a pot and a plant.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2400, batch = "builder_materials_potted", skyAccess = true)
    public static void pottedPlantCostsAPotAndAPlant(GameTestHelper helper) {
        EconomyVillage village = economyVillage(helper);
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(15, 1, 16);
        BlockState potted = Blocks.POTTED_POPPY.defaultBlockState();
        Identifier id = stateTemplate(helper, "builder_potted_poppy", from, 1,
                List.of(potted, potted, Blocks.BELL.defaultBlockState()));
        helper.setBlock(from, Blocks.FLOWER_POT);
        helper.setBlock(from.east(2), Blocks.STONE);
        BlockPos origin = helper.absolutePos(from);
        village.stock().set("minecraft:poppy", 2);
        BuilderMaterials.of(level.getServer(), Items.FLOWER_POT).cost().forEach((item, quantity) ->
                village.stock().set(item, (int) Math.ceil(quantity - 1.0E-6)));

        BuilderSite site = BuilderSites.start(level, id, origin, Rotation.NONE, Mirror.NONE,
                helper.absolutePos(HEART), null);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin), "The site must end: " + site.phase()
                        + " " + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps()))
                .thenExecute(() -> {
                    List<BlockState> placed = List.of(helper.getBlockState(from), helper.getBlockState(from.east()),
                            helper.getBlockState(from.east(2)));
                    Map<String, Integer> stock = Map.copyOf(village.stock().asMap());
                    cleanUp(helper, village.builders(), from, from.offset(2, 1, 0));
                    helper.assertTrue(placed.get(0).is(Blocks.POTTED_POPPY) && placed.get(1).is(Blocks.POTTED_POPPY)
                            && placed.get(2).is(Blocks.BELL), "The pots and the bell must be in place: " + placed);
                    helper.assertTrue(stock.isEmpty(), "The pots must take a pot and a poppy each, and the stone "
                            + "must give nothing: " + stock);
                })
                .thenSucceed();
    }

    /**
     * A double slab costs 2 slabs, and its removal gives 2 slabs. Candles on 1 candle cost the candles that the level
     * does not have. The stock gives 2 oak planks for 2 double oak slabs, and 3 candles for {@code candles=4} on 1
     * candle. The removal of a double spruce slab gives 1 spruce plank.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2400, batch = "builder_materials_counts", skyAccess = true)
    public static void doubleSlabsAndCandlesCostTheirItems(GameTestHelper helper) {
        EconomyVillage village = economyVillage(helper);
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(15, 1, 16);
        BlockState doubleSlab = Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE);
        BlockState candles = Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 4);
        Identifier id = stateTemplate(helper, "builder_counts", from, 1, List.of(doubleSlab, candles,
                doubleSlab));
        helper.setBlock(from.east(), Blocks.CANDLE);
        helper.setBlock(from.east(2), Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,
                SlabType.DOUBLE));
        BlockPos origin = helper.absolutePos(from);
        village.stock().set(PLANKS, 2);
        Map<String, Double> candle = BuilderMaterials.of(level.getServer(), Items.CANDLE).cost();
        candle.forEach((item, quantity) -> village.stock().set(item, (int) Math.ceil(3 * quantity - 1.0E-6)));

        BuilderSite site = BuilderSites.start(level, id, origin, Rotation.NONE, Mirror.NONE,
                helper.absolutePos(HEART), null);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin), "The site must end: " + site.phase()
                        + " " + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps()))
                .thenExecute(() -> {
                    List<BlockState> placed = List.of(helper.getBlockState(from), helper.getBlockState(from.east()),
                            helper.getBlockState(from.east(2)));
                    Map<String, Integer> stock = Map.copyOf(village.stock().asMap());
                    cleanUp(helper, village.builders(), from, from.offset(2, 1, 0));
                    helper.assertTrue(placed.equals(List.of(doubleSlab, candles, doubleSlab)),
                            "The slabs and the candles must be in place: " + placed);
                    helper.assertTrue(stock.equals(Map.of("minecraft:spruce_planks", 1)), "The double slabs must "
                            + "cost 2 slabs, the candles 3 candles, and the spruce slabs give 1 plank: " + stock);
                })
                .thenSucceed();
    }

    /**
     * The plan places a pot with a poppy, and the stock has the materials of a pot but no poppy. The step waits, and
     * the builders take nothing: the pot materials stay in the stock. With a poppy, the builders place the pot.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2400, batch = "builder_materials_potted_wait",
            skyAccess = true)
    public static void pottedPlantWaitsForItsPlant(GameTestHelper helper) {
        EconomyVillage village = economyVillage(helper);
        ServerLevel level = helper.getLevel();
        BlockPos pot = new BlockPos(16, 1, 16);
        Identifier id = stateTemplate(helper, "builder_potted_wait", pot, 1,
                List.of(Blocks.POTTED_POPPY.defaultBlockState()));
        BlockPos origin = helper.absolutePos(pot);
        Map<String, Integer> potItems = new TreeMap<>();
        BuilderMaterials.of(level.getServer(), Items.FLOWER_POT).cost().forEach((item, quantity) ->
                potItems.put(item, (int) Math.ceil(quantity - 1.0E-6)));
        potItems.forEach(village.stock()::set);

        BuilderSite site = BuilderSites.start(level, id, origin, Rotation.NONE, Mirror.NONE,
                helper.absolutePos(HEART), null);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(site.status() == BuilderSite.Status.MATERIALS
                        && site.missingMaterials().contains("minecraft:poppy"),
                        "The site must wait for the poppy: " + site.status() + " " + site.missingMaterials()))
                .thenIdle(PAUSE_TICKS)
                .thenExecute(() -> {
                    BlockState waiting = helper.getBlockState(pot);
                    Map<String, Integer> stock = Map.copyOf(village.stock().asMap());
                    helper.assertTrue(waiting.isAir(), "No pot with no poppy: " + waiting);
                    helper.assertTrue(stock.equals(potItems), "The pot materials must stay in the stock: " + stock);
                    village.stock().set("minecraft:poppy", 1);
                })
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin), "The site must end: " + site.phase()
                        + " " + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps()))
                .thenExecute(() -> {
                    BlockState placed = helper.getBlockState(pot);
                    Map<String, Integer> stock = Map.copyOf(village.stock().asMap());
                    cleanUp(helper, village.builders(), pot, pot.above());
                    helper.assertTrue(placed.is(Blocks.POTTED_POPPY), "The pot must have its plant: " + placed);
                    helper.assertTrue(stock.isEmpty(), "The pot must take a pot and a poppy: " + stock);
                })
                .thenSucceed();
    }

    /**
     * The plan removes blocks that are equal to their target, and places them again: a torch on a support of
     * another block, and a sign with other text. The removals give the items that the placements take: the stock
     * gives only the plank of the support, and gets the cobblestone of the removed stone.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2400, batch = "builder_materials_same_target",
            skyAccess = true)
    public static void removalOfTheSameBlockGivesItsCost(GameTestHelper helper) {
        EconomyVillage village = economyVillage(helper);
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(15, 1, 16);
        BlockPos to = from.offset(2, 1, 0);
        BlockPos torch = from.above();
        BlockPos sign = from.east(2);
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            helper.setBlock(pos, Blocks.AIR);
        }
        helper.setBlock(from, Blocks.OAK_PLANKS);
        helper.setBlock(torch, Blocks.TORCH);
        helper.setBlock(sign, Blocks.OAK_SIGN);
        writeSign(helper, sign, "A");
        Identifier id = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "test/builder_same_target");
        level.getStructureManager().getOrCreate(id).fillFromWorld(level, helper.absolutePos(from),
                to.subtract(from).offset(1, 1, 1), false, List.of());
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            helper.setBlock(pos, Blocks.AIR);
        }
        helper.setBlock(from, Blocks.STONE);
        helper.setBlock(torch, Blocks.TORCH);
        helper.setBlock(sign, Blocks.OAK_SIGN);
        writeSign(helper, sign, "B");
        BlockPos origin = helper.absolutePos(from);
        village.stock().set(PLANKS, 1);

        BuilderSite site = BuilderSites.start(level, id, origin, Rotation.NONE, Mirror.NONE,
                helper.absolutePos(HEART), null);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin), "The site must end: " + site.phase()
                        + " " + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps()))
                .thenExecute(() -> {
                    List<BlockState> placed = List.of(helper.getBlockState(from), helper.getBlockState(torch),
                            helper.getBlockState(sign));
                    String text = helper.getLevel()
                            .getBlockEntity(helper.absolutePos(sign)) instanceof SignBlockEntity entity
                            ? entity.getFrontText().getMessage(0, false).getString() : "";
                    Map<String, Integer> stock = Map.copyOf(village.stock().asMap());
                    cleanUp(helper, village.builders(), from, to);
                    helper.assertTrue(placed.get(0).is(Blocks.OAK_PLANKS) && placed.get(1).is(Blocks.TORCH)
                            && placed.get(2).is(Blocks.OAK_SIGN), "The blocks must be in place: " + placed);
                    helper.assertTrue(text.equals("A"), "The sign must have the text of the template: " + text);
                    helper.assertTrue(stock.equals(Map.of("minecraft:cobblestone", 1)),
                            "The removals must give the cost of the placements: " + stock);
                })
                .thenSucceed();
    }

    /** Writes a text on the first line of the front of a sign. */
    private static void writeSign(GameTestHelper helper, BlockPos pos, String text) {
        SignBlockEntity entity = (SignBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        entity.setText(new SignText().setMessage(0, Component.literal(text)), true);
    }

    /**
     * The builders remove containers of the village. The containers and the items with a cost go into the stock: 4
     * oak planks from 3 oak stairs (the last half plank is lost), the beef on a campfire, and cobblestone up to the
     * stock capacity. A music disc has no cost, and a damaged sword and a shulker box with items have changed data:
     * they fall on the ground with the cobblestone above the capacity. A chest with loot that is not made yet gives
     * only the chest: its loot never comes.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2400, batch = "builder_materials_chest", skyAccess = true)
    public static void removedChestGivesItsContents(GameTestHelper helper) {
        EconomyVillage village = economyVillage(helper);
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(15, 1, 16);
        BlockPos chestPos = from.above();
        BlockPos lootPos = chestPos.east();
        BlockPos campfirePos = chestPos.east(2);
        BlockState planks = Blocks.OAK_PLANKS.defaultBlockState();
        Identifier id = stateTemplate(helper, "builder_chest", from, 1, List.of(planks, planks, planks));
        helper.setBlock(chestPos, Blocks.CHEST);
        ChestBlockEntity chest = (ChestBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(chestPos));
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.setDamageValue(10);
        ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
        shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND))));
        chest.setItem(0, new ItemStack(Items.COBBLESTONE, 10));
        chest.setItem(1, new ItemStack(Items.OAK_STAIRS, 3));
        chest.setItem(2, new ItemStack(Items.MUSIC_DISC_CAT));
        chest.setItem(3, sword);
        chest.setItem(4, shulker);
        helper.setBlock(lootPos, Blocks.CHEST);
        ChestBlockEntity loot = (ChestBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(lootPos));
        loot.setLootTable(BuiltInLootTables.VILLAGE_PLAINS_HOUSE, 1L);
        helper.setBlock(campfirePos, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
        CampfireBlockEntity campfire = (CampfireBlockEntity) helper.getLevel()
                .getBlockEntity(helper.absolutePos(campfirePos));
        campfire.getItems().set(0, new ItemStack(Items.BEEF));
        BlockPos origin = helper.absolutePos(from);
        int capacity = LevelTables.get().traits(village.settlement().level()).stockCapacity();
        village.stock().set(PLANKS, 3);
        village.stock().set("minecraft:cobblestone", capacity - 5);

        BuilderSite site = BuilderSites.start(level, id, origin, Rotation.NONE, Mirror.NONE,
                helper.absolutePos(HEART), null);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin), "The site must end: " + site.phase()
                        + " " + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps()))
                .thenExecute(() -> {
                    List<BlockState> left = List.of(helper.getBlockState(chestPos), helper.getBlockState(lootPos),
                            helper.getBlockState(campfirePos));
                    Map<String, Integer> stock = Map.copyOf(village.stock().asMap());
                    List<ItemEntity> entities = helper.getEntities(EntityType.ITEM, lootPos, 5.0);
                    Map<Item, Integer> dropped = new HashMap<>();
                    entities.forEach(entity -> dropped.merge(entity.getItem().getItem(), entity.getItem().getCount(),
                            Integer::sum));
                    entities.forEach(Entity::discard);
                    cleanUp(helper, village.builders(), from, campfirePos);
                    helper.assertTrue(left.stream().allMatch(BlockState::isAir), "The builders must remove the "
                            + "containers: " + left);
                    Map<String, Integer> expected = Map.of("minecraft:chest", 2, "minecraft:cobblestone", capacity,
                            PLANKS, 4, "minecraft:beef", 1, "minecraft:charcoal", 2);
                    helper.assertTrue(stock.equals(expected), "The stock must keep the containers and their items: "
                            + stock + " instead of " + expected);
                    Map<Item, Integer> fallen = Map.of(Items.MUSIC_DISC_CAT, 1, Items.IRON_SWORD, 1,
                            Items.SHULKER_BOX, 1, Items.COBBLESTONE, 5);
                    helper.assertTrue(dropped.equals(fallen), "The items with no place in the stock must fall: "
                            + dropped + " instead of " + fallen);
                })
                .thenSucceed();
    }

    /**
     * With no materials in the stock, the builders wait: no block of the plan comes. With the materials, they build.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2400, batch = "builder_materials_wait", skyAccess = true)
    public static void buildersWaitForTheMaterials(GameTestHelper helper) {
        EconomyVillage village = economyVillage(helper);
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(14, 1, 16);
        BlockPos to = new BlockPos(17, 2, 16);
        Identifier id = template(helper, "builder_wall_wait", from, to, Blocks.OAK_PLANKS);
        BlockPos origin = helper.absolutePos(from);

        BuilderSite site = BuilderSites.start(level, id, origin, Rotation.NONE, Mirror.NONE,
                helper.absolutePos(HEART), null);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(site.phase() == BuilderSite.Phase.BUILD,
                        "The fences use no materials: " + site.phase()))
                .thenWaitUntil(() -> helper.assertTrue(site.status() == BuilderSite.Status.MATERIALS
                        && site.missingMaterials().contains(PLANKS),
                        "The site must wait for the planks: " + site.status() + " " + site.missingMaterials()))
                .thenIdle(PAUSE_TICKS)
                .thenExecute(() -> {
                    helper.assertTrue(site.appliedSteps() == 0, "No block with no materials: " + site.appliedSteps());
                    village.stock().set(PLANKS, WALL_BLOCKS);
                })
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin), "The site must end: " + site.phase()
                        + " " + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps()))
                .thenExecute(() -> {
                    List<BlockPos> missing = missing(helper, from, to, Blocks.OAK_PLANKS);
                    cleanUp(helper, village.builders(), from, to);
                    helper.assertTrue(missing.isEmpty(), "Blocks of the wall not in place: " + missing);
                })
                .thenSucceed();
    }

    /**
     * A rare block (calcite) gives a delivery quest of the village. The delivered blocks go into the stock, and the
     * builders take them there. At the end, the site withdraws its offers.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2400, batch = "builder_materials_quest", skyAccess = true)
    public static void rareBlocksGiveAQuest(GameTestHelper helper) {
        EconomyVillage village = economyVillage(helper);
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(14, 1, 16);
        BlockPos to = new BlockPos(17, 1, 16);
        Identifier id = template(helper, "builder_calcite", from, to, Blocks.CALCITE);
        BlockPos origin = helper.absolutePos(from);
        Quests quests = QuestData.get(level.getServer()).quests();
        List<Quest> asked = new ArrayList<>();

        BuilderSite site = BuilderSites.start(level, id, origin, Rotation.NONE, Mirror.NONE,
                helper.absolutePos(HEART), null);
        helper.startSequence()
                .thenWaitUntil(() -> {
                    asked.clear();
                    quests.offers(village.settlement().id()).stream()
                            .filter(quest -> quest.target().equals(CALCITE)).forEach(asked::add);
                    helper.assertTrue(asked.size() == 1, "The village must ask for the calcite: " + asked.size()
                            + " quests, site " + site.phase() + " " + site.status());
                })
                .thenExecute(() -> {
                    Quest quest = asked.get(0);
                    helper.assertTrue(quest.count() == CALCITE_BLOCKS && quest.kind() == QuestKind.DELIVERY,
                            "A delivery of " + CALCITE_BLOCKS + " calcite, not " + quest.count());
                    // A player delivers the calcite: it goes into the stock of the village.
                    village.stock().set(CALCITE, CALCITE_BLOCKS);
                })
                .thenWaitUntil(() -> helper.assertTrue(ended(helper, origin), "The site must end: " + site.phase()
                        + " " + site.status() + " " + site.appliedSteps() + "/" + site.totalSteps()))
                .thenExecute(() -> {
                    List<BlockPos> missing = missing(helper, from, to, Blocks.CALCITE);
                    boolean withdrawn = quests.byId(asked.get(0).id())
                            .filter(quest -> quest.state() == QuestState.OFFERED).isEmpty();
                    cleanUp(helper, village.builders(), from, to);
                    helper.assertTrue(missing.isEmpty(), "Blocks of calcite not in place: " + missing);
                    helper.assertTrue(withdrawn, "The site must withdraw its offer at its end");
                })
                .thenSucceed();
    }

    /**
     * A player in the work zone stops the builders. When the player goes out, the builders work again.
     */
    @GameTest(template = "arena_large", timeoutTicks = 600, batch = "builder_site_player", skyAccess = true)
    public static void playerInTheZoneStopsTheBuilders(GameTestHelper helper) {
        List<Villager> builders = village(helper);
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(14, 1, 16);
        BlockPos to = new BlockPos(17, 2, 16);
        Identifier id = template(helper, "builder_wall_player", from, to, Blocks.OAK_PLANKS);
        // With a player near, the heart makes its garrison. The player is farther from the heart than this radius.
        int activation = WorldConfig.GARRISON_ACTIVATION_RADIUS.get();
        TestSupport.setConfigForTest(helper, WorldConfig.GARRISON_ACTIVATION_RADIUS, PLAYER_ACTIVATION_RADIUS);
        ServerPlayer player = TestSupport.mockPlayer(helper);
        player.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(15, 1, 18))));

        BuilderSite site = BuilderSites.start(level, id, helper.absolutePos(from), Rotation.NONE, Mirror.NONE,
                helper.absolutePos(HEART), null);
        helper.startSequence()
                .thenIdle(PAUSE_TICKS)
                .thenExecute(() -> {
                    BuilderSite.Status status = site.status();
                    int applied = site.appliedSteps();
                    level.getServer().getPlayerList().remove(player);
                    // The player is away: the next steps use the normal radius.
                    TestSupport.setConfigForTest(helper, WorldConfig.GARRISON_ACTIVATION_RADIUS, activation);
                    helper.assertTrue(status == BuilderSite.Status.PLAYER,
                            "A player in the zone must stop the site: " + status);
                    helper.assertTrue(applied == 0 && site.fences().isEmpty(),
                            "No step while the player is in the zone: " + applied);
                })
                .thenWaitUntil(() -> helper.assertTrue(!site.fences().isEmpty(),
                        "The builders must work after the player goes out: " + site.status()))
                .thenExecute(() -> cleanUp(helper, builders, from, to))
                .thenSucceed();
    }

    /** At night, the builders do not work. */
    @GameTest(template = "arena_large", timeoutTicks = 400, batch = "builder_site_night", skyAccess = true)
    public static void buildersDoNotWorkAtNight(GameTestHelper helper) {
        List<Villager> builders = village(helper);
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(14, 1, 16);
        BlockPos to = new BlockPos(17, 2, 16);
        Identifier id = template(helper, "builder_wall_night", from, to, Blocks.OAK_PLANKS);
        TestSupport.setDayTimeForTest(helper, MIDNIGHT);

        BuilderSite site = BuilderSites.start(level, id, helper.absolutePos(from), Rotation.NONE, Mirror.NONE,
                helper.absolutePos(HEART), null);
        helper.startSequence()
                .thenIdle(PAUSE_TICKS)
                .thenExecute(() -> {
                    BuilderSite.Status status = site.status();
                    int applied = site.appliedSteps();
                    int workers = site.builderCount();
                    TestSupport.setDayTimeForTest(helper, TestSupport.NOON);
                    cleanUp(helper, builders, from, to);
                    helper.assertTrue(status == BuilderSite.Status.NIGHT, "The site must wait at night: " + status);
                    helper.assertTrue(applied == 0 && workers == 0, "No builder works at night: " + applied + " steps, "
                            + workers + " builders");
                })
                .thenSucceed();
    }

    /** The command {@code stop} ends a site: its fences go away. */
    @GameTest(template = "arena_large", timeoutTicks = 600, batch = "builder_site_stop", skyAccess = true)
    public static void stopRemovesTheFences(GameTestHelper helper) {
        List<Villager> builders = village(helper);
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(14, 1, 16);
        BlockPos to = new BlockPos(17, 2, 16);
        Identifier id = template(helper, "builder_wall_stop", from, to, Blocks.OAK_PLANKS);
        BlockPos origin = helper.absolutePos(from);
        BoundingBox box = BoundingBox.fromCorners(origin, helper.absolutePos(to));

        BuilderSite site = BuilderSites.start(level, id, origin, Rotation.NONE, Mirror.NONE,
                helper.absolutePos(HEART), null);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(site.fences().size() >= 4,
                        "The builders must put some fences: " + site.fences().size()))
                .thenExecute(() -> {
                    int stopped = BuilderSites.stop(level);
                    List<BlockPos> leftovers = leftovers(level, box);
                    boolean ended = ended(helper, origin);
                    cleanUp(helper, builders, from, to);
                    helper.assertTrue(stopped >= 1 && ended, "The command must stop the site");
                    helper.assertTrue(leftovers.isEmpty(), "Fences after the stop: " + leftovers);
                })
                .thenSucceed();
    }
}
