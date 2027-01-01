package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Catalogue;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.FreePlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.VillageLevel;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.WallSurface;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.construction.BuilderSite;
import io.github.nicolasgoyon.folkhold.world.construction.BuilderSites;
import io.github.nicolasgoyon.folkhold.world.construction.GhostPlacement;
import io.github.nicolasgoyon.folkhold.world.registry.ModProfessions;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.StreetBlocks;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import io.github.nicolasgoyon.folkhold.world.village.VillageGrowth;
import io.github.nicolasgoyon.folkhold.world.village.VillagePlots;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.VillageRepairData;
import io.github.nicolasgoyon.folkhold.world.village.VillageRepairs;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeBuildings;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreePlotPiece;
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
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.pathfinder.Path;

/**
 * In-game test of the growth and of the repairs of a village with a free outline (see {@link FreePlotPiece}): a village
 * on a hill, far from the other tests.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class FreeGrowthGameTests {
    /** The distance of the hill from the chunk (0, 0), in chunks. */
    private static final int DISTANCE = 990;
    private static final int SIZE = 112;
    /** The hill goes up 1 block for this number of blocks. */
    private static final int SLOPE = 6;
    /** The number of buildings of the growth. */
    private static final int NEW_BUILDINGS = 3;
    private static final Identifier HOMES = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "village/homes");
    private static final Identifier COTTAGE = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID,
            "village/house_cottage");

    private FreeGrowthGameTests() {
    }

    /**
     * The builders put the new buildings on the spare plots of the plan. Each building stands in the area of its own
     * plot, on its floor, and a villager has a path from the plaza to its door. A hole in a street and a missing log of
     * the palisade are damaged blocks, and the village starts a repair. A new workshop has the building of its job.
     */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "free_growth")
    public static void buildersUseTheSparePlotsAndRepairTheVillage(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        TestSupport.setConfigForTest(helper, WorldConfig.CONSTRUCTION_GROWTH, true);
        ChunkPos start = TestSupport.villageStart(DISTANCE, DISTANCE);
        VillageSiteGrid site = FreeSites.hill(level, start, SIZE, x -> x / SLOPE);
        FreePlan plan = FreePlan.of(site.grid(), new Catalogue(List.of(FreeSites.type("home", 9, 17, 1)), "home"),
                new VillageLevel(Map.of("home", 4), 0.12, List.of(), 0, 0));
        List<StructurePiece> pieces = pieces(level, site, plan);
        pieces.forEach(piece -> FreeSites.build(level, piece));
        VillageReference pieceReference = VillageReference.of(level, pieces).orElseThrow().withHomes(HOMES);
        List<VillagePlots.Plot> spare = pieceReference.plots().stream().filter(plot -> !plot.built()).toList();
        helper.assertTrue(spare.size() >= NEW_BUILDINGS,
                "Spare plots: " + spare);
        VillageReference reference = VillageReference.load(level.registryAccess().lookupOrThrow(Registries.BLOCK),
                pieceReference.withStreets(StreetBlocks.record(level, pieceReference)).save()).orElseThrow();
        helper.assertTrue(reference.plots().equals(pieceReference.plots()), "The save must keep the plots");

        int plaza = plan.ground().plaza().centerZ() * SIZE + plan.ground().plaza().centerX();
        BlockPos heartPos = FreeSites.feet(site, plaza, site.grid().height(plaza));
        VillageHeart village = heart(level, heartPos, reference);
        List<String> problems = new ArrayList<>();
        try {
            grow(level, village, spare, problems);
            repair(level, village, problems);
        } finally {
            BuilderSites.stop(level);
            village.builder().discard();
            village.block().getUnits().forEach(Entity::discard);
            village.block().getCats().forEach(Entity::discard);
            VillageFolk.inhabitants(level, heartPos).forEach(Entity::discard);
            VillageRepairData.get(level).forget(heartPos);
            level.setBlock(heartPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        helper.assertTrue(problems.isEmpty(), problems.size() + " problems: " + problems.stream().limit(10).toList());
        helper.succeed();
    }

    private static List<StructurePiece> pieces(ServerLevel level, VillageSiteGrid site, FreePlan plan) {
        FortifiedVillageStructure structure = (FortifiedVillageStructure) level.registryAccess()
                .lookupOrThrow(Registries.STRUCTURE).getOrThrow(Settlements.VILLAGE_STRUCTURE).value();
        WallSurface wall = plan.walls(plan.surface(), 0, 12).getLast();
        List<StructurePiece> pieces = new ArrayList<>(FreeBuildings.of(level.getServer().getStructureManager(), site,
                plan, List.of(wall), FreeSites.MATERIALS, building -> Optional.of(FreeSites.element(level, COTTAGE)))
                .pieces());
        pieces.addAll(FreeWalls.of(level.getServer().getStructureManager(), site,
                wall, structure.wall()));
        // The village reads its plan from the saved pieces.
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
        pieces.replaceAll(piece -> piece instanceof FreePlotPiece ? new FreePlotPiece(piece.createTag(context))
                : piece instanceof FreeStreetPiece ? new FreeStreetPiece(piece.createTag(context)) : piece);
        return pieces;
    }

    private record VillageHeart(VillageHeartBlockEntity block, Villager builder) {
    }

    private static VillageHeart heart(ServerLevel level, BlockPos heartPos, VillageReference reference) {
        level.setBlock(heartPos, ModBlocks.VILLAGE_HEART.get().defaultBlockState(), Block.UPDATE_ALL);
        VillageHeartBlockEntity heart = (VillageHeartBlockEntity) level.getBlockEntity(heartPos);
        heart.ensureSettlement();
        heart.setRepairReference(reference);
        Settlement settlement = Settlements.of(level.getServer(), heart).orElseThrow();
        settlement.setProgress(1, 0);
        settlement.setBiome("minecraft:plains");
        settlement.setLegacyJobs(false);
        settlement.setJobPosts(Optional.empty());
        heart.ensureGarrison(level.getGameTime());
        return new VillageHeart(heart, VillageFolk.spawn(level, heartPos, ModProfessions.BUILDER.get()));
    }

    /** The growth starts some buildings, one after the other. */
    private static void grow(ServerLevel level, VillageHeart village, List<VillagePlots.Plot> spare,
            List<String> problems) {
        Set<VillagePlots.Plot> used = new HashSet<>();
        for (int i = 0; i < NEW_BUILDINGS; i++) {
            Optional<BuilderSite> site = VillageGrowth.check(level, village.block());
            if (site.isEmpty()) {
                problems.add("no construction site after " + i + " buildings");
                return;
            }
            StructureTemplate template = level.getStructureManager().get(site.get().template()).orElseThrow();
            BoundingBox box = GhostPlacement.box(template.getSize(), site.get().rotation(), Mirror.NONE,
                    site.get().origin());
            if (site.get().template().getPath().startsWith("village/job_")) {
                problems.add("the plain workshop " + site.get().template());
            }
            Optional<VillagePlots.Plot> plot = spare.stream().filter(found -> found.area().filter(area ->
                    box.minX() >= area.minX() && box.maxX() <= area.maxX() && box.minZ() >= area.minZ()
                            && box.maxZ() <= area.maxZ() && box.minY() == area.floor() - 1).isPresent()).findFirst();
            if (plot.isEmpty() || !used.add(plot.get())) {
                problems.add("the building " + site.get().template() + " is not on a free spare plot: " + box);
                return;
            }
            template.placeInWorld(level, site.get().origin(), site.get().origin(),
                    GhostPlacement.settings(site.get().rotation(), Mirror.NONE)
                            .addProcessor(JigsawReplacementProcessor.INSTANCE), level.getRandom(),
                            Block.UPDATE_CLIENTS);
            BuilderSites.stop(level);
            village.block().requestScan();
            village.block().ensureGarrison(level.getGameTime());
            BlockPos door = plot.get().front();
            Path path = FreeSites.path(level, village.block().getBlockPos().south(2), door);
            if (path == null || !path.canReach()) {
                problems.add("no path from the plaza to the door at " + door.toShortString() + " of "
                        + site.get().template());
            }
        }
    }

    /** A hole in a street and a hole in the palisade are damage. */
    private static void repair(ServerLevel level, VillageHeart village, List<String> problems) {
        VillageReference reference = village.block().repairReference(level).orElseThrow();
        BlockPos street = reference.streets().keySet().stream().filter(reference::isInArea)
                .min((a, b) -> Double.compare(a.distSqr(village.block().getBlockPos()),
                        b.distSqr(village.block().getBlockPos()))).orElseThrow();
        BlockPos log = reference.palisades().getFirst().start().above(2);
        level.setBlock(street, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(log, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        Set<BlockPos> damaged = VillageRepairs.damaged(level, village.block(), reference);
        if (!damaged.equals(Set.of(street, log))) {
            problems.add("damaged blocks: " + damaged + ", expected " + street + " and " + log);
        }
        Optional<BuilderSite> site = VillageRepairs.check(level, village.block());
        if (site.isEmpty() || !site.get().isRepair()) {
            problems.add("no repair site: " + site);
        }
    }
}
