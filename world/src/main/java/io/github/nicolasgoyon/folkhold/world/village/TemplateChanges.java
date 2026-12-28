package io.github.nicolasgoyon.folkhold.world.village;

import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlock;
import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillagePlanVersion;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The changes of the templates of a village between two versions of the mod: a village keeps the blocks of its
 * generation when a template has another content. Without this rule, the repairs replace the blocks that are different
 * in the two templates (see {@link VillageRepairs}).
 *
 * <ul>
 *   <li>The saved data of the village has the content of the template of each piece (see
 *       {@link VillageRepairs#content}).</li>
 *   <li>When the template of a piece has another content than the saved one, the different positions of the piece
 *       become kept positions: the repairs do not change them.</li>
 *   <li>A piece with no saved content is a new piece: its positions are not kept. But in a world of an earlier plan
 *       version, the check cannot know the version of its template, and its different positions become kept
 *       positions.</li>
 *   <li>A job sign or a building sign and the lantern on it are not kept: the repairs move the signs to their place
 *       in the template of the current version.</li>
 *   <li>Damage that waits for a repair when a template changes stays: the check cannot tell it from a change of the
 *       template.</li>
 * </ul>
 */
final class TemplateChanges {
    private TemplateChanges() {
    }

    /**
     * Records the content of the templates of a village, and keeps the blocks that are different in a changed template.
     *
     * @param level     the level
     * @param heart     the village heart
     * @param reference the structure pieces of the village, with its land pieces
     */
    static void record(ServerLevel level, VillageHeartBlockEntity heart, VillageReference reference) {
        VillageRepairData data = VillageRepairData.get(level);
        BlockPos heartPos = heart.getBlockPos();
        Map<VillageReference.Piece, Integer> saved = data.contents(heartPos);
        Map<VillageReference.Piece, Integer> changed = new HashMap<>();
        List<VillageReference.Piece> added = new ArrayList<>();
        for (VillageReference.Piece piece : reference.pieces()) {
            OptionalInt content = VillageRepairs.content(level, piece.template());
            Integer before = saved.get(piece);
            if (content.isPresent() && (before == null || before != content.getAsInt())) {
                changed.put(piece, content.getAsInt());
                if (before == null) {
                    added.add(piece);
                }
            }
        }
        if (changed.isEmpty()) {
            return;
        }
        data.removeOldBlocks(heartPos, VillageRepairs.expectedBlocks(level, new VillageReference(added)).keySet());
        data.addContents(heartPos, changed);
        List<VillageReference.Piece> old = new ArrayList<>(changed.keySet());
        if (VillagePlanVersion.atLeast(PlanVersion.LATEST)) {
            old.removeAll(added);
        }
        Map<BlockPos, BlockState> expected = VillageRepairs.expectedBlocks(level, new VillageReference(old));
        Set<BlockPos> different = VillageRepairs.damaged(level, heart, reference);
        different.removeIf(pos -> !expected.containsKey(pos) || isOfSign(level, expected, pos));
        data.addOldBlocks(heartPos, different);
        FolkholdWorld.LOGGER.debug("Village {}: {} pieces with another template, {} blocks stay", heartPos, old.size(),
                different.size());
    }

    /** True if a position has a sign in the level or in the templates, or is above a sign of the templates. */
    private static boolean isOfSign(ServerLevel level, Map<BlockPos, BlockState> expected, BlockPos pos) {
        BlockState below = expected.get(pos.below());
        return isSign(level.getBlockState(pos)) || isSign(expected.get(pos)) || (below != null && isSign(below));
    }

    private static boolean isSign(BlockState state) {
        return state.getBlock() instanceof JobSignBlock || state.getBlock() instanceof BuildingSignBlock;
    }
}
