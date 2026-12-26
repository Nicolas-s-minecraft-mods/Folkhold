package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.BuildingType;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Catalogue;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.FreePlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Gate;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.SiteGrid;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.StreetSurface;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.VillageLevel;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.village.FolkNavigation;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeStreetPiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageSiteGrid;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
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
     * column has a block of path at its level with 2 free blocks above it, or a stair and 2 free blocks. The streets have
     * stairs and lamps. The pieces keep their columns in a save.
     */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "free_streets")
    public static void villagerWalksFromEachGateToThePlaza(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos start = TestSupport.villageStart(DISTANCE, DISTANCE);
        VillageSiteGrid site = hill(level, start);
        FreePlan plan = FreePlan.of(site.grid(), catalogue(),
                new VillageLevel(Map.of("home", 8, "hall", 1), 0.3, List.of(), 0, 0));
        StreetSurface surface = plan.surface();
        List<FreeStreetPiece> pieces = FreeStreetPiece.of(site, surface, new FreeStreetPiece.Materials(
                Blocks.COBBLESTONE_STAIRS.defaultBlockState(), Blocks.SPRUCE_FENCE.defaultBlockState(),
                Blocks.LANTERN.defaultBlockState()));
        List<String> problems = new ArrayList<>();
        for (FreeStreetPiece piece : pieces) {
            piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(),
                    piece.getBoundingBox(), ChunkPos.containing(piece.getBoundingBox().getCenter()),
                    piece.getBoundingBox().getCenter());
            FreeStreetPiece loaded = new FreeStreetPiece(piece.createTag(
                    StructurePieceSerializationContext.fromLevel(level)));
            if (!loaded.columns().equals(piece.columns())) {
                problems.add("a piece loses its columns in a save: " + piece.getBoundingBox());
            }
        }
        checkColumns(level, pieces, problems);

        int plaza = plan.ground().plaza().centerZ() * SIZE + plan.ground().plaza().centerX();
        BlockPos target = feet(site, plaza, site.grid().height(plaza));
        helper.assertTrue(plan.ground().gates().size() >= 2, "Gates: " + plan.ground().gates().size());
        for (Gate gate : plan.ground().gates()) {
            Villager villager = EntityType.VILLAGER.create(level, EntitySpawnReason.STRUCTURE);
            BlockPos feet = feet(site, gate.cell(), surface.height(gate.cell()));
            villager.setPos(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
            villager.setOnGround(true);
            villager.getPersistentData().putLong(Merchants.VILLAGE_TAG, target.asLong());
            FolkNavigation.equip(villager);
            Path path = villager.getNavigation().createPath(target, 1);
            if (path == null || !path.canReach()) {
                problems.add("no path from the gate at " + feet + " to the plaza at " + target);
            }
            villager.discard();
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

    private static BlockPos feet(VillageSiteGrid site, int cell, int height) {
        return new BlockPos(site.x(cell), height, site.z(cell));
    }

    /** Makes a hill of dirt with a top of grass: it goes up from the west to the east. */
    private static VillageSiteGrid hill(ServerLevel level, ChunkPos start) {
        int minX = start.getMinBlockX();
        int minZ = start.getMinBlockZ();
        level.getChunk(start.x(), start.z());
        int base = level.getHeight(Heightmap.Types.WORLD_SURFACE, minX, minZ);
        int[] heights = IntStream.range(0, SIZE * SIZE).map(cell -> base + cell % SIZE / SLOPE).toArray();
        for (int cell = 0; cell < heights.length; cell++) {
            int x = minX + cell % SIZE;
            int z = minZ + cell / SIZE;
            for (int y = base; y < heights[cell]; y++) {
                level.setBlock(new BlockPos(x, y, z), (y == heights[cell] - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT)
                        .defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        boolean[] none = new boolean[heights.length];
        return new VillageSiteGrid(new SiteGrid(SIZE, heights, none, none), minX, minZ);
    }

    private static Catalogue catalogue() {
        return new Catalogue(List.of(type("home", 9, 2), type("hall", 13, 1)), "home");
    }

    private static BuildingType type(String name, int side, int priority) {
        return new BuildingType(name, new BuildingType.Footprint(side, side), Optional.empty(), priority, 3,
                BuildingType.Preference.PLAZA, BuildingType.Distances.FREE, BuildingType.Avoid.NONE, Optional.empty(),
                List.of(new BuildingType.Tier(2, 0)));
    }
}
