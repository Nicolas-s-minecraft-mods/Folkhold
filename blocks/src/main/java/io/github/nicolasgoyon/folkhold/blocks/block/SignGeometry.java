package io.github.nicolasgoyon.folkhold.blocks.block;

import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The block shapes of a sign, for each form and facing. */
public final class SignGeometry {
    /** The outline of each form: the plaque and its stand or its bar. */
    private static final Map<SignForm, Map<Direction, VoxelShape>> SHAPES = Map.of(
            SignForm.POST, Shapes.rotateHorizontal(Block.box(0, 0, 5, 16, 22, 11)),
            SignForm.WALL, Shapes.rotateHorizontal(Block.box(6, 0, 0, 10, 16, 16)),
            SignForm.HANGING, Shapes.rotateHorizontal(Block.box(0, 0, 6, 16, 16, 10)),
            SignForm.BOARD, Shapes.rotateHorizontal(Block.box(0, 0, 13, 16, 16, 16)));
    /** The collision box of the post form. */
    private static final Map<Direction, VoxelShape> POST_COLLISIONS =
            Shapes.rotateHorizontal(Block.box(0, 0, 6, 16, 24, 10));
    /** The top of the bar of the wall form: a lantern stands on it. */
    private static final Map<Direction, VoxelShape> WALL_SUPPORTS =
            Shapes.rotateHorizontal(Block.box(6, 14, 0, 10, 16, 16));

    private SignGeometry() {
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
}
