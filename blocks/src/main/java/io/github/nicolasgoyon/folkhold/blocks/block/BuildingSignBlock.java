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
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The sign of a building of the village. The block of a kind with an emblem (see {@link BuildingSignKind}) is a frame
 * with the emblem of the kind under its arm. The frame has a {@link #FORM} and the style of a culture ({@link #FRAME}).
 * The block of a kind with no emblem is a sign stand with a plaque. The emblem faces the {@link #FACING} direction.
 *
 * <p>The default state is the form {@link SignForm#POST} and the frame {@link SignFrame#ASHMARK}. A saved sign with no
 * form and no frame gets the default state: it stays a sign on the ground.
 *
 * <p>The post form is 1.5 blocks high, as a fence. The path finders do not go through it. A mob cannot jump over it.
 * The wall and hanging forms have no collision box: a player walks under them. The {@link BlockFeature} of the block
 * can add actions.
 */
public class BuildingSignBlock extends HorizontalFeatureBlock {
    public static final MapCodec<BuildingSignBlock> CODEC = simpleCodec(BuildingSignBlock::new);
    /** The form of the frame. */
    public static final EnumProperty<SignForm> FORM = EnumProperty.create("form", SignForm.class);
    /** The style of the frame. */
    public static final EnumProperty<SignFrame> FRAME = EnumProperty.create("frame", SignFrame.class);

    private static final VoxelShape POST_NORTH_SOUTH = Block.box(0.0, 0.0, 6.0, 16.0, 24.0, 10.0);
    private static final VoxelShape POST_EAST_WEST = Block.box(6.0, 0.0, 0.0, 10.0, 24.0, 16.0);
    /** The outline of the wall form: the arm and the emblem, across the wall. */
    private static final VoxelShape WALL_NORTH_SOUTH = Block.box(6.0, 0.0, 0.0, 10.0, 16.0, 16.0);
    private static final VoxelShape WALL_EAST_WEST = Block.box(0.0, 0.0, 6.0, 16.0, 16.0, 10.0);
    /** The outline of the hanging form: the bar and the emblem. */
    private static final VoxelShape HANGING_NORTH_SOUTH = Block.box(1.0, 0.0, 6.0, 15.0, 16.0, 10.0);
    private static final VoxelShape HANGING_EAST_WEST = Block.box(6.0, 0.0, 1.0, 10.0, 16.0, 15.0);

    public BuildingSignBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FORM, SignForm.POST)
                .setValue(FRAME, SignFrame.ASHMARK));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FORM, FRAME);
    }

    /**
     * The form comes from the clicked face. A click on the side of a block gives the wall form: the emblem hangs from
     * an arm out of that block. A click on the bottom of a block gives the hanging form. Else the sign gets the post
     * form. The emblem of the post and hanging forms faces the player.
     */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction clicked = context.getClickedFace();
        if (clicked.getAxis().isHorizontal()) {
            return defaultBlockState().setValue(FACING, clicked).setValue(FORM, SignForm.WALL);
        }
        SignForm form = clicked == Direction.DOWN ? SignForm.HANGING : SignForm.POST;
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite())
                .setValue(FORM, form);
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
        boolean northSouth = state.getValue(FACING).getAxis() == Direction.Axis.Z;
        return switch (state.getValue(FORM)) {
            case POST -> northSouth ? POST_NORTH_SOUTH : POST_EAST_WEST;
            case WALL -> northSouth ? WALL_NORTH_SOUTH : WALL_EAST_WEST;
            case HANGING -> northSouth ? HANGING_NORTH_SOUTH : HANGING_EAST_WEST;
        };
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos,
            CollisionContext context) {
        return state.getValue(FORM) == SignForm.POST ? getShape(state, level, pos, context) : Shapes.empty();
    }
}
