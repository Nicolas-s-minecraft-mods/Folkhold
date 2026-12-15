package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.sim.construction.Walk;
import io.github.nicolasgoyon.folkhold.world.construction.ConstructionTargets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * The trap check of the village pieces: a villager that gets into a piece can always walk out of it (see
 * {@link #traps}). The script {@code tools/structures/village.py} has the same check ({@code traps}).
 */
final class TemplateExits {
    private TemplateExits() {
    }

    /**
     * The traps of a template: the positions where a villager can get and from where no walk leads out of the
     * template, and the tops of the climbs with no way off them.
     *
     * <p>The street is in front of the template, at the layer of the door connector {@code house_front} (else at the
     * layer 1). The ground around the template is at the same layer. A villager gets into the template from each
     * position of the edge at this layer. From a position, a villager gets to:
     *
     * <ul>
     *   <li>a position of the walk of {@link TemplateReach}: a step 1 block to a side, at the same level or 1 block
     *       higher or lower,</li>
     *   <li>the end of a fall: a step to a side into a free space with no floor under it, and a fall down to a
     *       floor,</li>
     *   <li>a climbable block (the block tag {@code minecraft:climbable}, for example a ladder) at its feet: a villager
     *       that pushes against a block there goes up. It climbs to the top of the climbable blocks and 1 block
     *       higher. At each level of the climb, it can step to a side onto a floor at the level of its feet, or fall
     *       to a side.</li>
     * </ul>
     *
     * <p>A villager gets out of the template from a position next to the edge, at the layer of the street or 1 block
     * higher or lower. Only the steps of the walk lead out: the path finder of a villager does not climb, and it does
     * not plan a fall of 2 blocks or more into a pit. A position where a villager can get and from where no walk leads
     * out is a trap. The top of a climb with no step and no fall to a side is a trap too: the villager pushes against
     * the blocks around it, climbs again and falls back, for ever.
     *
     * @param level    the level, for the block registry
     * @param template the template of the piece
     * @return the traps as {@code trap <x>, <y>, <z>} and {@code climb <x>, <y>, <z>}, sorted
     */
    static List<String> traps(ServerLevel level, StructureTemplate template) {
        Map<BlockPos, BlockState> states = new HashMap<>();
        for (ConstructionTargets.TemplateBlock block : ConstructionTargets.templateBlocks(level, template)) {
            states.put(block.pos(), block.state());
        }
        List<StructureTemplate.StructureBlockInfo> fronts = TemplateReach.fronts(template);
        Grid grid = new Grid(states, template.getSize(), fronts.size() == 1 ? fronts.get(0).pos().getY() : 1);
        return grid.traps();
    }

    /** The blocks of a template, with the rules of the walk, the falls and the climbs. */
    private record Grid(Map<BlockPos, BlockState> states, Vec3i size, int ground) {
        private static final Comparator<BlockPos> ORDER = Comparator.<BlockPos>comparingInt(BlockPos::getX)
                .thenComparingInt(BlockPos::getY).thenComparingInt(BlockPos::getZ);

        List<String> traps() {
            Set<BlockPos> reached = new HashSet<>();
            Deque<BlockPos> open = new ArrayDeque<>();
            for (int x = 0; x < size.getX(); x++) {
                for (int z = 0; z < size.getZ(); z++) {
                    BlockPos start = new BlockPos(x, ground, z);
                    boolean edge = x == 0 || x == size.getX() - 1 || z == 0 || z == size.getZ() - 1;
                    if (edge && body(start) && (z == 0 || standable(start)) && reached.add(start)) {
                        open.add(start);
                    }
                }
            }
            Set<BlockPos> climbs = new TreeSet<>(ORDER);
            while (!open.isEmpty()) {
                BlockPos pos = open.poll();
                List<BlockPos> next = new ArrayList<>(steps(pos));
                next.addAll(sides(pos, false));
                if (climbable(pos)) {
                    BlockPos top = pos;
                    while (climbable(top) && body(top.above())) {
                        top = top.above();
                        next.addAll(sides(top, true));
                    }
                    if (sides(top, true).isEmpty()) {
                        climbs.add(top);
                    }
                }
                for (BlockPos p : next) {
                    if (reached.add(p)) {
                        open.add(p);
                    }
                }
            }
            Map<BlockPos, List<BlockPos>> back = new HashMap<>();
            for (BlockPos pos : reached) {
                for (BlockPos p : steps(pos)) {
                    back.computeIfAbsent(p, key -> new ArrayList<>()).add(pos);
                }
            }
            Set<BlockPos> out = new HashSet<>();
            for (BlockPos pos : reached) {
                if (leaves(pos)) {
                    out.add(pos);
                }
            }
            Deque<BlockPos> todo = new ArrayDeque<>(out);
            while (!todo.isEmpty()) {
                for (BlockPos p : back.getOrDefault(todo.poll(), List.of())) {
                    if (out.add(p)) {
                        todo.add(p);
                    }
                }
            }
            Set<BlockPos> trapped = new TreeSet<>(ORDER);
            reached.stream().filter(pos -> !out.contains(pos)).forEach(trapped::add);
            List<String> problems = new ArrayList<>();
            trapped.forEach(pos -> problems.add("trap " + pos.toShortString()));
            climbs.forEach(pos -> problems.add("climb " + pos.toShortString()));
            return problems;
        }

        private boolean inside(BlockPos pos) {
            return pos.getX() >= 0 && pos.getX() < size.getX() && pos.getY() >= 0 && pos.getY() < size.getY()
                    && pos.getZ() >= 0 && pos.getZ() < size.getZ();
        }

        private BlockState state(BlockPos pos) {
            return states.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }

        private boolean free(BlockPos pos) {
            BlockState state = state(pos);
            return !TemplateReach.isWorkBlock(state) && !(state.getBlock() instanceof BedBlock)
                    && TemplateReach.walk(state) == Walk.THROUGH;
        }

        private boolean body(BlockPos pos) {
            return inside(pos) && free(pos) && free(pos.above());
        }

        private Walk floor(BlockPos pos) {
            return TemplateReach.walk(state(pos.below()));
        }

        private boolean standable(BlockPos pos) {
            return body(pos) && floor(pos) == Walk.ON && !(state(pos.below()).getBlock() instanceof BedBlock)
                    && TemplateReach.fits(states, pos);
        }

        private boolean climbable(BlockPos pos) {
            return state(pos).is(BlockTags.CLIMBABLE);
        }

        /** The positions of the walk from a position (see {@link TemplateReach#reached}). */
        private List<BlockPos> steps(BlockPos pos) {
            List<BlockPos> steps = new ArrayList<>();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos next = pos.relative(side).above(dy);
                    if ((dy <= 0 || free(pos.above(2))) && standable(next)) {
                        steps.add(next);
                    }
                }
            }
            return steps;
        }

        /** The end of a fall from a free space with no floor under it, or null. */
        @Nullable
        private BlockPos fall(BlockPos pos) {
            if (!body(pos) || floor(pos) != Walk.THROUGH) {
                return null;
            }
            for (BlockPos low = pos.below(); low.getY() > 0; low = low.below()) {
                if (!free(low)) {
                    return null;
                }
                Walk below = floor(low);
                if (below != Walk.THROUGH) {
                    return below == Walk.ON ? low : null;
                }
            }
            return null;
        }

        /** The ends of the falls to the 4 sides, and with a climb, the floors to the sides at the level of the feet. */
        private List<BlockPos> sides(BlockPos pos, boolean climbing) {
            List<BlockPos> sides = new ArrayList<>();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos next = pos.relative(side);
                BlockPos end = fall(next);
                if (end != null) {
                    sides.add(end);
                }
                if (climbing && standable(next)) {
                    sides.add(next);
                }
            }
            return sides;
        }

        /** True if a step from the position leads out of the template, onto the ground at the layer of the street. */
        private boolean leaves(BlockPos pos) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos next = pos.relative(side);
                if (inside(new BlockPos(next.getX(), ground, next.getZ()))) {
                    continue;
                }
                int dy = pos.getY() - ground;
                if (dy == 0 || dy == 1 || (dy == -1 && free(pos.above(2)))) {
                    return true;
                }
            }
            return false;
        }
    }
}
