package io.github.nicolasgoyon.folkhold.world.village;

import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.LongSets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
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
 *   <li>The covers of a deep hole go on in the same round: next to a new cover, a column of the same trap with its cell
 *       {@value #DEEP} blocks or more below the cover also gets a cover, and so on across the hole. Thus the mouth of a
 *       wide cave closes in one round.</li>
 *   <li>With the column rule, the cover of a water cell fills its column: the water cell and each block above it, up
 *       to the cover, become ground. A cover over water with free blocks under it makes a closed space of water. When
 *       the fill cannot close all the entries of this space, for example under the box of a template piece, a villager
 *       gets into the water under the cover and stays there. In the box of a template piece, the column stops below
 *       the box. Thus a pond far below the street becomes ground, column after column, up to the level of the street.
 *       Under a building, it becomes ground up to the bottom of the box of the building.</li>
 *   <li>The fill does not change a position of a template piece: a position of its box where the template has a block,
 *       air included (see {@link TemplatePieces}). A position with no block has the terrain, for example next to the
 *       stair of a tower: the fill can change it. The fill changes only air, water and plants. A
 *       cover goes 1 block below a cell with a walk to the plaza, in the column of a trap cell. A ramp or a step of a
 *       path has a walk back up, so it is not a trap: a cover never buries it. The box of a path of a gate can go deep
 *       under a ravine next to the path: the fill covers the ravine there.</li>
 *   <li>The fill checks the village again after each round of changes, {@value #MAX_ROUNDS} rounds at most. A cover
 *       can open a new entry, for example at the next column of a wide hole.</li>
 *   <li>The block of a cover is the floor block of the cell of the entry when it is natural ground. Else it is
 *       dirt.</li>
 *   <li>With the exit rule, a dry trap with a cover in the box of a template piece first gets a stair out at its far
 *       end: the fill does not change a template, and a cover next to a building can close the side of its stair. The stair
 *       goes up from the floor of the trap to a cell with a walk to the plaza, 1 block for each column, {@value
 *       #MAX_STAIR} blocks high at most. Its columns are trap cells of the group, {@value #STAIR_ROOM} blocks from the
 *       boxes of the template pieces or farther, with 3 free blocks above each step. The fill takes the stair that is
 *       the farthest from the boxes. The block of the stair is the floor block of the trap when it is natural ground,
 *       else dirt. The entries of a trap with a stair get no cover in the same round. A trap with no place for a stair
 *       gets the covers. After the rounds, the check with the dry rule (see {@link GroundTraps}) finds the low places of
 *       dry ground that a villager gets to on the ground, with no walk out on the ground: for example a low bank next to
 *       a wide pond with a step out at its far end. Each of them in the box of a template piece or next to it gets a
 *       stair out in the same way, and no cover. The report counts the trap cells with no dry rule.</li>
 *   <li>With the solid rule, a block of the fill does not fall. A block of ground with no support below it (a free
 *       block or water) is a block that does not fall: sandstone in place of sand, red sandstone in place of red sand,
 *       and stone in place of gravel. Thus a cover of sand over a hole, or a column of sand in deep water, stays in
 *       place. A block of the fill with a block below it is the normal block, for example sand on the top of a column
 *       of sandstone.</li>
 *   <li>With the water rule, the fill also removes the currents and the leaks (see {@link GroundTraps.Result}), after
 *       the work on the traps in each round. The flowing water that touches a current, in the area and out of the boxes
 *       of the template pieces, is one body. The flowing water in a template box can come from the sources of the
 *       template, for example a fountain of a courtyard. A block of the body becomes still water (a source) when the
 *       block below it and the blocks next to it on the horizontal plane hold water. These blocks are ground, still
 *       water, or blocks of the body that also become still water. A block of the body with other water next to it or
 *       above it becomes ground: the water that comes from out of the body stops there. Each other block of the body
 *       becomes air. Then each leak becomes ground, and the free block below a leak at the head also becomes ground.
 *       Thus a lake that flows through a cut into a hollow of the village gets a bank at the cut, and the hollow
 *       becomes a pond of still water or dry ground. A leak in the box of a template piece stays: the free block can be
 *       a part of the template.</li>
 *   <li>With the plaza rule, the fill first makes the plaza dry (see {@link #dryPlaza}). The plaza is the template
 *       piece with the heart in its box. A site at the edge of a lake can put the plaza 1 block below the surface of
 *       the lake: the lake then covers the plaza. The plaza template has no water. Thus the water of the plaza box
 *       at the level of the heart and above becomes air, and the water below this level becomes ground. Each block of
 *       water out of the box next to the free blocks of the plaza gets a bank: a column of ground down to the bed of
 *       the water. The bank of a block in the box of another template piece goes on the edge of the plaza.</li>
 * </ul>
 */
public final class GroundTrapFill {
    /** The fill checks the village again this number of times at most. */
    public static final int MAX_ROUNDS = 32;
    /** The covers go on across a hole with this depth or more in one round. */
    public static final int DEEP = 6;
    /** A body of flowing water with more blocks than this number stays: the fill does not change it. */
    public static final int MAX_BODY = 65536;
    /** A bank of the plaza goes this number of blocks down into the water at most. */
    public static final int BANK_DEPTH = 6;
    /** A stair out of a low place is this number of blocks high at most (the exit rule). */
    public static final int MAX_STAIR = 3;
    /** A stair out of a low place is this number of blocks from the boxes of the template pieces or farther. */
    public static final int STAIR_ROOM = 2;
    /** The stairs out of the dry traps after the rounds take this number of checks at most. */
    public static final int STAIR_ROUNDS = 8;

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
     * @param water  the changes of the water rule: blocks of flowing water and leaks that became still water, ground
     *               or air
     * @param wet    the currents and the leaks after the fill
     * @param stairs the number of stairs out of a low place (the exit rule)
     */
    public record Report(int rounds, int covers, int steps, int before, int after, int water, int wet, int stairs) {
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
     * @param water     true to also remove the currents and the leaks (the water rule)
     * @return the report
     */
    public static Report fill(ServerLevel level, BlockPos heart, VillageReference reference, boolean water) {
        return fill(level, heart, reference, water, false);
    }

    /**
     * Fills the ground traps of a new village (see {@link #fill(ServerLevel, BlockPos, VillageReference, boolean)}),
     * with the plaza rule as an option.
     *
     * @param level     the level
     * @param heart     the position of the heart
     * @param reference the pieces of the village
     * @param water     true to also remove the currents and the leaks (the water rule)
     * @param plaza     true to make the plaza dry first (the plaza rule, see {@link #dryPlaza})
     * @return the report
     */
    public static Report fill(ServerLevel level, BlockPos heart, VillageReference reference, boolean water,
            boolean plaza) {
        return fill(level, heart, reference, water, plaza, false);
    }

    /**
     * Fills the ground traps of a new village (see {@link #fill(ServerLevel, BlockPos, VillageReference, boolean)}),
     * with the plaza rule and the column rule as options.
     *
     * @param level     the level
     * @param heart     the position of the heart
     * @param reference the pieces of the village
     * @param water     true to also remove the currents and the leaks (the water rule)
     * @param plaza     true to make the plaza dry first (the plaza rule, see {@link #dryPlaza})
     * @param columns   true to fill the column of each cover of a water cell (the column rule)
     * @return the report
     */
    public static Report fill(ServerLevel level, BlockPos heart, VillageReference reference, boolean water,
            boolean plaza, boolean columns) {
        return fill(level, heart, reference, water, plaza, columns, false);
    }

    /**
     * Fills the ground traps of a new village (see {@link #fill(ServerLevel, BlockPos, VillageReference, boolean)}),
     * with the plaza rule, the column rule and the solid rule as options.
     *
     * @param level     the level
     * @param heart     the position of the heart
     * @param reference the pieces of the village
     * @param water     true to also remove the currents and the leaks (the water rule)
     * @param plaza     true to make the plaza dry first (the plaza rule, see {@link #dryPlaza})
     * @param columns   true to fill the column of each cover of a water cell (the column rule)
     * @param solid     true to put a block that does not fall where a block has no support (the solid rule)
     * @return the report
     */
    public static Report fill(ServerLevel level, BlockPos heart, VillageReference reference, boolean water,
            boolean plaza, boolean columns, boolean solid) {
        return fill(level, heart, reference, water, plaza, columns, solid, false);
    }

    /**
     * Fills the ground traps of a new village (see {@link #fill(ServerLevel, BlockPos, VillageReference, boolean)}),
     * with the plaza rule, the column rule, the solid rule and the exit rule as options.
     *
     * @param level     the level
     * @param heart     the position of the heart
     * @param reference the pieces of the village
     * @param water     true to also remove the currents and the leaks (the water rule)
     * @param plaza     true to make the plaza dry first (the plaza rule, see {@link #dryPlaza})
     * @param columns   true to fill the column of each cover of a water cell (the column rule)
     * @param solid     true to put a block that does not fall where a block has no support (the solid rule)
     * @param exits     true for the dry rule of the check and the stairs out of the low places (the exit rule)
     * @return the report
     */
    public static Report fill(ServerLevel level, BlockPos heart, VillageReference reference, boolean water,
            boolean plaza, boolean columns, boolean solid, boolean exits) {
        WallZones zones = WallZones.of(level.getStructureManager(), reference);
        TemplatePieces pieces = TemplatePieces.of(level.getStructureManager(), reference);
        return fill(level, heart, area(heart, reference, zones), zones, GroundTraps.villageGates(level), pieces, water,
                plaza ? plazaBox(pieces.boxes(), heart) : Optional.empty(), columns, solid, exits);
    }

    /**
     * The box of the plaza: the first box of a template piece with the heart in it.
     *
     * @param pieces the boxes of the template pieces
     * @param heart  the position of the heart
     * @return the box, or empty if no box has the heart
     */
    public static Optional<BoundingBox> plazaBox(List<BoundingBox> pieces, BlockPos heart) {
        return pieces.stream().filter(box -> box.isInside(heart)).findFirst();
    }

    /**
     * Makes the plaza of a village dry (the plaza rule, see the rules of the class). The water of the box at the level
     * of the heart and above becomes air, and a waterlogged block loses its water. The water of the box below this
     * level becomes ground. Each block of water out of the box, next to a free block of the box on the horizontal
     * plane, gets a bank: the block and the water below it, {@value #BANK_DEPTH} blocks at most, become ground. When
     * this block is out of the area or in the box of another template piece, the free block of the box becomes ground.
     *
     * @param level  the level
     * @param heart  the position of the heart: its Y is the level of the feet on the plaza
     * @param plaza  the box of the plaza
     * @param area   the columns of the village
     * @param pieces the boxes of the template pieces, the plaza included
     * @return the number of changed blocks
     */
    public static int dryPlaza(Level level, BlockPos heart, BoundingBox plaza, GroundTraps.Area area,
            List<BoundingBox> pieces) {
        return dryPlaza(level, heart, plaza, area, pieces, false);
    }

    /**
     * Makes the plaza of a village dry (see {@link #dryPlaza(Level, BlockPos, BoundingBox, GroundTraps.Area, List)}),
     * with the solid rule as an option.
     *
     * @param level  the level
     * @param heart  the position of the heart: its Y is the level of the feet on the plaza
     * @param plaza  the box of the plaza
     * @param area   the columns of the village
     * @param pieces the boxes of the template pieces, the plaza included
     * @param solid  true to put a block that does not fall where a block has no support (the solid rule)
     * @return the number of changed blocks
     */
    public static int dryPlaza(Level level, BlockPos heart, BoundingBox plaza, GroundTraps.Area area,
            List<BoundingBox> pieces, boolean solid) {
        int changes = 0;
        for (BlockPos pos : BlockPos.betweenClosed(plaza.minX(), plaza.minY(), plaza.minZ(), plaza.maxX(),
                plaza.maxY(), plaza.maxZ())) {
            BlockState state = level.getBlockState(pos);
            if (state.getFluidState().isEmpty()) {
                continue;
            }
            if (pos.getY() < heart.getY()) {
                if (state.getBlock() == Blocks.WATER) {
                    put(level, pos, ground(level, pos.below()), Block.UPDATE_CLIENTS, solid);
                    changes++;
                }
            } else if (state.getBlock() == Blocks.WATER) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                changes++;
            } else if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
                level.setBlock(pos, state.setValue(BlockStateProperties.WATERLOGGED, false), Block.UPDATE_CLIENTS);
                changes++;
            }
        }
        List<BoundingBox> others = pieces.stream().filter(box -> !box.equals(plaza)).toList();
        for (BlockPos pos : BlockPos.betweenClosed(plaza.minX(), heart.getY(), plaza.minZ(), plaza.maxX(),
                plaza.maxY(), plaza.maxZ())) {
            if (!isOpen(level, pos)) {
                continue;
            }
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos next = pos.relative(direction);
                if (plaza.isInside(next) || !level.getFluidState(next).is(FluidTags.WATER)) {
                    continue;
                }
                if (area.contains(next.getX(), next.getZ()) && !isInPiece(others, next)) {
                    changes += bank(level, next.immutable(), solid);
                } else if (isOpen(level, pos)) {
                    put(level, pos.immutable(), ground(level, pos.below()), Block.UPDATE_CLIENTS, solid);
                    changes++;
                }
            }
        }
        return changes;
    }

    /**
     * A bank at a block of water: the block and the water below it, {@value #BANK_DEPTH} blocks at most, become
     * ground. The block of the bank is the block of the bed of the water when it is natural ground, else dirt.
     *
     * @return the number of changed blocks
     */
    private static int bank(Level level, BlockPos top, boolean solid) {
        BlockPos.MutableBlockPos bed = top.mutable();
        int depth = 0;
        while (depth < BANK_DEPTH && level.getFluidState(bed).is(FluidTags.WATER)) {
            bed.move(Direction.DOWN);
            depth++;
        }
        BlockState ground = ground(level, bed);
        for (int i = depth - 1; i >= 0; i--) {
            put(level, top.below(i), ground, Block.UPDATE_CLIENTS, solid);
        }
        return depth;
    }

    /** The columns of a village inside its outer wall. */
    static GroundTraps.Area area(BlockPos heart, VillageReference reference, WallZones zones) {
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
     * @param water  true to also remove the currents and the leaks (the water rule)
     * @return the report
     */
    public static Report fill(Level level, BlockPos heart, GroundTraps.Area area, WallZones zones,
            GroundTraps.Gates gates, List<BoundingBox> pieces, boolean water) {
        return fill(level, heart, area, zones, gates, pieces, water, Optional.empty());
    }

    /**
     * Fills the ground traps of a village, and first makes its plaza dry with the plaza rule (see
     * {@link #dryPlaza}).
     *
     * @param level  the level
     * @param heart  the position of the heart, on the plaza
     * @param area   the columns of the village
     * @param zones  the zones of the wall of the village
     * @param gates  the fence gates that the villagers open
     * @param pieces the boxes of the template pieces of the village: the fill does not change them
     * @param water  true to also remove the currents and the leaks (the water rule)
     * @param plaza  the box of the plaza for the plaza rule, or empty with no plaza rule
     * @return the report
     */
    public static Report fill(Level level, BlockPos heart, GroundTraps.Area area, WallZones zones,
            GroundTraps.Gates gates, List<BoundingBox> pieces, boolean water, Optional<BoundingBox> plaza) {
        return fill(level, heart, area, zones, gates, pieces, water, plaza, false);
    }

    /**
     * Fills the ground traps of a village, with the plaza rule and the column rule as options.
     *
     * @param level   the level
     * @param heart   the position of the heart, on the plaza
     * @param area    the columns of the village
     * @param zones   the zones of the wall of the village
     * @param gates   the fence gates that the villagers open
     * @param pieces  the boxes of the template pieces of the village: the fill does not change them
     * @param water   true to also remove the currents and the leaks (the water rule)
     * @param plaza   the box of the plaza for the plaza rule, or empty with no plaza rule
     * @param columns true to fill the column of each cover of a water cell (the column rule)
     * @return the report
     */
    public static Report fill(Level level, BlockPos heart, GroundTraps.Area area, WallZones zones,
            GroundTraps.Gates gates, List<BoundingBox> pieces, boolean water, Optional<BoundingBox> plaza,
            boolean columns) {
        return fill(level, heart, area, zones, gates, pieces, water, plaza, columns, false);
    }

    /**
     * Fills the ground traps of a village, with the plaza rule, the column rule and the solid rule as options.
     *
     * @param level   the level
     * @param heart   the position of the heart, on the plaza
     * @param area    the columns of the village
     * @param zones   the zones of the wall of the village
     * @param gates   the fence gates that the villagers open
     * @param pieces  the boxes of the template pieces of the village: the fill does not change them
     * @param water   true to also remove the currents and the leaks (the water rule)
     * @param plaza   the box of the plaza for the plaza rule, or empty with no plaza rule
     * @param columns true to fill the column of each cover of a water cell (the column rule)
     * @param solid   true to put a block that does not fall where a block has no support (the solid rule)
     * @return the report
     */
    public static Report fill(Level level, BlockPos heart, GroundTraps.Area area, WallZones zones,
            GroundTraps.Gates gates, List<BoundingBox> pieces, boolean water, Optional<BoundingBox> plaza,
            boolean columns, boolean solid) {
        return fill(level, heart, area, zones, gates, pieces, water, plaza, columns, solid, false);
    }

    /**
     * Fills the ground traps of a village, with the plaza rule, the column rule, the solid rule and the exit rule as
     * options.
     *
     * @param level   the level
     * @param heart   the position of the heart, on the plaza
     * @param area    the columns of the village
     * @param zones   the zones of the wall of the village
     * @param gates   the fence gates that the villagers open
     * @param pieces  the boxes of the template pieces of the village: the fill does not change them
     * @param water   true to also remove the currents and the leaks (the water rule)
     * @param plaza   the box of the plaza for the plaza rule, or empty with no plaza rule
     * @param columns true to fill the column of each cover of a water cell (the column rule)
     * @param solid   true to put a block that does not fall where a block has no support (the solid rule)
     * @param exits   true for the dry rule of the check and the stairs out of the low places (the exit rule)
     * @return the report
     */
    public static Report fill(Level level, BlockPos heart, GroundTraps.Area area, WallZones zones,
            GroundTraps.Gates gates, List<BoundingBox> pieces, boolean water, Optional<BoundingBox> plaza,
            boolean columns, boolean solid, boolean exits) {
        return fill(level, heart, area, zones, gates, TemplatePieces.full(pieces), water, plaza, columns, solid, exits);
    }

    /** Fills the ground traps of a village around its template pieces (see the rules of the class). */
    private static Report fill(Level level, BlockPos heart, GroundTraps.Area area, WallZones zones,
            GroundTraps.Gates gates, TemplatePieces pieces, boolean water, Optional<BoundingBox> plaza,
            boolean columns, boolean solid, boolean exits) {
        int covers = 0;
        int stairs = 0;
        int steps = 0;
        int rounds = 0;
        int waterChanges = plaza.map(box -> dryPlaza(level, heart, box, area, pieces.boxes(), solid)).orElse(0);
        GroundTraps.Result result = GroundTraps.find(level, heart, area, zones, gates);
        int before = result.trapCells();
        while (rounds < MAX_ROUNDS && (!result.entries().isEmpty() || (water && isWet(result)))) {
            int changes = 0;
            // The water cells of the entries before the changes of this round: a step can replace one.
            Set<BlockPos> wetEntries = new HashSet<>();
            for (GroundTraps.Entry entry : result.entries()) {
                if (level.getFluidState(entry.trap()).is(FluidTags.WATER)) {
                    wetEntries.add(entry.trap());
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
                if (!stepped.contains(group) && result.traps().get(group).water() > 0
                        && step(level, entry, pieces, solid)) {
                    stepped.add(group);
                    steps++;
                    changes++;
                }
            }
            Set<Integer> exited = new HashSet<>();
            for (int group = 0; exits && group < result.traps().size(); group++) {
                GroundTraps.Trap trap = result.traps().get(group);
                if (!stepped.contains(group) && 2 * trap.water() < trap.cells()
                        && hasCoverInPiece(result, group, pieces) && stair(level, result, group, area, pieces, solid)) {
                    exited.add(group);
                    stairs++;
                    changes++;
                }
            }
            Deque<GroundTraps.Entry> open = new ArrayDeque<>(result.entries());
            while (!open.isEmpty()) {
                GroundTraps.Entry entry = open.remove();
                int group = result.groupOf(entry.trap());
                if ((stepped.contains(group) && wetEntries.contains(entry.trap())) || exited.contains(group)) {
                    continue;
                }
                if (cover(level, entry, pieces, columns, solid)) {
                    covers++;
                    changes++;
                    open.addAll(deepEntries(level, entry, result));
                }
            }
            if (water) {
                int drained = drain(level, area, pieces, result, solid);
                waterChanges += drained;
                changes += drained;
            }
            if (changes == 0) {
                break;
            }
            rounds++;
            result = GroundTraps.find(level, heart, area, zones, gates);
        }
        if (exits) {
            int dryStairs = dryStairs(level, heart, area, zones, gates, pieces, solid);
            if (dryStairs > 0) {
                stairs += dryStairs;
                result = GroundTraps.find(level, heart, area, zones, gates);
            }
        }
        int wet = water ? result.currents().size() + result.leaks().size() : 0;
        return new Report(rounds, covers, steps, before, result.trapCells(), waterChanges, wet, stairs);
    }

    /**
     * The stairs out of the dry traps (the exit rule): after the rounds, the check with the dry rule finds the low
     * places of dry ground that a villager gets to on the ground, with no walk out on the ground. Each dry trap in the
     * box of a template piece or next to it gets a stair out, {@value #STAIR_ROUNDS} rounds at most. A dry trap with no
     * place for a stair stays: the fill puts no cover there.
     *
     * @return the number of stairs
     */
    private static int dryStairs(Level level, BlockPos heart, GroundTraps.Area area, WallZones zones,
            GroundTraps.Gates gates, TemplatePieces pieces, boolean solid) {
        int stairs = 0;
        for (int round = 0; round < STAIR_ROUNDS; round++) {
            GroundTraps.Result dry = GroundTraps.find(level, heart, area, zones, gates, true);
            int placed = 0;
            for (int group = 0; group < dry.traps().size(); group++) {
                GroundTraps.Trap trap = dry.traps().get(group);
                if (2 * trap.water() < trap.cells() && touchesPiece(dry, group, pieces)
                        && stair(level, dry, group, area, pieces, solid)) {
                    placed++;
                }
            }
            if (placed == 0) {
                break;
            }
            stairs += placed;
        }
        return stairs;
    }

    /** True if a cell of a group is in the box of a template piece or next to it on the horizontal plane. */
    private static boolean touchesPiece(GroundTraps.Result result, int group, TemplatePieces pieces) {
        for (Long2IntMap.Entry cell : result.cells().long2IntEntrySet()) {
            if (cell.getIntValue() == group) {
                BlockPos pos = BlockPos.of(cell.getLongKey());
                if (room(pieces, pos.getX(), pos.getZ(), pos.getY() - 1, pos.getY() + 2) <= 1) {
                    return true;
                }
            }
        }
        return false;
    }

    /** True if a group has an entry with its cover in a template piece. */
    private static boolean hasCoverInPiece(GroundTraps.Result result, int group, TemplatePieces pieces) {
        for (GroundTraps.Entry entry : result.entries()) {
            BlockPos trap = entry.trap();
            if (result.groupOf(trap) == group && trap.getY() < entry.from().getY()
                    && pieces.contains(new BlockPos(trap.getX(), entry.from().getY() - 1, trap.getZ()))) {
                return true;
            }
        }
        return false;
    }

    /**
     * A stair out of a dry trap (the exit rule): the stair that is the farthest from the boxes of the template pieces,
     * at an entry of the trap. The first column of the stair is the trap cell of the entry, and the stair goes away
     * from the cell of the entry, 1 block lower for each column.
     *
     * @return true if the stair is in place
     */
    private static boolean stair(Level level, GroundTraps.Result result, int group, GroundTraps.Area area,
            TemplatePieces pieces, boolean solid) {
        List<BlockPos> best = List.of();
        int bestRoom = STAIR_ROOM - 1;
        BlockPos floor = null;
        for (GroundTraps.Entry entry : result.entries()) {
            BlockPos from = entry.from();
            BlockPos trap = entry.trap();
            int height = from.getY() - trap.getY() - 1;
            int dx = from.getX() - trap.getX();
            int dz = from.getZ() - trap.getZ();
            if (result.groupOf(trap) != group || height < 1 || height > MAX_STAIR || Math.abs(dx) + Math.abs(dz) != 1
                    || !level.getFluidState(from).isEmpty() || !level.getFluidState(trap).isEmpty()) {
                continue;
            }
            List<BlockPos> blocks = new ArrayList<>();
            int room = Integer.MAX_VALUE;
            for (int k = 0; k < height && room > bestRoom; k++) {
                int x = trap.getX() - k * dx;
                int z = trap.getZ() - k * dz;
                BlockPos cell = new BlockPos(x, trap.getY(), z);
                int top = trap.getY() + height - 1 - k;
                if (!area.contains(x, z) || !result.isTrap(cell) || result.groupOf(cell) != group
                        || !isStairColumn(level, cell, top, pieces)) {
                    room = -1;
                    break;
                }
                for (int y = trap.getY(); y <= top; y++) {
                    blocks.add(new BlockPos(x, y, z));
                }
                room = Math.min(room, room(pieces, x, z, trap.getY(), from.getY() + 2));
            }
            if (room > bestRoom) {
                best = blocks;
                bestRoom = room;
                floor = trap.below();
            }
        }
        if (best.isEmpty()) {
            return false;
        }
        BlockState ground = ground(level, floor);
        for (BlockPos pos : best) {
            put(level, pos, ground, Block.UPDATE_ALL, solid);
        }
        return true;
    }

    /**
     * True if a column of a stair can get its blocks from a trap cell up to a top block: free blocks out of the boxes
     * of the template pieces, with no door next to them, and 3 free blocks above the top block.
     */
    private static boolean isStairColumn(Level level, BlockPos cell, int top, TemplatePieces pieces) {
        for (int y = cell.getY(); y <= top + 3; y++) {
            BlockPos pos = new BlockPos(cell.getX(), y, cell.getZ());
            BlockState state = level.getBlockState(pos);
            if (!state.getFluidState().isEmpty() || !state.getCollisionShape(level, pos).isEmpty()) {
                return false;
            }
            if (y > top) {
                continue;
            }
            if (pieces.contains(pos) || !isReplaceable(state)) {
                return false;
            }
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                if (level.getBlockState(pos.relative(direction)).getBlock() instanceof DoorBlock) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * The horizontal distance from a column to the nearest box of a template piece between 2 levels, in blocks: 0 in a
     * box.
     */
    private static int room(TemplatePieces pieces, int x, int z, int minY, int maxY) {
        int room = Integer.MAX_VALUE;
        for (BoundingBox box : pieces.boxes()) {
            if (box.maxY() < minY || box.minY() > maxY) {
                continue;
            }
            int distanceX = Math.max(0, Math.max(box.minX() - x, x - box.maxX()));
            int distanceZ = Math.max(0, Math.max(box.minZ() - z, z - box.maxZ()));
            room = Math.min(room, Math.max(distanceX, distanceZ));
        }
        return room;
    }

    private static boolean isWet(GroundTraps.Result result) {
        return !result.currents().isEmpty() || !result.leaks().isEmpty();
    }

    /**
     * Removes the currents and the leaks of a check: the bodies of flowing water that touch a current become still
     * water, ground or air, and the leaks become ground.
     *
     * @return the number of changed blocks
     */
    private static int drain(Level level, GroundTraps.Area area, TemplatePieces pieces,
            GroundTraps.Result result, boolean solid) {
        int changes = 0;
        Set<BlockPos> visited = new HashSet<>();
        for (BlockPos current : result.currents()) {
            if (visited.contains(current) || !isBodyBlock(level, area, pieces, current)) {
                continue;
            }
            Set<BlockPos> body = body(level, area, pieces, current);
            visited.addAll(body);
            if (body.size() <= MAX_BODY) {
                changes += settle(level, body, solid);
            }
        }
        for (BlockPos leak : result.leaks()) {
            if (pieces.contains(leak) || !isOpen(level, leak) || !touchesWater(level, leak, null)) {
                continue;
            }
            BlockPos below = leak.below();
            if (!pieces.contains(below) && isOpen(level, below)) {
                put(level, below, ground(level, below.below()), Block.UPDATE_ALL, solid);
                changes++;
            }
            put(level, leak, ground(level, leak.below()), Block.UPDATE_ALL, solid);
            changes++;
        }
        return changes;
    }

    /** The body of flowing water that touches a block: the blocks of flowing water that touch, at most one more than
     * {@value #MAX_BODY}. */
    private static Set<BlockPos> body(Level level, GroundTraps.Area area, TemplatePieces pieces,
            BlockPos start) {
        Set<BlockPos> body = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        body.add(start);
        queue.add(start);
        while (!queue.isEmpty() && body.size() <= MAX_BODY) {
            BlockPos pos = queue.poll();
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (!body.contains(next) && isBodyBlock(level, area, pieces, next)) {
                    body.add(next);
                    queue.add(next);
                }
            }
        }
        return body;
    }

    /**
     * True for a block of flowing water in the area, out of the boxes of the template pieces. The flowing water in the
     * box of a template piece can come from the sources of the template, for example a fountain of a courtyard: the
     * fill does not change it.
     */
    private static boolean isBodyBlock(Level level, GroundTraps.Area area, TemplatePieces pieces, BlockPos pos) {
        FluidState fluid = level.getFluidState(pos);
        return fluid.is(FluidTags.WATER) && !fluid.isSource() && level.getBlockState(pos).getBlock() == Blocks.WATER
                && area.contains(pos.getX(), pos.getZ()) && !pieces.contains(pos);
    }

    /**
     * Changes a body of flowing water: still water where the water stays, ground where other water comes in, air at
     * the other blocks.
     *
     * @return the number of changed blocks
     */
    private static int settle(Level level, Set<BlockPos> body, boolean solid) {
        Set<BlockPos> still = new HashSet<>(body);
        boolean removed = true;
        while (removed) {
            removed = false;
            Iterator<BlockPos> iterator = still.iterator();
            while (iterator.hasNext()) {
                BlockPos pos = iterator.next();
                boolean holds = holds(level, body, still, pos.below());
                for (Direction direction : Direction.Plane.HORIZONTAL) {
                    holds = holds && holds(level, body, still, pos.relative(direction));
                }
                if (!holds) {
                    iterator.remove();
                    removed = true;
                }
            }
        }
        int changes = 0;
        for (BlockPos pos : body) {
            if (still.contains(pos)) {
                level.setBlock(pos, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
            } else if (touchesWater(level, pos, body)) {
                put(level, pos, ground(level, pos.below()), Block.UPDATE_ALL, solid);
            } else {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
            changes++;
        }
        return changes;
    }

    /**
     * True if a block holds the water of a block of still water next to it: ground, a source out of the body, or a
     * block of the body that becomes still water.
     */
    private static boolean holds(Level level, Set<BlockPos> body, Set<BlockPos> still, BlockPos pos) {
        if (body.contains(pos)) {
            return still.contains(pos);
        }
        BlockState state = level.getBlockState(pos);
        if (!state.getFluidState().isEmpty()) {
            return state.getFluidState().isSource();
        }
        return !isOpen(level, pos);
    }

    /**
     * True if water out of a set of blocks is next to a block on the horizontal plane or above it.
     *
     * @param body the blocks that do not count, or null
     */
    private static boolean touchesWater(Level level, BlockPos pos, Set<BlockPos> body) {
        for (Direction direction : Direction.values()) {
            BlockPos next = pos.relative(direction);
            if (direction != Direction.DOWN && (body == null || !body.contains(next))
                    && level.getFluidState(next).is(FluidTags.WATER)) {
                return true;
            }
        }
        return false;
    }

    /**
     * True for a block that flowing water goes into, as the rule of vanilla water: no fluid, no door, sign, ladder or
     * sugar cane, no block that takes water, and no collision shape.
     */
    private static boolean isOpen(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        Block block = state.getBlock();
        return state.getFluidState().isEmpty() && !(block instanceof LiquidBlockContainer)
                && !(block instanceof DoorBlock) && !state.is(BlockTags.SIGNS) && !state.is(Blocks.LADDER)
                && !state.is(Blocks.SUGAR_CANE) && state.getCollisionShape(level, pos).isEmpty();
    }

    /**
     * Makes the shallow flowing water of a trap still: each water cell of the group with a fluid height below
     * {@link GroundTraps#CLIMB_WATER} becomes a source. A villager floats in a source and gets over a bank of 1 block.
     *
     * @return the number of new sources
     */
    private static int still(Level level, GroundTraps.Result result, int group, TemplatePieces pieces) {
        int count = 0;
        for (Long2IntMap.Entry cell : result.cells().long2IntEntrySet()) {
            if (cell.getIntValue() != group) {
                continue;
            }
            BlockPos pos = BlockPos.of(cell.getLongKey());
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() == Blocks.WATER && !state.getFluidState().isSource() && !pieces.contains(pos)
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
    private static boolean step(Level level, GroundTraps.Entry entry, TemplatePieces pieces, boolean solid) {
        BlockPos trap = entry.trap();
        int drop = entry.from().getY() - trap.getY();
        FluidState fluid = level.getFluidState(trap);
        if (!fluid.is(FluidTags.WATER) || pieces.contains(trap)) {
            return false;
        }
        float height = fluid.getHeight(level, trap);
        if (drop == 2 && height >= GroundTraps.CLIMB_WATER) {
            return put(level, trap, ground(level, entry.from().below()), Block.UPDATE_ALL, solid);
        }
        return false;
    }

    /**
     * A cover at an entry: a block of ground 1 block below the cell of the entry, in the column of the trap cell.
     *
     * @return true if the cover is in place
     */
    private static boolean cover(Level level, GroundTraps.Entry entry, TemplatePieces pieces, boolean columns,
            boolean solid) {
        BlockPos from = entry.from();
        BlockPos trap = entry.trap();
        if (trap.getY() >= from.getY()) {
            return false;
        }
        BlockPos pos = new BlockPos(trap.getX(), from.getY() - 1, trap.getZ());
        if (columns && level.getFluidState(trap).is(FluidTags.WATER)) {
            return fillColumn(level, trap, pos, ground(level, from.below()), pieces, solid);
        }
        if (pieces.contains(pos) || !isReplaceable(level.getBlockState(pos))) {
            return false;
        }
        return put(level, pos, ground(level, from.below()), Block.UPDATE_ALL, solid);
    }

    /**
     * The entries of a deep hole next to a new cover: the cell on the cover, and the first trap cell below it in each
     * column next to it with a free space above, {@value #DEEP} blocks or more below the cell on the cover.
     *
     * @param covered the entry of the new cover
     * @param result  the check of this round
     * @return the entries
     */
    private static List<GroundTraps.Entry> deepEntries(Level level, GroundTraps.Entry covered,
            GroundTraps.Result result) {
        List<GroundTraps.Entry> entries = new ArrayList<>();
        BlockPos from = covered.trap().atY(covered.from().getY());
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos.MutableBlockPos pos = from.relative(direction).mutable();
            while (pos.getY() > level.getMinY() && !result.isTrap(pos) && level.getFluidState(pos).isEmpty()
                    && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                pos.move(Direction.DOWN);
            }
            if (from.getY() - pos.getY() >= DEEP && result.isTrap(pos)) {
                entries.add(new GroundTraps.Entry(from, pos.immutable()));
            }
        }
        return entries;
    }

    /**
     * The cover of a water cell (the column rule): the water cell and each block above it, up to the position of the
     * cover, become ground. The fill stops at the first position in the box of a template piece, or at a block that the
     * fill does not replace. Thus no free block stays between the water and the cover.
     *
     * @param trap   the water cell of the entry
     * @param top    the position of the cover
     * @param ground the block of the cover
     * @param solid  true for the solid rule
     * @return true if the water cell is ground
     */
    private static boolean fillColumn(Level level, BlockPos trap, BlockPos top, BlockState ground,
            TemplatePieces pieces, boolean solid) {
        if (pieces.contains(trap) || !isReplaceable(level.getBlockState(trap))) {
            return false;
        }
        for (BlockPos pos = trap; pos.getY() <= top.getY(); pos = pos.above()) {
            if (pieces.contains(pos) || !isReplaceable(level.getBlockState(pos))) {
                break;
            }
            put(level, pos, ground, Block.UPDATE_ALL, solid);
        }
        return true;
    }

    /**
     * Puts a block of the fill. With the solid rule, a block that falls with no support below it becomes a block that
     * does not fall (see {@link #solid}).
     *
     * @return true if the block changed
     */
    private static boolean put(Level level, BlockPos pos, BlockState state, int flags, boolean solid) {
        BlockState block = solid && state.getBlock() instanceof FallingBlock
                && FallingBlock.isFree(level.getBlockState(pos.below())) ? solid(state) : state;
        return level.setBlock(pos, block, flags);
    }

    /**
     * The block that does not fall for a block of ground that falls: sandstone for sand, red sandstone for red sand,
     * stone for gravel and for the other blocks.
     *
     * @param state a block that falls
     * @return the block that does not fall
     */
    public static BlockState solid(BlockState state) {
        if (state.is(Blocks.RED_SAND)) {
            return Blocks.RED_SANDSTONE.defaultBlockState();
        }
        if (state.is(BlockTags.SAND)) {
            return Blocks.SANDSTONE.defaultBlockState();
        }
        return Blocks.STONE.defaultBlockState();
    }

    /** The block of a cover: the floor block of the entry when it is natural ground, else dirt. */
    private static BlockState ground(Level level, BlockPos floor) {
        BlockState state = level.getBlockState(floor);
        if (state.is(BlockTags.SUBSTRATE_OVERWORLD) || state.is(BlockTags.SAND)
                || state.is(BlockTags.BASE_STONE_OVERWORLD)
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

    /** True if a position is in the box of a template piece. */
    static boolean isInPiece(List<BoundingBox> pieces, BlockPos pos) {
        for (BoundingBox box : pieces) {
            if (box.isInside(pos)) {
                return true;
            }
        }
        return false;
    }
}
