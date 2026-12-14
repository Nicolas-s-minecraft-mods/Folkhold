package io.github.nicolasgoyon.folkhold.blocks.block;

import com.mojang.serialization.MapCodec;
import io.github.nicolasgoyon.folkhold.blocks.feature.BlockFeature;
import io.github.nicolasgoyon.folkhold.blocks.feature.HorizontalFeatureBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The sign of a building of the village: a frame with the emblem of the kind (see {@link BuildingSignKind}) under its
 * arm. The frame has a {@link #FORM} and the style of a culture ({@link #FRAME}). The emblem faces the {@link #FACING}
 * direction.
 *
 * <p>The default state is the form {@link SignForm#POST}, the frame {@link SignFrame#ASHMARK} and the size
 * {@link SignSize#SMALL}. A saved sign with no form, no frame and no size gets the default state: it stays a sign on
 * the ground of one block. A sign that a player places gets the size {@link SignSize#STANDARD}.
 *
 * <p>The {@link #SIZE} scales the sign (see {@link SignGeometry}): a large sign goes out into the blocks next to it.
 * The outline shape covers the full sign. The collision box of the post form is its post in its own block, 1.5 blocks
 * high, as a fence. The path finders do not go through it. A mob cannot jump over it. The wall, hanging and board
 * forms have no collision box: a player walks under them. The {@link BlockFeature} of the block
 * can add actions.
 */
public class BuildingSignBlock extends HorizontalFeatureBlock {
    public static final MapCodec<BuildingSignBlock> CODEC = simpleCodec(BuildingSignBlock::new);
    /** The form of the frame. */
    public static final EnumProperty<SignForm> FORM = EnumProperty.create("form", SignForm.class);
    /** The style of the frame. */
    public static final EnumProperty<SignFrame> FRAME = EnumProperty.create("frame", SignFrame.class);

    /** The size of the sign: the scale of the frame and of the emblem. */
    public static final EnumProperty<SignSize> SIZE = EnumProperty.create("size", SignSize.class);

    public BuildingSignBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FORM, SignForm.POST)
                .setValue(FRAME, SignFrame.ASHMARK).setValue(SIZE, SignSize.SMALL));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FORM, FRAME, SIZE);
    }

    /**
     * The form comes from the clicked face. A click on the side of a block gives the wall form: the emblem hangs from
     * an arm out of that block. The same click with the sneak key gives the board form: a flat board on that block.
     * A click on the bottom of a block gives the hanging form. Else the sign gets the post form. The emblem of the
     * post and hanging forms faces the player.
     */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction clicked = context.getClickedFace();
        if (clicked.getAxis().isHorizontal()) {
            boolean board = context.getPlayer() != null && context.getPlayer().isShiftKeyDown();
            return defaultBlockState().setValue(FACING, clicked).setValue(FORM, board ? SignForm.BOARD
                    : SignForm.WALL).setValue(SIZE, SignSize.STANDARD);
        }
        SignForm form = clicked == Direction.DOWN ? SignForm.HANGING : SignForm.POST;
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(FORM, form).setValue(SIZE, SignSize.STANDARD);
    }

    /**
     * The post form is not passable. Its collision box is not a full block, so the vanilla value lets the path go
     * through the post, and a mob jumps against it again and again. The other forms have no collision box.
     */
    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return state.getValue(FORM) != SignForm.POST;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SignGeometry.shape(state.getValue(FORM), state.getValue(FACING), state.getValue(SIZE));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos,
            CollisionContext context) {
        return SignGeometry.collision(state.getValue(FORM), state.getValue(FACING));
    }

    /**
     * The arm of the wall form holds a lantern on its top (see {@link SignGeometry#support}): the street blades of the
     * village buildings have a lantern on the arm. The arm has no collision box.
     */
    @Override
    protected VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return SignGeometry.support(state.getValue(FORM), state.getValue(FACING));
    }

    /** The light level of a sign: the lantern of a large sign gives light (see {@link SignSize#light()}). */
    public static int lightLevel(BlockState state) {
        return state.hasProperty(SIZE) ? state.getValue(SIZE).light() : 0;
    }
}
