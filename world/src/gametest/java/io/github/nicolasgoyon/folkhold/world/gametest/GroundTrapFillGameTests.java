package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.BlockedVillagers;
import io.github.nicolasgoyon.folkhold.world.village.FolkNavigation;
import io.github.nicolasgoyon.folkhold.world.village.GroundTrapFill;
import io.github.nicolasgoyon.folkhold.world.village.GroundTraps;
import io.github.nicolasgoyon.folkhold.world.village.HangingGround;
import io.github.nicolasgoyon.folkhold.world.village.TemplatePieces;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.WallZones;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;

/**
 * In-game tests of the fill of the ground traps of a new village (see {@link GroundTrapFill}). Each scene is a ground
 * of stone, {@value #DEPTH} blocks above the floor of the arena, with one trap in it. The fill must leave no trap
 * cell (see {@link GroundTraps}).
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class GroundTrapFillGameTests {
    private static final int ARENA = 32;
    private static final int DEPTH = 4;
    /** The feet of a villager on the ground: on the top of the stone. */
    private static final int GROUND = DEPTH + 1;
    /** The heart, on the plaza of the check. */
    private static final BlockPos HEART = new BlockPos(3, GROUND, 3);

    /** The deep pond: 4 x 4 water sources, 2 blocks deep, with its surface 2 blocks below the ground. */
    private static final BlockPos DEEP_POND = new BlockPos(10, DEPTH - 2, 10);
    private static final int DEEP_SIZE = 4;
    /** The shallow pond: 3 x 3 blocks of flowing water, 1 block deep, with its surface 1 block below the ground. */
    private static final BlockPos SHALLOW_POND = new BlockPos(20, DEPTH, 20);
    private static final int SHALLOW_SIZE = 3;
    /** The level of the shallow flowing water: a fluid height of 5 / 9 block. */
    private static final int FLOW_LEVEL = 3;

    /** The cut: 2 blocks wide, {@value #DEPTH} blocks deep, closed at the 2 ends. */
    private static final int CUT_X = 10;
    private static final int CUT_MIN_Z = 6;
    private static final int CUT_MAX_Z = 20;

    /** The house: a box of planks on the ground. The fill does not change it. */
    private static final BoundingBox HOUSE = new BoundingBox(12, GROUND, 12, 18, GROUND + 3, 18);
    /** The cave under the house: 2 blocks high, larger than the house. */
    private static final BlockPos CAVE = new BlockPos(10, 1, 10);
    private static final int CAVE_SIZE = 11;
    /** The mouth of the cave: a hole in its roof, out of the house. */
    private static final BlockPos MOUTH = new BlockPos(11, 3, 11);

    /** The low pond: 6 x 6 water sources at the bottom of a hole, with its surface 4 blocks below the ground. */
    private static final BlockPos LOW_POND = new BlockPos(10, 1, 10);
    private static final int LOW_SIZE = 6;
    /**
     * The hall over the east half of the low pond: the box of a template piece with no block, from the top layer of
     * the ground. The fill does not change it.
     */
    private static final BoundingBox HALL = new BoundingBox(13, DEPTH, 10, 15, DEPTH + 3, 15);

    /** The deep pond in the sand: 4 x 4 water sources, 2 blocks deep, with its surface 2 blocks below the ground. */
    private static final BlockPos SAND_POND = new BlockPos(22, 1, 22);
    private static final int SAND_POND_SIZE = 4;
    /** The lowest hanging sand over the pond of the test of the hanging ground, at its corner. */
    private static final BlockPos HANGING = new BlockPos(10, DEPTH - 1, 10);
    /** The test checks the scene again after this time, in ticks: a block of sand with no support falls before. */
    private static final int SETTLE_TICKS = 400;

    /** The low bank: dry ground 2 blocks below the ground, west of the wide pond. */
    private static final int BANK_MIN_X = 6;
    private static final int BANK_MAX_X = 9;
    /** The wide pond: water sources 2 blocks below the ground, 12 blocks wide, east of the low bank. */
    private static final int POND_MAX_X = 21;
    private static final int STRIP_MIN_Z = 8;
    private static final int STRIP_MAX_Z = 24;
    /** The step out of the wide pond, at its east end, below the east bank 1 block below the ground. */
    private static final BlockPos POND_STEP = new BlockPos(POND_MAX_X, DEPTH - 2, 16);
    /** The box of the tower over the west half of the low bank. The fill does not change it. */
    private static final BoundingBox TOWER = new BoundingBox(4, 1, STRIP_MIN_Z, 7, DEPTH + 4, STRIP_MAX_Z);
    /** A villager on the low bank. */
    private static final BlockPos ON_BANK = new BlockPos(8, DEPTH - 1, 16);
    /** The test checks the way of the villager after this time, in ticks: the villager is on the ground. */
    private static final int WAY_TICKS = 20;

    /** The dry cut of {@link #coverInABoxGetsAStairAtTheFarEnd}: 2 blocks wide, 2 blocks deep. */
    private static final int DRY_CUT_X = 10;
    private static final int DRY_CUT_MIN_Z = 6;
    private static final int DRY_CUT_MAX_Z = 20;
    /** The box of a building over the north end of the dry cut. The fill does not change it. */
    private static final BoundingBox BUILDING = new BoundingBox(8, 1, 6, 13, DEPTH + 4, 9);

    /** The wide hole: a square hole in the ground. */
    private static final int WIDE_MIN = 9;
    private static final int WIDE_SIZE = 18;
    private static final int WIDE_DEPTH = 7;

    private static final Identifier TOWER_TEMPLATE
            = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "village/plains/tower");

    private GroundTrapFillGameTests() {
    }

    /**
     * A pond of water sources at the bottom of a hole, 4 blocks below the ground, with the box of a hall over its east
     * half. A villager that falls into the water cannot get out. A cover of a water cell fills its column: the pond
     * becomes ground up to the level of the ground, and up to the bottom of the hall under the hall. No free block
     * stays between the water and a cover, and the hall does not change.
     */
    @GameTest(template = "arena_large", timeoutTicks = 20, batch = "ground_trap_fill_low_pond", skyAccess = true)
    public static void lowPondUnderAHallBecomesGround(GameTestHelper helper) {
        ground(helper);
        for (int x = 0; x < LOW_SIZE; x++) {
            for (int z = 0; z < LOW_SIZE; z++) {
                setQuietly(helper, LOW_POND.offset(x, 0, z), Blocks.WATER.defaultBlockState());
                for (int y = 1; y < DEPTH; y++) {
                    setQuietly(helper, LOW_POND.offset(x, y, z), Blocks.AIR.defaultBlockState());
                }
            }
        }
        BoundingBox hall = BoundingBox.fromCorners(helper.absolutePos(new BlockPos(HALL.minX(), HALL.minY(),
                HALL.minZ())), helper.absolutePos(new BlockPos(HALL.maxX(), HALL.maxY(), HALL.maxZ())));
        fillAndCheck(helper, List.of(hall), true);
        for (int x = 0; x < LOW_SIZE; x++) {
            for (int z = 0; z < LOW_SIZE; z++) {
                BlockPos bottom = LOW_POND.offset(x, 0, z);
                boolean free = false;
                for (int y = 0; y <= DEPTH; y++) {
                    BlockPos pos = bottom.above(y);
                    BlockState state = helper.getBlockState(pos);
                    if (HALL.isInside(pos)) {
                        helper.assertTrue(state.isAir(), "The fill must not change the hall: " + pos + " " + state);
                        continue;
                    }
                    if (state.getCollisionShape(helper.getLevel(), helper.absolutePos(pos)).isEmpty()) {
                        free = true;
                    } else {
                        helper.assertTrue(!free, "No free block must stay under the ground in the column of the "
                                + "pond: " + bottom + ", ground at " + pos);
                    }
                    helper.assertTrue(!state.getFluidState().is(FluidTags.WATER), "The low pond must become ground: "
                            + pos);
                }
            }
        }
        helper.succeed();
    }

    /**
     * A pond of water sources, 2 blocks below the ground, and a pond of shallow flowing water, 1 block below the
     * ground. A villager in the water cannot get out of them. The fill gives each pond a way out: a block of ground in
     * the deep pond, and still water (sources) in the shallow pond. The ponds stay: their other water cells stay.
     */
    @GameTest(template = "arena_large", timeoutTicks = 20, batch = "ground_trap_fill_water", skyAccess = true)
    public static void waterHollowsGetAStepOut(GameTestHelper helper) {
        ground(helper);
        for (int x = 0; x < DEEP_SIZE; x++) {
            for (int z = 0; z < DEEP_SIZE; z++) {
                for (int y = 0; y < 2; y++) {
                    setQuietly(helper, DEEP_POND.offset(x, y, z), Blocks.WATER.defaultBlockState());
                }
                setQuietly(helper, DEEP_POND.offset(x, 2, z), Blocks.AIR.defaultBlockState());
            }
        }
        BlockState flowing = Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, FLOW_LEVEL);
        for (int x = 0; x < SHALLOW_SIZE; x++) {
            for (int z = 0; z < SHALLOW_SIZE; z++) {
                setQuietly(helper, SHALLOW_POND.offset(x, 0, z), flowing);
            }
        }
        GroundTrapFill.Report report = fillAndCheck(helper, List.of());
        helper.assertTrue(report.steps() == 2, "The fill must give one way out to each pond: " + report);
        int deepWater = water(helper, DEEP_POND.above(), DEEP_SIZE);
        helper.assertTrue(deepWater == DEEP_SIZE * DEEP_SIZE - 1, "The deep pond must keep all its water cells but "
                + "one: " + deepWater);
        int shallowWater = water(helper, SHALLOW_POND, SHALLOW_SIZE);
        helper.assertTrue(shallowWater == SHALLOW_SIZE * SHALLOW_SIZE, "The shallow pond must keep all its water "
                + "cells: " + shallowWater);
        for (int x = 0; x < SHALLOW_SIZE; x++) {
            for (int z = 0; z < SHALLOW_SIZE; z++) {
                helper.assertTrue(helper.getBlockState(SHALLOW_POND.offset(x, 0, z)).getFluidState().isSource(),
                        "The water of the shallow pond must be still water (sources)");
            }
        }
        helper.succeed();
    }

    /**
     * A cut of 2 blocks wide and {@value #DEPTH} blocks deep, closed at its 2 ends. A villager that falls into it
     * cannot climb out. The fill closes it at the level of its rim.
     */
    @GameTest(template = "arena_large", timeoutTicks = 20, batch = "ground_trap_fill_cut", skyAccess = true)
    public static void deepCutGetsAFloorAtItsRim(GameTestHelper helper) {
        ground(helper);
        for (int z = CUT_MIN_Z; z <= CUT_MAX_Z; z++) {
            for (int y = 1; y <= DEPTH; y++) {
                setQuietly(helper, new BlockPos(CUT_X, y, z), Blocks.AIR.defaultBlockState());
                setQuietly(helper, new BlockPos(CUT_X + 1, y, z), Blocks.AIR.defaultBlockState());
            }
        }
        fillAndCheck(helper, List.of());
        for (int z = CUT_MIN_Z; z <= CUT_MAX_Z; z++) {
            for (int x = CUT_X; x <= CUT_X + 1; x++) {
                helper.assertBlockPresent(Blocks.STONE, new BlockPos(x, DEPTH, z));
            }
        }
        helper.succeed();
    }

    /**
     * A cave under a house, with a mouth in its roof out of the house. A villager that falls into the mouth cannot
     * climb out. The fill closes the mouth at the level of the ground. It does not change the house.
     */
    @GameTest(template = "arena_large", timeoutTicks = 20, batch = "ground_trap_fill_cave", skyAccess = true)
    public static void caveMouthGetsACoverAtTheGround(GameTestHelper helper) {
        ground(helper);
        for (int x = 0; x < CAVE_SIZE; x++) {
            for (int z = 0; z < CAVE_SIZE; z++) {
                setQuietly(helper, CAVE.offset(x, 0, z), Blocks.AIR.defaultBlockState());
                setQuietly(helper, CAVE.offset(x, 1, z), Blocks.AIR.defaultBlockState());
            }
        }
        setQuietly(helper, MOUTH, Blocks.AIR.defaultBlockState());
        setQuietly(helper, MOUTH.above(), Blocks.AIR.defaultBlockState());
        // The house: walls of planks with a door hole, and a floor of planks at the level of the ground.
        BlockPos.betweenClosedStream(HOUSE.minX(), HOUSE.minY() - 1, HOUSE.minZ(), HOUSE.maxX(), HOUSE.maxY(),
                HOUSE.maxZ()).forEach(pos -> {
                    boolean wall = pos.getX() == HOUSE.minX() || pos.getX() == HOUSE.maxX()
                            || pos.getZ() == HOUSE.minZ() || pos.getZ() == HOUSE.maxZ();
                    boolean floor = pos.getY() == HOUSE.minY() - 1;
                    boolean door = pos.getX() == HOUSE.minX() && pos.getZ() == HOUSE.minZ() + 3
                            && pos.getY() < HOUSE.minY() + 2;
                    if ((wall || floor || pos.getY() == HOUSE.maxY()) && !door) {
                        setQuietly(helper, pos.immutable(), Blocks.OAK_PLANKS.defaultBlockState());
                    }
                });
        BoundingBox house = BoundingBox.fromCorners(helper.absolutePos(new BlockPos(HOUSE.minX(), HOUSE.minY() - 1,
                HOUSE.minZ())), helper.absolutePos(new BlockPos(HOUSE.maxX(), HOUSE.maxY(), HOUSE.maxZ())));
        fillAndCheck(helper, List.of(house));
        helper.assertBlockPresent(Blocks.STONE, MOUTH.above());
        helper.assertBlockPresent(Blocks.AIR, CAVE.offset(CAVE_SIZE / 2, 0, CAVE_SIZE / 2));
        BlockPos.betweenClosedStream(HOUSE.minX() + 1, HOUSE.minY(), HOUSE.minZ() + 1, HOUSE.maxX() - 1,
                HOUSE.maxY() - 1, HOUSE.maxZ() - 1).forEach(pos -> helper.assertBlockPresent(Blocks.AIR, pos));
        helper.succeed();
    }

    /**
     * A ground of sand on stone, with the cave and its mouth of {@link #caveMouthGetsACoverAtTheGround}, and a pond of
     * water sources, 2 blocks deep, 2 blocks below the ground. The cover of the mouth has a free block below it, and
     * the column of the cover of the pond starts on water. A block of sand there falls. With the solid rule, these
     * blocks are sandstone: after {@value #SETTLE_TICKS} ticks, the covers stay in place, and the scene has no trap and
     * no way into a trap. The top of the column of the pond is sand.
     */
    @GameTest(template = "arena_large", timeoutTicks = SETTLE_TICKS + 20, batch = "ground_trap_fill_sand",
            skyAccess = true)
    public static void sandCoversStayInPlace(GameTestHelper helper) {
        ground(helper);
        for (int x = 0; x < ARENA; x++) {
            for (int z = 0; z < ARENA; z++) {
                setQuietly(helper, new BlockPos(x, DEPTH, z), Blocks.SAND.defaultBlockState());
            }
        }
        for (int x = 0; x < CAVE_SIZE; x++) {
            for (int z = 0; z < CAVE_SIZE; z++) {
                setQuietly(helper, CAVE.offset(x, 0, z), Blocks.AIR.defaultBlockState());
                setQuietly(helper, CAVE.offset(x, 1, z), Blocks.AIR.defaultBlockState());
            }
        }
        setQuietly(helper, MOUTH, Blocks.AIR.defaultBlockState());
        setQuietly(helper, MOUTH.above(), Blocks.AIR.defaultBlockState());
        for (int x = 0; x < SAND_POND_SIZE; x++) {
            for (int z = 0; z < SAND_POND_SIZE; z++) {
                setQuietly(helper, SAND_POND.offset(x, 0, z), Blocks.WATER.defaultBlockState());
                setQuietly(helper, SAND_POND.offset(x, 1, z), Blocks.WATER.defaultBlockState());
                setQuietly(helper, SAND_POND.offset(x, 2, z), Blocks.AIR.defaultBlockState());
                setQuietly(helper, SAND_POND.offset(x, 3, z), Blocks.AIR.defaultBlockState());
            }
        }
        fillAndCheck(helper, List.of(), true, true);
        helper.runAtTickTime(SETTLE_TICKS, () -> {
            GroundTraps.Result after = find(helper, false);
            helper.assertTrue(after.trapCells() == 0 && after.entries().isEmpty(), "The covers of sand must stay in "
                    + "place: " + after.trapCells() + " trap cells, " + after.entries().size() + " ways in, "
                    + after.traps());
            helper.assertBlockPresent(Blocks.SANDSTONE, MOUTH.above());
            helper.assertBlockPresent(Blocks.SANDSTONE, SAND_POND.above());
            helper.assertBlockPresent(Blocks.SAND, SAND_POND.above(3));
            helper.succeed();
        });
    }

    /**
     * A ground of sand over a pond of water sources, 2 blocks deep: the sand hangs over the water. The heart holds the
     * hanging ground. The lowest sand of each column over the pond becomes sandstone, and the sand in the box of a
     * template piece stays the same. Then the test changes a block next to the sand, as a builder does. After
     * {@value #SETTLE_TICKS} ticks, the ground over the pond is in place, and the scene has no trap.
     */
    @GameTest(template = "arena_large", timeoutTicks = SETTLE_TICKS + 20, batch = "ground_trap_fill_hanging",
            skyAccess = true)
    public static void hangingSandStaysInPlace(GameTestHelper helper) {
        ground(helper);
        for (int x = 0; x < ARENA; x++) {
            for (int z = 0; z < ARENA; z++) {
                setQuietly(helper, new BlockPos(x, DEPTH - 1, z), Blocks.SAND.defaultBlockState());
                setQuietly(helper, new BlockPos(x, DEPTH, z), Blocks.SAND.defaultBlockState());
            }
        }
        for (int x = 0; x < DEEP_SIZE; x++) {
            for (int z = 0; z < DEEP_SIZE; z++) {
                setQuietly(helper, HANGING.offset(x, -1, z), Blocks.WATER.defaultBlockState());
                setQuietly(helper, HANGING.offset(x, -2, z), Blocks.WATER.defaultBlockState());
            }
        }
        BlockPos kept = HANGING.offset(DEEP_SIZE - 1, 0, DEEP_SIZE - 1);
        BlockPos corner = helper.absolutePos(BlockPos.ZERO);
        BoundingBox arena = BoundingBox.fromCorners(corner, corner.offset(ARENA - 1, 0, ARENA - 1));
        int held = HangingGround.hold(helper.getLevel(), helper.absolutePos(HEART), arena, area(helper),
                List.of(absolute(helper, BoundingBox.fromCorners(kept, kept))));
        helper.assertValueEqual(held, DEEP_SIZE * DEEP_SIZE - 1, "the number of held blocks");
        helper.assertBlockPresent(Blocks.SANDSTONE, HANGING);
        helper.assertBlockPresent(Blocks.SAND, HANGING.above());
        helper.assertBlockPresent(Blocks.SAND, kept);
        setQuietly(helper, kept, Blocks.SANDSTONE.defaultBlockState());
        helper.setBlock(HANGING.above(2), Blocks.STONE);
        helper.setBlock(HANGING.offset(-1, 1, 0), Blocks.STONE);
        helper.runAtTickTime(SETTLE_TICKS, () -> {
            for (int x = 0; x < DEEP_SIZE; x++) {
                for (int z = 0; z < DEEP_SIZE; z++) {
                    helper.assertBlockPresent(Blocks.SANDSTONE, HANGING.offset(x, 0, z));
                    helper.assertBlockPresent(Blocks.SAND, HANGING.offset(x, 1, z));
                }
            }
            GroundTraps.Result after = find(helper, false);
            helper.assertTrue(after.trapCells() == 0, "The ground over the pond must stay in place: "
                    + after.traps());
            helper.succeed();
        });
    }

    /**
     * A low bank of dry ground 2 blocks below the ground, next to a wide pond of sources at the same depth, with a
     * step out of the pond at its far end. The box of a tower with a stair covers the west half of the bank, as the
     * tower of the base town of seed {@code sqnew} (issue #1544). The check with no dry rule finds no trap: the bank
     * has a walk out across the pond. A villager on the bank has no way to the heart. With the exit rule, the bank is a
     * dry trap with covers in the box of the tower. It gets a stair of 1 block at its far end, 2 blocks from the box or
     * more. After the fill, the scene has no trap, the box of the tower does not change, and the villager has a way to
     * the heart.
     */
    @GameTest(template = "arena_large", timeoutTicks = WAY_TICKS + 20, batch = "ground_trap_fill_low_bank",
            skyAccess = true)
    public static void lowBankNextToAWidePondGetsAStair(GameTestHelper helper) {
        ground(helper);
        for (int x = BANK_MIN_X; x <= POND_MAX_X + 1; x++) {
            for (int z = STRIP_MIN_Z; z <= STRIP_MAX_Z; z++) {
                BlockState low = x <= BANK_MAX_X ? Blocks.STONE.defaultBlockState()
                        : x <= POND_MAX_X ? Blocks.WATER.defaultBlockState() : Blocks.STONE.defaultBlockState();
                setQuietly(helper, new BlockPos(x, DEPTH - 2, z), low);
                setQuietly(helper, new BlockPos(x, DEPTH - 1, z), x <= POND_MAX_X ? Blocks.AIR.defaultBlockState()
                        : Blocks.STONE.defaultBlockState());
                setQuietly(helper, new BlockPos(x, DEPTH, z), Blocks.AIR.defaultBlockState());
            }
        }
        setQuietly(helper, POND_STEP, Blocks.STONE.defaultBlockState());
        // The tower: a wall of stone bricks, and its stair up to a closed landing next to the low bank.
        for (int z = STRIP_MIN_Z; z <= STRIP_MAX_Z; z++) {
            for (int y = DEPTH - 1; y <= DEPTH + 4; y++) {
                setQuietly(helper, new BlockPos(4, y, z), Blocks.STONE_BRICKS.defaultBlockState());
                setQuietly(helper, new BlockPos(5, y, z), Blocks.STONE_BRICKS.defaultBlockState());
            }
        }
        setQuietly(helper, new BlockPos(6, DEPTH - 1, 20), Blocks.COBBLESTONE_STAIRS.defaultBlockState());
        setQuietly(helper, new BlockPos(6, DEPTH, 21), Blocks.COBBLESTONE_STAIRS.defaultBlockState());
        for (int y = DEPTH - 1; y <= DEPTH + 4; y++) {
            setQuietly(helper, new BlockPos(6, y, 22), Blocks.STONE_BRICKS.defaultBlockState());
        }
        Map<BlockPos, BlockState> tower = new HashMap<>();
        BlockPos.betweenClosedStream(TOWER).forEach(pos -> tower.put(pos.immutable(), helper.getBlockState(pos)));
        BlockPos heart = helper.absolutePos(HEART);
        GroundTraps.Result wet = find(helper, false);
        helper.assertTrue(wet.trapCells() == 0, "With no dry rule, the low bank must have a walk out across the "
                + "pond: " + wet.traps());
        GroundTrapFill.Report report = GroundTrapFill.fill(helper.getLevel(), heart, area(helper), WallZones.NONE,
                pos -> false, List.of(absolute(helper, TOWER)), true, Optional.empty(), true, true, true);
        GroundTraps.Result after = find(helper, true);
        helper.assertTrue(after.trapCells() == 0, "The fill must leave no trap cell: " + report + ", "
                + after.traps());
        helper.assertTrue(report.stairs() == 1, "The low bank must get one stair: " + report);
        tower.forEach((pos, state) -> helper.assertTrue(helper.getBlockState(pos).equals(state),
                "The fill must not change the tower and its stair: " + pos));
        int stairs = 0;
        for (int x = BANK_MIN_X; x <= BANK_MAX_X; x++) {
            for (int z = STRIP_MIN_Z; z <= STRIP_MAX_Z; z++) {
                if (helper.getBlockState(new BlockPos(x, DEPTH - 1, z)).is(Blocks.STONE)) {
                    stairs++;
                    helper.assertTrue(x >= TOWER.maxX() + GroundTrapFill.STAIR_ROOM, "The stair must be "
                            + GroundTrapFill.STAIR_ROOM + " blocks from the tower or more: " + x + " " + z);
                }
            }
        }
        helper.assertTrue(stairs == 1, "The stair out of the low bank must be one block: " + stairs);
        Villager villager = EntityType.VILLAGER.create(helper.getLevel(), EntitySpawnReason.MOB_SUMMONED);
        TestSupport.atTestEnd(helper, villager::discard);
        villager.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(ON_BANK)));
        helper.getLevel().addFreshEntity(villager);
        helper.runAtTickTime(WAY_TICKS, () -> {
            helper.assertTrue(FolkNavigation.hasWay(villager, heart, BlockedVillagers.HEART_DISTANCE),
                    "A villager on the low bank must have a way to the heart after the fill");
            helper.succeed();
        });
    }

    /**
     * A dry cut, 2 blocks wide and 2 blocks deep, closed at its 2 ends, with the box of a building over its north end.
     * The covers of the north end are in the box. With the exit rule, the cut gets a stair of 1 block at its south end,
     * far from the box, and no cover. After the fill, no cell is a trap and the box does not change.
     */
    @GameTest(template = "arena_large", timeoutTicks = 20, batch = "ground_trap_fill_dry_cut", skyAccess = true)
    public static void coverInABoxGetsAStairAtTheFarEnd(GameTestHelper helper) {
        ground(helper);
        for (int z = DRY_CUT_MIN_Z; z <= DRY_CUT_MAX_Z; z++) {
            for (int y = DEPTH - 1; y <= DEPTH; y++) {
                setQuietly(helper, new BlockPos(DRY_CUT_X, y, z), Blocks.AIR.defaultBlockState());
                setQuietly(helper, new BlockPos(DRY_CUT_X + 1, y, z), Blocks.AIR.defaultBlockState());
            }
        }
        GroundTrapFill.Report report = fillAndCheck(helper, List.of(absolute(helper, BUILDING)), true, true, true);
        helper.assertTrue(report.stairs() == 1 && report.covers() == 0, "The cut must get one stair and no cover: "
                + report);
        BlockPos.betweenClosedStream(DRY_CUT_X, DEPTH - 1, BUILDING.minZ(), DRY_CUT_X + 1, DEPTH, BUILDING.maxZ())
                .forEach(pos -> helper.assertBlockPresent(Blocks.AIR, pos));
        int south = 0;
        for (int z = BUILDING.maxZ() + GroundTrapFill.STAIR_ROOM; z <= DRY_CUT_MAX_Z; z++) {
            for (int x = DRY_CUT_X; x <= DRY_CUT_X + 1; x++) {
                if (helper.getBlockState(new BlockPos(x, DEPTH - 1, z)).is(Blocks.STONE)) {
                    south++;
                }
            }
        }
        helper.assertTrue(south == 1, "The stair must be one block far from the building: " + south);
        helper.succeed();
    }

    /**
     * The mouth of a wide and deep cave: a hole of {@value #WIDE_SIZE} x {@value #WIDE_SIZE} blocks,
     * {@value #WIDE_DEPTH} blocks deep. The covers go on across the hole: 1 round closes it at the level of its rim.
     */
    @GameTest(template = "arena_large", timeoutTicks = 20, batch = "ground_trap_fill_wide", skyAccess = true)
    public static void wideDeepHoleClosesInOneRound(GameTestHelper helper) {
        TestSupport.buildFloor(helper, ARENA);
        for (int x = 0; x < ARENA; x++) {
            for (int z = 0; z < ARENA; z++) {
                boolean hole = x >= WIDE_MIN && x < WIDE_MIN + WIDE_SIZE && z >= WIDE_MIN && z < WIDE_MIN + WIDE_SIZE;
                for (int y = 1; y <= WIDE_DEPTH && !hole; y++) {
                    setQuietly(helper, new BlockPos(x, y, z), Blocks.STONE.defaultBlockState());
                }
            }
        }
        TestSupport.atTestEnd(helper, () -> BlockPos.betweenClosedStream(helper.absolutePos(new BlockPos(0, 1, 0)),
                helper.absolutePos(new BlockPos(ARENA - 1, WIDE_DEPTH, ARENA - 1))).forEach(pos -> helper.getLevel()
                        .setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS)));
        GroundTrapFill.Report report = GroundTrapFill.fill(helper.getLevel(),
                helper.absolutePos(new BlockPos(3, WIDE_DEPTH + 1, 3)), area(helper), WallZones.NONE, pos -> false,
                List.of(), true);
        helper.assertTrue(report.before() == WIDE_SIZE * WIDE_SIZE && report.after() == 0 && report.rounds() == 1
                && report.covers() == WIDE_SIZE * WIDE_SIZE, "1 round must close the hole: " + report);
        for (int x = 0; x < WIDE_SIZE; x++) {
            for (int z = 0; z < WIDE_SIZE; z++) {
                BlockPos lid = new BlockPos(WIDE_MIN + x, WIDE_DEPTH, WIDE_MIN + z);
                helper.assertTrue(!helper.getBlockState(lid).isAir() && helper.getBlockState(lid.below()).isAir()
                        && helper.getBlockState(lid.above()).isAir(),
                        "A cover must be at the level of the rim: " + lid);
            }
        }
        helper.succeed();
    }

    /**
     * A low place in the columns of a tower with no block, next to its stair: the terrain is there. The fill closes the
     * low place, also in the box of the tower, and each block of the tower stays.
     */
    @GameTest(template = "arena_large", timeoutTicks = 20, batch = "ground_trap_fill_tower", skyAccess = true)
    public static void lowPlaceNextToTheStairOfATowerCloses(GameTestHelper helper) {
        ground(helper);
        ServerLevel level = helper.getLevel();
        VillageReference reference = new VillageReference(List.of(new VillageReference.Piece(TOWER_TEMPLATE,
                helper.absolutePos(new BlockPos(12, DEPTH, 12)), Rotation.NONE)),
                List.of(), Optional.of(absolute(helper, new BoundingBox(0, 1, 0, ARENA - 1, DEPTH + 12, ARENA - 1))));
        StructureTemplate template = level.getStructureManager().get(TOWER_TEMPLATE).orElseThrow();
        TemplatePieces pieces = TemplatePieces.of(level.getStructureManager(), reference);
        BoundingBox box = pieces.boxes().getFirst();
        template.placeInWorld(level, reference.pieces().getFirst().origin(), reference.pieces().getFirst().origin(),
                new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS);
        TestSupport.atTestEnd(helper, () -> BlockPos.betweenClosedStream(box).forEach(pos -> level.setBlock(pos,
                Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS)));
        int low = helper.absolutePos(new BlockPos(0, 1, 0)).getY();
        int dug = 0;
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                int column = x;
                int row = z;
                if (IntStream.rangeClosed(box.minY(), box.maxY()).noneMatch(y -> pieces.contains(new BlockPos(column, y,
                        row)))) {
                    dug++;
                    for (int y = low; y < low + DEPTH; y++) {
                        level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
        Map<BlockPos, BlockState> before = new HashMap<>();
        BlockPos.betweenClosedStream(box).map(BlockPos::immutable).filter(pieces::contains)
                .forEach(pos -> before.put(pos, level.getBlockState(pos)));
        GroundTrapFill.Report report = GroundTrapFill.fill(level, helper.absolutePos(HEART), reference, true,
                false, true,
                true, true);
        helper.assertTrue(dug > 4 && report.before() > 0 && report.after() == 0, "The low place of " + dug
                + " columns must close: " + report);
        before.forEach((pos, state) -> helper.assertTrue(level.getBlockState(pos).equals(state),
                "The tower must stay: " + pos + " " + state));
        helper.succeed();
    }

    /** The box of a scene in the coordinates of the level. */
    private static BoundingBox absolute(GameTestHelper helper, BoundingBox box) {
        return BoundingBox.fromCorners(helper.absolutePos(new BlockPos(box.minX(), box.minY(), box.minZ())),
                helper.absolutePos(new BlockPos(box.maxX(), box.maxY(), box.maxZ())));
    }

    /** Checks the scene, fills its traps with no column rule, and checks that no trap stays. */
    private static GroundTrapFill.Report fillAndCheck(GameTestHelper helper, List<BoundingBox> keep) {
        return fillAndCheck(helper, keep, false);
    }

    /** Checks the scene, fills its traps with no solid rule, and checks that no trap stays. */
    private static GroundTrapFill.Report fillAndCheck(GameTestHelper helper, List<BoundingBox> keep,
            boolean columns) {
        return fillAndCheck(helper, keep, columns, false);
    }

    /** Checks the scene, fills its traps with no exit rule, and checks that no trap stays. */
    private static GroundTrapFill.Report fillAndCheck(GameTestHelper helper, List<BoundingBox> keep,
            boolean columns, boolean solid) {
        return fillAndCheck(helper, keep, columns, solid, false);
    }

    /** Checks the scene, fills its traps, and checks that no trap stays. */
    private static GroundTrapFill.Report fillAndCheck(GameTestHelper helper, List<BoundingBox> keep,
            boolean columns, boolean solid, boolean exits) {
        GroundTraps.Result before = find(helper, exits);
        helper.assertTrue(before.trapCells() > 0, "The scene must have trap cells");
        GroundTrapFill.Report report = GroundTrapFill.fill(helper.getLevel(), helper.absolutePos(HEART), area(helper),
                WallZones.NONE, pos -> false, keep, true, Optional.empty(), columns, solid, exits);
        GroundTraps.Result after = find(helper, exits);
        helper.assertTrue(after.trapCells() == 0, "The fill must leave no trap cell: " + report + ", "
                + after.traps());
        return report;
    }

    /** The check of the ground traps of the scene, with the dry rule as an option. */
    private static GroundTraps.Result find(GameTestHelper helper, boolean dry) {
        return GroundTraps.find(helper.getLevel(), helper.absolutePos(HEART), area(helper), WallZones.NONE,
                pos -> false, dry);
    }

    /** The columns of the arena. */
    private static GroundTraps.Area area(GameTestHelper helper) {
        BlockPos corner = helper.absolutePos(BlockPos.ZERO);
        return (x, z) -> x >= corner.getX() && x < corner.getX() + ARENA && z >= corner.getZ()
                && z < corner.getZ() + ARENA;
    }

    /** The number of water blocks in a square layer. */
    private static int water(GameTestHelper helper, BlockPos corner, int size) {
        int count = 0;
        for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
                if (helper.getBlockState(corner.offset(x, 0, z)).getFluidState().is(FluidTags.WATER)) {
                    count++;
                }
            }
        }
        return count;
    }

    /** Builds the ground of stone. The blocks go away at the end of the test. */
    private static void ground(GameTestHelper helper) {
        TestSupport.buildFloor(helper, ARENA);
        for (int x = 0; x < ARENA; x++) {
            for (int z = 0; z < ARENA; z++) {
                for (int y = 1; y <= DEPTH; y++) {
                    setQuietly(helper, new BlockPos(x, y, z), Blocks.STONE.defaultBlockState());
                }
            }
        }
        TestSupport.atTestEnd(helper, () -> {
            BlockPos first = helper.absolutePos(new BlockPos(0, 1, 0));
            BlockPos last = helper.absolutePos(new BlockPos(ARENA - 1, GROUND + 4, ARENA - 1));
            BlockPos.betweenClosedStream(first, last).forEach(pos -> helper.getLevel().setBlock(pos,
                    Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
        });
    }

    /** Sets a block with no update of the blocks next to it: the flowing water does not spread before the fill. */
    private static void setQuietly(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.getLevel().setBlock(helper.absolutePos(pos), state, Block.UPDATE_CLIENTS);
    }
}
