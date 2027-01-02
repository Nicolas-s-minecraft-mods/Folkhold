package io.github.nicolasgoyon.folkhold.world.workshop;

import io.github.nicolasgoyon.folkhold.world.village.building.TemplateTags;
import it.unimi.dsi.fastutil.HashCommon;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

/**
 * The blocks of a plot of the workshop: the ground, the building, the street and the door marker.
 *
 * <ul>
 *   <li>The positions are relative to the corner: x and z go from 0 to {@value WorkshopGrid#AREA} - 1, and the layer 0
 *       is the top layer of the ground. The floor layer of a building file ({@code ground_y} - 1) is the layer 0.</li>
 *   <li>The ground is {@link #FILLER}. A filler block at the layer 0 or below is not a part of the building: the
 *       template has no block there, and a village keeps its terrain.</li>
 *   <li>The door marker is an {@link #DOOR} block in the ground of the street, in the row next to the area. It gives
 *       the x of the entrance.</li>
 * </ul>
 *
 * @param level  the level
 * @param corner the north-west corner of the area, at the layer 0
 * @param depth  the layers of ground under the layer 0 that a building can use
 */
public record PlotArea(ServerLevel level, BlockPos corner, int depth) {
    /** The ground of a plot. */
    public static final Block FILLER = Blocks.LIGHT_GRAY_CONCRETE;
    /** The ground of the street in front of a plot. */
    public static final Block STREET = Blocks.GRAY_CONCRETE;
    /** The marker of the door. */
    public static final Block DOOR = Blocks.EMERALD_BLOCK;
    private static final int MAX = WorkshopGrid.AREA - 1;
    /** The game sends the block to the clients, and gives no block update and no drop. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE
            | Block.UPDATE_SKIP_BLOCK_ENTITY_SIDEEFFECTS;

    /**
     * The blocks of a building on a plot.
     *
     * @param bounds the box of all the blocks of the building, or empty for an empty plot
     * @param hash   a hash of the blocks. The state of a door that a player opens and the flow of a liquid do not
     *               change it.
     * @param door   the x of the door marker
     * @param blocks the blocks of the building
     */
    public record Content(Optional<BoundingBox> bounds, long hash, OptionalInt door, Set<Block> blocks) {
    }

    /** Reads the building of the plot. */
    public Content scan() {
        Map<BlockState, Long> keys = new HashMap<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BoundingBox bounds = null;
        long hash = 0;
        for (int x = 0; x <= MAX; x++) {
            for (int z = 0; z <= MAX; z++) {
                int top = top(x, z);
                for (int y = -depth; y <= Math.max(top, 0); y++) {
                    BlockState state = level.getBlockState(pos.setWithOffset(corner, x, y, z));
                    if (isGround(state, y) || (state.getBlock() instanceof LiquidBlock
                            && !state.getFluidState().isSource())) {
                        continue;
                    }
                    BoundingBox block = new BoundingBox(x, y, z, x, y, z);
                    bounds = bounds == null ? block : BoundingBox.encapsulating(bounds, block);
                    long key = keys.computeIfAbsent(state, PlotArea::key) + data(state, pos);
                    hash = HashCommon.mix(hash * 31 + key + ((long) x << 40 | (long) (y + depth) << 20 | z));
                }
            }
        }
        return new Content(Optional.ofNullable(bounds), hash, door(), keys.keySet().stream().map(BlockState::getBlock)
                .collect(Collectors.toUnmodifiableSet()));
    }

    private static boolean isGround(BlockState state, int y) {
        return y <= 0 ? state.is(FILLER) : state.isAir();
    }

    /** The hash of a state that is the same in each game: it does not use the numbers of the registry. */
    private static long key(BlockState state) {
        BlockState still = state;
        if (state.getBlock() instanceof DoorBlock) {
            still = state.setValue(DoorBlock.OPEN, false).setValue(DoorBlock.POWERED, false);
        } else if (state.getBlock() instanceof FenceGateBlock) {
            still = state.setValue(FenceGateBlock.OPEN, false).setValue(FenceGateBlock.POWERED, false);
        } else if (state.getBlock() instanceof LeavesBlock) {
            still = state.getBlock().defaultBlockState();
        }
        return HashCommon.mix((long) still.toString().hashCode());
    }

