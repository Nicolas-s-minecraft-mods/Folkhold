package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.village.FolkNavigation;
import io.github.nicolasgoyon.folkhold.world.village.VillageHomes;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.structure.PalisadePiece;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.pathfinder.Path;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game test of the routes of the villagers through the gates of a wall (see {@link FolkNavigation}). The walk from
 * a gate to a home in the band behind the wall can be longer than {@link FolkNavigation#PATH_RANGE}.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RingBandRouteGameTests {
    /** The side of the arena, in blocks. The test framework closes the arena with barriers. */
    private static final int SIZE = 56;
    /** The palisade of the first wall stands on the lines at this distance from the border of the floor. */
    private static final int WALL = 6;
    /** The height of the outer wall of the band, in blocks. */
    private static final int OUTER_HEIGHT = 3;
    /** The number of logs of a column of the palisade. */
    private static final int LOGS = 4;
    /** The middle of the floor: the heart, and the line of the gate and of the bed. */
    private static final int MIDDLE = SIZE / 2;
    /** The heart of the village, in the core. */
    private static final BlockPos HEART = new BlockPos(MIDDLE, 1, MIDDLE);
    /** The only gate of the first wall: on the east side. */
    private static final BlockPos GATE = new BlockPos(SIZE - 1 - WALL, 1, MIDDLE);
    /** The head of the bed: on the west side of the band, across the core from the gate. */
    private static final BlockPos BED = new BlockPos(2, 1, MIDDLE);
    /** The start of the villager, in the core. */
    private static final BlockPos START = new BlockPos(MIDDLE + 4, 1, MIDDLE + 4);
    /** The day time of the test: the night. */
    private static final long NIGHT = 14000L;
    /** The first baffle of the north and the south sides of the band, and the distance between 2 baffles. */
    private static final int FIRST_BAFFLE = 10;
    private static final int BAFFLE_STEP = 4;
    /** The time of the walk to the bed, in ticks. */
    private static final int WALK_TICKS = 8000;

    private RingBandRouteGameTests() {
    }

    /**
     * At night, a villager of the core walks out through the only gate of the first wall and along the band to its
     * bed. The bed is on the west side of the band, across the core from the east gate. An outer wall of stone bricks
     * closes the band. On the north and the south sides of the band, baffles of stone bricks across the band leave a
     * gap at alternate sides. Thus the walk from the gate to the bed along the band is about 180 blocks: more than
     * {@link FolkNavigation#PATH_RANGE}. The villager must sleep in its bed.
     */
    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_route", skyAccess = true)
    public static void villagerOfTheCoreWalksAlongTheBandToAFarBed(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        VillageHeartBlockEntity heart = bandScene(helper);
        BlockPos bed = helper.absolutePos(BED);
        Villager villager = helper.spawn(EntityType.VILLAGER, START);
        long added = level.getGameTime();
        TestSupport.atTestEnd(helper, villager::discard);
        villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, heart.getBlockPos().asLong());
        FolkNavigation.equip(villager);
        BlockPos taken = level.getPoiManager()
                .take(type -> type.is(PoiTypes.HOME), (type, pos) -> pos.equals(bed), bed, 1)
                .orElseThrow(() -> new GameTestAssertException("The bed must have a free ticket"));
        villager.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), taken));
        String brName = helper.testInfo.getTestName() + "@" + helper.absolutePos(BlockPos.ZERO).toShortString();
        boolean[] brHome = {true};
        helper.onEachTick(() -> {
            long t = level.getGameTime() - added;
            boolean home = villager.getBrain().getMemory(MemoryModuleType.HOME).isPresent();
            if (home != brHome[0] || t % 100 == 0) {
                FolkholdWorld.LOGGER.info("BRDBG test {} t{} home {} {}", brName, t, home,
                        VillagerSleepGameTests.describe(level, villager));
                brHome[0] = home;
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> {
                    TestSupport.assertTicks(helper, villager, added);
                    helper.assertTrue(villager.isSleeping() && villager.getSleepingPos().filter(bed::equals)
                            .isPresent(), "The villager must walk through the gate and along the band to its bed at "
                                    + bed.toShortString() + ": " + VillagerSleepGameTests.describe(level, villager));
                })
                .thenExecute(() -> FolkholdWorld.LOGGER.info("Ring band route: the villager sleeps after {} ticks",
                        level.getGameTime() - added))
                .thenSucceed();
    }

    /**
     * A route search that cannot start gives no tried gate (issue #1527). The path finder does not search for a
     * villager that is not on the ground, for example a villager that falls or jumps. Then the search of the route
     * through the gate gives no path. This is not a proof that the gate has no way: the gate stays a gate to try (see
     * {@link FolkNavigation#hasUntriedGate}). Else the night reroute takes the bed of the villager (see
     * {@link VillageHomes#reroute}).
     *
     * <p>The scene is the scene of {@link #villagerOfTheCoreWalksAlongTheBandToAFarBed}. The villager is in the air
     * above its start in the core, and its navigation searches a path to its bed in the band.
     */
    @GameTest(template = "arena_huge", batch = "ring_band_no_search", skyAccess = true)
    public static void routeSearchThatCannotStartGivesNoTriedGate(GameTestHelper helper) {
        VillageHeartBlockEntity heart = bandScene(helper);
        BlockPos bed = helper.absolutePos(BED);
        Villager villager = helper.spawn(EntityType.VILLAGER, START.above(2));
        TestSupport.atTestEnd(helper, villager::discard);
        villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, heart.getBlockPos().asLong());
        FolkNavigation.equip(villager);
        helper.assertFalse(villager.onGround(), "The villager must be in the air");
        helper.assertTrue(FolkNavigation.hasUntriedGate(villager, bed), "The gate must be a gate to try before the "
                + "search");
        Path path = villager.getNavigation().createPath(bed, 0);
        helper.assertTrue(path == null, "The navigation must not search for a villager in the air: " + path);
        helper.assertTrue(FolkNavigation.hasUntriedGate(villager, bed), "A search that cannot start must not make "
                + "the gate a tried gate for the bed at " + bed.toShortString());
        helper.succeed();
    }

    /**
     * At night, a villager of the core walks to its bed in the band through the far gate, when the near gate has no
     * way to it (issue #1521). In a capital, the fill next to a street buried the ramp from the street down to an inner
     * gate. The villagers walked to the nearest point to this gate, next to a tower, and stayed there all night.
     *
     * <p>The first wall has 2 gates. The near gate is on the east side, next to the start of the villager and to the
     * bed: blocks of stone bricks close it on its 2 sides. The far gate is on the west side. The walk through the far
     * gate and along the band to the bed is about 130 blocks: more than {@link FolkNavigation#PATH_RANGE}. The route
     * selects the near gate first. The villager must try the far gate and sleep in its bed.
     */
    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_closed_gate", skyAccess = true)
    public static void villagerTriesTheNextGateWhenTheNearGateHasNoWay(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TestSupport.buildFloor(helper, SIZE);
        TestSupport.setDayTimeForTest(helper, NIGHT);
        BoundingBox area = area(helper);
        TestSupport.atTestEnd(helper, () -> BlockPos.betweenClosedStream(area).forEach(pos -> {
            if (pos.getY() > area.minY()) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }));
        for (int y = 1; y <= OUTER_HEIGHT; y++) {
            for (int i = 0; i < SIZE; i++) {
                for (BlockPos wall : List.of(new BlockPos(i, y, 0), new BlockPos(i, y, SIZE - 1),
                        new BlockPos(0, y, i), new BlockPos(SIZE - 1, y, i))) {
                    helper.setBlock(wall, Blocks.STONE_BRICKS);
                }
            }
        }
        int far = SIZE - 1 - WALL;
        int length = far - WALL + 1;
        List<VillageReference.Palisade> palisades = new ArrayList<>();
        palisades.add(palisade(helper, new BlockPos(WALL, 0, WALL), 1, 0, length));
        palisades.add(palisade(helper, new BlockPos(WALL, 0, far), 1, 0, length));
        palisades.add(palisade(helper, new BlockPos(WALL, 0, WALL + 1), 0, 1, MIDDLE - WALL - 1));
        palisades.add(palisade(helper, new BlockPos(WALL, 0, MIDDLE + 1), 0, 1, far - MIDDLE - 1));
        palisades.add(palisade(helper, new BlockPos(far, 0, WALL + 1), 0, 1, MIDDLE - WALL - 1));
        palisades.add(palisade(helper, new BlockPos(far, 0, MIDDLE + 1), 0, 1, far - MIDDLE - 1));
        BlockPos nearGate = new BlockPos(far, 1, MIDDLE);
        BlockPos farGate = new BlockPos(WALL, 1, MIDDLE);
        for (BlockPos gate : List.of(nearGate, farGate)) {
            helper.setBlock(gate.below(), Blocks.COBBLESTONE);
            helper.setBlock(gate, Blocks.SPRUCE_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING,
                    helper.testInfo.getRotation().rotate(Direction.EAST)));
        }
        // The stone bricks on the 2 sides of the near gate: no way through it.
        for (int dz = -1; dz <= 1; dz++) {
            for (int y = 1; y <= OUTER_HEIGHT; y++) {
                helper.setBlock(new BlockPos(far - 1, y, MIDDLE + dz), Blocks.STONE_BRICKS);
                helper.setBlock(new BlockPos(far + 1, y, MIDDLE + dz), Blocks.STONE_BRICKS);
            }
        }
        BlockPos head = new BlockPos(far + 3, 1, MIDDLE - 14);
        helper.setBlock(head.south(), bed(helper, BedPart.FOOT));
        helper.setBlock(head, bed(helper, BedPart.HEAD));
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        VillageHeartBlockEntity heart = helper.getBlockEntity(HEART);
        heart.setRepairReference(new VillageReference(List.of(), palisades, Optional.empty()));
        helper.assertTrue(heart.getLayout().scan(level, area), "The heart must scan the test area");
        List<BlockPos> gates = heart.getLayout().gates();
        helper.assertTrue(gates.size() == 2 && gates.contains(helper.absolutePos(nearGate))
                && gates.contains(helper.absolutePos(farGate)), "The first wall must have the 2 gates: " + gates);
        BlockPos bed = helper.absolutePos(head);
        Villager villager = helper.spawn(EntityType.VILLAGER, new BlockPos(far - 5, 1, MIDDLE + 2));
        long added = level.getGameTime();
        TestSupport.atTestEnd(helper, villager::discard);
        villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, heart.getBlockPos().asLong());
        FolkNavigation.equip(villager);
        BlockPos taken = level.getPoiManager()
                .take(type -> type.is(PoiTypes.HOME), (type, pos) -> pos.equals(bed), bed, 1)
                .orElseThrow(() -> new GameTestAssertException("The bed must have a free ticket"));
        villager.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), taken));
        helper.startSequence()
                .thenWaitUntil(() -> {
                    TestSupport.assertTicks(helper, villager, added);
                    helper.assertTrue(villager.isSleeping() && villager.getSleepingPos().filter(bed::equals)
                            .isPresent(), "The villager must walk through the far gate and along the band to its bed"
                                    + " at " + bed.toShortString() + ": " + VillagerSleepGameTests.describe(level,
                                            villager));
                })
                .thenExecute(() -> FolkholdWorld.LOGGER.info("Ring band route, closed gate: the villager sleeps after"
                        + " {} ticks", level.getGameTime() - added))
                .thenSucceed();
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_route_r01", skyAccess = true)
    public static void brRepeat01(GameTestHelper helper) {
        villagerOfTheCoreWalksAlongTheBandToAFarBed(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_route_r02", skyAccess = true)
    public static void brRepeat02(GameTestHelper helper) {
        villagerOfTheCoreWalksAlongTheBandToAFarBed(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_route_r03", skyAccess = true)
    public static void brRepeat03(GameTestHelper helper) {
        villagerOfTheCoreWalksAlongTheBandToAFarBed(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_route_r04", skyAccess = true)
    public static void brRepeat04(GameTestHelper helper) {
        villagerOfTheCoreWalksAlongTheBandToAFarBed(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_route_r05", skyAccess = true)
    public static void brRepeat05(GameTestHelper helper) {
        villagerOfTheCoreWalksAlongTheBandToAFarBed(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_route_r06", skyAccess = true)
    public static void brRepeat06(GameTestHelper helper) {
        villagerOfTheCoreWalksAlongTheBandToAFarBed(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_route_r07", skyAccess = true)
    public static void brRepeat07(GameTestHelper helper) {
        villagerOfTheCoreWalksAlongTheBandToAFarBed(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_route_r08", skyAccess = true)
    public static void brRepeat08(GameTestHelper helper) {
        villagerOfTheCoreWalksAlongTheBandToAFarBed(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_route_r09", skyAccess = true)
    public static void brRepeat09(GameTestHelper helper) {
        villagerOfTheCoreWalksAlongTheBandToAFarBed(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_route_r10", skyAccess = true)
    public static void brRepeat10(GameTestHelper helper) {
        villagerOfTheCoreWalksAlongTheBandToAFarBed(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_route_r11", skyAccess = true)
    public static void brRepeat11(GameTestHelper helper) {
        villagerOfTheCoreWalksAlongTheBandToAFarBed(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_route_r12", skyAccess = true)
    public static void brRepeat12(GameTestHelper helper) {
        villagerOfTheCoreWalksAlongTheBandToAFarBed(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_route_r13", skyAccess = true)
    public static void brRepeat13(GameTestHelper helper) {
        villagerOfTheCoreWalksAlongTheBandToAFarBed(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_route_r14", skyAccess = true)
    public static void brRepeat14(GameTestHelper helper) {
        villagerOfTheCoreWalksAlongTheBandToAFarBed(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_route_r15", skyAccess = true)
    public static void brRepeat15(GameTestHelper helper) {
        villagerOfTheCoreWalksAlongTheBandToAFarBed(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_route_r16", skyAccess = true)
    public static void brRepeat16(GameTestHelper helper) {
        villagerOfTheCoreWalksAlongTheBandToAFarBed(helper);
    }

    /**
     * Builds the scene of the band: a core with one gate on the east side, a band with baffles on the north and the
     * south sides, and a bed on the west side of the band (see {@link #villagerOfTheCoreWalksAlongTheBandToAFarBed}).
     *
     * @return the village heart, with its layout
     */
    private static VillageHeartBlockEntity bandScene(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TestSupport.buildFloor(helper, SIZE);
        TestSupport.setDayTimeForTest(helper, NIGHT);
        BoundingBox area = area(helper);
        TestSupport.atTestEnd(helper, () -> BlockPos.betweenClosedStream(area).forEach(pos -> {
            if (pos.getY() > area.minY()) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }));
        for (int y = 1; y <= OUTER_HEIGHT; y++) {
            for (int i = 0; i < SIZE; i++) {
                for (BlockPos wall : List.of(new BlockPos(i, y, 0), new BlockPos(i, y, SIZE - 1),
                        new BlockPos(0, y, i), new BlockPos(SIZE - 1, y, i))) {
                    helper.setBlock(wall, Blocks.STONE_BRICKS);
                }
            }
        }
        for (int x = FIRST_BAFFLE; x < SIZE - WALL - 2; x += BAFFLE_STEP) {
            int gap = (x / BAFFLE_STEP) % 2 == 0 ? 1 : WALL - 1;
            for (int z = 1; z < WALL; z++) {
                if (z != gap) {
                    for (int y = 1; y <= OUTER_HEIGHT; y++) {
                        helper.setBlock(new BlockPos(x, y, z), Blocks.STONE_BRICKS);
                        helper.setBlock(new BlockPos(x, y, SIZE - 1 - z), Blocks.STONE_BRICKS);
                    }
                }
            }
        }
        int far = SIZE - 1 - WALL;
        int length = far - WALL + 1;
        List<VillageReference.Palisade> palisades = new ArrayList<>();
        palisades.add(palisade(helper, new BlockPos(WALL, 0, WALL), 1, 0, length));
        palisades.add(palisade(helper, new BlockPos(WALL, 0, far), 1, 0, length));
        palisades.add(palisade(helper, new BlockPos(WALL, 0, WALL + 1), 0, 1, length - 2));
        palisades.add(palisade(helper, new BlockPos(far, 0, WALL + 1), 0, 1, MIDDLE - WALL - 1));
        palisades.add(palisade(helper, new BlockPos(far, 0, MIDDLE + 1), 0, 1, far - MIDDLE - 1));
        helper.setBlock(GATE.below(), Blocks.COBBLESTONE);
        helper.setBlock(GATE, Blocks.SPRUCE_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING,
                helper.testInfo.getRotation().rotate(Direction.EAST)));
        helper.setBlock(BED.south(), bed(helper, BedPart.FOOT));
        helper.setBlock(BED, bed(helper, BedPart.HEAD));
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        VillageHeartBlockEntity heart = helper.getBlockEntity(HEART);
        heart.setRepairReference(new VillageReference(List.of(), palisades, Optional.empty()));
        helper.assertTrue(heart.getLayout().scan(level, area), "The heart must scan the test area");
        BlockPos gate = helper.absolutePos(GATE);
        helper.assertTrue(heart.getLayout().gates().equals(List.of(gate)),
                "The first wall must have one gate at " + gate.toShortString() + ": " + heart.getLayout().gates());
        return heart;
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_closed_gate_r01", skyAccess = true)
    public static void brClosedRepeat01(GameTestHelper helper) {
        villagerTriesTheNextGateWhenTheNearGateHasNoWay(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_closed_gate_r02", skyAccess = true)
    public static void brClosedRepeat02(GameTestHelper helper) {
        villagerTriesTheNextGateWhenTheNearGateHasNoWay(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_closed_gate_r03", skyAccess = true)
    public static void brClosedRepeat03(GameTestHelper helper) {
        villagerTriesTheNextGateWhenTheNearGateHasNoWay(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_closed_gate_r04", skyAccess = true)
    public static void brClosedRepeat04(GameTestHelper helper) {
        villagerTriesTheNextGateWhenTheNearGateHasNoWay(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_closed_gate_r05", skyAccess = true)
    public static void brClosedRepeat05(GameTestHelper helper) {
        villagerTriesTheNextGateWhenTheNearGateHasNoWay(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_closed_gate_r06", skyAccess = true)
    public static void brClosedRepeat06(GameTestHelper helper) {
        villagerTriesTheNextGateWhenTheNearGateHasNoWay(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_closed_gate_r07", skyAccess = true)
    public static void brClosedRepeat07(GameTestHelper helper) {
        villagerTriesTheNextGateWhenTheNearGateHasNoWay(helper);
    }

    @GameTest(template = "arena_huge", timeoutTicks = WALK_TICKS, batch = "ring_band_closed_gate_r08", skyAccess = true)
    public static void brClosedRepeat08(GameTestHelper helper) {
        villagerTriesTheNextGateWhenTheNearGateHasNoWay(helper);
    }

    /** The box of the test: the floor and the blocks above it up to the top of the palisade. */
    private static BoundingBox area(GameTestHelper helper) {
        BlockPos first = helper.absolutePos(BlockPos.ZERO);
        BlockPos last = helper.absolutePos(new BlockPos(SIZE - 1, LOGS + 1, SIZE - 1));
        return BoundingBox.fromCorners(first, last);
    }

    /** A part of the bed along the Z axis, with its head to the north. */
    private static BlockState bed(GameTestHelper helper, BedPart part) {
        return Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING,
                helper.testInfo.getRotation().rotate(Direction.NORTH)).setValue(BedBlock.PART, part);
    }

    /** Places a segment of palisade on the floor, with its base in the floor. */
    private static VillageReference.Palisade palisade(GameTestHelper helper, BlockPos start, int stepX, int stepZ,
            int length) {
        BlockState base = Blocks.COBBLESTONE.defaultBlockState();
        BlockState log = Blocks.SPRUCE_LOG.defaultBlockState();
        List<Integer> bases = new ArrayList<>();
        for (int i = 0; i < length; i++) {
            BlockPos column = start.offset(stepX * i, 0, stepZ * i);
            helper.setBlock(column, base);
            for (int y = 1; y <= LOGS; y++) {
                helper.setBlock(column.above(y), log);
            }
            BlockPos absolute = helper.absolutePos(column);
            if (PalisadePiece.isPointed(absolute.getX(), absolute.getZ())) {
                helper.setBlock(column.above(LOGS + 1), Blocks.SPRUCE_FENCE);
            }
            bases.add(absolute.getY());
        }
        BlockPos step = helper.absolutePos(start.offset(stepX, 0, stepZ)).subtract(helper.absolutePos(start));
        return new VillageReference.Palisade(helper.absolutePos(start), step.getX(), step.getZ(), bases, base, log,
                LOGS);
    }
}
