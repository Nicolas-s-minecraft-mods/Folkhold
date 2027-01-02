package io.github.nicolasgoyon.folkhold.world.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.faction.FactionSpec;
import io.github.nicolasgoyon.folkhold.core.sim.garrison.GarrisonTraits;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.WallSurface;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.command.VillageGeneration;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.entity.CaptainEntity;
import io.github.nicolasgoyon.folkhold.world.entity.FactionUnit;
import io.github.nicolasgoyon.folkhold.world.entity.GuardEntity;
import io.github.nicolasgoyon.folkhold.world.faction.Cultures;
import io.github.nicolasgoyon.folkhold.world.faction.FactionData;
import io.github.nicolasgoyon.folkhold.world.pillager.PillagerFaction;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementData;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.GarrisonRole;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import io.github.nicolasgoyon.folkhold.world.village.VillageGround;
import io.github.nicolasgoyon.folkhold.world.village.VillageLayout;
import io.github.nicolasgoyon.folkhold.world.village.WallStations;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeOutlinePiece;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * In-game tests for the day stations of the guards (see {@code VillageHeartBlockEntity#assignStations}): by day, the
 * guards stay near the gates and the towers, not on the plaza. The template is the center piece of the village
 * ({@code folkhold_world:village/center}), with its gates and its 4 towers. The tests set the level 13: a city has 6
 * guards. A culture can give extra guards (see {@code culture_garrison} in the level table).
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class GuardStationGameTests {
    /** The number of the guards with no post in a city of the level {@link #CITY_LEVEL} with no extra guards. */
    private static final int CITY_GUARDS = 6;
    /** The level of the village of the tests: the first level of a city. */
    private static final int CITY_LEVEL = 13;
    /** A level of the tier village: no rings. */
    private static final int VILLAGE_LEVEL = 5;
    /** The share of the guards on rounds in the test of the rounds: 2 of the 6 guards of a city. */
    private static final double ROUND_SHARE = 0.34;
    /** The test waits this number of ticks at most for the rounds of the guards. */
    private static final int ROUND_TICKS = 3600;
    /** A station is at this horizontal distance from the heart or more, in blocks: out of the plaza. */
    private static final int MIN_HEART_DISTANCE = 8;
    /** A station is at this horizontal distance from its gate block or its tower post or less, in blocks. */
    private static final int MAX_WALL_DISTANCE = 9;
    /** The test waits this number of ticks at most for the walk of the guards to their stations. */
    private static final int WALK_TICKS = 1200;
    /** The position of the source of the command of the generated city: far from the areas of the other tests. */
    private static final BlockPos CITY_ORIGIN = new BlockPos(40000, 0, -40000);
    /** The test waits this number of ticks at most for the walk of the guards to their night watch positions. */
    private static final int WATCH_TICKS = 600;
    /** A guard is at its night watch position at this horizontal distance or less: the night radius of a unit. */
    private static final double WATCH_ARRIVED = 4.5;
    /** The test of the guards by day keeps the level at noon for this number of ticks. */
    private static final int DAY_TICKS = 2400;
    /** Noon, as a day time. */
    private static final long NOON = 6000L;
    /** The middle of the night, as a day time. */
    private static final long MIDNIGHT = 18000L;
    /** The position of the source of the command of the generated town: far from the areas of the other tests. */
    private static final BlockPos TOWN_ORIGIN = new BlockPos(-40000, 0, 40000);

    private GuardStationGameTests() {
    }

    /**
     * By day, each guard with no post gets a station inside a gate or at the foot of a tower. Each gate has a guard
     * near it, and the guards share the stations in turn. The anchor of the guard is its station, with the station
     * radius. The night state gives each guard a night watch position, and the guard keeps its station. Then the guards
     * walk to their stations. The test writes the distances of the guards to the heart in the log, at the spawn and at
     * their stations.
     */
    @GameTest(template = "village/center", timeoutTicks = WALK_TICKS + 100, batch = "guard_stations")
    public static void guardsKeepStationsAtTheGatesAndTowers(GameTestHelper helper) {
        // No rounds: each guard keeps one station (see guardsWalkRoundsFromStationToStation).
        TestSupport.setConfigForTest(helper, WorldConfig.ROUND_GUARD_SHARE, 0.0);
        VillageHeartBlockEntity heart = TestSupport.findHeart(helper);
        TestSupport.setLevel(helper, heart, CITY_LEVEL);
        heart.ensureGarrison(helper.getLevel().getGameTime());
        long added = helper.getLevel().getGameTime();
        BlockPos heartPos = heart.getBlockPos();
        VillageLayout layout = heart.getLayout();
        VillageFolk.inhabitants(helper.getLevel(), heartPos).forEach(Entity::discard);
        heart.getCats().forEach(Entity::discard);
        List<GuardEntity> guards = guards(heart);
        String spawn = distances(heartPos, guards, Entity::blockPosition);

        heart.applyDayNight(false);
        List<BlockPos> stations = heart.guardStations();
        long towers = stations.stream().filter(station -> nearest(station, layout.gates()) > MAX_WALL_DISTANCE)
                .count();
        Map<BlockPos, Long> perStation = guards.stream().filter(guard -> guard.getStationPos() != null)
                .collect(Collectors.groupingBy(GuardEntity::getStationPos, Collectors.counting()));
        List<BlockPos> wall = new ArrayList<>(layout.gates());
        wall.addAll(layout.validPosts());
        boolean allStationed = !guards.isEmpty() && guards.stream().allMatch(guard -> guard.getStationPos() != null
                && guard.getAnchorPos().equals(guard.getStationPos())
                && guard.getAnchorRadius() == FactionUnit.STATION_RADIUS);
        boolean outOfPlaza = stations.stream().allMatch(station -> horizontal(station, heartPos) >= MIN_HEART_DISTANCE);
        boolean nearWall = stations.stream().allMatch(station -> nearest(station, wall) <= MAX_WALL_DISTANCE);
        boolean gatesGuarded = !layout.gates().isEmpty() && layout.gates().stream()
                .allMatch(gate -> nearest(gate, List.copyOf(perStation.keySet())) <= MAX_WALL_DISTANCE);
        long most = perStation.values().stream().mapToLong(Long::longValue).max().orElse(0);
        long least = stations.stream().mapToLong(station -> perStation.getOrDefault(station, 0L)).min().orElse(0);

        heart.applyDayNight(true);
        // The level stays at noon: the anchor is the station. The night state gives the night watch positions.
        boolean nightWatch = guards.stream().allMatch(guard -> guard.getNightPos() != null
                && guard.getStationPos() != null);
        heart.applyDayNight(false);

        helper.assertTrue(guards.size() >= 6, "A city must have 6 guards or more: " + guards.size());
        helper.assertTrue(towers > 0 && stations.size() > towers,
                "The village must have stations at the gates and at the towers: " + towers + " towers, " + stations);
        helper.assertTrue(allStationed, "By day, each guard must have a station as its anchor: "
                + guards.stream().map(GuardEntity::getStationPos).toList());
        helper.assertTrue(outOfPlaza, "Each station must be " + MIN_HEART_DISTANCE + " blocks from the heart or more: "
                + stations);
        helper.assertTrue(nearWall, "Each station must be near a gate or a tower: " + stations);
        helper.assertTrue(gatesGuarded, "Each gate must have a guard at a station near it: " + perStation);
        helper.assertTrue(most - least <= 1, "The guards must share the stations in turn: " + perStation);
        helper.assertTrue(nightWatch, "At night, each guard must have a night watch position and keep its station");

        helper.runAfterDelay(1, () -> helper.succeedWhen(() -> {
            for (GuardEntity guard : guards) {
                TestSupport.assertTicks(helper, guard, added);
                double distance = Math.sqrt(guard.distanceToSqr(Vec3.atBottomCenterOf(guard.getStationPos())));
                helper.assertTrue(distance <= FactionUnit.STATION_RADIUS + 1.5,
                        "Each guard must walk to its station: " + guard.blockPosition() + " to "
                                + guard.getStationPos());
            }
            FolkholdWorld.LOGGER.info("Guard stations: distances of the guards to the heart, spawn {}, stations {}, "
                    + "now {}", spawn, distances(heartPos, guards, GuardEntity::getStationPos),
                    distances(heartPos, guards, Entity::blockPosition));
            heart.getUnits().forEach(Entity::discard);
        }));
    }

    /**
     * By day, a guard on a station walks in its station area on the heart side of its station only: it does not walk
     * out through the gate near its station. The test keeps the level at noon for {@link #DAY_TICKS} ticks and records
     * each guard in a gate. No rounds: each guard keeps one station.
     */
    @GameTest(template = "village/center", timeoutTicks = DAY_TICKS + 100, batch = "guard_day_inside")
    public static void guardsOnStationsStayInsideTheWallsByDay(GameTestHelper helper) {
        TestSupport.setConfigForTest(helper, WorldConfig.ROUND_GUARD_SHARE, 0.0);
        TestSupport.setDayTimeForTest(helper, NOON);
        VillageHeartBlockEntity heart = TestSupport.findHeart(helper);
        TestSupport.setLevel(helper, heart, CITY_LEVEL);
        heart.ensureGarrison(helper.getLevel().getGameTime());
        VillageFolk.inhabitants(helper.getLevel(), heart.getBlockPos()).forEach(Entity::discard);
        heart.getCats().forEach(Entity::discard);
        heart.applyDayNight(false);
        List<GuardEntity> guards = guards(heart);
        TestSupport.atTestEnd(helper, () -> heart.getUnits().forEach(Entity::discard));
        List<BlockPos> gates = heart.getLayout().gates();
        List<String> inGate = new ArrayList<>();
        int[] ticks = {0};
        helper.onEachTick(() -> {
            TestSupport.setDayTimeForTest(helper, NOON);
            ticks[0]++;
            for (GuardEntity guard : guards) {
                if (guard.getStationPos() == null) {
                    continue;
                }
                gates.stream().filter(gate -> new AABB(gate).intersects(guard.getBoundingBox())).findFirst()
                        .ifPresent(gate -> inGate.add("guard " + guard.getUUID() + " in gate " + gate.toShortString()
                                + " after " + ticks[0] + " ticks, station " + guard.getStationPos()));
            }
        });
        helper.runAfterDelay(DAY_TICKS, () -> {
            helper.assertTrue(!guards.isEmpty() && guards.stream().allMatch(guard -> guard.getStationPos() != null),
                    "Each guard must have a station");
            helper.assertTrue(!gates.isEmpty(), "The village must have gates");
            helper.assertTrue(inGate.isEmpty(), "By day, no guard on a station must walk into a gate: "
                    + inGate.stream().limit(5).toList());
            helper.succeed();
        });
    }

    /**
     * By day, in a city (2 rings) with a share of {@link #ROUND_SHARE}, 2 of the 6 guards walk rounds from station to
     * station, and the other guards keep their stations. With the default share, 1 guard walks rounds. The route is
     * the list of the stations in the order of their angle around the heart. Each guard on a round visits 3 stations or
     * more. A village (no rings) has no rounds. The village gets a faction of a culture with no extra guards (see
     * {@link #useCultureWithNoExtraGuards}).
     */
    @GameTest(template = "village/center", timeoutTicks = ROUND_TICKS + 100, batch = "guard_rounds")
    public static void guardsWalkRoundsFromStationToStation(GameTestHelper helper) {
        TestSupport.setConfigForTest(helper, WorldConfig.ROUND_GUARD_SHARE, ROUND_SHARE);
        VillageHeartBlockEntity heart = TestSupport.findHeart(helper);
        BlockPos heartPos = heart.getBlockPos();
        TestSupport.setLevel(helper, heart, VILLAGE_LEVEL);
        useCultureWithNoExtraGuards(helper, heart);
        heart.ensureGarrison(helper.getLevel().getGameTime());
        heart.applyDayNight(false);
        boolean noRoundsInAVillage = heart.roundGuards().isEmpty() && heart.roundRoute().isEmpty();
        TestSupport.setLevel(helper, heart, CITY_LEVEL);
        heart.ensureGarrison(helper.getLevel().getGameTime());
        long added = helper.getLevel().getGameTime();
        VillageFolk.inhabitants(helper.getLevel(), heartPos).forEach(Entity::discard);
        heart.getCats().forEach(Entity::discard);
        heart.applyDayNight(false);
        List<GuardEntity> guards = guards(heart);
        List<GuardEntity> onRounds = guards.stream().filter(guard -> heart.roundGuards().contains(guard.getUUID()))
                .toList();
        List<BlockPos> route = heart.roundRoute();
        boolean othersStationed = guards.stream().filter(guard -> !onRounds.contains(guard))
                .allMatch(guard -> guard.getStationPos() != null);
        boolean onRoute = onRounds.stream().allMatch(guard -> route.contains(guard.getStationPos()));
        long starts = onRounds.stream().map(GuardEntity::getStationPos).distinct().count();

        helper.assertTrue(noRoundsInAVillage, "A village with no rings must have no rounds");
        helper.assertTrue(guards.size() == CITY_GUARDS, "A city of the faction " + heart.getFactionId() + " must have "
                + CITY_GUARDS + " guards with no post: " + guards.size());
        helper.assertTrue(onRounds.size() == 2, "A city must have 2 guards on rounds: " + onRounds.size());
        helper.assertTrue(route.size() == heart.guardStations().size(), "The route must have all the stations");
        helper.assertTrue(onRoute && starts == onRounds.size(), "Each guard on a round must start at its own station "
                + "of the route: " + onRounds.stream().map(GuardEntity::getStationPos).toList());
        helper.assertTrue(othersStationed, "The other guards must keep their stations");

        Map<GuardEntity, Set<BlockPos>> visited = new HashMap<>();
        onRounds.forEach(guard -> visited.put(guard, new HashSet<>(List.of(guard.getStationPos()))));
        helper.onEachTick(() -> onRounds.forEach(guard -> visited.get(guard).add(guard.getStationPos())));
        helper.runAfterDelay(1, () -> helper.succeedWhen(() -> {
            for (GuardEntity guard : onRounds) {
                TestSupport.assertTicks(helper, guard, added);
                helper.assertTrue(visited.get(guard).size() >= 3,
                        "Each guard on a round must visit 3 stations or more: " + visited.get(guard));
            }
            FolkholdWorld.LOGGER.info("Guard rounds: route {}, visited {}", route.size(),
                    onRounds.stream().map(guard -> visited.get(guard).size()).toList());
            TestSupport.setConfigForTest(helper, WorldConfig.ROUND_GUARD_SHARE,
                    WorldConfig.ROUND_GUARD_SHARE.getDefault());
            heart.applyDayNight(false);
            helper.assertTrue(heart.roundGuards().size() == 1, "With the default share, a city must have 1 guard on "
                    + "rounds: " + heart.roundGuards().size());
            heart.getUnits().forEach(Entity::discard);
        }));
    }

    /**
     * By day, the guards of a city with a free outline keep stations at the gates of its inner walls and at the gates
     * and the towers of its outer wall. The command places a city. A station near a gate of the outer wall is on
     * the outer wall. The inner walls and the outer wall get 1 guard at least, in proportion to their stations (see
     * {@link WallStations#shares}). The test turns the rounds off.
     */
    @GameTest(template = "empty", timeoutTicks = TestSupport.WORKER_TICKS, batch = "guard_stations_walls")
    public static void guardsOfACityShareTheWalls(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        TestSupport.setConfigForTest(helper, WorldConfig.CONSTRUCTION_GROWTH, false);
        TestSupport.setConfigForTest(helper, WorldConfig.ROUND_GUARD_SHARE, 0.0);
        CommandSourceStack source = server.createCommandSourceStack().withLevel(level)
                .withPosition(Vec3.atBottomCenterOf(CITY_ORIGIN)).withPermission(LevelBasedPermissionSet.GAMEMASTER)
                        .withSuppressedOutput();
        Set<String> before = new HashSet<>();
        SettlementData.get(server).registry().all().stream().map(Settlement::id).forEach(before::add);
        VillageHeartBlockEntity[] heart = {null};
        VillageGround[] ground = {null};
        List<BoundingBox> forced = new ArrayList<>();
        TestSupport.atTestEnd(helper, () -> {
            if (heart[0] != null) {
                heart[0].getUnits().forEach(Entity::discard);
                heart[0].getCats().forEach(Entity::discard);
                VillageFolk.inhabitants(level, heart[0].getBlockPos()).forEach(Entity::discard);
            }
            forced.forEach(box -> setForced(level, box, false));
        });
        GameTestSequence sequence = helper.startSequence().thenExecute(() -> helper.assertTrue(
                execute(server, "folkhold village generate city", source) == 1, "The command must place a city"));
        TestSupport.thenWaitForWorker(helper, sequence, () -> !VillageGeneration.isRunning(),
                "The generation of the city must end")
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
                    ground[0] = start.getPieces().stream().filter(FreeOutlinePiece.class::isInstance)
                            .map(FreeOutlinePiece.class::cast).findFirst().orElseThrow().ground();
                    forced.add(heart[0].scanArea(level));
                    forced.forEach(box -> setForced(level, box, true));
                })
                // The heart scans the city and adds its garrison when the chunks of its area are ready.
                .thenWaitUntil(() -> {
                    heart[0].ensureGarrison(level.getGameTime());
                    helper.assertTrue(heart[0].getLayout().isScanned() && guards(heart[0]).size() >= 3,
                            "Waiting for the garrison of the city");
                })
                .thenExecute(() -> {
                    heart[0].applyDayNight(false);
                    BlockPos heartPos = heart[0].getBlockPos();
                    List<List<BlockPos>> walls = heart[0].guardStationsByWall();
                    List<GuardEntity> guards = guards(heart[0]);
                    int[] perWall = new int[walls.size()];
                    for (GuardEntity guard : guards) {
                        helper.assertTrue(guard.getStationPos() != null, "Each guard must have a station");
                        for (int wall = 0; wall < walls.size(); wall++) {
                            if (walls.get(wall).contains(guard.getStationPos())) {
                                perWall[wall]++;
                            }
                        }
                    }
                    FolkholdWorld.LOGGER.info("Guard walls: {} guards, stations of each wall {}, guards of each wall "
                            + "{}",
                            guards.size(), walls.stream().map(wall -> wall.stream()
                                    .map(station -> Math.round(horizontal(station, heartPos))).toList()).toList(),
                            Arrays.toString(perWall));
                    helper.assertTrue(walls.size() == 2 && walls.stream().noneMatch(List::isEmpty),
                            "The city must have stations on its inner walls and on its outer wall: " + walls);
                    int size = ground[0].outline().size();
                    int outerGates = 0;
                    for (WallSurface.Gateway gate : ground[0].outline().gates()) {
                        BlockPos pos = new BlockPos(ground[0].minX() + gate.cell() % size, gate.height(),
                                ground[0].minZ() + gate.cell() / size);
                        // A gate with no free ground near it has no station.
                        BlockPos nearest = walls.stream().flatMap(List::stream)
                                .min(Comparator.comparingDouble(station -> horizontal(station, pos))).orElseThrow();
                        if (horizontal(nearest, pos) <= MAX_WALL_DISTANCE) {
                            helper.assertTrue(walls.get(1).contains(nearest), "The station " + nearest + " of the gate "
                                    + pos + " must be on the outer wall: " + walls);
                            outerGates++;
                        }
                    }
                    helper.assertTrue(outerGates >= 1, "A gate of the outer wall must have a station: " + walls);
                    helper.assertTrue(guards.size() >= walls.size(), "The city must have a guard for each wall: "
                            + guards.size());
                    helper.assertTrue(Arrays.stream(perWall).allMatch(count -> count >= 1),
                            "Each wall must have a guard at its stations: " + Arrays.toString(perWall));
                    helper.assertTrue(Arrays.equals(perWall, WallStations.shares(guards.size(),
                            walls.stream().mapToInt(List::size).toArray())),
                            "The guards of each wall must be its share: " + Arrays.toString(perWall));
                })
                .thenSucceed();
    }

    /**
     * At night, a guard watches a gate of its wall from inside the wall. The command places a town: the town has
     * gates in the first wall and in its ring.
     *
     * <ul>
     *   <li>For each gate block at the floor, the watch position is on the axis of passage of the fence gate, on the
     *       side of the heart. Thus the position is not in the line of the wall and not in a gate.</li>
     *   <li>The test puts each guard at its day station, then starts the night. Each guard goes to its watch
     *       position in {@value #WATCH_TICKS} ticks or less, and no guard goes into a gate on its walk. A guard in a
     *       gate keeps the gate open at night (see {@code VillageHeartBlockEntity#closeGates}).</li>
     * </ul>
     */
    @GameTest(template = "empty", timeoutTicks = TestSupport.WORKER_TICKS, batch = "guard_gate_watch_town")
    public static void guardsOfATownWatchTheGatesFromInsideTheWalls(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        TestSupport.setConfigForTest(helper, WorldConfig.CONSTRUCTION_GROWTH, false);
        CommandSourceStack source = server.createCommandSourceStack().withLevel(level)
                .withPosition(Vec3.atBottomCenterOf(TOWN_ORIGIN)).withPermission(LevelBasedPermissionSet.GAMEMASTER)
                        .withSuppressedOutput();
        Set<String> before = new HashSet<>();
        SettlementData.get(server).registry().all().stream().map(Settlement::id).forEach(before::add);
        VillageHeartBlockEntity[] heart = {null};
        List<BoundingBox> forced = new ArrayList<>();
        TestSupport.atTestEnd(helper, () -> {
            if (heart[0] != null) {
                heart[0].getUnits().forEach(Entity::discard);
                heart[0].getCats().forEach(Entity::discard);
                VillageFolk.inhabitants(level, heart[0].getBlockPos()).forEach(Entity::discard);
            }
            forced.forEach(box -> setForced(level, box, false));
        });
        boolean[] night = {false};
        int[] nightTicks = {0};
        List<String> inGate = new ArrayList<>();
        Set<BlockPos> watches = new HashSet<>();
        helper.onEachTick(() -> {
            if (!night[0]) {
                return;
            }
            TestSupport.setDayTimeForTest(helper, MIDNIGHT);
            nightTicks[0]++;
            List<BlockPos> gates = heart[0].getLayout().gates();
            for (GuardEntity guard : guards(heart[0])) {
                gates.stream().filter(gate -> new AABB(gate).intersects(guard.getBoundingBox())).findFirst()
                        .ifPresent(gate -> inGate.add("guard " + guard.getUUID() + " in gate " + gate.toShortString()
                                + " after " + nightTicks[0] + " ticks, station " + guard.getStationPos()
                                + ", night position " + guard.getNightPos()));
            }
        });
        GameTestSequence sequence = helper.startSequence().thenExecute(() -> helper.assertTrue(
                execute(server, "folkhold village generate town", source) == 1, "The command must place a town"));
        TestSupport.thenWaitForWorker(helper, sequence, () -> !VillageGeneration.isRunning(),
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
                // The heart scans the town and adds its garrison when the chunks of its area are ready.
                .thenWaitUntil(() -> {
                    heart[0].ensureGarrison(level.getGameTime());
                    helper.assertTrue(heart[0].getLayout().isScanned() && !guards(heart[0]).isEmpty(),
                            "Waiting for the garrison of the town");
                })
                .thenExecute(() -> {
                    BlockPos heartPos = heart[0].getBlockPos();
                    List<BlockPos> gates = heart[0].getLayout().gates();
                    List<String> wrong = new ArrayList<>();
                    for (BlockPos gate : heart[0].floorGates()) {
                        BlockState state = level.getBlockState(gate);
                        if (!(state.getBlock() instanceof FenceGateBlock)) {
                            continue;
                        }
                        BlockPos watch = heart[0].gateWatchPosition(gate);
                        watches.add(watch);
                        Direction.Axis axis = state.getValue(FenceGateBlock.FACING).getAxis();
                        int along = axis.choose(watch.getX() - gate.getX(), 0, watch.getZ() - gate.getZ());
                        int across = axis.choose(watch.getZ() - gate.getZ(), 0, watch.getX() - gate.getX());
                        int toHeart = axis.choose(heartPos.getX() - gate.getX(), 0, heartPos.getZ() - gate.getZ());
                        boolean inside = along != 0 && across == 0 && watch.getY() == gate.getY()
                                && Integer.signum(along) == Integer.signum(toHeart) && !gates.contains(watch);
                        if (!inside) {
                            wrong.add("gate " + gate.toShortString() + " axis " + axis + " watch "
                                    + watch.toShortString());
                        }
                    }
                    FolkholdWorld.LOGGER.info("Gate watch: heart {}, {} gate blocks, watch positions {}, wrong {}",
                            heartPos.toShortString(), gates.size(), watches, wrong);
                    helper.assertTrue(!watches.isEmpty(), "The town must have gates: " + gates);
                    helper.assertTrue(wrong.isEmpty(), "Each watch position must be inside the wall, on the axis of "
                            + "passage of its gate: " + wrong);
                    heart[0].applyDayNight(false);
                })
                // A guard that goes to a chunk with no entity ticking stops, and the heart does not find it.
                .thenWaitUntil(() -> helper.assertTrue(guards(heart[0]).stream().allMatch(guard ->
                        guard.getStationPos() != null && level.isPositionEntityTicking(guard.getStationPos())),
                        "Waiting for the stations of the guards and their chunks"))
                .thenExecute(() -> {
                    List<GuardEntity> guards = guards(heart[0]);
                    for (GuardEntity guard : guards) {
                        BlockPos station = guard.getStationPos();
                        guard.getNavigation().stop();
                        guard.teleportTo(station.getX() + 0.5, station.getY(), station.getZ() + 0.5);
                    }
                    night[0] = true;
                    TestSupport.setDayTimeForTest(helper, MIDNIGHT);
                    heart[0].applyDayNight(true);
                    helper.assertTrue(guards(heart[0]).size() == guards.size(), "Each guard must be at its station: "
                            + guards(heart[0]).size() + " of " + guards.size());
                    for (GuardEntity guard : guards(heart[0])) {
                        helper.assertTrue(guard.getNightPos() != null && watches.contains(guard.getNightPos()),
                                "Each guard must watch a gate at night: " + guard.getNightPos());
                    }
                    FolkholdWorld.LOGGER.info("Gate watch start: stations {}, night positions {}",
                            guards(heart[0]).stream().map(guard -> guard.getStationPos().toShortString()).toList(),
                            guards(heart[0]).stream().map(guard -> guard.getNightPos().toShortString()).toList());
                })
                .thenWaitUntil(() -> helper.assertTrue(nightTicks[0] > WATCH_TICKS || guards(heart[0]).stream()
                        .allMatch(guard -> horizontal(guard.blockPosition(), guard.getNightPos()) <= WATCH_ARRIVED),
                        "Waiting for the walk of the guards to their night watch positions"))
                .thenExecute(() -> {
                    List<String> far = guards(heart[0]).stream()
                            .filter(guard -> horizontal(guard.blockPosition(), guard.getNightPos()) > WATCH_ARRIVED)
                            .map(guard -> "guard at " + guard.blockPosition().toShortString() + ", station "
                                    + guard.getStationPos() + ", night position " + guard.getNightPos())
                            .toList();
                    FolkholdWorld.LOGGER.info("Gate watch walk: {} guards, {} ticks, {} guards far, {} ticks in a gate "
                            + "{}",
                            guards(heart[0]).size(), nightTicks[0], far.size(), inGate.size(),
                            inGate.stream().limit(4).toList());
                    helper.assertTrue(inGate.isEmpty(), "No guard must go into a gate on its walk to its night "
                            + "watch position: " + inGate.size() + " ticks in a gate, first "
                            + inGate.stream().limit(2).toList());
                    helper.assertTrue(far.isEmpty(), "Each guard must be at its night watch position after "
                            + nightTicks[0] + " ticks: " + far);
                })
                .thenSucceed();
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

    /** With the option {@code guardStations} off, the guards have no station and stay near their home. */
    @GameTest(template = "village/center", timeoutTicks = 100, batch = "guard_stations_off")
    public static void guardsHaveNoStationWithTheOptionOff(GameTestHelper helper) {
        TestSupport.setConfigForTest(helper, WorldConfig.GUARD_STATIONS, false);
        VillageHeartBlockEntity heart = TestSupport.findHeart(helper);
        TestSupport.setLevel(helper, heart, CITY_LEVEL);
        heart.ensureGarrison(helper.getLevel().getGameTime());
        heart.applyDayNight(false);
        List<GuardEntity> guards = guards(heart);
        boolean noStation = !guards.isEmpty() && guards.stream().allMatch(guard -> guard.getStationPos() == null
                && guard.getAnchorPos().equals(guard.getHomePos()));
        heart.getUnits().forEach(Entity::discard);
        heart.getCats().forEach(Entity::discard);
        VillageFolk.inhabitants(helper.getLevel(), heart.getBlockPos()).forEach(Entity::discard);

        helper.assertTrue(noStation, "With the option off, the guards must have no station");
        helper.succeed();
    }

    /**
     * Gives the settlement of the heart a faction of a culture with no extra guards at the level {@link #CITY_LEVEL}.
     * The faction of a new settlement is the owner of its position (see {@code FactionData#ownerAt}), and the
     * position of a test changes with the other tests of its shard. A culture with extra guards changes the number
     * of the guards, and thus the number of the guards on rounds.
     */
    private static void useCultureWithNoExtraGuards(GameTestHelper helper, VillageHeartBlockEntity heart) {
        MinecraftServer server = helper.getLevel().getServer();
        GarrisonTraits garrison = LevelTables.get().traits(CITY_LEVEL).garrison();
        FactionSpec faction = FactionData.get(server).factions().stream()
                .filter(spec -> !PillagerFaction.ID.equals(spec.id()) && Cultures.byId(spec.cultureId()).isPresent()
                        && GarrisonRole.GUARD.count(garrison.forCulture(spec.cultureId()))
                                == GarrisonRole.GUARD.count(garrison))
                .findFirst()
                .orElseThrow(() -> helper.assertionException(Component.literal(
                        "No faction of a culture with no extra guards")));
        Settlement settlement = Settlements.of(server, heart).orElseThrow();
        settlement.setFactionId(faction.id());
        heart.adoptSettlement(UUID.fromString(settlement.id()), faction.id(), settlement.name());
    }

    /** The loaded guards of the heart with no post, not the captain. */
    private static List<GuardEntity> guards(VillageHeartBlockEntity heart) {
        return heart.getUnits().stream()
                .filter(unit -> unit instanceof GuardEntity && !(unit instanceof CaptainEntity)
                        && unit.getPostPos() == null)
                .map(GuardEntity.class::cast).toList();
    }

    /** The horizontal distances of a position of each guard to the heart, rounded, in blocks. */
    private static String distances(BlockPos heart, List<GuardEntity> guards, Function<GuardEntity, BlockPos> pos) {
        return guards.stream().map(guard -> String.valueOf(Math.round(horizontal(pos.apply(guard), heart))))
                .collect(Collectors.joining(", ", "[", "]"));
    }

    /** The smallest horizontal distance from a position to a list of positions, in blocks. */
    private static double nearest(BlockPos pos, List<BlockPos> others) {
        return others.stream().mapToDouble(other -> horizontal(pos, other)).min().orElse(Double.MAX_VALUE);
    }

    private static double horizontal(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }
}
