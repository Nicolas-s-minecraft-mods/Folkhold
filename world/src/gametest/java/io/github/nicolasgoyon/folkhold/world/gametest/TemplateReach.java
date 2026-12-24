package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.sim.construction.Walk;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.construction.BlockKinds;
import io.github.nicolasgoyon.folkhold.world.construction.ConstructionTargets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.JigsawBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

/**
 * The reach check of the village pieces: a villager can walk from the front of a piece to each work block and to each
 * bed of the piece (see {@link #unreachable}).
 */
final class TemplateReach {
    /** The name of the jigsaw connector at the front of a home or a job building: the street is in front of it. */
    private static final String HOUSE_FRONT = FolkholdWorld.MOD_ID + ":house_front";
    /**
     * The work blocks: the job sites of the vanilla professions, the containers and the work tables. A cauldron and an
     * anvil of each kind are work blocks too (see {@link #isWorkBlock}).
     */
    private static final Set<Block> WORK_BLOCKS = Set.of(Blocks.BARREL, Blocks.CHEST, Blocks.TRAPPED_CHEST,
            Blocks.CRAFTING_TABLE, Blocks.FURNACE, Blocks.BLAST_FURNACE, Blocks.SMOKER, Blocks.SMITHING_TABLE,
            Blocks.GRINDSTONE, Blocks.LOOM, Blocks.LECTERN, Blocks.FLETCHING_TABLE, Blocks.STONECUTTER,
            Blocks.COMPOSTER, Blocks.CARTOGRAPHY_TABLE, Blocks.BREWING_STAND);

    /** The height of a villager, in blocks (see {@link #fits}). */
    static final double VILLAGER_HEIGHT = 1.95;
    /** The box of a villager in the middle of a block is this number of blocks from each side of the block. */
    private static final double HALF_SPAN = 0.2;

    private TemplateReach() {
    }

    /**
     * The work blocks and the bed heads of a template that a walk from the front of the template does not reach.
     *
     * <p>The front is the side of the jigsaw connector {@code house_front}: the street is in front of it. The walk
     * starts at each position of the front row: the positions at the level of the connector, on the side of the
     * template that the connector faces, with the feet and the head free. The street gives the floor of the front row.
     *
     * <p>A position is a position to stand when the block at the feet and the block at the head let a villager walk
     * through them, a villager walks on the block below (see {@link #walk(BlockState)}), and the villager fits
     * there (see {@link #fits}). A villager cannot stand in the space of a work block or a bed. It can stand on top of
     * a work block, but not on a bed: a villager can sleep in the bed. From a position, the walk goes to a position
     * to stand 1 block to the north, south, east or west, at the same level or 1 block higher or lower. A step 1
     * block higher also needs a free block 2 blocks above the start position: the head of the villager goes through
     * it. A block is reached when a reached position is next
     * to it, to the north, south, east or west, with the feet or the head at the level of the block. A bed head is
     * reached when a reached position is next to it with the feet at the level of the bed, on a side that is not the
     * side of the foot (see {@link #isHeadReached}).
     *
     * @param level    the level, for the block registry
     * @param template the template of the piece
     * @return the unreached blocks as {@code <block> <x>, <y>, <z>}, sorted, or a problem when the template has not
     *         exactly 1 connector {@code house_front}
     */
    static List<String> unreachable(ServerLevel level, StructureTemplate template) {
        Map<BlockPos, BlockState> states = new HashMap<>();
        Optional<Set<BlockPos>> walk = reached(level, template, states);
        if (walk.isEmpty()) {
            return List.of(fronts(template).size() + " connectors " + HOUSE_FRONT);
        }
        Set<BlockPos> reached = walk.get();
        List<String> blocks = new ArrayList<>();
        states.forEach((pos, state) -> {
            boolean bedHead = state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.HEAD;
            if (bedHead ? !isHeadReached(reached, pos, state) : isWorkBlock(state) && !isReached(reached, pos)) {
                blocks.add(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath() + " " + pos.toShortString());
            }
        });
        blocks.sort(null);
        return blocks;
    }

