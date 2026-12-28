package io.github.nicolasgoyon.folkhold.world.command;

import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlockEntity;
import io.github.nicolasgoyon.folkhold.blocks.block.SignForm;
import io.github.nicolasgoyon.folkhold.blocks.block.SignFrame;
import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.core.sim.economy.Job;
import io.github.nicolasgoyon.folkhold.world.economy.EconomyData;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * The sign row of {@code /folkhold debug signs [frame]}: each sign of the game in one row along the X axis,
 * for the visual checks of the emblems. The row faces north: look at it from the north.
 *
 * <p>Each column has one sign in each form: the post form on the ground, the hanging form under a beam 2 blocks
 * behind, and the wall form on a bar out of a stone brick wall at the back. The hanging and wall signs leave 2 free
 * blocks under them. The board form is on the back of the wall: look at it from the south. An oak sign on the wall
 * gives the name of the sign. A lantern stands between the columns for the night views.
 * The columns: the building signs of each kind, the job sign of each job, and the job signs with another emblem
 * ({@link #EXTRA_EMBLEMS}).
 *
 * <p>The row changes the blocks of its box with no undo: use it in a test world.
 */
public final class DebugSigns {
    /** The job signs with an emblem that is not the emblem of the job: the herbalist cottage of the forager. */
    static final List<String> EXTRA_EMBLEMS = List.of("folkhold_blocks:herbalist");

    /** The distance between two columns, in blocks. */
    private static final int STEP = 2;
    /** The Z of the beam and of the hanging signs under it, in blocks from the origin. */
    private static final int HANGING_Z = 2;
    /** The Z of the wall, in blocks from the origin: the wall signs are in front of it. */
    private static final int WALL_Z = 5;
    /** The Y of the hanging signs and of the wall signs: 2 blocks stay free under them. */
    private static final int SIGN_Y = 2;

    private DebugSigns() {
    }

    /** One column of the row: a building sign kind, or a job with an optional emblem. */
    record Column(String label, @Nullable BuildingSignKind kind, String job, @Nullable Identifier emblem,
            @Nullable Identifier icon) {
    }

    /** The columns of the row: the building signs, then the jobs in the order of their ids, then the extra emblems. */
    static List<Column> columns() {
        List<Column> columns = new ArrayList<>();
        for (BuildingSignKind kind : BuildingSignKind.values()) {
            columns.add(new Column(kind.serializedName(), kind, "", null, null));
        }
        for (Job job : new TreeMap<>(EconomyData.jobs()).values()) {
            Identifier icon = job.recipe().outputs().isEmpty() ? null
                    : Identifier.tryParse(job.recipe().outputs().get(0).item());
            columns.add(new Column(Identifier.parse(job.id()).getPath(), null, job.id(), null, icon));
        }
        for (String emblem : EXTRA_EMBLEMS) {
            Identifier id = Identifier.parse(emblem);
            columns.add(new Column(id.getPath(), null, "forager", id, null));
        }
        return columns;
    }

    /**
     * Places the row with its west end at the origin.
     *
     * @return the box of the row
     */
    static BoundingBox place(ServerLevel level, BlockPos origin, SignFrame frame) {
        List<Column> columns = columns();
        int length = columns.size() * STEP + 1;
        BoundingBox box = new BoundingBox(origin.getX() - 3, origin.getY() - 1, origin.getZ() - 3,
                origin.getX() + length + 3, origin.getY() + SIGN_Y + 3, origin.getZ() + WALL_Z + 4);
        BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())
                .forEach(pos -> level.setBlock(pos, pos.getY() == box.minY() ? Blocks.GRASS_BLOCK.defaultBlockState()
                        : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int y = origin.getY(); y < origin.getY() + SIGN_Y + 2; y++) {
                level.setBlock(new BlockPos(x, y, origin.getZ() + WALL_Z),
                        Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            level.setBlock(new BlockPos(x, origin.getY() + SIGN_Y + 1, origin.getZ() + HANGING_Z),
                    Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X),
                    Block.UPDATE_CLIENTS);
        }
        for (int i = 0; i < columns.size(); i++) {
            Column column = columns.get(i);
            BlockPos base = origin.offset(i * STEP + 1, 0, 0);
            sign(level, base, column, SignForm.POST, frame);
            sign(level, base.offset(0, SIGN_Y, WALL_Z - 1), column, SignForm.WALL, frame);
            sign(level, base.offset(0, SIGN_Y, HANGING_Z), column, SignForm.HANGING, frame);
            sign(level, base.offset(0, 1, WALL_Z + 1), column, SignForm.BOARD, frame, Direction.SOUTH);
            label(level, base.offset(0, 1, WALL_Z - 1), column.label());
            level.setBlock(base.offset(1, 0, 1), Blocks.LANTERN.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        return box;
    }

    private static void sign(ServerLevel level, BlockPos pos, Column column, SignForm form, SignFrame frame) {
        sign(level, pos, column, form, frame, Direction.NORTH);
    }

    private static void sign(ServerLevel level, BlockPos pos, Column column, SignForm form, SignFrame frame,
            Direction facing) {
        Block block = column.kind() != null ? ModBlocks.buildingSign(column.kind()) : ModBlocks.JOB_SIGN.get();
        BlockState state = block.defaultBlockState().setValue(BuildingSignBlock.FACING, facing)
                .setValue(BuildingSignBlock.FORM, form).setValue(BuildingSignBlock.FRAME, frame);
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        if (column.kind() == null && level.getBlockEntity(pos) instanceof JobSignBlockEntity sign) {
            sign.setJob(column.job(), column.icon());
            sign.setEmblem(column.emblem());
        }
    }

    private static void label(ServerLevel level, BlockPos pos, String text) {
        level.setBlock(pos, Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, Direction.NORTH),
                Block.UPDATE_CLIENTS);
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
            SignText front = sign.getFrontText().setMessage(1, Component.literal(text));
            sign.setText(front, true);
        }
    }

    /** The frame of a name, for the command argument. */
    static Optional<SignFrame> frame(String name) {
        for (SignFrame frame : SignFrame.values()) {
            if (frame.getSerializedName().equals(name)) {
                return Optional.of(frame);
            }
        }
        return Optional.empty();
    }
}
