package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.village.FolkNavigation;
import io.github.nicolasgoyon.folkhold.world.village.VillageHomes;
import io.github.nicolasgoyon.folkhold.world.village.structure.HoleFillPiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillagePlanVersion;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests for a low building next to a slope at the height of its roof, as the low cottage of the village of the
 * sleep survey (issues #1496 and #1498). The building stands on the floor of the arena. Its eave is a row of stairs
 * {@value #EAVE_Y} blocks above the floor, on the east side of its box. The slope east of the building has its top at
 * the height of the eave, with a gap of 1 block between them. At the south-east corner, the slope is 1 block higher
 * and touches the corner of the eave on a diagonal.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HighGroundGameTests {
    /** The Y of the eave: a row of stairs on the walls of the building. */
    private static final int EAVE_Y = 5;
    /** The feet of a villager on the eave. */
    private static final int EAVE_FEET = EAVE_Y + 1;
    /** The X of the walls of the building, from the west side. */
    private static final int WALL_MIN_X = 2;
    private static final int WALL_MAX_X = 5;
    /** The X of the eave: the east side of the box of the building. */
    private static final int EAVE_X = 6;
    private static final int BUILDING_MIN_Z = 3;
    private static final int BUILDING_MAX_Z = 10;
    /** The X of the gap of 1 block between the eave and the slope. */
    private static final int GAP_X = 7;
    /** The X of the slope, from its west side. */
    private static final int SLOPE_MIN_X = 8;
    private static final int SLOPE_MAX_X = 13;
    private static final int SLOPE_MAX_Z = 14;
    /** The head of the bed of the villager, on the floor south-west of the building. */
    private static final BlockPos BED_HEAD = new BlockPos(2, 1, 13);
    /** The position of the villager on the eave. */
    private static final BlockPos ON_EAVE = new BlockPos(EAVE_X, EAVE_FEET, 6);
    /** The checks of the heart call the rule of the beds with no way at this interval, in ticks. */
    private static final int HEART_CHECK_TICKS = 40;
    private static final long NIGHT = 14000L;
    /** The test of the villager on the eave waits this number of ticks at most. */
    private static final int EAVE_TICKS = 1600;
    /** The level of the slowness that keeps the villager still. */
    private static final int STILL_SLOWNESS = 9;
    /** The height of the jump of the villager at the check of its way, in blocks. */
    private static final double JUMP = 0.5;

    private HighGroundGameTests() {
    }

    /**
     * The hole fill piece of the building cuts the high terrain next to it (see {@link HoleFillPiece}).
     *
     * <ul>
     *   <li>With the piece of the plan version before {@link PlanVersion#HIGH_GROUND}, the slope stays at the height
     *       of the eave, 2 blocks from the box or nearer: the test checks this. Thus the test fails with no cut.</li>
     *   <li>With the piece of the last plan version, no terrain 2 blocks from the box or nearer is 1 block lower than
     *       the feet on the eave, or higher. The terrain 3 blocks from the box does not change: the cut is the
     *       smallest that keeps a slope of 1 block for each block. The new top of a cut column of grass is grass.</li>
     * </ul>
     */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "high_ground_cut")
    public static void slopeNextToALowRoofIsCut(GameTestHelper helper) {
        scene(helper);
        BoundingBox box = buildingBox(helper);
        int version = VillagePlanVersion.current();
        try {
            VillagePlanVersion.set(PlanVersion.HIGH_GROUND - 1);
            place(helper, new HoleFillPiece(box, box.minY(), List.of()));
        } finally {
            VillagePlanVersion.set(version);
        }
        List<BlockPos> high = highGround(helper);
        helper.assertFalse(high.isEmpty(), "With the earlier plan version, the slope must stay at the height of the "
                + "eave");

        HoleFillPiece piece = new HoleFillPiece(box, box.minY(), List.of());
        helper.assertTrue(piece.cuts(), "The piece of a building with a roof must cut the high terrain");
        place(helper, piece);
        high = highGround(helper);
        helper.assertTrue(high.isEmpty(), "No terrain near the box must be at the height of the eave: " + high);
        for (int z = 0; z <= SLOPE_MAX_Z; z++) {
            helper.assertBlockPresent(Blocks.GRASS_BLOCK, new BlockPos(SLOPE_MIN_X + 1, EAVE_Y, z));
        }
        helper.assertBlockPresent(Blocks.GRASS_BLOCK, new BlockPos(GAP_X, 1, BUILDING_MAX_Z + 1));
        helper.assertBlockPresent(Blocks.AIR, new BlockPos(GAP_X, 2, BUILDING_MAX_Z + 1));
        helper.assertBlockPresent(Blocks.GRASS_BLOCK, new BlockPos(SLOPE_MIN_X, 2, BUILDING_MAX_Z));
        helper.assertBlockPresent(Blocks.AIR, new BlockPos(SLOPE_MIN_X, 3, BUILDING_MAX_Z));
        helper.succeed();
    }

    /**
     * At night, a still villager on the eave has no way to its bed. The eave is a place with no walk out: the path
     * finder plans no step over the gap of 1 block, and the drop to the floor is too deep for a path. The rule of the
     * beds with no way (see {@link VillageHomes#reroute}) moves the villager down to the floor next to the eave (see
     * {@link FolkNavigation#stepDown}), and the villager keeps its bed. The drop does not hurt the villager. With no
     * drop, the rule takes the bed of the villager, as in the village of the sleep survey: the test then fails.
     */
    @GameTest(template = "arena", timeoutTicks = EAVE_TICKS, batch = "high_ground_eave")
    public static void villagerOnAnEaveDropsAndKeepsItsBed(GameTestHelper helper) {
        scene(helper);
        TestSupport.setDayTimeForTest(helper, NIGHT);
        ServerLevel level = helper.getLevel();
        placeBed(helper, BED_HEAD);
        BlockPos bed = helper.absolutePos(BED_HEAD);
        Villager villager = helper.spawn(EntityType.VILLAGER, ON_EAVE);
        TestSupport.atTestEnd(helper, villager::discard);
        villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, helper.absolutePos(BlockPos.ZERO).asLong());
        claimBed(level, villager, bed);
        villager.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, EAVE_TICKS, STILL_SLOWNESS));
        float health = villager.getHealth();
        Map<BlockPos, Long> noWay = new HashMap<>();
        Map<UUID, VillageHomes.Watch> watches = new HashMap<>();
        helper.onEachTick(() -> {
            if (level.getGameTime() % HEART_CHECK_TICKS == 0) {
                VillageHomes.reroute(level, List.of(villager), List.of(bed), noWay, watches);
            }
        });
        int floorFeet = helper.absolutePos(new BlockPos(0, 1, 0)).getY();
        helper.succeedWhen(() -> {
            helper.assertTrue(bedOf(level, villager).filter(bed::equals).isPresent(),
                    "The villager must keep its bed: " + describe(helper, villager));
            helper.assertTrue(noWay.isEmpty(), "The bed must keep its place: " + noWay);
            helper.assertTrue(villager.onGround() && villager.blockPosition().getY() == floorFeet,
                    "The villager must stand on the floor: " + describe(helper, villager));
            helper.assertTrue(villager.getHealth() >= health, "The drop must not hurt the villager: "
                    + villager.getHealth() + " of " + health);
        });
    }

    /**
     * At night, a still villager on the eave that is in the air at the check of its way keeps its bed (issue #1531).
     * The path finder does not search for a villager that is not on the ground, for example in a jump (see
     * {@link FolkNavigation#canSearch}). Also, a villager in the air does not drop (see
     * {@link FolkNavigation#stepDown}). Thus the rule of the beds with no way (see {@link VillageHomes#reroute}) does
     * not check this villager. Its watch stays, and the next check on the ground drops it to the floor next to the
     * eave. With a check in the air, the rule takes the bed of the villager: the test then fails.
     */
    @GameTest(template = "arena", timeoutTicks = EAVE_TICKS, batch = "high_ground_eave_jump")
    public static void villagerInAJumpOnAnEaveKeepsItsBed(GameTestHelper helper) {
        scene(helper);
        TestSupport.setDayTimeForTest(helper, NIGHT);
        ServerLevel level = helper.getLevel();
        placeBed(helper, BED_HEAD);
        BlockPos bed = helper.absolutePos(BED_HEAD);
        Villager villager = helper.spawn(EntityType.VILLAGER, ON_EAVE);
        TestSupport.atTestEnd(helper, villager::discard);
        villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, helper.absolutePos(BlockPos.ZERO).asLong());
        claimBed(level, villager, bed);
        villager.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, EAVE_TICKS, STILL_SLOWNESS));
        Map<BlockPos, Long> noWay = new HashMap<>();
        Map<UUID, VillageHomes.Watch> watches = new HashMap<>();
        int floorFeet = helper.absolutePos(new BlockPos(0, 1, 0)).getY();
        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertTrue(villager.onGround(), "The villager must stand on the eave: "
                            + describe(helper, villager));
                    helper.assertTrue(villager.getBrain().isActive(Activity.REST), "The villager must rest");
                })
                .thenExecute(() -> {
                    // The villager is still on the eave for the time of a watch. Then it jumps.
                    watches.put(villager.getUUID(), new VillageHomes.Watch(villager.blockPosition().immutable(),
                            level.getGameTime() - VillageHomes.STILL_TICKS));
                    villager.setPos(villager.getX(), villager.getY() + JUMP, villager.getZ());
                    villager.setOnGround(false);
                    helper.assertFalse(FolkNavigation.canSearch(villager), "The navigation must not search for a "
                            + "villager in the air");
                    VillageHomes.reroute(level, List.of(villager), List.of(bed), noWay, watches);
                    helper.assertTrue(bedOf(level, villager).filter(bed::equals).isPresent(),
                            "A villager in the air must keep its bed: " + describe(helper, villager));
                    helper.assertTrue(noWay.isEmpty(), "The bed must keep its place: " + noWay);
                    helper.assertTrue(watches.containsKey(villager.getUUID()), "The watch of the villager must stay");
                })
                .thenWaitUntil(() -> helper.assertTrue(villager.onGround(), "The villager must land on the eave: "
                        + describe(helper, villager)))
                .thenExecute(() -> {
                    helper.assertTrue(FolkNavigation.canSearch(villager), "The navigation must search for a "
                            + "villager on the ground");
                    VillageHomes.reroute(level, List.of(villager), List.of(bed), noWay, watches);
                    helper.assertTrue(bedOf(level, villager).filter(bed::equals).isPresent(),
                            "The villager must keep its bed: " + describe(helper, villager));
                    helper.assertTrue(noWay.isEmpty(), "The bed must keep its place: " + noWay);
                    helper.assertTrue(villager.blockPosition().getY() == floorFeet, "On the ground, the next check "
                            + "must drop the villager to the floor: " + describe(helper, villager));
                })
                .thenSucceed();
    }

    /**
     * Builds the building, its eave and the slope on the floor of the arena. The building has walls of stone bricks
     * and a flat roof at the height of the eave. The space under the eave is free.
     */
    private static void scene(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        for (int x = 0; x < TestSupport.ARENA_SIZE; x++) {
            for (int z = 0; z < TestSupport.ARENA_SIZE; z++) {
                for (int y = 1; y <= EAVE_Y + 3; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
        for (int x = WALL_MIN_X; x <= WALL_MAX_X; x++) {
            for (int z = BUILDING_MIN_Z; z <= BUILDING_MAX_Z; z++) {
                for (int y = 1; y <= EAVE_Y; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.STONE_BRICKS);
                }
            }
        }
        for (int z = BUILDING_MIN_Z; z <= BUILDING_MAX_Z; z++) {
            helper.setBlock(new BlockPos(EAVE_X, EAVE_Y, z), Blocks.OAK_STAIRS.defaultBlockState()
                    .setValue(StairBlock.FACING, Direction.WEST));
        }
        for (int x = SLOPE_MIN_X; x <= SLOPE_MAX_X; x++) {
            for (int z = 0; z <= SLOPE_MAX_Z; z++) {
                column(helper, x, z, EAVE_Y);
            }
        }
        column(helper, GAP_X, BUILDING_MAX_Z + 1, EAVE_Y + 1);
    }

    /** A column of dirt from the floor up to a top of grass. */
    private static void column(GameTestHelper helper, int x, int z, int top) {
        for (int y = 1; y <= top; y++) {
            helper.setBlock(new BlockPos(x, y, z), y == top ? Blocks.GRASS_BLOCK : Blocks.DIRT);
        }
    }

    /** The box of the building: its walls and its eave, from the floor (its ground) up to 1 block above the eave. */
    private static BoundingBox buildingBox(GameTestHelper helper) {
        return BoundingBox.fromCorners(helper.absolutePos(new BlockPos(WALL_MIN_X, 0, BUILDING_MIN_Z)),
                helper.absolutePos(new BlockPos(EAVE_X, EAVE_Y + 1, BUILDING_MAX_Z)));
    }

    /**
     * The columns 2 blocks from the box of the building or nearer with a top of terrain 1 block lower than the feet on
     * the eave, or higher. A villager on such a column can step or fall onto the eave.
     */
    private static List<BlockPos> highGround(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<BlockPos> high = new ArrayList<>();
        for (int x = WALL_MIN_X - 2; x <= EAVE_X + 2; x++) {
            for (int z = BUILDING_MIN_Z - 2; z <= BUILDING_MAX_Z + 2; z++) {
                boolean inBox = x >= WALL_MIN_X && x <= EAVE_X && z >= BUILDING_MIN_Z && z <= BUILDING_MAX_Z;
                if (inBox) {
                    continue;
                }
                int top = EAVE_Y + 3;
                while (top > 0 && level.getBlockState(helper.absolutePos(new BlockPos(x, top, z))).isAir()) {
                    top--;
                }
                if (top + 1 >= EAVE_FEET - 1) {
                    high.add(new BlockPos(x, top, z));
                }
            }
        }
        return high;
    }

    private static void placeBed(GameTestHelper helper, BlockPos head) {
        helper.setBlock(head.west(), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST)
                .setValue(BedBlock.PART, BedPart.FOOT));
        helper.setBlock(head, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST)
                .setValue(BedBlock.PART, BedPart.HEAD));
    }

    private static void claimBed(ServerLevel level, Villager villager, BlockPos bed) {
        BlockPos taken = level.getPoiManager()
                .take(type -> type.is(PoiTypes.HOME), (type, pos) -> pos.equals(bed), bed, 1)
                .orElseThrow(() -> new GameTestAssertException("The bed at " + bed.toShortString()
                        + " must have a free ticket"));
        villager.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), taken));
    }

    private static Optional<BlockPos> bedOf(ServerLevel level, Villager villager) {
        return villager.getBrain().getMemory(MemoryModuleType.HOME)
                .filter(home -> home.dimension().equals(level.dimension())).map(GlobalPos::pos);
    }

    private static String describe(GameTestHelper helper, Villager villager) {
        return "villager at " + villager.blockPosition().subtract(helper.absolutePos(BlockPos.ZERO)).toShortString()
                + " (y " + villager.getY() + "), on ground " + villager.onGround() + ", home "
                + bedOf(helper.getLevel(), villager).map(BlockPos::toShortString).orElse("none");
    }

    /** Places the blocks of a piece in the level, in all its box. */
    private static void place(GameTestHelper helper, StructurePiece piece) {
        ServerLevel level = helper.getLevel();
        BlockPos pivot = piece.getBoundingBox().getCenter();
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(),
                piece.getBoundingBox(), new ChunkPos(pivot), pivot);
    }
}