    /**
     * True when the walk of {@link #reached} reaches a block: a reached position is next to the block, to the north,
     * south, east or west, with the feet or the head at the level of the block.
     *
     * @param reached the positions of the walk
     * @param pos     the position of the block
     * @return true for a reached block
     */
    static boolean isReached(Set<BlockPos> reached, BlockPos pos) {
        return Direction.Plane.HORIZONTAL.stream().map(pos::relative)
                .anyMatch(next -> reached.contains(next) || reached.contains(next.below()));
    }

    /**
     * True when the walk of {@link #reached} reaches the head of a bed: a reached position is next to the head, with the
     * feet at the level of the bed, on one of the 3 sides that are not the side of the foot. The vanilla behavior
     * {@code SleepInBed} starts at 2 blocks or less from the head of the bed: a villager at the foot does not lie down.
     *
     * @param reached the positions of the walk
     * @param head    the position of the bed head
     * @param state   the state of the bed head
     * @return true for a reached bed head
     */
    static boolean isHeadReached(Set<BlockPos> reached, BlockPos head, BlockState state) {
        Direction foot = state.getValue(BedBlock.FACING).getOpposite();
        return Direction.Plane.HORIZONTAL.stream().filter(side -> side != foot).map(head::relative)
                .anyMatch(reached::contains);
    }

