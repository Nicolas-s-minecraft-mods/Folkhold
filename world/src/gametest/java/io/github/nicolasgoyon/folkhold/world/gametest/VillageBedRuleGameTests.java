package io.github.nicolasgoyon.folkhold.world.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.command.VillageGeneration;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.economy.Economies;
import io.github.nicolasgoyon.folkhold.world.registry.ModProfessions;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementData;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import io.github.nicolasgoyon.folkhold.world.village.VillageHomes;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.Vec3;

/**
 * In-game tests of the rule of the beds: a village has an inhabitant only if it has a bed for it. Each villager of a
 * village, also a builder or a handyman, gets its own bed when the heart creates it (see {@link VillageHomes}).
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class VillageBedRuleGameTests {
    /** The source of the command of the first tier: far from the areas of the other tests. */
    private static final BlockPos ORIGIN = new BlockPos(56000, 0, 56000);
    /** The distance between the sources of 2 tiers, in blocks. */
    private static final int TIER_SPACING = 3000;
    /** The position of the heart in the arena of the tests with no structure. */
    private static final BlockPos HEART = new BlockPos(8, 1, 8);
    /** The tests call the checks of the heart this number of times to create all the villagers of a step. */
    private static final int FILL_CHECKS = 40;
    /** The noon: the day time of the day part of a test. */
    private static final long NOON = 6000L;
    /** The midnight: the day time of the night part of a test. */
    private static final long MIDNIGHT = 18000L;
    /** The heart checks its villagers at this interval in the arena tests, in ticks. */
    private static final int CHECK_TICKS = 20;
    /** The duration of the day part and of the night part of each night of the staff test, in ticks. */
    private static final int PART_TICKS = 200;
    /** The number of nights of the staff test. */
    private static final int NIGHTS = 3;
    /** The beds of the arena of the staff test: more than the villagers of the 3 nights. */
    private static final int STAFF_TEST_BEDS = 12;
    /** The population of the staff test at the start: the 3 staff villagers and 3 other inhabitants. */
    private static final int STAFF_TEST_POPULATION = 6;
    /** The time of the night of the test of a village with more villagers than beds, in ticks. */
    private static final int NO_BED_NIGHT_TICKS = 600;
    /** A villager with no bed must stay at this distance from the heart or nearer, in blocks. */
    private static final double NEAR_HEART = 7.0;

    private VillageBedRuleGameTests() {
    }

    /** A new hamlet has a reserved bed for each villager, at the spawn and after a growth of the population. */
    @GameTest(template = "empty", timeoutTicks = TestSupport.WORKER_TICKS, batch = "village_bed_rule_hamlet")
    public static void newHamletHasABedForEachVillager(GameTestHelper helper) {
        newVillageHasABedForEachVillager(helper, "hamlet", 0);
    }

    /** A new village has a reserved bed for each villager, at the spawn and after a growth of the population. */
    @GameTest(template = "empty", timeoutTicks = TestSupport.WORKER_TICKS, batch = "village_bed_rule_village")
    public static void newVillageHasABedForEachVillager(GameTestHelper helper) {
        newVillageHasABedForEachVillager(helper, "village", 1);
    }

    /** A new town has a reserved bed for each villager, at the spawn and after a growth of the population. */
    @GameTest(template = "empty", timeoutTicks = TestSupport.WORKER_TICKS, batch = "village_bed_rule_town")
    public static void newTownHasABedForEachVillager(GameTestHelper helper) {
        newVillageHasABedForEachVillager(helper, "town", 2);
    }

    /** A new city has a reserved bed for each villager, at the spawn and after a growth of the population. */
    @GameTest(template = "empty", timeoutTicks = TestSupport.WORKER_TICKS, batch = "village_bed_rule_city")
    public static void newCityHasABedForEachVillager(GameTestHelper helper) {
        newVillageHasABedForEachVillager(helper, "city", 3);
    }

    /** A new capital has a reserved bed for each villager, at the spawn and after a growth of the population. */
    @GameTest(template = "empty", timeoutTicks = TestSupport.WORKER_TICKS, batch = "village_bed_rule_capital")
    public static void newCapitalHasABedForEachVillager(GameTestHelper helper) {
        newVillageHasABedForEachVillager(helper, "capital", 4);
    }

    /**
     * The command places a village of a tier. The heart creates the villagers of its start population. Each villager
     * has its own bed at once: a bed of the village that no other villager has. Then the population grows by one step
     * of the economy, and then to the maximum population of the level. After each step, each villager has its own
     * bed, and the village has no more villagers than beds. At the maximum population, the village has the maximum
     * population of villagers: the plan gives a home bed to each of them (plan version {@code FULL_BEDS}).
     */
    private static void newVillageHasABedForEachVillager(GameTestHelper helper, String tier, int index) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        TestSupport.setConfigForTest(helper, WorldConfig.CONSTRUCTION_GROWTH, false);
        TestSupport.setDayTimeForTest(helper, NOON);
        BlockPos origin = ORIGIN.offset(0, 0, index * TIER_SPACING);
        CommandSourceStack source = server.createCommandSourceStack().withLevel(level)
                .withPosition(Vec3.atBottomCenterOf(origin)).withPermission(LevelBasedPermissionSet.GAMEMASTER)
                        .withSuppressedOutput();
        Set<String> before = new HashSet<>();
        SettlementData.get(server).registry().all().stream().map(Settlement::id).forEach(before::add);
        VillageHeartBlockEntity[] heart = {null};
        List<BoundingBox> forced = new ArrayList<>();
        long[] step = {0L};
        TestSupport.atTestEnd(helper, () -> {
            if (heart[0] != null) {
                clear(level, heart[0]);
            }
            forced.forEach(box -> setForced(level, box, false));
        });
        GameTestSequence sequence = helper.startSequence().thenExecute(() -> helper.assertTrue(
                execute(server, "folkhold village generate " + tier, source) == 1, "The command must place a "
                        + tier));
        TestSupport.thenWaitForWorker(helper, sequence, () -> !VillageGeneration.isRunning(),
                "The generation of the " + tier + " must end")
                .thenExecute(() -> {
                    Settlement settlement = SettlementData.get(server).registry().all().stream()
                            .filter(s -> !before.contains(s.id())).findFirst().orElseThrow();
                    heart[0] = heartOf(level, settlement);
                    forced.add(heart[0].scanArea(level));
                    forced.forEach(box -> setForced(level, box, true));
                    heart[0].ensureSettlement();
                    // The first abstract tick of the settlement sets its start population: the test does it now.
                    if (!settlement.economy().isInitialized()) {
                        Economies.initialize(server, settlement);
                    }
                })
                .thenWaitUntil(() -> waitForFill(helper, level, heart[0], step[0]))
                .thenExecute(() -> {
                    checkBeds(helper, level, heart[0], tier + " at the spawn");
                    Settlement settlement = Settlements.of(server, heart[0]).orElseThrow();
                    int population = settlement.economy().population();
                    int growth = Math.max(1, (int) Math.round(population * Economies.settings().growthRate()));
                    settlement.economy().setPopulation(population + growth);
                    step[0] += refillTicks();
                })
                .thenWaitUntil(() -> waitForFill(helper, level, heart[0], step[0]))
                .thenExecute(() -> {
                    checkBeds(helper, level, heart[0], tier + " after one growth step");
                    Settlement settlement = Settlements.of(server, heart[0]).orElseThrow();
                    settlement.economy().setPopulation(LevelTables.get().traits(settlement.level()).maxPopulation());
                    step[0] += refillTicks();
                })
                .thenWaitUntil(() -> waitForFill(helper, level, heart[0], step[0]))
                .thenExecute(() -> {
                    Settlement settlement = Settlements.of(server, heart[0]).orElseThrow();
                    int max = LevelTables.get().traits(settlement.level()).maxPopulation();
                    helper.assertTrue(settlement.economy().population() == max, "The population must stay at the "
                            + "maximum " + max + ": " + settlement.economy().population());
                    checkBeds(helper, level, heart[0], tier + " at the maximum population");
                    // The plan gives a home bed to each villager of the maximum population, the staff included.
                    int villagers = VillageFolk.inhabitants(level, heart[0].getBlockPos()).size();
                    helper.assertTrue(villagers == max, "The " + tier + " must have the maximum population of "
                            + max + " villagers, each in its own bed: " + villagers + " villagers, "
                            + settlement.beds() + " beds");
                })
                .thenSucceed();
    }

    /**
     * The builders and the handyman of a village keep the same bed for 3 nights. Each night a new inhabitant comes:
     * it gets a free bed, not the bed of an other villager. At midnight each villager has a bed in its memory
     * {@code HOME}, and no 2 villagers have the same bed.
     */
    @GameTest(template = "arena", timeoutTicks = 4 * NIGHTS * PART_TICKS + 400, batch = "village_bed_rule_staff")
    public static void staffKeepsItsBedForThreeNights(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TestSupport.setConfigForTest(helper, WorldConfig.BUILDERS, 2);
        TestSupport.setConfigForTest(helper, WorldConfig.HANDYMEN, 1);
        VillageHeartBlockEntity heart = arenaHeart(helper);
        Settlement settlement = Settlements.of(level.getServer(), heart).orElseThrow();
        settlement.economy().setPopulation(STAFF_TEST_POPULATION);
        TestSupport.placeBeds(helper, STAFF_TEST_BEDS);
        TestSupport.atTestEnd(helper, () -> clear(level, heart));
        long[] dayTime = {NOON};
        long[] offset = {0L};
        helper.onEachTick(() -> {
            TestSupport.setDayTimeForTest(helper, dayTime[0]);
            if (helper.getTick() % CHECK_TICKS == 0) {
                heart.ensureGarrison(level.getGameTime() + offset[0]);
            }
        });
        fill(level, heart, 0L);
        Map<UUID, BlockPos> staffBeds = new HashMap<>();
        for (Villager villager : VillageFolk.inhabitants(level, heart.getBlockPos())) {
            VillagerProfession profession = villager.getVillagerData().profession().value();
            if (profession == ModProfessions.BUILDER.get() || profession == ModProfessions.HANDYMAN.get()) {
                staffBeds.put(villager.getUUID(), VillageHomes.home(level, villager).orElse(null));
            }
        }
        helper.assertTrue(staffBeds.size() == 3, "The village must have 2 builders and 1 handyman: " + staffBeds);
        helper.assertTrue(!staffBeds.containsValue(null), "Each builder and handyman must have a bed at its creation: "
                + staffBeds);
        checkBeds(helper, level, heart, "the arena at the spawn");
        GameTestSequence sequence = helper.startSequence();
        for (int night = 1; night <= NIGHTS; night++) {
            int number = night;
            Map<UUID, BlockPos> beforeArrival = new HashMap<>();
            sequence.thenExecute(() -> dayTime[0] = NOON)
                    .thenIdle(PART_TICKS)
                    .thenExecute(() -> {
                        dayTime[0] = MIDNIGHT;
                        beforeArrival.clear();
                        VillageFolk.inhabitants(level, heart.getBlockPos()).forEach(villager -> beforeArrival.put(
                                villager.getUUID(), VillageHomes.home(level, villager).orElse(null)));
                        settlement.economy().setPopulation(settlement.economy().population() + 1);
                        offset[0] += refillTicks();
                        heart.ensureGarrison(level.getGameTime() + offset[0]);
                        List<Villager> villagers = VillageFolk.inhabitants(level, heart.getBlockPos());
                        helper.assertTrue(villagers.size() == beforeArrival.size() + 1, "A new inhabitant must come "
                                + "in the night " + number + ": " + villagers.size() + " villagers");
                        for (Villager villager : villagers) {
                            BlockPos bed = VillageHomes.home(level, villager).orElse(null);
                            if (beforeArrival.containsKey(villager.getUUID())) {
                                helper.assertTrue(bed != null && bed.equals(beforeArrival.get(villager.getUUID())),
                                        "The arrival in the night " + number + " must not take the bed of an other "
                                                + "villager: " + beforeArrival.get(villager.getUUID()) + " became "
                                                + bed);
                            } else {
                                helper.assertTrue(bed != null && !beforeArrival.containsValue(bed), "The arrival in "
                                        + "the night " + number + " must get a free bed: " + bed);
                            }
                        }
                    })
                    .thenIdle(PART_TICKS)
                    .thenExecute(() -> {
                        checkBeds(helper, level, heart, "the arena at the midnight " + number);
                        for (Map.Entry<UUID, BlockPos> entry : staffBeds.entrySet()) {
                            Villager staff = (Villager) level.getEntity(entry.getKey());
                            helper.assertTrue(staff != null, "The staff villager " + entry.getKey() + " must exist");
                            Optional<BlockPos> bed = VillageHomes.home(level, staff);
                            helper.assertTrue(bed.filter(entry.getValue()::equals).isPresent(), "The staff villager "
                                    + staff.getVillagerData().profession().value() + " must keep its bed "
                                    + entry.getValue().toShortString() + " in the night " + number + ", not " + bed);
                        }
                    });
        }
        sequence.thenSucceed();
    }

    /**
     * A village of an old world has more villagers than beds. A villager with no place takes a free bed with no
     * place. At night, a villager with no bed and no free bed stays near the heart: it does not walk to the bed of
     * an other villager. The villager of the place keeps its bed.
     */
    @GameTest(template = "arena", timeoutTicks = NO_BED_NIGHT_TICKS + 200, batch = "village_bed_rule_no_bed")
    public static void villagerWithNoBedRestsAtTheHeart(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        VillageHeartBlockEntity heart = arenaHeart(helper);
        Settlement settlement = Settlements.of(level.getServer(), heart).orElseThrow();
        settlement.economy().setPopulation(1);
        TestSupport.placeBeds(helper, 2);
        TestSupport.atTestEnd(helper, () -> clear(level, heart));
        fill(level, heart, 0L);
        helper.assertTrue(VillageFolk.inhabitants(level, heart.getBlockPos()).size() == 1,
                "The village must have 1 inhabitant for a population of 1");
        // 2 villagers of an old world: the village has no place for them.
        VillageFolk.spawn(level, heart.getBlockPos(), ModProfessions.INHABITANT.get());
        VillageFolk.spawn(level, heart.getBlockPos(), ModProfessions.INHABITANT.get());
        long[] offset = {0L};
        helper.onEachTick(() -> {
            TestSupport.setDayTimeForTest(helper, MIDNIGHT);
            if (helper.getTick() % CHECK_TICKS == 0) {
                heart.ensureGarrison(level.getGameTime() + offset[0]);
            }
        });
        helper.startSequence()
                .thenIdle(NO_BED_NIGHT_TICKS)
                .thenExecute(() -> {
                    List<Villager> villagers = VillageFolk.inhabitants(level, heart.getBlockPos());
                    helper.assertTrue(villagers.size() == 3, "The heart must keep the 3 villagers: "
                            + villagers.size());
                    List<BlockPos> beds = villagers.stream().map(villager -> VillageHomes.home(level, villager))
                            .flatMap(Optional::stream).toList();
                    helper.assertTrue(beds.size() == 2 && beds.stream().distinct().count() == 2, "2 villagers must "
                            + "have the 2 beds, one bed each: " + beds);
                    BlockPos center = heart.getBlockPos();
                    for (Villager villager : villagers) {
                        if (VillageHomes.home(level, villager).isPresent()) {
                            continue;
                        }
                        double distance = Math.sqrt(villager.distanceToSqr(Vec3.atBottomCenterOf(center)));
                        helper.assertTrue(distance <= NEAR_HEART, "The villager with no bed must rest near the heart, "
                                + "not at a bed of an other villager: " + VillagerSleepGameTests.describe(level,
                                        villager) + ", " + Math.round(distance) + " blocks from the heart");
                    }
                })
                .thenSucceed();
    }

    /** A heart in the middle of the arena. The area of its village is the arena. */
    private static VillageHeartBlockEntity arenaHeart(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        helper.setBlock(HEART, ModBlocks.VILLAGE_HEART.get());
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) helper.getLevel()
                .getBlockEntity(helper.absolutePos(HEART));
        heart.ensureSettlement();
        BoundingBox arena = BoundingBox.fromCorners(helper.absolutePos(BlockPos.ZERO),
                helper.absolutePos(new BlockPos(TestSupport.ARENA_SIZE - 1, 3, TestSupport.ARENA_SIZE - 1)));
        heart.setRepairReference(new VillageReference(List.of(), List.of(), Optional.of(arena)));
        return heart;
    }

    /**
     * Calls the checks of the heart until the village has all the villagers of its places: the fill uses groups.
     *
     * @param offset the time after the last fill: the refill delay of the garrison or more
     */
    private static void fill(ServerLevel level, VillageHeartBlockEntity heart, long offset) {
        long now = level.getGameTime() + offset;
        for (int i = 0; i < FILL_CHECKS; i++) {
            heart.ensureGarrison(now + i);
        }
    }

    /**
     * One check of the heart, then a wait for the villagers of all the places of the village.
     *
     * @param offset the time after the last fill: the refill delay of the garrison or more
     */
    private static void waitForFill(GameTestHelper helper, ServerLevel level, VillageHeartBlockEntity heart,
            long offset) {
        heart.ensureGarrison(level.getGameTime() + offset);
        Settlement settlement = Settlements.of(level.getServer(), heart).orElseThrow();
        int expected = VillageFolk.inhabitantCount(settlement);
        int count = VillageFolk.inhabitants(level, heart.getBlockPos()).size();
        helper.assertTrue(settlement.beds() > 0 && count >= expected, "Waiting for the villagers: " + count + " of "
                + expected);
    }

    /** The refill delay of the garrison and a margin, in ticks. */
    private static long refillTicks() {
        return WorldConfig.GARRISON_REFILL_DELAY_SECONDS.get() * 20L + FILL_CHECKS;
    }

    /**
     * Checks the rule of the beds: the village has the villagers of its places, no more villagers than beds, and each
     * villager has its own bed in its memory {@code HOME}.
     */
    private static void checkBeds(GameTestHelper helper, ServerLevel level, VillageHeartBlockEntity heart,
            String when) {
        Settlement settlement = Settlements.of(level.getServer(), heart).orElseThrow();
        List<Villager> villagers = VillageFolk.inhabitants(level, heart.getBlockPos());
        int expected = VillageFolk.inhabitantCount(settlement);
        helper.assertTrue(expected > 0 && villagers.size() == expected, "The village must have its " + expected
                + " villagers (" + when + "): " + villagers.size());
        helper.assertTrue(villagers.size() <= settlement.beds(), "The village must have a bed for each villager ("
                + when + "): " + villagers.size() + " villagers, " + settlement.beds() + " beds");
        List<String> noBed = new ArrayList<>();
        Set<BlockPos> beds = new HashSet<>();
        List<String> shared = new ArrayList<>();
        for (Villager villager : villagers) {
            Optional<BlockPos> bed = VillageHomes.home(level, villager);
            if (bed.isEmpty() || !level.getBlockState(bed.get()).is(BlockTags.BEDS)) {
                noBed.add(VillagerSleepGameTests.describe(level, villager));
            } else if (!beds.add(bed.get())) {
                shared.add(bed.get().toShortString());
            }
        }
        helper.assertTrue(noBed.isEmpty(), "Each villager must have its own bed (" + when + "): " + noBed.size()
                + " of " + villagers.size() + " with no bed: " + noBed.stream().limit(5).toList());
        helper.assertTrue(shared.isEmpty(), "No 2 villagers must have the same bed (" + when + "): " + shared);
    }

    /** The heart of the village of a settlement: the heart in the first piece of its structure start. */
    private static VillageHeartBlockEntity heartOf(ServerLevel level, Settlement settlement) {
        Structure structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .getValue(Settlements.VILLAGE_STRUCTURE);
        BlockPos center = new BlockPos(settlement.x(), level.getHeight(Heightmap.Types.WORLD_SURFACE,
                settlement.x(), settlement.z()), settlement.z());
        StructureStart start = level.structureManager().getStructureAt(center, structure);
        return BlockPos.betweenClosedStream(start.getPieces().get(0).getBoundingBox())
                .map(level::getBlockEntity).filter(VillageHeartBlockEntity.class::isInstance)
                .map(VillageHeartBlockEntity.class::cast).findFirst().orElseThrow();
    }

    /** Removes the units, the cats and the villagers of a heart. */
    private static void clear(ServerLevel level, VillageHeartBlockEntity heart) {
        heart.getUnits().forEach(Entity::discard);
        heart.getCats().forEach(Entity::discard);
        VillageFolk.members(level, heart.getBlockPos()).forEach(Entity::discard);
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
}
