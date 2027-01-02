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
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * The details of a villager that does not get to its bed, for the message of a failed sleep test: the movement of
 * the villager, its path, the blocks at its feet and around it, and its history in the night.
 *
 * <p>The tracker records the last move of each villager. Call {@link #track} at each tick of the night. Each
 * {@value #HISTORY_TICKS} ticks, the tracker also records the position of each villager, its activity, its walk
 * target, its path and the states of the fence gates next to it. The message of a failed test gives this history.
 */
final class SleepDiagnostics {
    /** A move of less than this distance in one tick is no move, in blocks. */
    private static final double MOVE = 0.01;
    /** The radius of the blocks around the feet in the message, in blocks. */
    private static final int AROUND = 1;
    /** The tracker records the history of each villager at this interval, in ticks. */
    static final int HISTORY_TICKS = 100;

    private final Map<UUID, Vec3> lastPos = new HashMap<>();
    private final Map<UUID, Long> lastMove = new HashMap<>();
    private final Map<UUID, List<String>> history = new HashMap<>();
    private long firstTime = -1L;

    /**
     * Records the position of each villager, and the game time of its last move.
     *
     * @param villagers the villagers
     * @param time      the game time
     */
    void track(List<Villager> villagers, long time) {
        if (firstTime < 0L) {
            firstTime = time;
        }
        boolean record = (time - firstTime) % HISTORY_TICKS == 0L;
        for (Villager villager : villagers) {
            if (record) {
                history.computeIfAbsent(villager.getUUID(), id -> new ArrayList<>())
                        .add(step(villager, time - firstTime));
            }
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
        text.append(String.join("; ", blocks)).append("]");
        text.append(", history [").append(String.join("; ", history.getOrDefault(villager.getUUID(), List.of())));
        return text.append("]}").toString();
    }

    /**
     * One step of the history of a villager: the tick of the night, the block of the villager, its activity, its
     * walk target, its path (next node, number of nodes, target) and the fence gates next to its feet.
     */
    private static String step(Villager villager, long tick) {
        StringBuilder text = new StringBuilder("t").append(tick).append(" ")
                .append(villager.blockPosition().toShortString()).append(" ")
                .append(villager.getBrain().getActiveNonCoreActivity().map(Object::toString).orElse("-"))
                .append(" walk ").append(villager.getBrain().getMemory(MemoryModuleType.WALK_TARGET)
                        .map(target -> target.getTarget().currentBlockPosition().toShortString()).orElse("-"));
        Path path = villager.getNavigation().getPath();
        if (path != null) {
            text.append(" path ").append(path.getNextNodeIndex()).append("/").append(path.getNodeCount())
                    .append(" to ").append(path.getTarget().toShortString());
        }
        BlockPos feet = villager.blockPosition();
        List<String> gates = new ArrayList<>();
        for (BlockPos cell : BlockPos.betweenClosed(feet.offset(-AROUND, 0, -AROUND), feet.offset(AROUND, 0,
                AROUND))) {
            BlockState state = villager.level().getBlockState(cell);
            if (state.getBlock() instanceof FenceGateBlock) {
                BlockPos rel = cell.subtract(feet);
                gates.add(rel.getX() + "," + rel.getZ() + (state.getValue(FenceGateBlock.OPEN) ? " open" : " closed"));
            }
        }
        if (!gates.isEmpty()) {
            text.append(" gates ").append(String.join(" ", gates));
        }
        return text.toString();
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
