package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.construction.VillageRescues;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.registry.ModProfessions;
import io.github.nicolasgoyon.folkhold.world.village.BlockedVillagers;
import io.github.nicolasgoyon.folkhold.world.village.StrandedVillagers;
import io.github.nicolasgoyon.folkhold.world.village.VillageHomes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;

/**
 * In-game tests of the move of a stranded villager out of a place with no way (see {@link StrandedVillagers}). Each
 * test does the work of the check of the heart: the update of the blocked villagers, the rule of the beds with no way
 * (see {@link VillageHomes#reroute}), the rescues and the moves, in this order.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class StrandedVillagerGameTests {
    private static final int ARENA = 32;
    /** The lower corner of the inside of the first pit: a square of 2 x 2 blocks on the floor. */
    private static final BlockPos PIT = new BlockPos(5, 1, 5);
    /** The lower corner of the inside of the second pit, 3 blocks east of the first pit. */
    private static final BlockPos SECOND_PIT = new BlockPos(8, 1, 5);
    private static final int PIT_SIZE = 2;
    /** The walls of a pit are this number of blocks high: a rescue of a builder has a plan. */
    private static final int PIT_DEPTH = 3;
    private static final BlockPos HEART = new BlockPos(24, 1, 24);
    private static final BlockPos BED = new BlockPos(20, 1, 10);
    private static final BlockPos BUILDER_BED = new BlockPos(20, 1, 16);
    /** The heart checks its villagers each this number of ticks. */
    private static final int CHECK_TICKS = 40;
    private static final long MIDNIGHT = 18000L;
    /** A villager gets out of a pit in this time: the detection, the wait and the move. */
    private static final int OUT_TICKS = BlockedVillagers.STILL_TICKS + BlockedVillagers.SEARCH_TICKS
            + StrandedVillagers.WAIT_TICKS + 400;
    /** A villager walks to its bed and lies down in this time after the move. */
    private static final int SLEEP_TICKS = 600;
    private static final int STILL_SLOWNESS = 9;

    private StrandedVillagerGameTests() {
    }

    /**
     * At night, a villager in a pit of 3 blocks has no way to its bed and to the heart. The builder of the village
     * sleeps: the rescue of the villager waits for a builder. The villager keeps its bed (the place is the cause), it
     * moves near its bed after the wait, and it sleeps in its bed. The builder does not wake up for a rescue. With no
     * move, the villager stays in the pit all night: the test then fails.
     */
    @GameTest(template = "arena_large", timeoutTicks = OUT_TICKS + SLEEP_TICKS, batch = "stranded_night",
            skyAccess = true)
    public static void villagerInAPitAtNightSleepsInItsBed(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TestSupport.buildFloor(helper, ARENA);
        pit(helper, PIT, PIT_DEPTH);
        helper.onEachTick(() -> TestSupport.setDayTimeForTest(helper, MIDNIGHT));
        VillageHeartBlockEntity heart = heart(helper);
        BlockPos bed = bed(helper, BED);
        BlockPos builderBed = bed(helper, BUILDER_BED);
        Villager builder = villager(helper, heart, BUILDER_BED.west(2), ModProfessions.BUILDER.get());
        claimBed(helper, level, builder, builderBed);
        builder.startSleeping(builderBed);
        Villager penned = villager(helper, heart, PIT, ModProfessions.INHABITANT.get());
        claimBed(helper, level, penned, bed);
        Check check = new Check(helper, heart, List.of(penned, builder), Map.of(penned, bed, builder, builderBed));
        helper.onEachTick(() -> helper.assertFalse(heart.rescues().isReached(penned.getUUID()),
                "No builder must rescue the villager at night: the builder sleeps " + builder.isSleeping()));
        helper.succeedWhen(() -> {
            helper.assertTrue(bedOf(level, penned).filter(bed::equals).isPresent(), "The villager must keep its bed: "
                    + describe(helper, penned));
            helper.assertTrue(penned.isSleeping() && penned.getSleepingPos().filter(bed::equals).isPresent(),
                    "The villager must sleep in its bed: " + describe(helper, penned) + ", moves " + check.moves);
            helper.assertTrue(check.moves == 1, "The villager must move one time: " + check.moves);
            helper.assertTrue(check.nearBed, "The villager must move near its bed: " + check.movedTo);
        });
    }

    /**
     * In the day, a builder in a pit of 3 blocks is the only builder of the village. A builder is not the builder of
     * its own rescue: the rescue waits for a builder. The builder moves near its bed after the wait, and has a way to
     * its bed. With no move, or with a rescue by the blocked builder, the test fails.
     */
    @GameTest(template = "arena_large", timeoutTicks = OUT_TICKS, batch = "stranded_builder", skyAccess = true)
    public static void blockedBuilderWithNoOtherBuilderGetsOut(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TestSupport.buildFloor(helper, ARENA);
        pit(helper, PIT, PIT_DEPTH);
        VillageHeartBlockEntity heart = heart(helper);
        BlockPos bed = bed(helper, BUILDER_BED);
        Villager builder = villager(helper, heart, PIT, ModProfessions.BUILDER.get());
        claimBed(helper, level, builder, bed);
        Check check = new Check(helper, heart, List.of(builder), Map.of(builder, bed));
        helper.onEachTick(() -> helper.assertFalse(heart.rescues().isReached(builder.getUUID()),
                "The blocked builder must not rescue itself: rescue " + heart.rescues().state()));
        helper.succeedWhen(() -> {
            helper.assertTrue(check.moves == 1, "The builder must move out of the pit one time: "
                    + describe(helper, builder) + ", moves " + check.moves);
            helper.assertTrue(isOut(helper, builder, PIT), "The builder must be out of the pit: "
                    + describe(helper, builder));
            helper.assertTrue(builder.blockPosition().closerThan(bed, StrandedVillagers.GUARD_DISTANCE),
                    "The builder must be near its bed: " + describe(helper, builder));
        });
    }

    /**
     * A villager moves out of a pit with no plan of a rescue. Then it gets into a second pit, 3 blocks from the first
     * pit, and is blocked again. The time of a move again (see {@link StrandedVillagers#MOVE_TICKS}) is over, but the
     * second pit is {@value StrandedVillagers#GUARD_DISTANCE} blocks from the first pit or nearer: the villager does
     * not move again. Thus a villager that goes back into the same place gets no loop of moves.
     */
    @GameTest(template = "arena_large", timeoutTicks = 2 * OUT_TICKS + 400, batch = "stranded_guard",
            skyAccess = true)
    public static void villagerBlockedAgainNearItsLastMoveDoesNotMoveAgain(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TestSupport.buildFloor(helper, ARENA);
        pit(helper, PIT, PIT_DEPTH);
        pit(helper, SECOND_PIT, PIT_DEPTH);
        VillageHeartBlockEntity heart = heart(helper);
        BlockPos bed = bed(helper, BED);
        Villager penned = villager(helper, heart, PIT, ModProfessions.INHABITANT.get());
        claimBed(helper, level, penned, bed);
        Check check = new Check(helper, heart, List.of(penned), Map.of(penned, bed));
        long[] blockedAgainAt = {-1};
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(check.moves == 1, "The villager must move out of the first "
                        + "pit: " + describe(helper, penned)))
                .thenWaitUntil(() -> helper.assertFalse(check.blocked.isBlocked(penned.getUUID()), "The next check "
                        + "must see the villager out of the first pit"))
                .thenExecute(() -> {
                    helper.assertTrue(isOut(helper, penned, PIT), "The villager must be out of the first pit: "
                            + describe(helper, penned));
                    // The time of a move again is over at the next check.
                    check.shift += StrandedVillagers.MOVE_TICKS;
                    penned.teleportTo(helper.absolutePos(SECOND_PIT).getX() + 0.5,
                            helper.absolutePos(SECOND_PIT).getY(), helper.absolutePos(SECOND_PIT).getZ() + 0.5);
                    penned.getNavigation().stop();
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(check.blocked.isBlocked(penned.getUUID()), "The villager must be blocked in "
                            + "the second pit: " + describe(helper, penned));
                    blockedAgainAt[0] = level.getGameTime();
                })
                .thenWaitUntil(() -> helper.assertTrue(level.getGameTime() - blockedAgainAt[0]
                        > StrandedVillagers.WAIT_TICKS + 2 * CHECK_TICKS, "Wait"))
                .thenExecute(() -> {
                    helper.assertTrue(check.moves == 1, "The villager must not move again near its last move: "
                            + describe(helper, penned) + ", moves " + check.moves);
                    helper.assertFalse(isOut(helper, penned, SECOND_PIT), "The villager must stay in the second pit: "
                            + describe(helper, penned));
                })
                .thenSucceed();
    }

    /**
     * A still villager in a hollow of 1 block has a way to the heart: it is not blocked, and it never moves. The test
     * runs for the time of a move out of a pit.
     */
    @GameTest(template = "arena_large", timeoutTicks = OUT_TICKS + 200, batch = "stranded_not_blocked",
            skyAccess = true)
    public static void villagerThatIsNotBlockedNeverMoves(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TestSupport.buildFloor(helper, ARENA);
        pit(helper, PIT, 1);
        VillageHeartBlockEntity heart = heart(helper);
        BlockPos bed = bed(helper, BED);
        Villager still = villager(helper, heart, PIT, ModProfessions.INHABITANT.get());
        claimBed(helper, level, still, bed);
        still.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, OUT_TICKS + 200, STILL_SLOWNESS));
        Check check = new Check(helper, heart, List.of(still), Map.of(still, bed));
        BlockPos start = helper.absolutePos(PIT);
        helper.onEachTick(() -> {
            helper.assertFalse(check.blocked.isBlocked(still.getUUID()), "The villager must not be blocked: "
                    + describe(helper, still));
            helper.assertTrue(check.moves == 0, "The villager must not move: " + check.moves);
            helper.assertTrue(still.blockPosition().closerThan(start, BlockedVillagers.STILL_RADIUS + 1),
                    "The villager must stay in the hollow: " + describe(helper, still));
        });
        helper.runAtTickTime(OUT_TICKS, helper::succeed);
    }

    /**
     * The check of the heart for some villagers, each {@value #CHECK_TICKS} ticks, with a clock that can go ahead. As
     * the claim of the beds of the heart (see {@link VillageHomes#claim}), the check gives its bed back to a villager
     * with no bed: the vanilla brain erases the bed of a villager with no path to it for 1 minute.
     */
    private static final class Check {
        private final BlockedVillagers blocked = new BlockedVillagers();
        private final StrandedVillagers stranded = new StrandedVillagers();
        private final Map<BlockPos, Long> noWay = new HashMap<>();
        private final Map<UUID, VillageHomes.Watch> watches = new HashMap<>();
        private final List<String> movedTo = new ArrayList<>();
        private int moves;
        /** True if each move goes near the bed of the villager. */
        private boolean nearBed = true;
        /** The clock of the rules is the game time with this shift, in ticks. */
        private long shift;

        Check(GameTestHelper helper, VillageHeartBlockEntity heart, List<Villager> villagers,
                Map<Villager, BlockPos> beds) {
            ServerLevel level = helper.getLevel();
            BlockPos heartPos = heart.getBlockPos();
            VillageRescues rescues = heart.rescues();
            helper.onEachTick(() -> {
                if (level.getGameTime() % CHECK_TICKS != 0) {
                    return;
                }
                beds.forEach((villager, bed) -> {
                    if (bedOf(level, villager).isEmpty() && !villager.isSleeping()) {
                        claimBed(helper, level, villager, bed);
                    }
                });
                long now = level.getGameTime() + shift;
                blocked.update(heartPos, villagers, now);
                VillageHomes.reroute(level, villagers, List.of(), noWay, watches, blocked::isBlocked);
                rescues.update(level, heartPos, blocked.blocked(), now);
                int moved = stranded.update(level, heartPos, villagers, blocked, rescues, now);
                if (moved > 0) {
                    for (Villager villager : villagers) {
                        if (stranded.lastMove(villager.getUUID()).isPresent()) {
                            movedTo.add(describe(helper, villager));
                            nearBed &= villager.blockPosition().closerThan(beds.get(villager),
                                    StrandedVillagers.GUARD_DISTANCE);
                        }
                    }
                }
                moves += moved;
            });
        }
    }

    /** Builds the walls around the inside of a pit: a square ring of stone, of a height. */
    private static void pit(GameTestHelper helper, BlockPos inside, int height) {
        for (int x = -1; x <= PIT_SIZE; x++) {
            for (int z = -1; z <= PIT_SIZE; z++) {
                if (x < 0 || z < 0 || x == PIT_SIZE || z == PIT_SIZE) {
                    for (int y = 0; y < height; y++) {
                        helper.setBlock(inside.offset(x, y, z), Blocks.STONE);
                    }
                }
            }
        }
        TestSupport.atTestEnd(helper, () -> {
            BlockPos first = helper.absolutePos(BlockPos.ZERO);
            BlockPos last = helper.absolutePos(new BlockPos(ARENA - 1, PIT_DEPTH + 4, ARENA - 1));
            BlockPos.betweenClosedStream(first, last).forEach(pos -> helper.getLevel().setBlock(pos,
                    pos.getY() == first.getY() ? Blocks.SMOOTH_STONE.defaultBlockState()
                            : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
        });
    }

    /** True if a villager is out of the inside of a pit. */
    private static boolean isOut(GameTestHelper helper, Villager villager, BlockPos inside) {
        BlockPos pos = villager.blockPosition().subtract(helper.absolutePos(BlockPos.ZERO));
        return pos.getX() < inside.getX() || pos.getX() >= inside.getX() + PIT_SIZE || pos.getZ() < inside.getZ()
                || pos.getZ() >= inside.getZ() + PIT_SIZE;
    }

    private static VillageHeartBlockEntity heart(GameTestHelper helper) {
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        return (VillageHeartBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(HEART));
    }

    /** Places a bed with its head at a relative position, and returns the absolute position of the head. */
    private static BlockPos bed(GameTestHelper helper, BlockPos head) {
        helper.setBlock(head.west(), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST)
                .setValue(BedBlock.PART, BedPart.FOOT));
        helper.setBlock(head, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST)
                .setValue(BedBlock.PART, BedPart.HEAD));
        return helper.absolutePos(head);
    }

    private static void claimBed(GameTestHelper helper, ServerLevel level, Villager villager, BlockPos bed) {
        BlockPos taken = level.getPoiManager()
                .take(type -> type.is(PoiTypes.HOME), (type, pos) -> pos.equals(bed), bed, 1)
                .orElseThrow(() -> helper.assertionException(Component.literal("The bed at "
                        + bed.toShortString() + " must have a free ticket")));
        villager.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), taken));
    }

    /** Creates an adult villager of the village of a heart, at a relative position. */
    private static Villager villager(GameTestHelper helper, VillageHeartBlockEntity heart, BlockPos pos,
            VillagerProfession profession) {
        ServerLevel level = helper.getLevel();
        Villager villager = EntityType.VILLAGER.create(level, EntitySpawnReason.EVENT);
        TestSupport.atTestEnd(helper, villager::discard);
        villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, heart.getBlockPos().asLong());
        villager.setVillagerData(villager.getVillagerData()
                .withProfession(BuiltInRegistries.VILLAGER_PROFESSION.wrapAsHolder(profession)).withLevel(1));
        villager.snapTo(Vec3.atBottomCenterOf(helper.absolutePos(pos)));
        level.addFreshEntity(villager);
        villager.refreshBrain(level);
        return villager;
    }

    private static Optional<BlockPos> bedOf(ServerLevel level, Villager villager) {
        return villager.getBrain().getMemory(MemoryModuleType.HOME)
                .filter(home -> home.dimension().equals(level.dimension())).map(GlobalPos::pos);
    }

    private static String describe(GameTestHelper helper, Villager villager) {
        List<String> parts = new ArrayList<>();
        parts.add("at " + villager.blockPosition().subtract(helper.absolutePos(BlockPos.ZERO)).toShortString());
        parts.add("on ground " + villager.onGround());
        parts.add("sleeping " + villager.isSleeping());
        parts.add("home " + bedOf(helper.getLevel(), villager).map(BlockPos::toShortString).orElse("none"));
        return String.join(", ", parts);
    }
}
