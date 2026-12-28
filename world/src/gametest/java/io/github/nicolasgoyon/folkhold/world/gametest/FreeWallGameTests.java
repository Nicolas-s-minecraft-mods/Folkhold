package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Catalogue;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.FreePlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.StreetSurface;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.VillageLevel;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.WallSurface;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageExits;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeStreetPiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeWalls;
import io.github.nicolasgoyon.folkhold.world.village.structure.PalisadePiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.PierPiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageSiteGrid;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.pathfinder.Path;

/**
 * In-game test of the walls of a plan with a free outline (see {@link FreeWalls}): a small village between 2 rivers.
 * The test makes the site far from the other tests.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class FreeWallGameTests {
    /** The distance of the site from the chunk (0, 0), in chunks. */
    private static final int DISTANCE = 960;
    private static final int SIZE = 144;
    /** The site is this number of blocks above the ground of the test world: the river has its place. */
    private static final int RISE = 6;
    /** The first X of the 2 rivers. The village is between them. */
    private static final int WEST_RIVER = 36;
    private static final int EAST_RIVER = 104;
    private static final int RIVER_WIDTH = 8;

    private FreeWallGameTests() {
    }

    /**
     * The village has a palisade on the land side, and no palisade along the rivers. Each gate stands on its place, and
     * the raids find an approach for each gate. With the gates open, a villager has a path from the plaza through each
     * gate, also over the bridge to the other bank, and a pillager has a path from each approach to the plaza.
     */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "free_walls")
    public static void villagerCrossesTheBridgeOfAVillageBetweenRivers(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos start = TestSupport.villageStart(DISTANCE, DISTANCE);
        VillageSiteGrid site = FreeSites.river(level, start, SIZE, x -> RISE,
                x -> (x >= WEST_RIVER && x < WEST_RIVER + RIVER_WIDTH)
                        || (x >= EAST_RIVER && x < EAST_RIVER + RIVER_WIDTH));
        FreePlan plan = FreePlan.of(site.grid(), new Catalogue(List.of(FreeSites.type("home", 9, 9, 1)), "home"),
                new VillageLevel(Map.of("home", 16), 0.3, List.of(), 0, 0));
        StreetSurface surface = plan.surface();
        WallSurface wall = plan.walls(surface, 0, 12).getLast();
        FortifiedVillageStructure structure = (FortifiedVillageStructure) level.registryAccess()
                .lookupOrThrow(Registries.STRUCTURE).getOrThrow(Settlements.VILLAGE_STRUCTURE).value();
        List<StructurePiece> pieces = new ArrayList<>(FreeStreetPiece.of(site, plan, surface, List.of(), List.of(wall),
                FreeSites.MATERIALS));
        pieces.addAll(FreeWalls.of(level.getServer().getStructureManager(), site, wall, structure.wall()));
        pieces.forEach(piece -> FreeSites.build(level, piece));
        helper.assertTrue(wall.gateways().size() >= 2
                && wall.gateways().stream().anyMatch(WallSurface.Gateway::bridge),
                "Gates: " + wall.gateways());

        List<String> problems = new ArrayList<>();
        // A deck before the palisade cannot cut a column at its side.
        if (pieces.reversed().stream().dropWhile(piece -> !(piece instanceof PierPiece))
                .anyMatch(PalisadePiece.class::isInstance)) {
            problems.add("a bridge or a pier after the palisade");
        }
        checkPalisade(level, site, wall, pieces, problems);
        int plaza = plan.ground().plaza().centerZ() * SIZE + plan.ground().plaza().centerX();
        BlockPos heart = FreeSites.feet(site, plaza, site.grid().height(plaza));
        List<BlockPos> gates = new ArrayList<>();
        for (WallSurface.Gateway gateway : wall.gateways()) {
            BlockPos middle = FreeSites.feet(site, gateway.cell(), gateway.height());
            for (int along = -1; along <= 1; along++) {
                BlockPos pos = middle.offset(gateway.out().dz() * along, 0, gateway.out().dx() * along);
                if (!level.getBlockState(pos).is(BlockTags.FENCE_GATES)) {
                    problems.add("no fence gate at " + pos.toShortString());
                }
                gates.add(pos);
            }
        }
        List<VillageExits.Approach> approaches = VillageExits.approaches(level, heart, gates);
        if (approaches.size() != wall.gateways().size()) {
            problems.add(approaches.size() + " approaches for the plaza " + heart + " and the gates "
                    + wall.gateways());
        }
        gates.forEach(pos -> level.setBlock(pos, level.getBlockState(pos).setValue(FenceGateBlock.OPEN, true),
                Block.UPDATE_CLIENTS));
        for (WallSurface.Gateway gateway : wall.gateways()) {
            int rows = gateway.span().size() + 4;
            BlockPos out = FreeSites.feet(site, gateway.cell(), gateway.height()).offset(gateway.out().dx() * rows, 0,
                    gateway.out().dz() * rows);
            Path path = FreeSites.path(level, heart, out);
            if (path == null || !path.canReach()) {
                problems.add("no path of a villager from the plaza to " + out.toShortString() + " out of " + gateway);
            } else if (IntStream.range(0, path.getNodeCount()).anyMatch(node -> !level.getFluidState(
                    path.getNodePos(node)).isEmpty())) {
                problems.add("a path of a villager in the water at " + gateway);
            }
        }
        for (VillageExits.Approach approach : approaches) {
            Pillager pillager = EntityType.PILLAGER.create(level, EntitySpawnReason.EVENT);
            pillager.setPos(approach.point().getBottomCenter());
            pillager.setOnGround(true);
            // The march of a raid goes in stages. One search needs a long range here.
            pillager.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(SIZE);
            Path path = pillager.getNavigation().createPath(heart, 1);
            if (path == null || !path.canReach()) {
                problems.add("no path of a pillager from " + approach.point().toShortString() + " to the plaza");
            }
            pillager.discard();
        }
        helper.assertTrue(problems.isEmpty(), problems.size() + " problems of the wall: "
                + problems.stream().limit(10).toList());
        helper.succeed();
    }

    /** Each column of the plan is in one segment, with its logs. No column stands next to the river bank only. */
    private static void checkPalisade(ServerLevel level, VillageSiteGrid site, WallSurface wall,
            List<StructurePiece> pieces, List<String> problems) {
        int columns = pieces.stream().filter(PalisadePiece.class::isInstance).map(PalisadePiece.class::cast)
                .mapToInt(piece -> piece.bases().length).sum();
        if (columns != wall.columns().size() || columns < 50) {
            problems.add(columns + " columns in the segments, " + wall.columns().size() + " in the plan");
        }
        int bank = 0;
        for (Map.Entry<Integer, Integer> column : wall.columns().entrySet()) {
            BlockPos base = FreeSites.feet(site, column.getKey(), column.getValue());
            for (int log = 0; log < 4; log++) {
                if (!level.getBlockState(base.above(log)).is(BlockTags.LOGS)) {
                    problems.add("no log at " + base.above(log).toShortString());
                }
            }
            bank += column.getKey() % SIZE == EAST_RIVER - 1
                    || column.getKey() % SIZE == WEST_RIVER + RIVER_WIDTH ? 1 : 0;
        }
        if (bank > 4) {
            problems.add(bank + " columns along the rivers");
        }
    }
}
