package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.entity.ArcherEntity;
import io.github.nicolasgoyon.folkhold.world.entity.FactionUnit;
import io.github.nicolasgoyon.folkhold.world.entity.GuardEntity;
import io.github.nicolasgoyon.folkhold.world.village.GarrisonRole;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import io.github.nicolasgoyon.folkhold.world.village.VillageRaids;
import io.github.nicolasgoyon.folkhold.world.village.VillageWalls;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;

/** In-game test of a complete raid against a generated town: its walls, its gates and its garrison. */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class TownRaidGameTests {
    /** The position of the source of the command: far from the areas of the other tests. */
    private static final BlockPos ORIGIN = new BlockPos(40000, 0, -40000);
    private static final int RAID_LEVEL = 3;
    /** The raiders come from outside the walls: the chunks stay loaded at this distance around the town. */
    private static final int MARGIN = 64;
    /** The heart checks its garrison at this interval before the raid, in ticks. */
    private static final int HEART_CHECK_TICKS = 40;
    /** The units walk to their stations in this time after their spawn, in ticks. */
    private static final int STATION_TICKS = 1200;
    /** The raid must change in this number of ticks: a kill, a loss of health or a new wave. */
    private static final int STALL_TICKS = 4800;

    private TownRaidGameTests() {
    }

    /**
     * A town with its full garrison gets a raid of level {@value #RAID_LEVEL} at noon. Each wave starts out of the
     * walls, and the raid ends with a victory or a defeat of the town: no raider and no unit stays blocked. The test
     * does not check the balance: see {@link RaidBalanceGameTests}.
     */
    @GameTest(template = "empty", timeoutTicks = TestSupport.WORKER_TICKS, batch = "town_raid")
    public static void aCompleteRaidAtATownEnds(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        GeneratedVillage town = new GeneratedVillage(helper, MARGIN);
        Raid[] raid = {null};
        long[] lastChange = {0L};
        int[] waves = {0};
        List<String> inWalls = new ArrayList<>();
        List<?>[] lastState = {List.of()};
        helper.onEachTick(() -> {
            if (raid[0] == null) {
                TestSupport.setDayTimeForTest(helper, TestSupport.NOON);
                if (town.heart() != null && helper.getTick() % HEART_CHECK_TICKS == 0) {
                    town.heart().ensureGarrison(level.getGameTime());
                }
            }
        });
        TestSupport.atTestEnd(helper, () -> {
            if (raid[0] != null) {
                raid[0].getAllRaiders().forEach(Raider::discard);
                raid[0].stop();
                TestSupport.removeDrops(level, new AABB(town.heart().getBlockPos()).inflate(2 * MARGIN));
            }
        });
        town.generate(helper, "town", ORIGIN)
                .thenWaitUntil(() -> {
                    int units = 0;
                    for (GarrisonRole role : GarrisonRole.values()) {
                        units += role.count(town.heart().garrisonTraits());
                    }
                    helper.assertTrue(town.heart().getLayout().isScanned() && !town.heart().getLayout().gates().isEmpty()
                            && town.heart().getGarrison().aliveCount() == units, "The town must have its " + units
                                    + " units: " + town.heart().getGarrison().aliveCount());
                })
                .thenIdle(STATION_TICKS)
                .thenExecute(() -> checkWays(helper, town.heart().getUnits()))
                .thenExecute(() -> {
                    ServerPlayer player = TestSupport.mockPlayer(helper);
                    raid[0] = level.getRaids().createOrExtendRaid(player, town.heart().getBlockPos());
                    level.getServer().getPlayerList().remove(player);
                    helper.assertTrue(raid[0] != null, "The raid must start at the town");
                    raid[0].setRaidOmenLevel(RAID_LEVEL);
                    lastChange[0] = helper.getTick();
                })
                .thenWaitUntil(() -> {
                    List<Object> state = List.of(raid[0].getTotalRaidersAlive(), raid[0].getHealthOfLivingRaiders(),
                            raid[0].getGroupsSpawned(), town.heart().getGarrison().aliveCount());
                    if (!state.equals(lastState[0]) || !raid[0].isStarted()) {
                        if (raid[0].getGroupsSpawned() > waves[0]) {
                            waves[0] = raid[0].getGroupsSpawned();
                            FolkholdWorld.LOGGER.info("Town raid: wave {} at the tick {}, {} units, {} inhabitants, {}",
                                    waves[0], helper.getTick() - lastChange[0], town.heart().getGarrison().aliveCount(),
                                    VillageFolk.inhabitants(level, town.heart().getBlockPos()).size(),
                                    describe(raid[0], town.heart().getBlockPos()));
                            VillageWalls walls = VillageRaids.walls(level, town.heart().getBlockPos());
                            if (!raid[0].getAllRaiders().stream()
                                    .allMatch(raider -> walls.isOutside(raider.blockPosition()))) {
                                inWalls.add("wave " + waves[0] + " " + describe(raid[0], walls.heart()));
                            }
                        }
                        lastState[0] = state;
                        lastChange[0] = helper.getTick();
                    }
                    helper.assertTrue(raid[0].isOver() || raid[0].isStopped()
                            || helper.getTick() - lastChange[0] > STALL_TICKS, "Waiting for the end of the raid");
                })
                .thenExecute(() -> helper.assertTrue(inWalls.isEmpty(), "Waves with a start in the walls: " + inWalls))
                .thenExecute(() -> helper.assertTrue(raid[0].isOver() || raid[0].isStopped(),
                        "The raid must end with a result: wave " + raid[0].getGroupsSpawned() + ", "
                                + town.heart().getGarrison().aliveCount() + " units, raiders: "
                                + describe(raid[0], town.heart().getBlockPos())))
                .thenExecute(() -> FolkholdWorld.LOGGER.info("Town raid: {} in the wave {}, {} units",
                        raid[0].isVictory() ? "victory" : "defeat", raid[0].getGroupsSpawned(),
                        town.heart().getGarrison().aliveCount()))
                .thenSucceed();
    }

    /** Each guard must have a way to the unit on the ground that is the farthest from it, from wall to wall. */
    private static void checkWays(GameTestHelper helper, List<FactionUnit> units) {
        List<FactionUnit> ground = units.stream().filter(unit -> !(unit instanceof ArcherEntity)).toList();
        List<String> noWay = new ArrayList<>();
        for (FactionUnit unit : ground) {
            FactionUnit farthest = ground.stream().max(Comparator.comparingDouble(unit::distanceToSqr)).orElseThrow();
            Path way = unit.getNavigation().createPath(farthest.blockPosition(), 1);
            String text = unit.getType().toShortString() + " to a unit at " + (int) unit.distanceTo(farthest) + " blocks";
            FolkholdWorld.LOGGER.info("Way of {}: {}", text, way == null ? "none" : way.canReach());
            if (unit instanceof GuardEntity && (way == null || !way.canReach())) {
                noWay.add(text);
            }
        }
        helper.assertTrue(noWay.isEmpty(), "Guards with no way to the other end of the town: " + noWay);
    }

    /** The raiders: their type and their offset from the heart. */
    private static List<String> describe(Raid raid, BlockPos heart) {
        return raid.getAllRaiders().stream().map(raider -> raider.getType().toShortString() + " "
                + raider.blockPosition().subtract(heart).toShortString()).toList();
    }
}
