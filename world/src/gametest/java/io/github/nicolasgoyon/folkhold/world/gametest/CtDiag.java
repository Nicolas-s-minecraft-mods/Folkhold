package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.entity.VillageCat;
import java.util.stream.Collectors;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/** TEMP CT: per-tick trace of a village cat. Removed before the merge. */
final class CtDiag {
    private CtDiag() {
    }

    static void trace(GameTestHelper helper, VillageCat cat, Vec3 anchor, String tag) {
        int[] tick = {0};
        helper.onEachTick(() -> {
            Path path = cat.getNavigation().getPath();
            Vec3 rel = cat.position().subtract(Vec3.atLowerCornerOf(helper.absolutePos(net.minecraft.core.BlockPos.ZERO)));
            String p = path == null ? "null" : path.getNextNodeIndex() + "/" + path.getNodeCount() + " end="
                    + (path.getEndNode() == null ? "-" : helper.relativePos(path.getEndNode().asBlockPos()).toShortString())
                    + " reach=" + path.canReach() + " done=" + path.isDone();
            String goals = cat.goalSelector.getAvailableGoals().stream().filter(WrappedGoal::isRunning)
                    .map(g -> g.getPriority() + ":" + g.getGoal().getClass().getSimpleName()).collect(Collectors.joining(","));
            FolkholdWorld.LOGGER.info("CTDBG {} t{} rel=({},{},{}) ground={} navDone={} path={} goals=[{}] sit={} ordered={} lying={} d={} day={}",
                    tag, tick[0]++, String.format("%.2f", rel.x), String.format("%.2f", rel.y), String.format("%.2f", rel.z),
                    cat.onGround(), cat.getNavigation().isDone(), p, goals, cat.isInSittingPose(), cat.isOrderedToSit(),
                    cat.isLying(), String.format("%.2f", Math.sqrt(cat.distanceToSqr(anchor))),
                    helper.getLevel().getDayTime() % 24000L);
        });
    }
}
