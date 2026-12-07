package io.github.nicolasgoyon.folkhold.world.gametest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * The details of a villager that does not get to its bed, for the message of a failed sleep test: the movement of
 * the villager, its path, and the blocks at its feet and around it.
 *
 * <p>The tracker records the last move of each villager. Call {@link #track} at each tick of the test.
 */
final class SleepDiagnostics {
    /** A move of less than this distance in one tick is no move, in blocks. */
    private static final double MOVE = 0.01;
    /** The radius of the blocks around the feet in the message, in blocks. */
    private static final int AROUND = 1;

    private final Map<UUID, Vec3> lastPos = new HashMap<>();
    private final Map<UUID, Long> lastMove = new HashMap<>();

    /**
     * Records the position of each villager, and the game time of its last move.
     *
     * @param villagers the villagers
     * @param time      the game time
     */
    void track(List<Villager> villagers, long time) {
        for (Villager villager : villagers) {
            Vec3 pos = villager.position();
            Vec3 last = lastPos.put(villager.getUUID(), pos);
            if (last == null || last.distanceToSqr(pos) > MOVE * MOVE) {
                lastMove.put(villager.getUUID(), time);
            }
        }
    }

    /**
     * The details of a villager.
     *
     * @param level    the level
     * @param villager the villager
     * @param time     the game time
     * @return the text of the details
     */
    String describe(ServerLevel level, Villager villager, long time) {
        Vec3 pos = villager.position();
        Vec3 motion = villager.getDeltaMovement();
        Long moved = lastMove.get(villager.getUUID());
        StringBuilder text = new StringBuilder(String.format(Locale.ROOT,
                " {exact %.2f %.2f %.2f, still %s ticks, ground %b, hcollision %b, motion %.3f %.3f %.3f",
                pos.x, pos.y, pos.z, moved == null ? "?" : Long.toString(time - moved), villager.onGround(),
                villager.horizontalCollision, motion.x, motion.y, motion.z));
        PathNavigation navigation = villager.getNavigation();
        Path path = navigation.getPath();
        text.append(", navigation ").append(navigation.getClass().getSimpleName()).append(" done ")
                .append(navigation.isDone()).append(" stuck ").append(navigation.isStuck());
        if (path != null) {
            text.append(", path next ").append(path.getNextNodeIndex()).append("/").append(path.getNodeCount())
                    .append(" target ").append(path.getTarget().toShortString()).append(" nodes [");
            int from = Math.max(0, path.getNextNodeIndex() - 1);
            int to = Math.min(path.getNodeCount(), path.getNextNodeIndex() + 3);
            List<String> nodes = new ArrayList<>();
            for (int i = from; i < to; i++) {
                Node node = path.getNode(i);
                nodes.add(node.asBlockPos().toShortString() + " " + node.type);
            }
            text.append(String.join(", ", nodes)).append("]");
        }
        BlockPos feet = BlockPos.containing(pos.x, pos.y + 0.5, pos.z);
        text.append(", blocks at feet ").append(feet.toShortString()).append(" [");
        List<String> blocks = new ArrayList<>();
        for (BlockPos cell : BlockPos.betweenClosed(feet.offset(-AROUND, -1, -AROUND), feet.offset(AROUND, 1,
                AROUND))) {
            BlockState state = level.getBlockState(cell);
            if (!state.isAir()) {
                BlockPos rel = cell.subtract(feet);
                blocks.add(rel.getX() + "," + rel.getY() + "," + rel.getZ() + " " + block(state));
            }
        }
        return text.append(String.join("; ", blocks)).append("]}").toString();
    }

    /** The id of the block, with the open state of a fence gate or a door. */
    private static String block(BlockState state) {
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (state.getBlock() instanceof FenceGateBlock) {
            return id + (state.getValue(FenceGateBlock.OPEN) ? " open " : " closed ")
                    + state.getValue(FenceGateBlock.FACING).getAxis();
        }
        if (state.hasProperty(BlockStateProperties.OPEN)) {
            return id + (state.getValue(BlockStateProperties.OPEN) ? " open" : " closed");
        }
        return id;
    }
}
