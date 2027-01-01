package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.BuildingType;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Catalogue;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.FreePlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.VillageLevel;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.VillageOutline;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.WallSurface;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.construction.BuilderSite;
import io.github.nicolasgoyon.folkhold.world.construction.BuilderSites;
import io.github.nicolasgoyon.folkhold.world.registry.ModProfessions;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.RingWall;
import io.github.nicolasgoyon.folkhold.world.village.VillageExits;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import io.github.nicolasgoyon.folkhold.world.village.VillagePlots;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.VillageRepairData;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeBuildings;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeOutlinePiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeStreetPiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeWalls;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageSiteGrid;
import io.github.nicolasgoyon.folkhold.world.village.structure.WallSettings;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * In-game test of the next wall of a village with a free outline (see
 * {@link io.github.nicolasgoyon.folkhold.world.village.structure.FreeRings}): a village on a hill, far from the other
 * tests.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class FreeRingGameTests {
    /** The distance of the hill from the chunk (0, 0), in chunks. */
    private static final int DISTANCE = 1050;
    private static final int SIZE = 256;
    /** The hill goes up 1 block for this number of blocks. */
    private static final int SLOPE = 16;
    /** The height of the coast above the base of the test, with a sea 3 blocks deep. */
    private static final int COAST = 5;
    private static final int HAMLET_LEVEL = 4;
    private static final int TOWN_LEVEL = 9;
    /** The test loads the chunks of this number of blocks around the village. */
    private static final int LOAD_REACH = 96;
    private static final BuildingType.Footprint HOME = new BuildingType.Footprint(9, 9);
    private static final Identifier COTTAGE = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID,
            "village/house_cottage");

    private FreeRingGameTests() {
    }

    /**
     * A hamlet gets to the town tier. The builders start one site for each part of the next wall: the wall goes around
     * the village and its first wall stays. With all the blocks in place and the gates open, a walk from the plaza goes
     * out of each new gate, to each new plot and to the stair of each tower. With the new gates closed, no walk goes
     * out.
     */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "free_ring")
    public static void townBuildsTheNextWallOfAFreeVillage(GameTestHelper helper) {
        ChunkPos start = TestSupport.villageStart(DISTANCE, DISTANCE);
        growToTown(helper, start, FreeSites.hill(helper.getLevel(), start, SIZE, x -> x / SLOPE), FreeSites.MATERIALS,
                false);
    }

    /**
     * As {@link #townBuildsTheNextWallOfAFreeVillage}, for a village on the coast with streets on stilts: the next wall
     * is on the land side.
     */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "free_ring_coast")
    public static void townBuildsTheNextWallOfAVillageOnTheCoast(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos start = TestSupport.villageStart(DISTANCE, DISTANCE + SIZE / 16 + 1);
        WallSettings wall = ((FortifiedVillageStructure) level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(Settlements.VILLAGE_STRUCTURE).value()).wall();
        FreeStreetPiece.Materials land = FreeSites.MATERIALS;
        growToTown(helper, start, FreeSites.river(level, start, SIZE, x -> COAST, x -> x >= SIZE / 2 + 12)
                .withStilts(), new FreeStreetPiece.Materials(land.stairs(), land.post(), land.lantern(),
                        Optional.of(wall.pier())), true);
    }

    private static void growToTown(GameTestHelper helper, ChunkPos start, VillageSiteGrid site,
            FreeStreetPiece.Materials materials, boolean coast) {
        ServerLevel level = helper.getLevel();
        FreePlan plan = FreePlan.of(site.grid(), new Catalogue(List.of(FreeSites.type("home", 9, 9, 1)), "home"),
                new VillageLevel(Map.of("home", 8), 0.2, List.of(), 0, 0));
        FortifiedVillageStructure structure = (FortifiedVillageStructure) level.registryAccess()
                .lookupOrThrow(Registries.STRUCTURE).getOrThrow(Settlements.VILLAGE_STRUCTURE).value();
        WallSurface wall = plan.walls(plan.surface(), 0, 12).getLast();
        List<StructurePiece> pieces = new ArrayList<>(FreeBuildings.of(level.getServer().getStructureManager(), site,
                plan, List.of(wall), materials, building -> Optional.of(FreeSites.element(level, COTTAGE)))
                .pieces());
        pieces.addAll(FreeWalls.of(level.getServer().getStructureManager(), site, wall, structure.wall()));
        pieces.forEach(piece -> FreeSites.build(level, piece));
        VillageOutline outline = plan.outline(wall);
        FreeOutlinePiece saved = new FreeOutlinePiece(new FreeOutlinePiece(site, outline,
                new FreeOutlinePiece.Style(1, HOME, materials)).createTag(
                        StructurePieceSerializationContext.fromLevel(level)));
        helper.assertTrue(saved.outline().equals(outline), "The save must keep the outline");

        int plaza = plan.ground().plaza().centerZ() * SIZE + plan.ground().plaza().centerX();
        BlockPos heartPos = FreeSites.feet(site, plaza, site.grid().height(plaza));
        level.setBlock(heartPos, ModBlocks.VILLAGE_HEART.get().defaultBlockState(), Block.UPDATE_ALL);
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) level.getBlockEntity(heartPos);
        heart.ensureSettlement();
        pieces.add(saved);
        VillageReference first = VillageReference.of(level, pieces).orElseThrow();
        heart.setRepairReference(first);
        heart.ringWall().setSite(new RingWall.Site(new FortifiedVillageStructure.Variant(HolderSet.direct(),
                structure.startPool(), structure.wall(), structure.homes(), Optional.empty()), start, heartPos,
                Optional.empty(), Optional.of(saved)));
        Settlement settlement = Settlements.of(level.getServer(), heart).orElseThrow();
        Settlements.startEconomy(level.getServer(), settlement);
        settlement.setProgress(HAMLET_LEVEL, 0);
        Villager builder = VillageFolk.spawn(level, heartPos, ModProfessions.BUILDER.get());
        TestSupport.atTestEnd(helper, () -> {
            BuilderSites.stop(level);
            builder.discard();
            VillageFolk.inhabitants(level, heartPos).forEach(Entity::discard);
            heart.ringWall().clear();
            VillageRepairData.get(level).forget(heartPos);
            level.setBlock(heartPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        });
        helper.assertTrue(RingWall.check(level, heart).isEmpty(), "A hamlet must start no wall");

        BoundingBox firstArea = first.area().orElseThrow();
        for (int x = (firstArea.minX() - LOAD_REACH) >> 4; x <= (firstArea.maxX() + LOAD_REACH) >> 4; x++) {
            for (int z = (firstArea.minZ() - LOAD_REACH) >> 4; z <= (firstArea.maxZ() + LOAD_REACH) >> 4; z++) {
                level.getChunk(x, z);
            }
        }
        settlement.setProgress(TOWN_LEVEL, 0);
        int sites = 0;
        for (Optional<BuilderSite> found = RingWall.check(level, heart); found.isPresent();
                found = RingWall.check(level, heart)) {
            sites++;
            BuilderSites.stop(level);
            helper.assertTrue(found.get().isRepair() && sites < 500, "Wrong site " + sites);
        }
        FreeOutlinePiece next = heart.ringWall().pieces(level).stream().filter(FreeOutlinePiece.class::isInstance)
                .map(FreeOutlinePiece.class::cast).findFirst().orElseThrow();
        helper.assertTrue(sites > 4 && next.style().walls() == 2,
                "The town must start the sites of its wall: " + sites);
        RingWall.startedBlocks(level, heart).forEach((pos, state) -> level.setBlock(pos, state, Block.UPDATE_CLIENTS));

        VillageReference reference = heart.repairReference(level).orElseThrow();
        helper.assertTrue(reference.palisades().containsAll(first.palisades())
                && reference.plots().containsAll(first.plots()), "The first wall and the plots must stay");
        helper.assertTrue(reference.grounds().equals(List.of(saved.ground(), next.ground())),
                "The 2 walls must give their ground: " + reference.grounds().size());
        BoundingBox area = reference.area().orElseThrow();
        helper.assertTrue(area.minX() < firstArea.minX() && (coast || area.maxX() > firstArea.maxX())
                && area.minZ() < firstArea.minZ() && area.maxZ() > firstArea.maxZ(),
                "The area " + area + " must hold the next wall around " + firstArea);
        heart.getLayout().scan(level, heart.scanArea(level));
        List<String> problems = new ArrayList<>();
        checkWalks(level, heart, reference, first, area.inflatedBy(16), problems);
        helper.assertTrue(problems.isEmpty(), problems.size() + " problems: " + problems.stream().limit(10).toList());
        helper.succeed();
    }

    private static void checkWalks(ServerLevel level, VillageHeartBlockEntity heart, VillageReference reference,
            VillageReference first, BoundingBox walk, List<String> problems) {
        BlockPos heartPos = heart.getBlockPos();
        List<BlockPos> gates = heart.getLayout().gates();
        gates.forEach(gate -> open(level, gate, true));
        Set<Long> reached = FortifiedVillageGameTests.reachedColumns(level, heartPos, walk);
        List<VillageExits.Approach> approaches = VillageExits.approaches(level, heartPos, gates);
        List<VillageExits.Approach> added = approaches.stream().filter(approach -> first.pieces().stream()
                .noneMatch(piece -> piece.template().getPath().endsWith("gate")
                        && piece.origin().closerThan(approach.gates().getFirst(), 6))).toList();
        if (added.isEmpty() || added.size() == approaches.size()) {
            problems.add(added.size() + " new gates of " + approaches.size());
        }
        for (VillageExits.Approach approach : approaches) {
            check(reached, approach.point(), "gate", problems);
        }
        int plots = 0;
        for (VillagePlots.Plot plot : reference.plots()) {
            if (!first.plots().contains(plot)) {
                plots++;
                check(reached, plot.front(), "plot", problems);
            }
        }
        long towers = reference.pieces().stream()
                .filter(piece -> piece.template().getPath().endsWith("/tower")).count();
        if (plots < 4 || towers < added.size() || heart.getLayout().validPosts().size() != towers) {
            problems.add(plots + " new plots, " + towers + " towers, posts " + heart.getLayout().validPosts());
        }
        Set<BlockPos> closed = new HashSet<>();
        added.forEach(approach -> closed.addAll(approach.blocks()));
        closed.forEach(gate -> open(level, gate, false));
        Set<Long> inside = FortifiedVillageGameTests.reachedColumns(level, heartPos, walk);
        for (VillageExits.Approach approach : added) {
            if (inside.contains(ChunkPos.pack(approach.point().getX(), approach.point().getZ()))) {
                problems.add("a walk out of the closed wall to " + approach.point().toShortString());
            }
        }
    }

    private static void check(Set<Long> reached, BlockPos pos, String name, List<String> problems) {
        if (!reached.contains(ChunkPos.pack(pos.getX(), pos.getZ()))) {
            problems.add("no walk to the " + name + " at " + pos.toShortString());
        }
    }

    private static void open(ServerLevel level, BlockPos gate, boolean open) {
        BlockState state = level.getBlockState(gate);
        if (state.getBlock() instanceof FenceGateBlock) {
            level.setBlock(gate, state.setValue(FenceGateBlock.OPEN, open), Block.UPDATE_CLIENTS);
        }
    }
}
