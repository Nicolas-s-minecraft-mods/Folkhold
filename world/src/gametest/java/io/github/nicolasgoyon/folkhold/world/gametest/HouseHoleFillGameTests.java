package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.structure.HoleFillPiece;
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
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests for the hole fill piece of a house that the ramp profile of the streets moves down (see
 * {@code StreetRamps.moveHouses}), as the carpenter yard of the village of the second sleep survey. The yard went 1
 * block down after the village made its hole fill piece. The fill and the cut then started 1 block too high, and a
 * bank of 2 blocks stayed between the front of the yard and its street: the beds of the yard had no way in.
 *
 * <p>The scene: the floor of the arena, then a terrain of dirt with a top of grass {@value #BANK_TOP} blocks above the
 * floor. The columns of the box of the house and the rows of the street have their top at {@value #GROUND}: the ground
 * of the house after the move. The row between the front of the box and the street keeps the high terrain: the bank.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HouseHoleFillGameTests {
    /** The template of the house: the carpenter yard of the survey. */
    private static final String YARD = "folkhold_world:catalogue/ashmark/carpenter/plains/carpenter_yard";
    /** The Y of the top block of the ground of the house after the move, and of the street. */
    private static final int GROUND = 1;
    /** The Y of the top of the bank and of the terrain around the scene. */
    private static final int BANK_TOP = GROUND + 2;
    /** The corner of the box of the house with the lowest X and Z. The front of the house is at this Z. */
    private static final int HOUSE_X = 3;
    private static final int HOUSE_Z = 3;
    /** The Z of the bank: the row in front of the box. The rows of the street are in front of it. */
    private static final int BANK_Z = HOUSE_Z - 1;

    private HouseHoleFillGameTests() {
    }

    /**
     * The house goes 1 block down after the village makes its hole fill piece (see {@link VillageWall#holeFills}).
     *
     * <ul>
     *   <li>With the plan version before {@link PlanVersion#HOUSE_HOLE_FILL}, the piece keeps the ground before the
     *       move, and the bank of 2 blocks stays in front of the house: the test checks this. Thus the test fails when
     *       the piece does not follow the house.</li>
     *   <li>With the last plan version, the piece gets the ground of the house where it stands (see
     *       {@link VillageWall#followHouses}). The cut then makes the bank 1 block above the ground at most, along all
     *       the front of the box: a villager steps from the street onto the bank and down to the front row.</li>
     * </ul>
     */
    @GameTest(template = "arena", timeoutTicks = 20, batch = "house_hole_fill")
    public static void bankInFrontOfAHouseThatGoesDownIsCut(GameTestHelper helper) {
        scene(helper);
        int version = VillagePlanVersion.current();
        try {
            VillagePlanVersion.set(PlanVersion.HOUSE_HOLE_FILL - 1);
            HoleFillPiece earlier = movedHouseFill(helper);
            helper.assertTrue(earlier.ground() == helper.absolutePos(new BlockPos(0, GROUND + 1, 0)).getY(),
                    "With the earlier plan version, the piece must keep the ground before the move");
            place(helper, earlier);
        } finally {
            VillagePlanVersion.set(version);
        }
        PoolElementStructurePiece house = house(helper);
        int width = house.getBoundingBox().getXSpan();
        helper.assertTrue(highBank(helper, width).size() == width, "With the earlier plan version, the bank must stay "
                + "2 blocks above the ground: " + highBank(helper, width));

        HoleFillPiece piece = movedHouseFill(helper);
        helper.assertTrue(piece.ground() == helper.absolutePos(new BlockPos(0, GROUND, 0)).getY(),
                "The piece must have the ground of the house after the move: " + piece.ground());
        helper.assertTrue(piece.cuts(), "The piece of the house must cut the high terrain");
        place(helper, piece);
        List<Integer> high = highBank(helper, width);
        helper.assertTrue(high.isEmpty(), "The bank in front of the house must be 1 block above its ground at most, "
                + "at the X: " + high);
        for (int x = HOUSE_X; x < HOUSE_X + width; x++) {
            helper.assertBlockPresent(Blocks.GRASS_BLOCK, new BlockPos(x, GROUND + 1, BANK_Z));
        }
        helper.succeed();
    }

    /**
     * The hole fill piece of a house: the village makes it with the house at 1 block above its last position, then
     * the house goes down, then the pieces follow their houses (see {@link VillageWall#followHouses}).
     */
    private static HoleFillPiece movedHouseFill(GameTestHelper helper) {
        PoolElementStructurePiece house = house(helper);
        house.move(0, 1, 0);
        List<StructurePiece> pieces = new ArrayList<>(VillageWall.holeFills(List.of(house), new ArrayList<>()));
        house.move(0, -1, 0);
        VillageWall.followHouses(List.of(house), pieces);
        return (HoleFillPiece) pieces.get(0);
    }

    /** The house at its last position: the top block of its ground is at {@value #GROUND}. */
    private static PoolElementStructurePiece house(GameTestHelper helper) {
        return piece(helper.getLevel().getStructureManager(), YARD, helper.absolutePos(new BlockPos(HOUSE_X, GROUND,
                HOUSE_Z)));
    }

    /**
     * A piece of a template at a position, with no rotation, as the village makes it: the jigsaw gives a rigid
     * template a ground level delta of 1, so the top block of its ground is the lowest layer of its box.
     *
     * @param templates the templates
     * @param id        the id of the template
     * @param origin    the lowest corner of the box
     * @return the piece
     */
    static PoolElementStructurePiece piece(StructureTemplateManager templates, String id, BlockPos origin) {
        StructurePoolElement element = StructurePoolElement.single(id).apply(StructureTemplatePool.Projection.RIGID);
        return new PoolElementStructurePiece(templates, element, origin, 1, Rotation.NONE,
                element.getBoundingBox(templates, origin, Rotation.NONE), LiquidSettings.APPLY_WATERLOGGING);
    }

    /** Builds the terrain, the floor of the house and the street (see {@link HouseHoleFillGameTests}). */
    private static void scene(GameTestHelper helper) {
        TestSupport.buildFloor(helper);
        int width = house(helper).getBoundingBox().getXSpan();
        int depth = house(helper).getBoundingBox().getZSpan();
        for (int x = 0; x < TestSupport.ARENA_SIZE; x++) {
            for (int z = 0; z < TestSupport.ARENA_SIZE; z++) {
                boolean inBox = x >= HOUSE_X && x < HOUSE_X + width && z >= HOUSE_Z && z < HOUSE_Z + depth;
                int top = inBox || z < BANK_Z ? GROUND : BANK_TOP;
                for (int y = 1; y <= BANK_TOP + 2; y++) {
                    helper.setBlock(new BlockPos(x, y, z), y > top ? Blocks.AIR
                            : y == top ? Blocks.GRASS_BLOCK : Blocks.DIRT);
                }
            }
        }
    }

    /** The X of the columns of the bank in front of the box with a top 2 blocks or more above the ground. */
    private static List<Integer> highBank(GameTestHelper helper, int width) {
        ServerLevel level = helper.getLevel();
        List<Integer> high = new ArrayList<>();
        for (int x = HOUSE_X; x < HOUSE_X + width; x++) {
            int top = BANK_TOP + 2;
            while (top > 0 && level.getBlockState(helper.absolutePos(new BlockPos(x, top, BANK_Z))).isAir()) {
                top--;
            }
            if (top >= GROUND + 2) {
                high.add(x);
            }
        }
        return high;
    }

    /** Places the blocks of a piece in the level, in all its box. */
    private static void place(GameTestHelper helper, StructurePiece piece) {
        ServerLevel level = helper.getLevel();
        BlockPos pivot = piece.getBoundingBox().getCenter();
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(),
                piece.getBoundingBox(), new ChunkPos(pivot), pivot);
    }
}
