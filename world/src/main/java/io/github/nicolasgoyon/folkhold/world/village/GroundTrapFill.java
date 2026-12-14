package io.github.nicolasgoyon.folkhold.world.village;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.LongSets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.FluidState;

/**
 * The fill of the ground traps of a new village (see {@link GroundTraps}): each way into a trap gets closed, or the
 * trap gets a way out.
 *
 * <ul>
 *   <li>An entry of a trap is a move from a cell with a walk to the plaza down into a trap cell (see
 *       {@link GroundTraps.Result#entries}).</li>
 *   <li>A pond gets a way out first, and it stays. A pond is a trap with water in half of its cells or more. Its
 *       shallow flowing water becomes still water (sources): a villager floats in it and gets over a bank of 1 block.
 *       A bank 2 blocks above deep water gets a block of ground in the water next to it: the villager floats up onto
 *       it. In this round, the entries into the water of the trap get no cover.</li>
 *   <li>Each other entry gets a cover: a block of ground 1 block below the cell of the entry, in the column of the trap
 *       cell. The column gets the level of the cell of the entry, and the hole under it closes. Thus the mouth of a
 *       cave gets a cover at the level of the street, and a cut gets a floor at the level of its rim.</li>
 *   <li>The fill does not change a position in the box of a template piece or in a column of a path of a gate, and
 *       it changes only air, water and plants.</li>
 *   <li>The fill checks the village again after each round of changes, {@value #MAX_ROUNDS} rounds at most. A cover
 *       can open a new entry, for example at the next column of a wide hole.</li>
 *   <li>The block of a cover is the floor block of the cell of the entry when it is natural ground. Else it is
 *       dirt.</li>
 * </ul>
 */
public final class GroundTrapFill {
    /** The fill checks the village again this number of times at most. */
    public static final int MAX_ROUNDS = 32;

    private GroundTrapFill() {
    }

    /**
     * The result of a fill.
     *
     * @param rounds the number of rounds with changes
     * @param covers the number of covers
     * @param steps  the number of steps out of the water
     * @param before the trap cells before the fill
     * @param after  the trap cells after the fill
     */
    public record Report(int rounds, int covers, int steps, int before, int after) {
    }

    /**
     * The check of the ground traps of a village (see {@link GroundTraps}): the area inside the outer wall of the box of
     * the village, with the fence gates that are not the gates of a pen.
     *
     * @param level     the level
     * @param heart     the position of the heart
     * @param reference the pieces of the village
     * @return the result
     */
    public static GroundTraps.Result check(ServerLevel level, BlockPos heart, VillageReference reference) {
        WallZones zones = WallZones.of(level.getStructureManager(), reference);
        return GroundTraps.find(level, heart, area(heart, reference, zones), zones, GroundTraps.villageGates(level));
    }

    /**
     * Fills the ground traps of a new village, before its first scan: the area inside the outer wall of the box of the
     * village, with the fence gates that are not the gates of a pen. The fill does not change the template pieces.
     *
     * @param level     the level
     * @param heart     the position of the heart
     * @param reference the pieces of the village
     * @return the report
     */
    public static Report fill(ServerLevel level, BlockPos heart, VillageReference reference) {
        WallZones zones = WallZones.of(level.getStructureManager(), reference);
        List<BoundingBox> keep = new ArrayList<>(VillageClearing.pieceBoxes(level, reference));
        // The columns of the paths of the gates keep their blocks at all the heights, as the hole fill of the plan.
        for (BoundingBox path : reference.paths()) {
            keep.add(new BoundingBox(path.minX(), level.getMinBuildHeight(), path.minZ(), path.maxX(),
                    level.getMaxBuildHeight(), path.maxZ()));
        }
        return fill(level, heart, area(heart, reference, zones), zones, GroundTraps.villageGates(level), keep);
    }

    private static GroundTraps.Area area(BlockPos heart, VillageReference reference, WallZones zones) {
        return GroundTraps.insideOuterWall(zones, LongSets.EMPTY_SET, heart, VillageLayout.area(heart, reference));
    }

