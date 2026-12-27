package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Catalogue;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.FreePlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Gate;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.StreetSurface;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.VillageLevel;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeStreetPiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageSiteGrid;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.pathfinder.Path;

/**
 * In-game test of the streets of a plan with a free outline (see {@link FreeStreetPiece}): the streets of a small
 * village on a hill of dirt. The test makes the hill far from the other tests.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class FreeStreetGameTests {
    /** The distance of the hill from the chunk (0, 0), in chunks. */
    private static final int DISTANCE = 900;
    /** The number of cells of a side of the site. */
    private static final int SIZE = 112;
    /** The hill goes up 1 block for this number of cells. */
    private static final int SLOPE = 7;

    private FreeStreetGameTests() {
    }

    /**
     * A villager of a faction village has a path from each gate to the plaza, on the streets of a hill. Each street
     * column has a block of path at its level with 2 free blocks above it, or a stair and 2 free blocks. The streets
     * have stairs and lamps. The pieces keep their columns in a save.
     */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "free_streets")
    public static void villagerWalksFromEachGateToThePlaza(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos start = TestSupport.villageStart(DISTANCE, DISTANCE);
        VillageSiteGrid site = FreeSites.hill(level, start, SIZE, x -> x / SLOPE);
        FreePlan plan = FreePlan.of(site.grid(), new Catalogue(List.of(FreeSites.type("home", 9, 9, 2),
                FreeSites.type("hall", 13, 13, 1)), "home"),
                new VillageLevel(Map.of("home", 8, "hall", 1), 0.3, List.of(), 0, 0));
        StreetSurface surface = plan.surface();
        List<FreeStreetPiece> pieces = FreeStreetPiece.of(site, plan, surface, List.of(), List.of(),
                FreeSites.MATERIALS);
        List<String> problems = new ArrayList<>();
        for (FreeStreetPiece piece : pieces) {
            FreeSites.build(level, piece);
            FreeStreetPiece loaded = new FreeStreetPiece(piece.createTag(
                    StructurePieceSerializationContext.fromLevel(level)));
            if (!loaded.columns().equals(piece.columns())) {
                problems.add("a piece loses its columns in a save: " + piece.getBoundingBox());
            }
        }
        checkColumns(level, pieces, problems);

        int plaza = plan.ground().plaza().centerZ() * SIZE + plan.ground().plaza().centerX();
        BlockPos target = FreeSites.feet(site, plaza, site.grid().height(plaza));
        helper.assertTrue(plan.ground().gates().size() >= 2, "Gates: " + plan.ground().gates().size());
        for (Gate gate : plan.ground().gates()) {
            BlockPos feet = FreeSites.feet(site, gate.cell(), surface.height(gate.cell()));
            Path path = FreeSites.path(level, feet, target);
            if (path == null || !path.canReach()) {
                problems.add("no path from the gate at " + feet + " to the plaza at " + target);
            }
        }
        helper.assertTrue(problems.isEmpty(), problems.size() + " problems of the streets: "
                + problems.stream().limit(10).toList());
        helper.succeed();
    }

    /** Checks the blocks of the columns of the pieces. */
    private static void checkColumns(ServerLevel level, List<FreeStreetPiece> pieces, List<String> problems) {
        int stairs = 0;
        int lamps = 0;
        for (FreeStreetPiece.Column column : pieces.stream().flatMap(piece -> piece.columns().stream()).toList()) {
            BlockPos ground = new BlockPos(column.x(), column.level(), column.z());
            if (column.lamp()) {
                lamps++;
                if (!level.getBlockState(ground.above(1)).is(BlockTags.FENCES)
                        || !level.getBlockState(ground.above(3)).is(Blocks.LANTERN)) {
                    problems.add("no lamp at " + ground);
                }
                continue;
            }
            BlockState path = level.getBlockState(ground);
            if (!path.is(Blocks.DIRT_PATH) && !path.is(Blocks.GRAVEL) && !path.is(Blocks.COARSE_DIRT)) {
                problems.add("no path at " + ground + ": " + path);
            }
            boolean stair = level.getBlockState(ground.above()).is(BlockTags.STAIRS);
            if (stair != column.stair().isPresent()) {
                problems.add("wrong stair at " + ground);
            }
            stairs += stair ? 1 : 0;
            BlockPos free = stair ? ground.above(2) : ground.above();
            if (!level.getBlockState(free).isAir() || !level.getBlockState(free.above()).isAir()) {
                problems.add("no free space above " + ground);
            }
        }
        if (stairs < 10 || lamps < 5) {
            problems.add(stairs + " stairs and " + lamps + " lamps");
        }
    }
}
