package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.village.VillageBedHalves;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.VillageRepairs;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

/** In-game test for the two halves of the beds of a new village (see {@link VillageBedHalves}). */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class VillageBedHalvesGameTests {
    /** A piece with beds. */
    private static final Identifier PIECE = Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID,
            "village/house_cottage");

    private VillageBedHalvesGameTests() {
    }

    /**
     * The generation puts one half of a bed, then a block changes in the place of the other half: the game removes the
     * first half. The method puts it back with the state of the template. It adds nothing to a bed with its two halves
     * and nothing to a bed that is not there.
     */
    @GameTest(template = "arena_large", timeoutTicks = 20, batch = "village_bed_halves")
    public static void lostHalfOfABedComesBack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(4, 2, 4));
        VillageReference reference = new VillageReference(List.of(new VillageReference.Piece(PIECE, origin,
                Rotation.NONE)));
        Map.Entry<BlockPos, BlockState> bed = VillageRepairs.expectedBlocks(level, reference).entrySet().stream()
                .filter(entry -> entry.getValue().getBlock() instanceof BedBlock
                        && entry.getValue().getValue(BedBlock.PART) == BedPart.FOOT)
                .findFirst().orElseThrow();
        BlockPos foot = bed.getKey();
        BlockPos head = foot.relative(BedBlock.getConnectedDirection(bed.getValue()));
        BlockState headState = bed.getValue().setValue(BedBlock.PART, BedPart.HEAD);
        int placed = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

        helper.assertTrue(VillageBedHalves.restore(level, origin, reference) == 0, "No bed must appear");
        level.setBlock(head, Blocks.DIRT.defaultBlockState(), placed);
        level.setBlock(foot, bed.getValue(), placed);
        level.setBlock(head, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(head, headState, placed);
        helper.assertTrue(level.getBlockState(foot).isAir(), "The game must remove the foot with no head");

        int restored = VillageBedHalves.restore(level, origin, reference);
        helper.assertTrue(restored == 1, "One half must come back: " + restored);
        helper.assertTrue(level.getBlockState(foot) == bed.getValue() && level.getBlockState(head) == headState,
                "The bed must have its two halves: " + level.getBlockState(foot));
        helper.assertTrue(VillageBedHalves.restore(level, origin, reference) == 0, "A full bed must not change");
        helper.succeed();
    }
}
