package io.github.nicolasgoyon.folkhold.blocks.block;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The geometry of a sign with a frame: the turn of the facing, the scale of the size and the outline shapes. The
 * client model ({@code SignEmblemModel}) and the block shapes use the same matrices.
 *
 * <p>The models of the frames face north. The game turns a model around the middle of the block for the facing. A
 * sign with a size larger than {@link SignSize#SMALL} grows around the fixed point of its form ({@link #pivot}): the
 * foot of the post, the top of the wall plate, the top of the hanging bar, or the bottom of the board on the wall. Thus a large sign stays on its wall and
 * under its beam, and it goes out into the blocks next to it.
 */
public final class SignGeometry {
    /** The outline of each form for a sign that faces north, in pixels: {min x, min y, min z, max x, max y, max z}. */
    private static final Map<SignForm, float[]> OUTLINES = new EnumMap<>(Map.of(
            SignForm.POST, new float[] {0, 0, 6, 18, 24, 10},
            SignForm.WALL, new float[] {6, -4, -5, 10, 16, 16},
            SignForm.HANGING, new float[] {0, -3, 6, 16, 16, 10},
            SignForm.BOARD, new float[] {0, 0, 12, 16, 16, 16}));
    /** The collision box of the post form, in pixels: the post and the arm in the block of the sign. */
    private static final float[] POST_COLLISION = {0, 0, 6, 16, 24, 10};
    /** The top of the arm of the wall form, in pixels: a lantern stands on it. */
    private static final float[] WALL_ARM_TOP = {6, 14, 0, 10, 16, 16};
    private static final Map<SignForm, Map<Direction, Map<SignSize, VoxelShape>>> SHAPES = shapes();
    private static final Map<Direction, VoxelShape> POST_COLLISIONS = postCollisions();
    private static final Map<Direction, VoxelShape> WALL_SUPPORTS = wallSupports();

    private SignGeometry() {
    }

    /**
     * The fixed point of a form, in pixels, for a sign that faces north: the point that stays in place when the sign
     * grows.
     */
    public static Vector3f pivot(SignForm form) {
        return switch (form) {
            case POST -> new Vector3f(0, 0, 8);
            case WALL -> new Vector3f(8, 16, 16);
            case HANGING -> new Vector3f(8, 16, 8);
            case BOARD -> new Vector3f(8, 0, 16);
        };
    }

    /**
     * The matrix that moves a point of a frame model (a model that faces north, in blocks) to its place in the block of
     * the sign: the scale of the size around the {@link #pivot}, then the turn of the facing.
     *
     * @param form   the form of the frame
     * @param facing the facing of the sign
     * @param size   the size of the sign
     * @return a new matrix
     */
    public static Matrix4f frame(SignForm form, Direction facing, SignSize size) {
        Matrix4f matrix = new Matrix4f();
        // The facing turns the sign around the middle of the block, as the "y" rotation of a block state.
        matrix.translate(0.5F, 0.0F, 0.5F);
        matrix.rotateY((float) Math.toRadians(-((facing.toYRot() + 180.0F) % 360.0F)));
        matrix.translate(-0.5F, 0.0F, -0.5F);
        if (size != SignSize.SMALL) {
            Vector3f pivot = pivot(form).div(16.0F);
            matrix.translate(pivot);
            matrix.scale(size.scale());
            matrix.translate(pivot.negate());
        }
        return matrix;
    }

    /** The outline shape of a sign: the frame and the emblem, also out of the block for a large sign. */
    public static VoxelShape shape(SignForm form, Direction facing, SignSize size) {
        return SHAPES.get(form).get(facing).get(size);
    }

    /**
     * The collision shape of a sign. The post form has the box of its post in its own block, 1.5 blocks high, for each
     * size: a mob cannot jump over it, and the blocks next to it stay free. The other forms have no collision box.
     */
    public static VoxelShape collision(SignForm form, Direction facing) {
        return form == SignForm.POST ? POST_COLLISIONS.get(facing) : Shapes.empty();
    }

    /**
     * The support shape of a sign: the shape that holds a block on the sign. The arm of the wall form holds a lantern
     * on its top, for each size: the arm stays at the top of the block. The other forms use their collision shape.
     */
    public static VoxelShape support(SignForm form, Direction facing) {
        return form == SignForm.WALL ? WALL_SUPPORTS.get(facing) : collision(form, facing);
    }

    private static Map<Direction, VoxelShape> wallSupports() {
        Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            shapes.put(facing, box(frame(SignForm.WALL, facing, SignSize.SMALL), WALL_ARM_TOP));
        }
        return shapes;
    }

    private static Map<SignForm, Map<Direction, Map<SignSize, VoxelShape>>> shapes() {
        Map<SignForm, Map<Direction, Map<SignSize, VoxelShape>>> shapes = new EnumMap<>(SignForm.class);
        for (SignForm form : SignForm.values()) {
            Map<Direction, Map<SignSize, VoxelShape>> byFacing = new EnumMap<>(Direction.class);
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                Map<SignSize, VoxelShape> bySize = new EnumMap<>(SignSize.class);
                for (SignSize size : SignSize.values()) {
                    bySize.put(size, box(frame(form, facing, size), OUTLINES.get(form)));
                }
                byFacing.put(facing, bySize);
            }
            shapes.put(form, byFacing);
        }
        return shapes;
    }

    private static Map<Direction, VoxelShape> postCollisions() {
        Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            shapes.put(facing, box(frame(SignForm.POST, facing, SignSize.SMALL), POST_COLLISION));
        }
        return shapes;
    }

    /** The box around the corners of a box in pixels, moved by a matrix in blocks. */
    private static VoxelShape box(Matrix4f matrix, float[] pixels) {
        float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (int corner = 0; corner < 8; corner++) {
            Vector3f point = matrix.transformPosition(new Vector3f(pixels[(corner & 1) == 0 ? 0 : 3] / 16.0F,
                    pixels[(corner & 2) == 0 ? 1 : 4] / 16.0F, pixels[(corner & 4) == 0 ? 2 : 5] / 16.0F));
            float[] values = {point.x, point.y, point.z};
            for (int axis = 0; axis < 3; axis++) {
                min[axis] = Math.min(min[axis], values[axis]);
                max[axis] = Math.max(max[axis], values[axis]);
            }
        }
        return Shapes.box(round(min[0]), round(min[1]), round(min[2]), round(max[0]), round(max[1]), round(max[2]));
    }

    /** A value in blocks, on the grid of 1/64 of a block: the rotation gives small errors. */
    private static double round(float value) {
        return Math.round(value * 64.0F) / 64.0;
    }
}
