package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Catalogue;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.FreePlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Gate;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Tower;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.VillageLevel;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.WallSurface;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.entity.GuardEntity;
import io.github.nicolasgoyon.folkhold.world.entity.ai.MarchOnVillageGoal;
import io.github.nicolasgoyon.folkhold.world.registry.ModEntities;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageExits;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import io.github.nicolasgoyon.folkhold.world.village.VillageLayout;
import io.github.nicolasgoyon.folkhold.world.village.VillageRaids;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.VillageWalls;
import io.github.nicolasgoyon.folkhold.world.village.ferry.Ferries;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeBuildings;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeStreetPiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeWalls;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageSiteGrid;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.illager.Vindicator;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.pathfinder.Path;

/**
 * In-game test of the defense of a village with a free outline: its towers, its guard stations and a raid through its
 * gates. The village is between 2 rivers, far from the other tests.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class FreeRaidGameTests {
    /** The distance of the site from the chunk (0, 0), in chunks. */
    private static final int DISTANCE = 1020;
    private static final int SIZE = 144;
    private static final int RISE = 6;
    /** The first X of the 2 rivers. The village is between them. */
    private static final int WEST_RIVER = 36;
    private static final int EAST_RIVER = 104;
    private static final int RIVER_WIDTH = 8;
    /** The site of the village on 2 banks: its distance, its size and the first X of its river. */
    private static final int BANKS_DISTANCE = 1200;
    private static final int BANKS_SIZE = 208;
    private static final int MIDDLE_RIVER = 118;
    /** The site of the village on the coast: its distance, the height of its ground and the first X of the sea. */
    private static final int COAST_DISTANCE = 1400;
    private static final int COAST_SIZE = 208;
    private static final int COAST = 5;
    private static final int SEA = 116;
    private static final int TOWERS = 6;
    private static final long MIDNIGHT = 18_000L;
    private static final Identifier COTTAGE = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID,
            "village/house_cottage");

    private FreeRaidGameTests() {
    }

    /**
     * The heart finds the gates and the towers of the plan. A guard has a way from the plaza to each station and to
     * each archer post. At midnight the gates are closed. One vindicator starts at the approach of each gate, also at
     * the end of a bridge: it forces the gate and goes to the heart. Then a vindicator in a cage out of the walls has
     * no path to a gate: it leaves the raid.
     */
    @GameTest(template = "empty", timeoutTicks = 8000, batch = "free_raid")
    public static void raidersForceTheGatesOfAFreeVillage(GameTestHelper helper) {
        VillageSiteGrid site = FreeSites.river(helper.getLevel(), TestSupport.villageStart(DISTANCE, DISTANCE), SIZE,
                x -> RISE, x -> (x >= WEST_RIVER && x < WEST_RIVER + RIVER_WIDTH)
                        || (x >= EAST_RIVER && x < EAST_RIVER + RIVER_WIDTH));
        raid(helper, site, plan(site, 12, 0.2));
    }

    /**
     * The same raid on a village with ground on the 2 banks of a river. A guard walks over the bridge to the stations
     * and to the archer posts of the other bank, and the vindicators of the other bank walk over it to the heart.
     */
    @GameTest(template = "empty", timeoutTicks = 8000, batch = "free_raid_banks")
    public static void raidersCrossTheBridgeOfAVillageOnTwoBanks(GameTestHelper helper) {
        VillageSiteGrid site = FreeSites.river(helper.getLevel(),
                TestSupport.villageStart(BANKS_DISTANCE, BANKS_DISTANCE), BANKS_SIZE, x -> RISE,
                x -> x >= MIDDLE_RIVER && x < MIDDLE_RIVER + RIVER_WIDTH).withTwoBanks();
        FreePlan plan = plan(site, 70, 0.3);
        helper.assertTrue(plan.ground().bridge().isPresent(), "The village must have a bridge");
        raid(helper, site, plan);
    }

    /**
     * The same raid on a village on the coast, with streets on stilts and a fishing port. Each gate on land and the
     * gate of the port have an approach. A ferry goes between the port and the pier.
     */
    @GameTest(template = "empty", timeoutTicks = 8000, batch = "free_raid_coast")
    public static void raidersForceTheGatesOfAVillageOnTheCoast(GameTestHelper helper) {
        VillageSiteGrid site = FreeSites.river(helper.getLevel(),
                TestSupport.villageStart(COAST_DISTANCE, COAST_DISTANCE), COAST_SIZE,
                x -> COAST, x -> x >= SEA).withStilts();
        FreePlan plan = plan(site, 24, 0.2);
        helper.assertTrue(plan.walls(plan.surface(), TOWERS, 12).getLast().gateways().stream()
                .anyMatch(gate -> gate.kind() == Gate.Kind.PORT), "The village must have a port");
        raid(helper, site, plan);
    }

    private static FreePlan plan(VillageSiteGrid site, int homes, double cover) {
        return FreePlan.of(site.grid(), new Catalogue(List.of(FreeSites.type("home", 9, 9, 1)), "home"),
                new VillageLevel(Map.of("home", homes), cover, List.of(), 0, 0));
    }

    private static void raid(GameTestHelper helper, VillageSiteGrid site, FreePlan plan) {
        ServerLevel level = helper.getLevel();
        int size = site.grid().size();
        ChunkPos middle = new ChunkPos((site.minX() >> 4) + size / 32, (site.minZ() >> 4) + size / 32);
        int radius = size / 32 + 3;
        level.getChunkSource().addTicketWithRadius(TestTickets.raidTrial(), middle, radius);
        WallSurface wall = plan.walls(plan.surface(), TOWERS, 12).getLast();
        List<StructurePiece> pieces = pieces(level, site, plan, wall);
        pieces.forEach(piece -> FreeSites.build(level, piece));

        int plaza = plan.ground().plaza().centerZ() * size + plan.ground().plaza().centerX();
        BlockPos heartPos = FreeSites.feet(site, plaza, site.grid().height(plaza));
        level.setBlock(heartPos, ModBlocks.VILLAGE_HEART.get().defaultBlockState(), Block.UPDATE_ALL);
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) level.getBlockEntity(heartPos);
        List<Vindicator> raiders = new ArrayList<>();
        TestSupport.atTestEnd(helper, () -> {
            raiders.forEach(Entity::discard);
            heart.getUnits().forEach(Entity::discard);
            heart.getCats().forEach(Entity::discard);
            VillageFolk.inhabitants(level, heartPos).forEach(Entity::discard);
            level.setBlock(heartPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.getChunkSource().removeTicketWithRadius(TestTickets.raidTrial(), middle, radius);
        });
        List<VillageExits.Approach> approaches = new ArrayList<>();
        Set<BlockPos> forced = new HashSet<>();
        helper.onEachTick(() -> {
            TestSupport.setDayTimeForTest(helper, MIDNIGHT);
            for (VillageExits.Approach approach : approaches) {
                if (!raiders.isEmpty() && approach.isOpen(level)) {
                    forced.add(approach.point());
                }
            }
        });
        helper.startSequence()
                // The chunks of the ticket are ready after some ticks.
                .thenIdle(40)
                .thenExecute(() -> {
                    VillageReference reference = VillageReference.of(level, pieces).orElseThrow();
                    heart.setRepairReference(reference);
                    helper.assertTrue(heart.getLayout().scan(level,
                            VillageLayout.area(heartPos, reference)), "The heart must scan the village");
                    approaches.addAll(VillageExits.approaches(level, heartPos, heart.getLayout().gates()));
                    helper.assertTrue(wall.gateways().size() >= 2 && approaches.size() == wall.gateways().size(),
                            "Fence gates: " + heart.getLayout().gates() + ", approaches: " + approaches + ", gates: "
                            + wall.gateways());
                    helper.assertTrue(wall.towers().size() >= wall.gateways().size()
                            && heart.getLayout().validPosts().size() == wall.towers().size(),
                            "Archer posts: " + heart.getLayout().validPosts() + ", towers: " + wall.towers());
                    List<String> problems = stationProblems(level, site, heart, wall);
                    helper.assertTrue(problems.isEmpty(), "Problems of the stations: " + problems);
                    if (wall.gateways().stream().anyMatch(gate -> gate.kind() == Gate.Kind.PORT)) {
                        checkFerry(helper, heartPos, reference);
                    }
                })
                .thenExecute(() -> {
                    heart.getLayout().gates().forEach(gate -> level.setBlock(gate, level.getBlockState(gate)
                            .setValue(FenceGateBlock.OPEN, false), Block.UPDATE_CLIENTS));
                    Raid raid = new Raid(heartPos, level.getDifficulty());
                    for (VillageExits.Approach approach : VillageRaids.walls(level, heartPos).approaches()) {
                        Vindicator raider = EntityType.VINDICATOR.create(level, EntitySpawnReason.EVENT);
                        raider.setPos(approach.point().getBottomCenter());
                        level.addFreshEntity(raider);
                        raid.joinRaid(level, 1, raider, null, true);
                        raiders.add(raider);
                    }
                    helper.assertTrue(raiders.size() == approaches.size(), "Raiders: " + raiders.size());
                })
                .thenWaitUntil(() -> helper.assertTrue(raiders.stream().allMatch(raider -> VillageWalls.squareDistance(
                        heartPos, raider.blockPosition()) <= MarchOnVillageGoal.ARRIVAL),
                        "The raiders must go to the heart at " + heartPos.toShortString() + ": " + raiders.stream()
                                .map(raider -> raider.blockPosition().toShortString()).toList()))
                .thenExecute(() -> helper.assertTrue(forced.size() == approaches.size(),
                        "Forced gates: " + forced + " of " + approaches))
                .thenExecute(() -> {
                    Raid raid = raiders.getFirst().getCurrentRaid();
                    BlockPos cage = approaches.getFirst().point();
                    BlockPos.betweenClosed(cage.offset(-1, 0, -1), cage.offset(1, 2, 1))
                            .forEach(pos -> level.setBlock(pos,
                                    pos.getX() == cage.getX() && pos.getZ() == cage.getZ()
                                            && pos.getY() < cage.getY() + 2
                                            ? Blocks.AIR.defaultBlockState() : Blocks.STONE.defaultBlockState(),
                                    Block.UPDATE_CLIENTS));
                    Vindicator raider = EntityType.VINDICATOR.create(level, EntitySpawnReason.EVENT);
                    raider.setPos(cage.getBottomCenter());
                    level.addFreshEntity(raider);
                    raid.joinRaid(level, 1, raider, null, true);
                    raiders.add(raider);
                    helper.assertTrue(raider.getCurrentRaid() == raid, "The vindicator in the cage must join the raid");
                })
                .thenWaitUntil(() -> helper.assertTrue(raiders.getLast().getCurrentRaid() == null,
                        "The vindicator in the cage must leave the raid"))
                .thenExecuteFor(100, () -> helper.assertTrue(raiders.getLast().getCurrentRaid() == null,
                        "The vindicator in the cage must not join the raid again"))
                .thenExecute(() -> helper.assertTrue(raiders.getFirst().getCurrentRaid() != null,
                        "The raiders in the village must stay in the raid"))
                .thenSucceed();
    }

    /** The ferry has a route over the water between the port and the pier. */
    private static void checkFerry(GameTestHelper helper, BlockPos heart, VillageReference reference) {
        Optional<AbstractBoat> boat = Ferries.open(helper.getLevel(), heart, reference.piers());
        TestSupport.atTestEnd(helper, () -> boat.ifPresent(ferry -> {
            ferry.getPassengers().forEach(Entity::discard);
            ferry.discard();
        }));
        helper.assertTrue(reference.piers().size() == 2 && boat.isPresent(),
                "The port and the pier must have a ferry: " + reference.piers());
    }

    private static List<StructurePiece> pieces(ServerLevel level, VillageSiteGrid site, FreePlan plan,
            WallSurface wall) {
        FortifiedVillageStructure structure = (FortifiedVillageStructure) level.registryAccess()
                .lookupOrThrow(Registries.STRUCTURE).getOrThrow(Settlements.VILLAGE_STRUCTURE).value();
        FreeStreetPiece.Materials land = FreeSites.MATERIALS;
        FreeStreetPiece.Materials materials = new FreeStreetPiece.Materials(land.stairs(), land.post(), land.lantern(),
                Optional.of(structure.wall().pier()));
        List<StructurePiece> pieces = new ArrayList<>(FreeBuildings.of(level.getServer().getStructureManager(), site,
                plan, List.of(wall), materials, building -> Optional.of(FreeSites.element(level, COTTAGE)))
                .pieces());
        FreeWalls.bridge(site, plan.ground(), structure.wall().pier()).ifPresent(pieces::add);
        pieces.addAll(FreeWalls.of(level.getServer().getStructureManager(), site, wall, structure.wall()));
        return pieces;
    }

    /** Each gate and each tower gives a station. A guard walks to the stations and to the archer posts. */
    private static List<String> stationProblems(ServerLevel level, VillageSiteGrid site, VillageHeartBlockEntity heart,
            WallSurface wall) {
        List<String> problems = new ArrayList<>();
        List<BlockPos> stations = heart.guardStations();
        if (stations.size() < wall.gateways().size()) {
            problems.add(stations.size() + " stations");
        }
        BlockPos plaza = heart.getBlockPos().south(2);
        stations.forEach(station -> checkWay(level, plaza, station, problems));
        for (Tower tower : wall.towers()) {
            BlockPos landing = FreeSites.feet(site, tower.landing(site.grid()), tower.height());
            BlockPos middle = FreeSites.feet(site, tower.middle(site.grid()), tower.height());
            checkWay(level, plaza, landing, problems);
            heart.getLayout().validPosts().stream().filter(post -> post.getX() == middle.getX()
                    && post.getZ() == middle.getZ()).findFirst().ifPresentOrElse(
                            post -> checkWay(level, landing, post, problems),
                            () -> problems.add("no archer post on " + tower));
        }
        return problems;
    }

    /** A guard has a way with the range of its own navigation. */
    private static void checkWay(ServerLevel level, BlockPos from, BlockPos to, List<String> problems) {
        GuardEntity walker = ModEntities.GUARD.get().create(level, EntitySpawnReason.EVENT);
        walker.setPos(from.getBottomCenter());
        walker.setOnGround(true);
        Path path = walker.getNavigation().createPath(to, 0);
        if (path == null || !path.canReach()) {
            problems.add("no way from " + from.toShortString() + " to " + to.toShortString());
        }
        walker.discard();
    }
}