    /** The hash of the data of a block entity. A block entity that changes with the time gives 0. */
    private long data(BlockState state, BlockPos pos) {
        if (!(state.getBlock() instanceof EntityBlock block)) {
            return 0;
        }
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity == null || block.getTicker(level, state, entity.getType()) != null) {
            return 0;
        }
        return HashCommon.mix((long) entity.saveWithoutMetadata(level.registryAccess()).toString().hashCode());
    }

    /** The x of the door marker: the first marker of the row next to the area. */
    public OptionalInt door() {
        for (int x = 0; x <= MAX; x++) {
            if (level.getBlockState(corner.offset(x, 0, -1)).is(DOOR)) {
                return OptionalInt.of(x);
            }
        }
        return OptionalInt.empty();
    }

    /**
     * The x of the front door of the building: the door block nearest to the street, then nearest to the middle of the
     * area. With no door block, the middle of the building. Empty for an empty plot.
     */
    public OptionalInt findDoor() {
        Content content = scan();
        if (content.bounds().isEmpty()) {
            return OptionalInt.empty();
        }
        BoundingBox box = content.bounds().get();
        int middle = (box.minX() + box.maxX()) / 2;
        for (int z = box.minZ(); z <= box.maxZ(); z++) {
            int best = -1;
            for (int x = box.minX(); x <= box.maxX(); x++) {
                for (int y = 1; y <= 2; y++) {
                    boolean door = level.getBlockState(corner.offset(x, y, z)).getBlock() instanceof DoorBlock;
                    if (door && (best < 0 || Math.abs(x - middle) < Math.abs(best - middle))) {
                        best = x;
                    }
                }
            }
            if (best >= 0) {
                return OptionalInt.of(best);
            }
        }
        return OptionalInt.of(middle);
    }

    /** Puts the door marker at an x, or removes it. */
    public void setDoor(OptionalInt door) {
        for (int x = 0; x <= MAX; x++) {
            set(x, 0, -1, (door.isPresent() && door.getAsInt() == x ? DOOR : STREET).defaultBlockState());
        }
    }

    /** True if a block above the ground touches the outside of the area: a part of the building is not on the plot. */
    public boolean hasBlocksOutside() {
        for (int i = -1; i <= MAX + 1; i++) {
            if (isBuiltAt(i, -1) || isBuiltAt(i, MAX + 1) || isBuiltAt(-1, i) || isBuiltAt(MAX + 1, i)) {
                return true;
            }
        }
        return false;
    }

    private boolean isBuiltAt(int x, int z) {
        return top(x, z) > 0;
    }

    /**
     * The Y of the highest block of a column, from the ground. This loads the chunk: the level gives the bottom of
     * the world as the height of a column that is not loaded.
     */
    private int top(int x, int z) {
        BlockPos column = corner.offset(x, 0, z);
        return level.getChunkAt(column).getHeight(Heightmap.Types.WORLD_SURFACE, column.getX(), column.getZ())
                - corner.getY();
    }

    /** Removes the building and its entities. The ground and the street are new. The plot has no door marker. */
    public void clear() {
        for (int x = 0; x <= MAX; x++) {
            for (int z = -WorkshopGrid.STREET; z <= MAX; z++) {
                int top = top(x, z);
                if (z < 0) {
                    set(x, 0, z, STREET.defaultBlockState());
                    continue;
                }
                for (int y = Math.max(top, 0); y >= -depth; y--) {
                    set(x, y, z, (y > 0 ? Blocks.AIR : FILLER).defaultBlockState());
                }
            }
        }
        AABB box = new AABB(corner.getX(), corner.getY() - depth, corner.getZ(), corner.getX() + MAX + 1.0,
                level.getMaxY(), corner.getZ() + MAX + 1.0);
        level.getEntitiesOfClass(Entity.class, box, entity -> !(entity instanceof Player)).forEach(Entity::discard);
    }

    private void set(int x, int y, int z, BlockState state) {
        BlockPos pos = corner.offset(x, y, z);
        if (level.getBlockState(pos) != state) {
            level.setBlock(pos, state, FLAGS);
        }
    }

    /**
     * Copies the blocks of a box into a structure tag. The tag has no block at the positions of the ground.
     *
     * @param box the box
     */
    public CompoundTag capture(BoundingBox box) {
        StructureTemplate template = new StructureTemplate();
        template.fillFromWorld(level, corner.offset(box.minX(), box.minY(), box.minZ()), new Vec3i(box.getXSpan(),
                box.getYSpan(), box.getZSpan()), false, List.of());
        CompoundTag tag = template.save(new CompoundTag());
        TemplateTags.removeBlocks(tag, (pos, name) -> pos.getY() + box.minY() <= 0 && name.equals(blockName(FILLER)));
        return tag;
    }

    private static String blockName(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block).toString();
    }

    /**
     * Places a structure on the plot. The air of the structure does not make a hole in the ground.
     *
     * @param tag      the structure tag. This method changes it.
     * @param target   the north-west corner of the lowest layer of the structure
     * @param rotation the rotation of the structure
     */
    public void place(CompoundTag tag, BlockPos target, Rotation rotation) {
        TemplateTags.removeBlocks(tag, (pos, name) -> pos.getY() + target.getY() <= 0
                && (name.equals("minecraft:air") || name.equals("minecraft:cave_air")));
        StructureTemplate template = new StructureTemplate();
        template.load(level.registryAccess().lookupOrThrow(Registries.BLOCK), tag);
        StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation)
                .addProcessor(JigsawReplacementProcessor.INSTANCE).setKnownShape(true);
        BlockPos origin = template.getZeroPositionWithTransform(corner.offset(target), settings.getMirror(), rotation);
        template.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS
                | Block.UPDATE_KNOWN_SHAPE);
    }
}
