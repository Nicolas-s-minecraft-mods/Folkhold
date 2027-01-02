package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.entity.ArcherEntity;
import io.github.nicolasgoyon.folkhold.world.entity.FactionUnit;
import io.github.nicolasgoyon.folkhold.world.entity.GuardEntity;
import io.github.nicolasgoyon.folkhold.world.entity.RiderEntity;
import io.github.nicolasgoyon.folkhold.world.entity.ai.UnitNavigation;
import io.github.nicolasgoyon.folkhold.world.registry.ModEntities;
import io.github.nicolasgoyon.folkhold.world.village.GarrisonRole;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import io.github.nicolasgoyon.folkhold.world.village.VillageRaids;
import io.github.nicolasgoyon.folkhold.world.village.VillageWalls;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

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
    /** Each guard must have a way in this time, in ticks. */
    private static final int WAY_TICKS = 1200;
    /** The raid must change in this number of ticks: a kill, a loss of health or a new wave. */
    private static final int STALL_TICKS = 4800;

    /** The offset from the heart of a free position next to the inner wall, on its outer side. */
    private static final BlockPos OUT_OF_INNER_WALL = new BlockPos(-25, 0, 48);
    /** The offset from the heart of a free position in the inner wall, near {@link #OUT_OF_INNER_WALL}. */
    private static final BlockPos IN_INNER_WALL = new BlockPos(-20, 0, 38);
    /** The pillager that leaves the inner wall is at this distance from its start, in blocks. */
    private static final int LEAVE_REACH = 12;
    /** A mob goes around the inner wall in this time, in ticks. */
    private static final int AROUND_TICKS = 2400;

    /** The distance from the heart to the places near the outer wall, in blocks. */
    private static final int EDGE = 58;
    /** The smallest number of ways that the check across the town does. */
    private static final int MIN_WAYS = 10;

    private TownRaidGameTests() {
    }

    /**
     * A town with its full garrison gets a raid of level {@value #RAID_LEVEL} at noon. Each wave starts out of the
     * walls, and the raid ends with a victory or a defeat of the town: no raider and no unit stays blocked. A town with
     * no hunter and with all the raiders in its walls is also a defeat. The test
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
        long[] waysEnd = {0L};
        boolean[] checked = {false};
        Set<FactionUnit> withWay = new HashSet<>();
        List<String> noWay = new ArrayList<>();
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
                    helper.assertTrue(town.heart().getLayout().isScanned()
                            && !town.heart().getLayout().gates().isEmpty()
                            && town.heart().getGarrison().aliveCount() == units, "The town must have its " + units
                                    + " units: " + town.heart().getGarrison().aliveCount());
                })
                .thenIdle(STATION_TICKS)
                .thenExecute(() -> checkWaysAcross(helper, town.heart()))
                .thenExecute(() -> waysEnd[0] = helper.getTick() + WAY_TICKS)
                .thenWaitUntil(() -> {
                    if (helper.getTick() % UnitNavigation.FAILED_SEARCH_TICKS == 0) {
                        noWay.clear();
                        noWay.addAll(guardsWithNoWay(town.heart(), withWay));
                        checked[0] = true;
                    }
                    helper.assertTrue(checked[0] && (noWay.isEmpty() || helper.getTick() >= waysEnd[0]),
                            "Waiting for the ways of the guards: " + noWay);
                })
                .thenExecute(() -> helper.assertTrue(noWay.isEmpty(),
                        "Guards with no way to the other end of the town: " + noWay))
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
                .thenExecute(() -> helper.assertTrue(raid[0].isOver() || raid[0].isStopped()
                        || isLost(raid[0], town.heart()),
                        "The raid must end with a result: wave " + raid[0].getGroupsSpawned() + ", "
                                + town.heart().getGarrison().aliveCount() + " units, raiders: "
                                + describe(raid[0], town.heart().getBlockPos())))
                .thenExecute(() -> FolkholdWorld.LOGGER.info("Town raid: {} in the wave {}, {} units",
                        raid[0].isVictory() ? "victory" : "defeat", raid[0].getGroupsSpawned(),
                        town.heart().getGarrison().aliveCount()))
                .thenSucceed();
    }

    /**
     * The inner wall of a town is between a mob and its target, and the gates of this wall are far. A pillager with a
     * villager as target does not stay at the wall: it goes to a gate. A guard goes through a gate and kills a raider
     * on the other side of the wall.
     */
    @GameTest(template = "empty", timeoutTicks = TestSupport.WORKER_TICKS, batch = "town_inner_wall")
    public static void mobsGoAroundTheInnerWallToTheirTarget(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        GeneratedVillage town = new GeneratedVillage(helper, MARGIN);
        List<Mob> mobs = new ArrayList<>();
        BlockPos[] start = {BlockPos.ZERO};
        long[] end = {0L};
        helper.onEachTick(() -> {
            TestSupport.setDayTimeForTest(helper, 6_000L);
            if (town.heart() != null && helper.getTick() % HEART_CHECK_TICKS == 0) {
                town.heart().ensureGarrison(level.getGameTime());
            }
        });
        TestSupport.atTestEnd(helper, () -> mobs.forEach(Entity::discard));
        town.generate(helper, "town", ORIGIN)
                .thenWaitUntil(() -> helper.assertTrue(town.heart().getLayout().isScanned()
                        && !town.heart().getLayout().gates().isEmpty(), "The heart must scan the town"))
                .thenExecute(() -> {
                    BlockPos heart = town.heart().getBlockPos();
                    start[0] = heart.offset(OUT_OF_INNER_WALL);
                    assertFree(helper, start[0]);
                    assertFree(helper, heart.offset(IN_INNER_WALL));
                    Mob villager = spawn(level, EntityType.VILLAGER, heart.offset(IN_INNER_WALL), mobs);
                    villager.setNoAi(true);
                    Pillager pillager = spawn(level, EntityType.PILLAGER, start[0], mobs);
                    pillager.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.CROSSBOW));
                    new Raid(heart, level.getDifficulty()).joinRaid(level, 1, pillager, null, true);
                    pillager.setTarget(villager);
                    end[0] = helper.getTick() + AROUND_TICKS;
                })
                .thenWaitUntil(() -> helper.assertTrue(helper.getTick() >= end[0]
                        || !mobs.getLast().blockPosition().closerThan(start[0], LEAVE_REACH),
                        "Waiting for the pillager"))
                .thenExecute(() -> helper.assertTrue(!mobs.getLast().blockPosition().closerThan(start[0], LEAVE_REACH),
                        "The pillager must leave the inner wall: "
                                + offset(mobs.getLast(), town.heart().getBlockPos())))
                .thenExecute(() -> {
                    mobs.forEach(Entity::discard);
                    Mob raider = spawn(level, EntityType.VINDICATOR, start[0], mobs);
                    raider.setNoAi(true);
                    GuardEntity guard = spawn(level, ModEntities.GUARD.get(),
                            town.heart().getBlockPos().offset(IN_INNER_WALL), mobs);
                    guard.setTarget(raider);
                    end[0] = helper.getTick() + AROUND_TICKS;
                })
                .thenWaitUntil(() -> {
                    GuardEntity guard = (GuardEntity) mobs.getLast();
                    Mob raider = mobs.get(mobs.size() - 2);
                    if (guard.getTarget() == null) {
                        guard.setTarget(raider);
                    }
                    helper.assertTrue(helper.getTick() >= end[0] || !raider.isAlive(), "Waiting for the guard");
                })
                .thenExecute(() -> helper.assertTrue(!mobs.get(mobs.size() - 2).isAlive(),
                        "The guard must kill the raider behind the inner wall: "
                                + offset(mobs.getLast(), town.heart().getBlockPos())))
                .thenSucceed();
    }

    /** A mob in a block of the wall goes out on one side or on the other side: the test needs free positions. */
    private static void assertFree(GameTestHelper helper, BlockPos pos) {
        ServerLevel level = helper.getLevel();
        helper.assertTrue(level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
                && level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty(),
                "The position of a mob must be free: " + level.getBlockState(pos));
    }

    private static <T extends Mob> T spawn(ServerLevel level, EntityType<T> type, BlockPos pos, List<Mob> mobs) {
        T mob = type.create(level, EntitySpawnReason.EVENT);
        mob.setPos(pos.getBottomCenter());
        level.addFreshEntity(mob);
        mobs.add(mob);
        return mob;
    }

    /**
     * The guards with no way to the unit on the ground that is the farthest from them, from wall to wall. A guard that
     * had a way in an earlier check is not in the list: a unit moves, and its position at one time can have no way.
     *
     * @param heart   the heart of the town
     * @param withWay the guards that had a way. The method adds guards to it
     * @return the guards with no way yet, with the 2 positions as offsets from the heart
     */
    private static List<String> guardsWithNoWay(VillageHeartBlockEntity heart, Set<FactionUnit> withWay) {
        List<FactionUnit> ground = heart.getUnits().stream().filter(unit -> !(unit instanceof ArcherEntity)).toList();
        List<String> noWay = new ArrayList<>();
        for (FactionUnit unit : ground) {
            if (!(unit instanceof GuardEntity) || withWay.contains(unit)) {
                continue;
            }
            FactionUnit farthest = ground.stream().max(Comparator.comparingDouble(unit::distanceToSqr)).orElseThrow();
            Path way = unit.getNavigation().createPath(farthest.blockPosition(), 1);
            if (way != null && way.canReach()) {
                withWay.add(unit);
            } else {
                noWay.add(offset(unit, heart.getBlockPos()) + " to " + offset(farthest, heart.getBlockPos()));
            }
        }
        return noWay;
    }

    /** Each place near the outer wall has a way to the place on the opposite side of the town. */
    private static void checkWaysAcross(GameTestHelper helper, VillageHeartBlockEntity heart) {
        ServerLevel level = helper.getLevel();
        GuardEntity guard = ModEntities.GUARD.get().create(level, EntitySpawnReason.EVENT);
        List<String> noWay = new ArrayList<>();
        int ways = 0;
        for (int angle = 0; angle < 360; angle += 10) {
            Optional<BlockPos> from = ground(level, heart.getBlockPos(), angle);
            Optional<BlockPos> to = ground(level, heart.getBlockPos(), angle + 180);
            if (from.isEmpty() || to.isEmpty()) {
                continue;
            }
            guard.snapTo(Vec3.atBottomCenterOf(from.get()));
            guard.setOnGround(true);
            // A new navigation has no memory of a failed search.
            Path way = new UnitNavigation(guard, level).createPath(to.get(), 1);
            ways++;
            if (way == null || !way.canReach()) {
                noWay.add(from.get().subtract(heart.getBlockPos()).toShortString());
            }
        }
        guard.discard();
        helper.assertTrue(ways >= MIN_WAYS && noWay.isEmpty(), ways
                + " ways across the town, places with no way to the opposite side: " + noWay);
    }

    /** The free place on the ground at an angle and at {@link #EDGE} blocks from the heart. */
    private static Optional<BlockPos> ground(ServerLevel level, BlockPos heart, int angle) {
        BlockPos column = heart.offset((int) Math.round(EDGE * Math.cos(Math.toRadians(angle))), 0,
                (int) Math.round(EDGE * Math.sin(Math.toRadians(angle))));
        return Stream.of(1, 0, -1, -2).map(column::above).filter(pos -> level.getBlockState(pos).isAir()
                && level.getBlockState(pos.above()).isAir()
                && level.getBlockState(pos.below()).isCollisionShapeFullBlock(level, pos.below())).findFirst();
    }

    /** The type of an entity and its offset from the heart. */
    private static String offset(Entity entity, BlockPos heart) {
        return entity.getType().toShortString() + " " + entity.blockPosition().subtract(heart).toShortString();
    }

    /**
     * True if the town lost its hunters and all the raiders are in its walls. The raid can stay open for a long time:
     * the vanilla game ends a lost raid only when all the inhabitants are dead, and they hide in their homes.
     */
    private static boolean isLost(Raid raid, VillageHeartBlockEntity heart) {
        VillageWalls walls = VillageRaids.walls((ServerLevel) heart.getLevel(), heart.getBlockPos());
        return !hasHunter(heart.getUnits()) && raid.getAllRaiders().stream()
                .noneMatch(raider -> walls.isOutside(raider.blockPosition()));
    }

    /** True if a unit that can hunt the raiders is alive: a guard, a captain or a rider. */
    private static boolean hasHunter(List<FactionUnit> units) {
        return units.stream().anyMatch(unit -> unit.isAlive()
                && (unit instanceof GuardEntity || unit instanceof RiderEntity));
    }

    /** The raiders: their type and their offset from the heart. */
    private static List<String> describe(Raid raid, BlockPos heart) {
        return raid.getAllRaiders().stream().map(raider -> offset(raider, heart)).toList();
    }
}
