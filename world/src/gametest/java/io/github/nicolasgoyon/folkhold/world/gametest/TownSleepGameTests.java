package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.entity.FactionUnit;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import io.github.nicolasgoyon.folkhold.world.village.VillageHomes;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * In-game test of the sleep of the villagers of a town. The homes of the ring band of a town are behind the inner
 * wall: a villager of the core walks to a gate of the wall, opens it at night and closes it after it.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class TownSleepGameTests {
    /** The position of the source of the command: far from the areas of the other tests. */
    private static final BlockPos ORIGIN = new BlockPos(-40000, 0, -40000);
    /** The population target of the settlement: more than its places, so each bed of the homes gets a villager. */
    private static final int FULL_POPULATION = 1000;
    /** The heart checks its villagers at this interval in the test, in ticks. */
    private static final int HEART_CHECK_TICKS = 40;
    /** The noon: the day time of the fill of the village. */
    private static final long NOON = 6000L;
    /** The start of the night: the vanilla activity {@code REST} starts at this day time. */
    private static final long EVENING = 12000L;
    /** The villagers have this number of ticks of night to get to their beds. */
    private static final int NIGHT_TICKS = 2400;
    /**
     * The test waits this number of ticks after the first night tick of the level, for the night check of the heart.
     */
    private static final int GATE_CHECK_TICKS = 100;
    /**
     * A gate that is open at the check of the gates closes in this number of ticks. An archer on its way to the next
     * post, or a cat on a stroll, can walk through a gate at the time of the check, and the gate closes after it.
     */
    private static final int GATE_CLOSE_TICKS = 200;
    /** The message of an open gate gives the entities at this distance from the gate or nearer, in blocks. */
    private static final double NEAR_GATE = 4.0;

    private TownSleepGameTests() {
    }

    /**
     * The command places a town. The settlement gets more population than its places, so each bed of the homes gets
     * a villager. The test checks that the beds of the homes and the places of the staff give a place to each
     * inhabitant. Then the night starts at the day time 12000, and the day time goes on at 1 tick for each tick.
     * Each villager with a bed sleeps in it after {@value #NIGHT_TICKS} ticks or less. In the night, each fence
     * gate of the gates of the village closes: a mob that walks through a gate closes it after it. No gate stays open
     * for the {@value #GATE_CLOSE_TICKS} ticks of the check.
     */
    @GameTest(template = "empty", timeoutTicks = TestSupport.WORKER_TICKS, batch = "villager_sleep_town")
    public static void villagersOfATownGetToTheirBedsBehindTheInnerWall(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TestSupport.setConfigForTest(helper, WorldConfig.CONSTRUCTION_GROWTH, false);
        long[] dayTime = {NOON};
        boolean[] night = {false};
        int[] nightTicks = {0};
        helper.onEachTick(() -> {
            TestSupport.setDayTimeForTest(helper, dayTime[0]);
            if (night[0]) {
                dayTime[0]++;
                nightTicks[0]++;
            }
        });
        GeneratedVillage town = new GeneratedVillage(helper, 0);
        // The heart checks its villagers only when a player is near it: the test does the checks of the heart.
        long[] lastCheck = {0L};
        SleepDiagnostics diagnostics = new SleepDiagnostics();
        // The gates that are open since the start of the check of the gates.
        Set<BlockPos> gates = new HashSet<>();
        int[] gateTicks = {0};
        helper.onEachTick(() -> {
            if (night[0]) {
                diagnostics.track(VillageFolk.inhabitants(level, town.heart().getBlockPos()), level.getGameTime());
            }
            if (town.heart() != null && helper.getTick() - lastCheck[0] >= HEART_CHECK_TICKS) {
                lastCheck[0] = helper.getTick();
                town.heart().ensureGarrison(level.getGameTime());
            }
        });
        town.generate(helper, "town", ORIGIN)
                .thenExecute(() -> town.settlement().economy().setPopulation(FULL_POPULATION))
                .thenWaitUntil(() -> {
                    Settlement settlement = town.settlement();
                    int expected = VillageFolk.inhabitantCount(settlement);
                    int count = VillageFolk.inhabitants(level, town.heart().getBlockPos()).size();
                    helper.assertTrue(settlement.beds() > 0 && count >= expected, "The town must be full: " + count
                            + " of " + expected);
                })
                .thenExecute(() -> {
                    Settlement settlement = town.settlement();
                    List<Villager> villagers = VillageFolk.inhabitants(level, town.heart().getBlockPos());
                    helper.assertTrue(settlement.beds() >= villagers.size(),
                            "The homes must have a bed for each inhabitant, also for the builders and the handymen: "
                                    + settlement.beds() + " beds, " + villagers.size() + " inhabitants");
                    FolkholdWorld.LOGGER.info("Town sleep: level {}, {} beds, {} villagers at the start of the night",
                            settlement.level(), settlement.beds(), villagers.size());
                    dayTime[0] = EVENING;
                    night[0] = true;
                })
                .thenWaitUntil(() -> helper.assertTrue(awake(level, town.heart()).isEmpty()
                        || nightTicks[0] > NIGHT_TICKS, "Waiting for the sleep of the villagers"))
                .thenExecute(() -> {
                    List<String> noBed = VillageFolk.inhabitants(level, town.heart().getBlockPos()).stream()
                            .filter(villager -> VillageHomes.home(level, villager).isEmpty())
                            .map(villager -> VillagerSleepGameTests.describe(level, villager)).toList();
                    helper.assertTrue(noBed.isEmpty(), "Each villager must have its own bed at night: " + noBed.size()
                            + " with no bed: " + noBed);
                    List<Villager> awake = awake(level, town.heart());
                    long time = level.getGameTime();
                    helper.assertTrue(awake.isEmpty(), "Each villager with a bed must sleep in it after "
                            + nightTicks[0] + " ticks of night: " + awake.size() + " awake: " + awake.stream()
                                    .limit(4).map(villager -> VillagerSleepGameTests.describe(level, villager)
                                            + " home " + VillageHomes.home(level, villager).map(BlockPos::toShortString)
                                                    .orElse("none") + diagnostics.describe(level, villager, time))
                                    .toList());
                })
                .thenWaitUntil(() -> helper.assertTrue(level.isDarkOutside(), "Waiting for the night"))
                .thenIdle(GATE_CHECK_TICKS)
                .thenExecute(() -> gates.addAll(town.heart().getLayout().gates()))
                .thenWaitUntil(() -> {
                    gateTicks[0]++;
                    gates.removeIf(gate -> !isOpenGate(level, gate));
                    helper.assertTrue(gates.isEmpty() || gateTicks[0] > GATE_CLOSE_TICKS, "Waiting for the gates");
                })
                .thenExecute(() -> {
                    List<String> open = gates.stream().map(gate -> gate.toShortString() + " near "
                            + level.getEntitiesOfClass(Entity.class, new AABB(gate).inflate(NEAR_GATE)).stream()
                                    .map(TownSleepGameTests::describe).toList()).toList();
                    helper.assertTrue(open.isEmpty(), "Each gate must close at night: open for " + gateTicks[0]
                            + " ticks " + open);
                })
                .thenSucceed();
    }

    /**
     * The type and the position of an entity near an open gate. For a unit, also its station, its night watch
     * position and its target.
     */
    private static String describe(Entity entity) {
        String text = entity.getType().toShortString() + " at " + entity.blockPosition().toShortString();
        if (entity instanceof FactionUnit unit) {
            text += " (station " + unit.getStationPos() + ", night position " + unit.getNightPos() + ", target "
                    + unit.getTarget() + ")";
        }
        return text;
    }

    /** True if a position has an open fence gate. */
    private static boolean isOpenGate(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof FenceGateBlock && state.getValue(FenceGateBlock.OPEN);
    }

    /** The villagers with a bed that do not sleep. */
    private static List<Villager> awake(ServerLevel level, VillageHeartBlockEntity heart) {
        return VillageFolk.inhabitants(level, heart.getBlockPos()).stream()
                .filter(villager -> !villager.isSleeping() && VillageHomes.home(level, villager).isPresent())
                .toList();
    }
}
