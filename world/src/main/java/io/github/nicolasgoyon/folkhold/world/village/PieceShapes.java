package io.github.nicolasgoyon.folkhold.world.village;

import io.github.nicolasgoyon.folkhold.world.construction.GhostPlacement;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * The boxes of the template pieces of a village, with the positions of each box where the template has a block. The
 * ground fill (see {@link GroundTrapFill}) does not change a kept position.
 *
 * <ul>
 *   <li>A position of a template has a block, or no block (a structure void, the terrain stays there). A block of air
 *       is a block.</li>
 *   <li>An open column of a box is a column where the template has no block above its bottom layer. The bottom layer
 *       is the floor or the road of the template, below the feet of a villager. For example, a tower has open columns
 *       next to its stair, and a gate has open columns at its corners and over its road.</li>
 *   <li>An open position is a position of an open column where the template has no block, with no block of the
 *       template directly below it. Each block of the template next to it on the horizontal plane is a wall block:
 *       a full block with no block entity, not a door, a fence gate, a trapdoor or a work block. Thus a block of the
 *       fill at an open position does not stand on the road of a gate, and it does not close a door, a passage, a
 *       stair or the front of a work block.</li>
 *   <li>Each other position of a box is kept. With the shapes of the templates off (the villages of an older plan
 *       version), each position of a box is kept.</li>
 *   <li>The water of a template is a water block or a waterlogged block of the template. Water at a block of air of
 *       a template, with no water of the template next to it, comes from the terrain (see
 *       {@link GroundTrapFill#dryBoxes}).</li>
 * </ul>
 */
public final class PieceShapes {
    /** No block of the template: the terrain stays. */
    static final byte VOID = 0;
    /** A full block of the template with no block entity: a wall, a floor or a roof. */
    static final byte WALL = 1;
    /** A block of air of the template. */
    static final byte AIR = 2;
    /** Another block of the template: a door, a stair, a slab, a work block, a plant, and others. */
    static final byte OTHER = 3;
    /** A block of the template with water: a water block or a waterlogged block. */
    static final byte WET = 4;

    private final List<Shape> shapes;

    private PieceShapes(List<Shape> shapes) {
        this.shapes = List.copyOf(shapes);
    }

    /** The shape of a placed template: its box, the code of each position of the box, and its open columns. */
    private static final class Shape {
        private final BoundingBox box;
        private final byte[] codes;
        private final boolean[] open;

        /**
         * A shape.
         *
         * @param box   the box of the template
         * @param codes the code of each position of the box (see {@link #index}), or null to keep each position
         * @param open  the open columns, as {@code dx + dz * sizeX}, or null to keep each position
         */
        Shape(BoundingBox box, byte[] codes, boolean[] open) {
            this.box = box;
            this.codes = codes;
            this.open = open;
        }

        BoundingBox box() {
            return box;
        }

        boolean knows() {
            return codes != null;
        }

        int index(int x, int y, int z) {
            return (x - box.minX()) + box.getXSpan() * ((z - box.minZ()) + box.getZSpan() * (y - box.minY()));
        }

        void set(int x, int y, int z, byte code) {
            codes[index(x, y, z)] = code;
        }

        void open(int column, boolean value) {
            open[column] = value;
        }

        byte code(int x, int y, int z) {
            return codes == null ? WALL : codes[index(x, y, z)];
        }

        boolean isOpenColumn(int x, int z) {
            return open != null && open[(x - box.minX()) + box.getXSpan() * (z - box.minZ())];
        }
    }

    /**
     * Shapes with each position of each box kept.
     *
     * @param boxes the boxes of the template pieces
     * @return the shapes
     */
    public static PieceShapes boxes(List<BoundingBox> boxes) {
        List<Shape> shapes = new ArrayList<>();
        for (BoundingBox box : boxes) {
            shapes.add(new Shape(box, null, null));
        }
        return new PieceShapes(shapes);
    }

    /**
     * The shapes of the template pieces of a village.
     *
     * @param level     the level
     * @param reference the pieces of the village
     * @param templates true to read the blocks of the templates, false to keep each position of each box
     * @return the shapes
     */
    public static PieceShapes of(ServerLevel level, VillageReference reference, boolean templates) {
        if (!templates) {
            return boxes(VillageClearing.pieceBoxes(level, reference));
        }
        List<Shape> shapes = new ArrayList<>();
        for (VillageReference.Piece piece : reference.pieces()) {
            level.getStructureManager().get(piece.template()).ifPresent(template -> shapes.add(shape(template,
                    GhostPlacement.settings(piece.rotation(), Mirror.NONE), piece.origin())));
        }
        return new PieceShapes(shapes);
    }

    /**
     * The shape of a template at a place.
     *
     * @param template the template
     * @param settings the settings of the placement
     * @param origin   the origin of the placement
     * @return the shapes with this one shape
     */
    public static PieceShapes of(StructureTemplate template, StructurePlaceSettings settings, BlockPos origin) {
        return new PieceShapes(List.of(shape(template, settings, origin)));
    }

    /**
     * The shapes of these shapes and of other shapes.
     *
     * @param other the other shapes
     * @return the shapes of both
     */
    public PieceShapes with(PieceShapes other) {
        List<Shape> all = new ArrayList<>(shapes);
        all.addAll(other.shapes);
        return new PieceShapes(all);
    }

    private static Shape shape(StructureTemplate template, StructurePlaceSettings settings, BlockPos origin) {
        BoundingBox box = template.getBoundingBox(settings, origin);
        byte[] codes = new byte[box.getXSpan() * box.getYSpan() * box.getZSpan()];
        CompoundTag saved = template.save(new CompoundTag());
        ListTag palette = saved.contains("palette") ? saved.getList("palette", Tag.TAG_COMPOUND)
                : saved.getList("palettes", Tag.TAG_LIST).getList(0);
        byte[] kinds = new byte[palette.size()];
        for (int i = 0; i < palette.size(); i++) {
            BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), palette.getCompound(i));
            kinds[i] = kind(state);
        }
        ListTag blocks = saved.getList("blocks", Tag.TAG_COMPOUND);
        Shape shape = new Shape(box, codes, new boolean[box.getXSpan() * box.getZSpan()]);
        boolean[] high = new boolean[box.getXSpan() * box.getZSpan()];
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag block = blocks.getCompound(i);
            int state = block.getInt("state");
            if (state < 0 || state >= kinds.length || kinds[state] == VOID) {
                continue;
            }
            ListTag pos = block.getList("pos", Tag.TAG_INT);
            BlockPos placed = StructureTemplate.calculateRelativePosition(settings,
                    new BlockPos(pos.getInt(0), pos.getInt(1), pos.getInt(2))).offset(origin);
            if (!box.isInside(placed)) {
                continue;
            }
            shape.set(placed.getX(), placed.getY(), placed.getZ(), kinds[state]);
            if (placed.getY() > box.minY()) {
                high[(placed.getX() - box.minX()) + box.getXSpan() * (placed.getZ() - box.minZ())] = true;
            }
        }
        for (int i = 0; i < high.length; i++) {
            shape.open(i, !high[i]);
        }
        return shape;
    }

    private static byte kind(BlockState state) {
        if (state.is(Blocks.STRUCTURE_VOID)) {
            return VOID;
        }
        if (state.isAir()) {
            return AIR;
        }
        if (!state.getFluidState().isEmpty()) {
            return WET;
        }
        boolean full = state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        Block kindOf = state.getBlock();
        if (full && !state.hasBlockEntity() && !(kindOf instanceof DoorBlock) && !(kindOf instanceof FenceGateBlock)
                && !(kindOf instanceof TrapDoorBlock) && PoiTypes.forState(state).isEmpty()) {
            return WALL;
        }
        return OTHER;
    }

    /**
     * The boxes of the template pieces.
     *
     * @return the boxes
     */
    public List<BoundingBox> boxes() {
        return shapes.stream().map(Shape::box).toList();
    }

    /**
     * True if the ground fill keeps a position: the position is in a box, and it is not an open position (see the
     * rules of the class).
     *
     * @param pos the position
     * @return true if the fill does not change the position
     */
    public boolean keeps(BlockPos pos) {
        boolean inBox = false;
        for (Shape shape : shapes) {
            if (!shape.box().isInside(pos)) {
                continue;
            }
            inBox = true;
            if (!shape.isOpenColumn(pos.getX(), pos.getZ())
                    || shape.code(pos.getX(), pos.getY(), pos.getZ()) != VOID) {
                return true;
            }
        }
        return inBox && !isFree(pos);
    }

    /**
     * True if an open position of a box is free for a block of the fill: no block of a template directly below it,
     * and only wall blocks or no block of a template next to it on the horizontal plane.
     */
    private boolean isFree(BlockPos pos) {
        if (code(pos.below()) != VOID) {
            return false;
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            byte code = code(pos.relative(direction));
            if (code != VOID && code != WALL) {
                return false;
            }
        }
        return true;
    }

    /** The code of the block of a template at a position: the first box with a block there, else {@link #VOID}. */
    private byte code(BlockPos pos) {
        for (Shape shape : shapes) {
            if (shape.box().isInside(pos)) {
                byte code = shape.code(pos.getX(), pos.getY(), pos.getZ());
                if (code != VOID) {
                    return code;
                }
            }
        }
        return VOID;
    }

    /**
     * The boxes of the templates with known blocks.
     *
     * @return the boxes, with the blocks of their templates
     */
    List<DryBox> dryBoxes() {
        return shapes.stream().filter(Shape::knows).map(DryBox::new).toList();
    }

    /** The box of a template with known blocks (see {@link #dryBoxes}). */
    static final class DryBox {
        private final Shape shape;

        private DryBox(Shape shape) {
            this.shape = shape;
        }

        /** The box. */
        BoundingBox box() {
            return shape.box();
        }

        /** The code of the block of the template at a position of the box (see {@link PieceShapes#AIR}). */
        byte code(BlockPos pos) {
            return shape.code(pos.getX(), pos.getY(), pos.getZ());
        }

        /** True if water of the template is next to a position of the box (see the rules of the class). */
        boolean nearTemplateWater(BlockPos pos) {
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (shape.box().isInside(next) && code(next) == WET) {
                    return true;
                }
            }
            return false;
        }
    }
}
