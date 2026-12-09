package io.github.nicolasgoyon.folkhold.world.command;

import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignBlock;
import io.github.nicolasgoyon.folkhold.blocks.block.BuildingSignKind;
import io.github.nicolasgoyon.folkhold.blocks.block.JobSignBlockEntity;
import io.github.nicolasgoyon.folkhold.blocks.block.SignForm;
import io.github.nicolasgoyon.folkhold.blocks.block.SignFrame;
import io.github.nicolasgoyon.folkhold.blocks.block.SignSize;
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
import net.minecraft.resources.ResourceLocation;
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
 * The sign row of {@code /folkhold debug signs [frame] [size]}: each sign of the game in one row along the X axis,
 * for the visual checks of the emblems. The row faces north: look at it from the north.
 *
 * <p>Each column has one sign in each form: the post form on the ground, the hanging form under a beam 2 blocks
 * behind, and the wall form on an arm out of a stone brick wall at the back. The columns, the beam and the wall are
 * far enough apart for the size of the signs ({@link Layout}). The hanging and wall signs leave 2 free blocks under
 * them. The board form is on the back of the wall: look at it from the south. An oak sign on the wall gives the
 * name of the sign. A lantern stands between the columns for the night views.
 * The columns: the building signs of each kind, the job sign of each job, and the job signs with another emblem
 * ({@link #EXTRA_EMBLEMS}).
 *
 * <p>The row changes the blocks of its box with no undo: use it in a test world.
 */
public final class DebugSigns {
    /** The job signs with an emblem that is not the emblem of the job: the herbalist cottage of the forager. */
    static final List<String> EXTRA_EMBLEMS = List.of("folkhold_blocks:herbalist");

    /**
     * The places of the signs of one size, in blocks from the origin.
     *
     * @param step     the distance between two columns
     * @param hangingZ the Z of the hanging signs: the beam is above them
     * @param hangingY the Y of the hanging signs
     * @param wallZ    the Z of the wall: the wall signs are in front of it
     * @param wallY    the Y of the wall signs: the wall is 2 blocks higher
     */
    record Layout(int step, int hangingZ, int hangingY, int wallZ, int wallY) {
        static Layout of(SignSize size) {
            return switch (size) {
                case SMALL -> new Layout(2, 2, 3, 5, 3);
                case STANDARD -> new Layout(3, 2, 3, 7, 4);
                case LARGE -> new Layout(4, 3, 4, 10, 5);
            };
        }

        int height() {
            return wallY + 3;
        }
    }

    private DebugSigns() {
    }

    /** One column of the row: a building sign kind, or a job with an optional emblem. */
    record Column(String label, @Nullable BuildingSignKind kind, String job, @Nullable ResourceLocation emblem,
            @Nullable ResourceLocation icon) {
    }

    /** The columns of the row: the building signs, then the jobs in the order of their ids, then the extra emblems. */
    static List<Column> columns() {
        List<Column> columns = new ArrayList<>();
        for (BuildingSignKind kind : BuildingSignKind.values()) {
            columns.add(new Column(kind.serializedName(), kind, "", null, null));
        }
        for (Job job : new TreeMap<>(EconomyData.jobs()).values()) {
            ResourceLocation icon = job.recipe().outputs().isEmpty() ? null
                    : ResourceLocation.tryParse(job.recipe().outputs().get(0).item());
            columns.add(new Column(ResourceLocation.parse(job.id()).getPath(), null, job.id(), null, icon));
        }
        for (String emblem : EXTRA_EMBLEMS) {
            ResourceLocation id = ResourceLocation.parse(emblem);
            columns.add(new Column(id.getPath(), null, "forager", id, null));
        }
        return columns;
    }

    /**
     * Places the row with its west end at the origin.
     *
     * @return the box of the row
     */
    static BoundingBox place(ServerLevel level, BlockPos origin, SignFrame frame, SignSize size) {
        List<Column> columns = columns();
        Layout layout = Layout.of(size);
        int length = columns.size() * layout.step() + 1;
        BoundingBox box = new BoundingBox(origin.getX() - 3, origin.getY() - 1, origin.getZ() - 3,
                origin.getX() + length + 3, origin.getY() + layout.height(), origin.getZ() + layout.wallZ() + 4);
        BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())
                .forEach(pos -> level.setBlock(pos, pos.getY() == box.minY() ? Blocks.GRASS_BLOCK.defaultBlockState()
                        : Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int y = origin.getY(); y < origin.getY() + layout.wallY() + 2; y++) {
                level.setBlock(new BlockPos(x, y, origin.getZ() + layout.wallZ()),
                        Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            level.setBlock(new BlockPos(x, origin.getY() + layout.hangingY() + 1, origin.getZ() + layout.hangingZ()),
                    Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X),
                    Block.UPDATE_CLIENTS);
        }
        for (int i = 0; i < columns.size(); i++) {
            Column column = columns.get(i);
            BlockPos base = origin.offset(i * layout.step() + 1, 0, 0);
            sign(level, base, column, SignForm.POST, frame, size);
            sign(level, base.offset(0, layout.wallY(), layout.wallZ() - 1), column, SignForm.WALL, frame, size);
            sign(level, base.offset(0, layout.hangingY(), layout.hangingZ()), column, SignForm.HANGING, frame, size);
            sign(level, base.offset(0, 1, layout.wallZ() + 1), column, SignForm.BOARD, frame, size, Direction.SOUTH);
            label(level, base.offset(0, 1, layout.wallZ() - 1), column.label());
            level.setBlock(base.offset(1, 0, 1), Blocks.LANTERN.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        return box;
    }

    private static void sign(ServerLevel level, BlockPos pos, Column column, SignForm form, SignFrame frame,
            SignSize size) {
        sign(level, pos, column, form, frame, size, Direction.NORTH);
    }

    private static void sign(ServerLevel level, BlockPos pos, Column column, SignForm form, SignFrame frame,
            SignSize size, Direction facing) {
        Block block = column.kind() != null ? ModBlocks.buildingSign(column.kind()) : ModBlocks.JOB_SIGN.get();
        BlockState state = block.defaultBlockState().setValue(BuildingSignBlock.FACING, facing)
                .setValue(BuildingSignBlock.FORM, form).setValue(BuildingSignBlock.FRAME, frame)
                .setValue(BuildingSignBlock.SIZE, size);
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
