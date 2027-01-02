package io.github.nicolasgoyon.folkhold.world.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.command.VillageGeneration;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementData;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import io.github.nicolasgoyon.folkhold.world.village.VillageLayout;
import io.github.nicolasgoyon.folkhold.world.village.VillagePens;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The animals in the pens of the job buildings (see {@link VillagePens}). */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class VillagePenGameTests {
    private static final int HUGE = 56;
    /** The origin of the building of a test, in the arena. */
    private static final BlockPos ORIGIN = new BlockPos(20, 1, 20);
    /** The job sign of a job building stands next to the west porch post. */
    private static final BlockPos SIGN = ORIGIN.offset(1, 1, 0);
    /** The folders of the pieces of the tests: each style, with a variant that changes the edge of the yard. */
    private static final List<String> FOLDERS = List.of("", "desert/", "swamp/", "valeholm/", "valeholm/desert/",
            "sunreach/", "sunreach/swamp/");
    private static final List<String> JOBS = List.of("rancher", "shepherd");
    /** The sheepfolds of the catalogue, one for each culture. */
    private static final List<String> SHEEPFOLDS = List.of("ashmark/shepherd/shepherd_fold_house",
            "valeholm/shepherd/shepherd_long_fold", "sunreach/shepherd/shepherd_wool_tent");
    /** The position of the source of the command of the generated village: far from the areas of the other tests. */
    private static final BlockPos GENERATED_ORIGIN = new BlockPos(40000, 0, 40000);
    /** The noon: the day time of the days of the test. */
    private static final long NOON = 6000L;
    /** The start of the night. */
    private static final long EVENING = 13000L;
    /** The number of nights and days of the test of the generated village. */
    private static final int DAYS = 3;
    /** The length of a night and of a day in the test of the generated village, in ticks. */
    private static final int HALF_DAY_TICKS = 300;

    private VillagePenGameTests() {
    }

    /**
     * The pen of a complete rancher building gets its cows one time. A second check and a second placement of the
     * building add no cow. When a cow dies, a cow comes back after the delay, and not before.
     */
    @GameTest(template = "arena_huge", timeoutTicks = 40, batch = "village_pen_animals", skyAccess = true)
    public static void penGetsItsAnimalsOneTime(GameTestHelper helper) {
        TestSupport.buildFloor(helper, HUGE);
        TestSupport.setConfigForTest(helper, WorldConfig.PEN_REPLACE_SECONDS, 10);
        ServerLevel level = helper.getLevel();
        int count = WorldConfig.PEN_ANIMALS.get();
        BoundingBox box = place(helper, "", "rancher");
        AABB area = AABB.of(box);
        TestSupport.atTestEnd(helper, () -> clear(level, box));
        VillagePens pens = new VillagePens();
        List<VillageLayout.JobSign> signs = List.of(new VillageLayout.JobSign(helper.absolutePos(SIGN), "rancher"));

        helper.assertTrue(pens.check(level, signs, 0L), "The first check must find the pen");
        helper.assertTrue(cows(level, area).size() == count && pens.animals(helper.absolutePos(SIGN)) == count,
                "The pen must get " + count + " cows: " + cows(level, area).size());
        pens.check(level, signs, 200L);
        place(helper, "", "rancher");
        pens.check(level, signs, 400L);
        helper.assertTrue(cows(level, area).size() == count, "A second check and a second construction must add no"
                + " cow: " + cows(level, area).size());

        cows(level, area).get(0).discard();
        pens.check(level, signs, 600L);
        pens.check(level, signs, 600L + 10 * 20 - 1);
        helper.assertTrue(cows(level, area).size() == count - 1, "No cow must come back before the delay: "
                + cows(level, area).size());
        pens.check(level, signs, 600L + 10 * 20);
        helper.assertTrue(cows(level, area).size() == count, "A cow must come back after the delay: "
                + cows(level, area).size());
        helper.assertTrue(cows(level, area).stream().allMatch(Animal::hasHome),
                "The cows of the village must have the pen as their walk area");

        // The state of the pens goes through the saved data: a loaded state adds no cow.
        VillagePens loaded = new VillagePens();
        loaded.load(pens.save());
        loaded.check(level, signs, 2000L);
        helper.assertTrue(cows(level, area).size() == count && loaded.animals(helper.absolutePos(SIGN)) == count,
                "A loaded state must keep the cows and add no cow: " + cows(level, area).size());
        helper.succeed();
    }

    /**
     * The sheepfolds of the catalogue have a closed pen with one fence gate, and no other bale of hay gives a yard:
     * the sheep go into the pen, and not on a roof.
     */
    @GameTest(template = "arena_huge", timeoutTicks = 40, batch = "village_pen_styles", skyAccess = true)
    public static void eachSheepfoldHasOneClosedPen(GameTestHelper helper) {
        TestSupport.buildFloor(helper, HUGE);
        ServerLevel level = helper.getLevel();
        for (String path : SHEEPFOLDS) {
            BoundingBox box = place(helper, "catalogue/" + path);
            try {
                List<BlockPos> hay = BlockPos.betweenClosedStream(box)
                        .filter(pos -> !VillagePens.find(level, pos).isEmpty()).map(BlockPos::immutable).toList();
                helper.assertTrue(hay.size() == 1, path + " must have one bale of hay with a closed pen: " + hay);
                List<BlockPos> cells = VillagePens.find(level, hay.get(0));
                // An animal can also stand on the bale and on the salt lick.
                helper.assertTrue(cells.stream().allMatch(cell -> cell.getY() - box.minY() <= 2),
                        "The pen of " + path + " must be on the ground: " + cells);
                long gates = BlockPos.betweenClosedStream(box).filter(pos -> level.getBlockState(pos)
                        .getBlock() instanceof FenceGateBlock).count();
                helper.assertTrue(gates == 1, path + " must have one pen gate: " + gates);
            } finally {
                clear(level, box);
            }
        }
        helper.succeed();
    }

    /**
     * The pen of the rancher and of the shepherd is a closed yard in each style: the search finds its positions from
     * a hay block. With no gate in the edge of the yard, the yard is open: it is not a pen, and it gets no animals.
     */
    @GameTest(template = "arena_huge", timeoutTicks = 40, batch = "village_pen_styles", skyAccess = true)
    public static void eachStyleHasAClosedPen(GameTestHelper helper) {
        TestSupport.buildFloor(helper, HUGE);
        ServerLevel level = helper.getLevel();
        for (String folder : FOLDERS) {
            for (String job : JOBS) {
                BoundingBox box = place(helper, folder, job);
                try {
                    String name = folder + "job_" + job;
                    List<BlockPos> hay = BlockPos.betweenClosedStream(box).filter(pos -> level.getBlockState(pos)
                            .is(Blocks.HAY_BLOCK)).map(BlockPos::immutable)
                            .filter(pos -> !VillagePens.find(level, pos).isEmpty()).toList();
                    helper.assertTrue(!hay.isEmpty(), "The piece " + name + " must have a closed pen with a hay block");
                    List<BlockPos> gates = BlockPos.betweenClosedStream(box).filter(pos -> level.getBlockState(pos)
                            .getBlock() instanceof FenceGateBlock).map(BlockPos::immutable).toList();
                    helper.assertTrue(gates.size() == 1, "The piece " + name + " must have one pen gate: " + gates);
                    level.setBlock(gates.get(0), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    helper.assertTrue(VillagePens.find(level, hay.get(0)).isEmpty(), "The yard of " + name
                            + " with no gate must not be a pen");
                    VillagePens pens = new VillagePens();
                    pens.check(level, List.of(new VillageLayout.JobSign(helper.absolutePos(SIGN), job)), 0L);
                    helper.assertTrue(level.getEntitiesOfClass(Animal.class, AABB.of(box).inflate(8.0)).isEmpty(),
                            "The open yard of " + name + " must get no animals");
                } finally {
                    clear(level, box);
                }
            }
        }
        helper.succeed();
    }

    /**
     * The pens of a generated village keep their animals by day and by night. The command places a town, and the test
     * keeps the day time at noon. Each pen of a rancher or a shepherd gets its animals at the first checks of the
     * heart, by day. The fence gate of a pen is not a gate of the village. Then the village has
     * {@value #DAYS} nights and days of {@value #HALF_DAY_TICKS} ticks each. At the end, each fence gate of a pen is
     * closed, and each pen has all its animals in its yard.
     */
    @GameTest(template = "empty", timeoutTicks = TestSupport.WORKER_TICKS, batch = "village_pen_generated")
    public static void generatedVillageKeepsTheAnimalsInItsPens(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        TestSupport.setConfigForTest(helper, WorldConfig.CONSTRUCTION_GROWTH, false);
        CommandSourceStack source = server.createCommandSourceStack().withLevel(level)
                .withPosition(Vec3.atBottomCenterOf(GENERATED_ORIGIN))
                        .withPermission(LevelBasedPermissionSet.GAMEMASTER).withSuppressedOutput();
        Set<String> before = new HashSet<>();
        SettlementData.get(server).registry().all().stream().map(Settlement::id).forEach(before::add);
        long[] dayTime = {NOON};
        helper.onEachTick(() -> TestSupport.setDayTimeForTest(helper, dayTime[0]));
        VillageHeartBlockEntity[] heart = {null};
        List<BoundingBox> forced = new ArrayList<>();
        List<BlockPos> signs = new ArrayList<>();
        int target = WorldConfig.PEN_ANIMALS.get();
        TestSupport.atTestEnd(helper, () -> {
            if (heart[0] != null) {
                heart[0].getUnits().forEach(Entity::discard);
                heart[0].getCats().forEach(Entity::discard);
                VillageFolk.inhabitants(level, heart[0].getBlockPos()).forEach(Entity::discard);
                level.getEntitiesOfClass(Animal.class, AABB.of(heart[0].scanArea(level))).forEach(Entity::discard);
            }
            forced.forEach(box -> setForced(level, box, false));
        });
        GameTestSequence sequence = helper.startSequence().thenExecute(() -> helper.assertTrue(
                execute(server, "folkhold village generate town", source) == 1, "The command must place a town"));
        sequence = TestSupport.thenWaitForWorker(helper, sequence, () -> !VillageGeneration.isRunning(),
                "The generation of the town must end")
                .thenExecute(() -> {
                    Settlement settlement = SettlementData.get(server).registry().all().stream()
                            .filter(s -> !before.contains(s.id())).findFirst().orElseThrow();
                    Structure structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                            .getValue(Settlements.VILLAGE_STRUCTURE);
                    BlockPos center = new BlockPos(settlement.x(), level.getHeight(Heightmap.Types.WORLD_SURFACE,
                            settlement.x(), settlement.z()), settlement.z());
                    StructureStart start = level.structureManager().getStructureAt(center, structure);
                    heart[0] = BlockPos.betweenClosedStream(start.getPieces().get(0).getBoundingBox())
                            .map(level::getBlockEntity).filter(VillageHeartBlockEntity.class::isInstance)
                            .map(VillageHeartBlockEntity.class::cast).findFirst().orElseThrow();
                    forced.add(heart[0].scanArea(level));
                    forced.forEach(box -> setForced(level, box, true));
                })
                // The heart scans the town when the chunks of its area are ready.
                .thenWaitUntil(() -> {
                    heart[0].ensureGarrison(level.getGameTime());
                    helper.assertTrue(heart[0].getLayout().isScanned(), "Waiting for the scan of the town");
                })
                .thenExecute(() -> {
                    heart[0].getLayout().jobSigns().stream().filter(sign -> VillagePens.hasPen(sign.jobId()))
                            .forEach(sign -> signs.add(sign.pos()));
                    helper.assertFalse(signs.isEmpty(), "The town must have a pen of a rancher or a shepherd: "
                            + heart[0].getLayout().jobSigns());
                })
                .thenWaitUntil(() -> helper.assertTrue(signs.stream().allMatch(sign -> heart[0].getPens()
                        .animals(sign) == target), "Waiting for the animals of the pens by day"))
                .thenExecute(() -> checkPens(helper, heart[0], signs, target, "at the first day"));
        for (int day = 0; day < DAYS; day++) {
            sequence = sequence.thenExecute(() -> dayTime[0] = EVENING).thenIdle(HALF_DAY_TICKS)
                    .thenExecute(() -> dayTime[0] = NOON).thenIdle(HALF_DAY_TICKS);
        }
        sequence.thenExecute(() -> checkPens(helper, heart[0], signs, target, "after " + DAYS + " days"))
                .thenSucceed();
    }

    /**
     * Each pen of the job signs has its animals in its yard, and its fence gate is closed and is not a gate of the
     * village.
     */
    private static void checkPens(GameTestHelper helper, VillageHeartBlockEntity heart, List<BlockPos> signs,
            int target, String when) {
        ServerLevel level = helper.getLevel();
        for (BlockPos sign : signs) {
            BlockPos hay = heart.getPens().hay(sign).orElseThrow();
            List<BlockPos> cells = VillagePens.find(level, hay);
            helper.assertFalse(cells.isEmpty(), "The pen of the sign " + sign.toShortString() + " must be closed "
                    + when);
            AABB area = new AABB(cells.get(0)).inflate(1.0);
            for (BlockPos cell : cells) {
                area = area.minmax(new AABB(cell).inflate(1.0));
            }
            long animals = level.getEntitiesOfClass(Animal.class, area, Animal::isAlive).size();
            helper.assertTrue(animals >= target, "The pen of the sign " + sign.toShortString() + " must have "
                    + target + " animals " + when + ": " + animals);
            for (BlockPos cell : cells) {
                for (Direction direction : Direction.Plane.HORIZONTAL) {
                    BlockPos gate = cell.relative(direction);
                    BlockState state = level.getBlockState(gate);
                    if (state.getBlock() instanceof FenceGateBlock) {
                        helper.assertFalse(state.getValue(FenceGateBlock.OPEN), "The fence gate of the pen at "
                                + gate.toShortString() + " must be closed " + when);
                        helper.assertFalse(heart.getLayout().gates().contains(gate), "The fence gate of the pen at "
                                + gate.toShortString() + " must not be a gate of the village");
                    }
                }
            }
        }
    }

    /** Runs a command. Returns its result, or 0 for a command that is not valid. */
    private static int execute(MinecraftServer server, String command, CommandSourceStack source) {
        try {
            return server.getCommands().getDispatcher().execute(command, source);
        } catch (CommandSyntaxException e) {
            return 0;
        }
    }

    /** Forces the chunks of a box to stay loaded and to tick, or stops this. */
    private static void setForced(ServerLevel level, BoundingBox box, boolean forced) {
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
            for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                level.setChunkForced(x, z, forced);
            }
        }
    }

    private static List<Cow> cows(ServerLevel level, AABB area) {
        return level.getEntities(EntityType.COW, area, Cow::isAlive);
    }

    /** Places the job building of a job from a folder of the pieces. Returns its box. */
    private static BoundingBox place(GameTestHelper helper, String folder, String job) {
        return place(helper, "village/" + folder + "job_" + job);
    }

    /** Places a template of the mod, with the final blocks of its jigsaw blocks. */
    private static BoundingBox place(GameTestHelper helper, String path) {
        ServerLevel level = helper.getLevel();
        StructureTemplate template = level.getStructureManager().get(Identifier.fromNamespaceAndPath(
                FolkholdWorld.MOD_ID, path)).orElseThrow();
        StructurePlaceSettings settings = new StructurePlaceSettings()
                .addProcessor(JigsawReplacementProcessor.INSTANCE).setKnownShape(true);
        BlockPos origin = helper.absolutePos(ORIGIN);
        template.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS);
        return template.getBoundingBox(settings, origin);
    }

    /** Removes the blocks and the animals of a building. */
    private static void clear(ServerLevel level, BoundingBox box) {
        level.getEntitiesOfClass(Animal.class, AABB.of(box).inflate(8.0)).forEach(Animal::discard);
        BlockPos.betweenClosedStream(box).forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(),
                Block.UPDATE_CLIENTS));
    }
}
