package io.github.nicolasgoyon.folkhold.blocks.block;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The geometry of a sign: the turn of the facing and the block shapes. The client model ({@code SignEmblemModel}) and
 * the block shapes use the same matrix. The models of the frames face north. The game turns a model around the middle
 * of the block for the facing.
 */
public final class SignGeometry {
    /** The outline of each form for a sign that faces north, in pixels: {min x, min y, min z, max x, max y, max z}. */
    private static final Map<SignForm, float[]> OUTLINES = new EnumMap<>(Map.of(
            SignForm.POST, new float[] {0, 0, 5, 16, 22, 11},
            SignForm.WALL, new float[] {6, 0, 0, 10, 16, 16},
            SignForm.HANGING, new float[] {0, 0, 6, 16, 16, 10},
            SignForm.BOARD, new float[] {0, 0, 13, 16, 16, 16}));
    /** The collision box of the post form, in pixels. */
    private static final float[] POST_COLLISION = {0, 0, 6, 16, 24, 10};
    /** The top of the bar of the wall form, in pixels: a lantern stands on it. */
    private static final float[] WALL_BAR_TOP = {6, 14, 0, 10, 16, 16};
    private static final Map<SignForm, Map<Direction, VoxelShape>> SHAPES = shapes();
    private static final Map<Direction, VoxelShape> POST_COLLISIONS = boxes(POST_COLLISION);
    private static final Map<Direction, VoxelShape> WALL_SUPPORTS = boxes(WALL_BAR_TOP);

    private SignGeometry() {
    }

    /**
     * The matrix that moves a point of a frame model (a model that faces north, in blocks) to its place in the block of
     * the sign: the turn of the facing around the middle of the block, as the "y" rotation of a block state.
     *
     * @param facing the facing of the sign
     * @return a new matrix
     */
    public static Matrix4f frame(Direction facing) {
        Matrix4f matrix = new Matrix4f();
        matrix.translate(0.5F, 0.0F, 0.5F);
        matrix.rotateY((float) Math.toRadians(-((facing.toYRot() + 180.0F) % 360.0F)));
        matrix.translate(-0.5F, 0.0F, -0.5F);
        return matrix;
    }

    /** The outline shape of a sign: the plaque and its stand or its bar. */
    public static VoxelShape shape(SignForm form, Direction facing) {
        return SHAPES.get(form).get(facing);
    }

    /**
     * The collision shape of a sign. The post form has a box of 1.5 blocks: a mob cannot jump over it. The other forms
     * have no collision box.
     */
    public static VoxelShape collision(SignForm form, Direction facing) {
        return form == SignForm.POST ? POST_COLLISIONS.get(facing) : Shapes.empty();
    }

    /**
     * The support shape of a sign: the shape that holds a block on the sign. The bar of the wall form holds a lantern
     * on its top. The other forms use their collision shape.
     */
    public static VoxelShape support(SignForm form, Direction facing) {
        return form == SignForm.WALL ? WALL_SUPPORTS.get(facing) : collision(form, facing);
    }

    private static Map<SignForm, Map<Direction, VoxelShape>> shapes() {
        Map<SignForm, Map<Direction, VoxelShape>> shapes = new EnumMap<>(SignForm.class);
        for (SignForm form : SignForm.values()) {
            shapes.put(form, boxes(OUTLINES.get(form)));
        }
        return shapes;
    }

    /** The shape of a box in pixels for each facing. The box is for a sign that faces north. */
    private static Map<Direction, VoxelShape> boxes(float[] pixels) {
        Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            Matrix4f matrix = frame(facing);
            Vector3f from = matrix.transformPosition(new Vector3f(pixels[0], pixels[1], pixels[2]).div(16.0F));
            Vector3f to = matrix.transformPosition(new Vector3f(pixels[3], pixels[4], pixels[5]).div(16.0F));
            shapes.put(facing, Shapes.box(round(Math.min(from.x, to.x)), round(from.y), round(Math.min(from.z, to.z)),
                    round(Math.max(from.x, to.x)), round(to.y), round(Math.max(from.z, to.z))));
        }
        return shapes;
    }

    /** A value in blocks, on the grid of 1/64 of a block: the rotation gives small errors. */
    private static double round(float value) {
        return Math.round(value * 64.0F) / 64.0;
    }
}