    /**
     * Fills the ground traps of a village.
     *
     * @param level  the level
     * @param heart  the position of the heart, on the plaza
     * @param area   the columns of the village
     * @param zones  the zones of the wall of the village
     * @param gates  the fence gates that the villagers open
     * @param pieces the boxes of the template pieces of the village: the fill does not change them
     * @return the report
     */
    public static Report fill(Level level, BlockPos heart, GroundTraps.Area area, WallZones zones,
            GroundTraps.Gates gates, List<BoundingBox> pieces) {
        int covers = 0;
        int steps = 0;
        int rounds = 0;
        GroundTraps.Result result = GroundTraps.find(level, heart, area, zones, gates);
        int before = result.trapCells();
        while (rounds < MAX_ROUNDS && !result.entries().isEmpty()) {
            int changes = 0;
            // The water cells of the entries before the changes of this round: a step can replace one.
            Set<BlockPos> water = new HashSet<>();
            for (GroundTraps.Entry entry : result.entries()) {
                if (level.getFluidState(entry.trap()).is(FluidTags.WATER)) {
                    water.add(entry.trap());
                }
            }
            Set<Integer> stepped = new HashSet<>();
            for (int group = 0; group < result.traps().size(); group++) {
                GroundTraps.Trap trap = result.traps().get(group);
                if (2 * trap.water() >= trap.cells() && still(level, result, group, pieces) > 0) {
                    stepped.add(group);
                    steps++;
                    changes++;
                }
            }
            for (GroundTraps.Entry entry : result.entries()) {
                int group = result.groupOf(entry.trap());
                if (!stepped.contains(group) && result.traps().get(group).water() > 0 && step(level, entry, pieces)) {
                    stepped.add(group);
                    steps++;
                    changes++;
                }
            }
            for (GroundTraps.Entry entry : result.entries()) {
                if (stepped.contains(result.groupOf(entry.trap())) && water.contains(entry.trap())) {
                    continue;
                }
                if (cover(level, entry, pieces)) {
                    covers++;
                    changes++;
                }
            }
            if (changes == 0) {
                break;
            }
            rounds++;
            result = GroundTraps.find(level, heart, area, zones, gates);
        }
        return new Report(rounds, covers, steps, before, result.trapCells());
    }

    /**
     * Makes the shallow flowing water of a trap still: each water cell of the group with a fluid height below
     * {@link GroundTraps#CLIMB_WATER} becomes a source. A villager floats in a source and gets over a bank of 1 block.
     *
     * @return the number of new sources
     */
    private static int still(Level level, GroundTraps.Result result, int group, List<BoundingBox> pieces) {
        int count = 0;
        for (Long2IntMap.Entry cell : result.cells().long2IntEntrySet()) {
            if (cell.getIntValue() != group) {
                continue;
            }
            BlockPos pos = BlockPos.of(cell.getLongKey());
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() == Blocks.WATER && !state.getFluidState().isSource() && !isInPiece(pieces, pos)
                    && state.getFluidState().getHeight(level, pos) < GroundTraps.CLIMB_WATER) {
                level.setBlock(pos, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
                count++;
            }
        }
        return count;
    }

    /**
     * A step out of the water at an entry from a bank: a block of ground in deep water 2 blocks below the bank.
     *
     * @return true if the step is in place
     */
    private static boolean step(Level level, GroundTraps.Entry entry, List<BoundingBox> pieces) {
        BlockPos trap = entry.trap();
        int drop = entry.from().getY() - trap.getY();
        FluidState fluid = level.getFluidState(trap);
        if (!fluid.is(FluidTags.WATER) || isInPiece(pieces, trap)) {
            return false;
        }
        float height = fluid.getHeight(level, trap);
        if (drop == 2 && height >= GroundTraps.CLIMB_WATER) {
            return level.setBlock(trap, ground(level, entry.from().below()), Block.UPDATE_ALL);
        }
        return false;
    }

    /**
     * A cover at an entry: a block of ground 1 block below the cell of the entry, in the column of the trap cell.
     *
     * @return true if the cover is in place
     */
    private static boolean cover(Level level, GroundTraps.Entry entry, List<BoundingBox> pieces) {
        BlockPos from = entry.from();
        BlockPos trap = entry.trap();
        if (trap.getY() >= from.getY()) {
            return false;
        }
        BlockPos pos = new BlockPos(trap.getX(), from.getY() - 1, trap.getZ());
        if (isInPiece(pieces, pos) || !isReplaceable(level.getBlockState(pos))) {
            return false;
        }
        return level.setBlock(pos, ground(level, from.below()), Block.UPDATE_ALL);
    }

    /** The block of a cover: the floor block of the entry when it is natural ground, else dirt. */
    private static BlockState ground(Level level, BlockPos floor) {
        BlockState state = level.getBlockState(floor);
        if (state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD)
                || state.is(BlockTags.TERRACOTTA) || state.is(Blocks.GRAVEL) || state.is(Blocks.SNOW_BLOCK)
                || state.is(Blocks.SANDSTONE) || state.is(Blocks.RED_SANDSTONE)) {
            return state.getBlock().defaultBlockState();
        }
        return Blocks.DIRT.defaultBlockState();
    }

    /** True for air, fluids and plants: the blocks that a fill replaces. */
    private static boolean isReplaceable(BlockState state) {
        return state.isAir() || state.canBeReplaced();
    }

    private static boolean isInPiece(List<BoundingBox> pieces, BlockPos pos) {
        for (BoundingBox box : pieces) {
            if (box.isInside(pos)) {
                return true;
            }
        }
        return false;
    }
}
