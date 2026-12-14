package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillagePathPiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillagePlanVersion;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageWall;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game test for the hole fill piece of a street next to the ramp of a path (see {@link VillageWall#holeFills}). In
 * a capital (issue #1521), the street end at the top of a slope had a path down to an inner gate. The fill of the
 * street end put dirt in the ramp up to the level of the street. The gate then had no way from the core.
 *
 * <p>The scene: the floor of the arena, then a terrain of dirt with a top of grass at {@value #TOP}. The street end
 * has its ground at {@value #TOP}. The path starts at the front of the box of the street end and goes down 1 block at
 * each row, in the band of the fill.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PathHoleFillGameTests {
    /** The template of the street: the street end of the capital. */
    private static final String STREET_END = "folkhold_world:village/plains/street_end";
    /** The Y of the top block of the terrain and of the ground of the street end. */
    private static final int TOP = 6;
    /** The corner of the box of the street end with the lowest X and Z. */
    private static final int STREET_X = 2;
    private static final int STREET_Z = 2;
    /** The number of rows of the ramp of the path. */
    private static final int ROWS = 4;

    private PathHoleFillGameTests() {
    }

    /**
     * The fill of the street end does not change the columns of the path, from the plan version
     * {@link PlanVersion#PATH_COLUMNS}. With the version before it, the fill buries the ramp: the test checks this.
     * Thus the test fails when the fill does not keep the columns of the path.
     */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "path_hole_fill")
    public static void streetFillDoesNotBuryTheRampOfAPath(GameTestHelper helper) {
        TestSupport.atTestEnd(helper, () -> clear(helper));
        int version = VillagePlanVersion.current();
        try {
            VillagePlanVersion.set(PlanVersion.PATH_COLUMNS - 1);
            fillScene(helper);
        } finally {
            VillagePlanVersion.set(version);
        }
        List<Integer> buried = buriedRows(helper);
        helper.assertTrue(!buried.isEmpty(), "With the earlier plan version, the fill must bury the ramp: the test needs"
                + " this");
        fillScene(helper);
        buried = buriedRows(helper);
        helper.assertTrue(buried.isEmpty(), "The fill of the street end must not bury the ramp of the path, rows at the"
                + " Z: " + buried);
        helper.succeed();
    }

    /** Builds the terrain, cuts the ramp with the path, then puts the fill of the street end. */
    private static void fillScene(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        for (int x = 0; x < TestSupport.ARENA_SIZE; x++) {
            for (int z = 0; z < TestSupport.ARENA_SIZE; z++) {
                for (int y = 1; y <= TOP + 2; y++) {
                    helper.setBlock(new BlockPos(x, y, z), y > TOP ? Blocks.AIR
                            : y == TOP ? Blocks.GRASS_BLOCK : Blocks.DIRT);
                }
            }
        }
        PoolElementStructurePiece street = HouseHoleFillGameTests.piece(helper.getLevel().getStructureManager(),
                STREET_END, helper.absolutePos(new BlockPos(STREET_X, TOP, STREET_Z)));
        VillagePathPiece path = path(helper, street);
        place(helper, path);
        List<StructurePiece> village = List.of(street, path);
        for (StructurePiece fill : VillageWall.holeFills(village, new ArrayList<>())) {
            place(helper, fill);
        }
    }

    /** The path from the front of the box of the street end, down 1 block at each row. */
    private static VillagePathPiece path(GameTestHelper helper, PoolElementStructurePiece street) {
        int x = (street.getBoundingBox().minX() + street.getBoundingBox().maxX()) / 2;
        int z = street.getBoundingBox().maxZ() + 1;
        int[] levels = new int[ROWS];
        for (int i = 0; i < ROWS; i++) {
            levels[i] = helper.absolutePos(new BlockPos(0, TOP - 1 - i, 0)).getY();
        }
        return new VillagePathPiece(x, z, 0, 1, levels);
    }

    /** The Z of the rows of the ramp with a block above the level of the row (relative to the test). */
    private static List<Integer> buriedRows(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        PoolElementStructurePiece street = HouseHoleFillGameTests.piece(level.getStructureManager(), STREET_END,
                helper.absolutePos(new BlockPos(STREET_X, TOP, STREET_Z)));
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        int x = (street.getBoundingBox().minX() + street.getBoundingBox().maxX()) / 2;
        int z0 = street.getBoundingBox().maxZ() + 1;
        List<Integer> buried = new ArrayList<>();
        for (int i = 0; i < ROWS; i++) {
            int y = origin.getY() + TOP - i;
            if (!level.getBlockState(new BlockPos(x, y, z0 + i)).isAir()) {
                buried.add(z0 + i - origin.getZ());
            }
        }
        return buried;
    }

    /** Removes the terrain of the scene above the floor. */
    private static void clear(GameTestHelper helper) {
        for (int x = 0; x < TestSupport.ARENA_SIZE; x++) {
            for (int z = 0; z < TestSupport.ARENA_SIZE; z++) {
                for (int y = 1; y <= TOP + 2; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
    }

    /** Places the blocks of a piece in the level, in all its box. */
    private static void place(GameTestHelper helper, StructurePiece piece) {
        ServerLevel level = helper.getLevel();
        BlockPos pivot = piece.getBoundingBox().getCenter();
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(),
                piece.getBoundingBox(), new ChunkPos(pivot), pivot);
    }
}