    /**
     * The positions to stand that a walk from the front of a template reaches (see {@link #unreachable}).
     *
     * @param level    the level, for the block registry
     * @param template the template of the piece
     * @param states   the map that gets the blocks of the template by position
     * @return the reached positions, or empty when the template has not exactly 1 connector {@code house_front}
     */
    static Optional<Set<BlockPos>> reached(ServerLevel level, StructureTemplate template,
            Map<BlockPos, BlockState> states) {
        List<StructureTemplate.StructureBlockInfo> fronts = fronts(template);
        if (fronts.size() != 1) {
            return Optional.empty();
        }
        for (ConstructionTargets.TemplateBlock block : ConstructionTargets.templateBlocks(level, template)) {
            states.put(block.pos(), block.state());
        }
        Vec3i size = template.getSize();
        Deque<BlockPos> open = new ArrayDeque<>();
        Set<BlockPos> reached = new HashSet<>();
        for (BlockPos start : frontRow(fronts.get(0), size)) {
            if (free(states, start) && free(states, start.above()) && reached.add(start)) {
                open.add(start);
            }
        }
        while (!open.isEmpty()) {
            BlockPos pos = open.poll();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos next = pos.relative(side).above(dy);
                    if (next.getX() >= 0 && next.getX() < size.getX() && next.getZ() >= 0 && next.getZ() < size.getZ()
                            && (dy <= 0 || free(states, pos.above(2))) && standable(states, next)
                            && reached.add(next)) {
                        open.add(next);
                    }
                }
            }
        }
        return Optional.of(reached);
    }

    /** The jigsaw connectors {@code house_front} of a template. */
    static List<StructureTemplate.StructureBlockInfo> fronts(StructureTemplate template) {
        return template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), Blocks.JIGSAW).stream()
                .filter(info -> info.nbt() != null
                        && HOUSE_FRONT.equals(info.nbt().getStringOr(JigsawBlockEntity.NAME, "")))
                .toList();
    }

    /**
     * The front row of a template: the positions at the level of the connector, on the side of the template that the
     * connector faces.
     */
    private static List<BlockPos> frontRow(StructureTemplate.StructureBlockInfo front, Vec3i size) {
        Direction facing = JigsawBlock.getFrontFacing(front.state());
        BlockPos pos = front.pos();
        List<BlockPos> row = new ArrayList<>();
        if (facing.getAxis() == Direction.Axis.Z) {
            int z = facing == Direction.NORTH ? 0 : size.getZ() - 1;
            for (int x = 0; x < size.getX(); x++) {
                row.add(new BlockPos(x, pos.getY(), z));
            }
        } else {
            int x = facing == Direction.WEST ? 0 : size.getX() - 1;
            for (int z = 0; z < size.getZ(); z++) {
                row.add(new BlockPos(x, pos.getY(), z));
            }
        }
        return row;
    }

    /**
     * A villager can stand at the position: the feet and the head are free, and the block below carries it. The block
     * below is not a bed: a villager can sleep in it.
     */
    private static boolean standable(Map<BlockPos, BlockState> states, BlockPos pos) {
        return free(states, pos) && free(states, pos.above()) && walk(states, pos.below()) == Walk.ON
                && !(states.getOrDefault(pos.below(), Blocks.AIR.defaultBlockState()).getBlock() instanceof BedBlock)
                && fits(states, pos);
    }

    /**
     * True if a villager fits at a position: the free height above its feet is {@link #VILLAGER_HEIGHT} blocks or
     * more. The feet stand on the top of the block below, or on the top of a thin block at the position (a carpet).
     * The free height goes up to the lowest box above the feet in the 3 blocks from the position up, under the box of
     * a villager in the middle of the block: a slab, a trapdoor, a lantern or a full block. As the path finder of a
     * villager of a village (see {@code FolkNavigation}).
     *
     * @param states the blocks of the template by position
     * @param pos    the position of the feet
     * @return true if the villager fits
     */
    static boolean fits(Map<BlockPos, BlockState> states, BlockPos pos) {
        AABB body = new AABB(HALF_SPAN, 0.0, HALF_SPAN, 1.0 - HALF_SPAN, 3.0, 1.0 - HALF_SPAN);
        double feet = -1.0;
        for (AABB box : boxes(states, pos.below())) {
            if (box.intersects(body.move(0.0, -1.0, 0.0))) {
                feet = Math.max(feet, box.maxY - 1.0);
            }
        }
        for (AABB box : boxes(states, pos)) {
            if (box.intersects(body) && box.maxY <= 1.0) {
                feet = Math.max(feet, box.maxY);
            }
        }
        double ceiling = 3.0;
        for (int dy = 0; dy <= 2; dy++) {
            for (AABB box : boxes(states, pos.above(dy))) {
                AABB lifted = box.move(0.0, dy, 0.0);
                if (lifted.intersects(body) && lifted.maxY > feet) {
                    ceiling = Math.min(ceiling, Math.max(lifted.minY, feet));
                }
            }
        }
        return ceiling - feet >= VILLAGER_HEIGHT;
    }

    /** The boxes of the collision shape of the block at a position, in the frame of the block. */
    private static List<AABB> boxes(Map<BlockPos, BlockState> states, BlockPos pos) {
        return states.getOrDefault(pos, Blocks.AIR.defaultBlockState())
                .getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).toAabbs();
    }

    /**
     * A villager walks through the block at the position. The space of a work block or a bed is never free: a villager
     * cannot stand in it (see {@link #standable}).
     */
    private static boolean free(Map<BlockPos, BlockState> states, BlockPos pos) {
        BlockState state = states.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        return !isWorkBlock(state) && !(state.getBlock() instanceof BedBlock) && walk(states, pos) == Walk.THROUGH;
    }

    private static Walk walk(Map<BlockPos, BlockState> states, BlockPos pos) {
        return walk(states.getOrDefault(pos, Blocks.AIR.defaultBlockState()));
    }

    /**
     * How a villager of a village walks through a block or on it: as a builder (see {@link BlockKinds#describe}),
     * except a closed trapdoor on the top half of a block. The path finder of a villager of a village does not walk
     * under such a trapdoor and does not jump onto it (see {@code FolkNavigation}): it is a wall.
     *
     * @param state the block
     * @return the walk
     */
    static Walk walk(BlockState state) {
        if (state.getBlock() instanceof TrapDoorBlock && !state.getValue(TrapDoorBlock.OPEN)
                && state.getValue(TrapDoorBlock.HALF) == Half.TOP) {
            return Walk.BLOCKED;
        }
        return BlockKinds.describe(BlockPos.ZERO, state, Optional.empty()).walk();
    }

    /** True for a work block of the reach check: see {@link #WORK_BLOCKS}. */
    static boolean isWorkBlock(BlockState state) {
        return WORK_BLOCKS.contains(state.getBlock()) || state.getBlock() instanceof AbstractCauldronBlock
                || state.getBlock() instanceof AnvilBlock;
    }
}
