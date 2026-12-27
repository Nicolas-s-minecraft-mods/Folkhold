package io.github.nicolasgoyon.folkhold.world.village.ferry;

import io.github.nicolasgoyon.folkhold.core.sim.village.WaterRoute;
import io.github.nicolasgoyon.folkhold.world.level.ReadyChunks;
import io.github.nicolasgoyon.folkhold.world.village.WallGates;
import io.github.nicolasgoyon.folkhold.world.village.structure.Decks;
import io.github.nicolasgoyon.folkhold.world.village.structure.MooredBoats;
import io.github.nicolasgoyon.folkhold.world.village.structure.PortPiece;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * The end of a pier where the ferry stops.
 *
 * @param deck  the block of the deck at the middle of the last row of the pier
 * @param berth the top block of the water under the middle of the ferry
 * @param out   the direction of the pier, out over the water
 */
public record FerryLanding(BlockPos deck, BlockPos berth, Direction out) {
    /** The distance from the last row of the pier to the middle of the ferry, in blocks. */
    static final int DISTANCE = 2;
    /** The free blocks that a passenger needs over the water. */
    private static final int CLEARANCE = 3;

    /**
     * The landing of a pier or of a port. The pier goes out of the village in the direction of its gate. With no gate
     * at the pier, the direction is the direction from the heart, on the longer axis. The landing of a port is the end
     * of a side jetty: the middle jetty has the ship.
     *
     * @param level the level
     * @param heart the position of the heart of the village
     * @param gates the gates of the village
     * @param pier  the box of the pier or of the port
     * @return the landing, or empty for a box with no deck or with no open water after its end (a bridge)
     */
    public static Optional<FerryLanding> of(ServerLevel level, BlockPos heart, WallGates gates,
            BoundingBox pier) {
        Direction out = gates.outOf(pier).orElseGet(() -> awayFrom(heart, pier.getCenter()));
        boolean alongX = out.getAxis() == Direction.Axis.X;
        int minAcross = alongX ? pier.minZ() : pier.minX();
        int width = alongX ? pier.getZSpan() : pier.getXSpan();
        // The steps of a pier are on the side of the higher X or Z: the middle of its deck is next to the lower side.
        int across = minAcross + (width > 2 * PortPiece.QUAY_HALF ? PortPiece.QUAY_HALF - PortPiece.JETTY_OFFSET : 1);
        int y = pier.maxY() - Decks.HEADROOM;
        BlockPos deck = switch (out) {
            case EAST -> new BlockPos(pier.maxX(), y, across);
            case WEST -> new BlockPos(pier.minX(), y, across);
            case SOUTH -> new BlockPos(across, y, pier.maxZ());
            default -> new BlockPos(across, y, pier.minZ());
        };
        BlockPos middle = deck.relative(out, DISTANCE);
        if (!ReadyChunks.isReady(level, deck) || !ReadyChunks.isReady(level, middle)
                || level.getBlockState(deck).getCollisionShape(level, deck).isEmpty()) {
            return Optional.empty();
        }
        return MooredBoats.waterTop(level, middle.getX(), y, middle.getZ())
                .map(top -> new FerryLanding(deck, middle.atY(top), out))
                .filter(landing -> isFree(level, landing.berth().getX(), landing.berth().getY(),
                        landing.berth().getZ()));
    }

    /** The direction from the heart to a position, on the longer axis. */
    private static Direction awayFrom(BlockPos heart, BlockPos pos) {
        int dx = pos.getX() - heart.getX();
        int dz = pos.getZ() - heart.getZ();
        return Math.abs(dx) >= Math.abs(dz) ? (dx >= 0 ? Direction.EAST : Direction.WEST)
                : (dz >= 0 ? Direction.SOUTH : Direction.NORTH);
    }

    /**
     * True if the ferry floats on a column with no block at its hull: the column and the 8 columns around it have water
     * at the level of the ferry and free blocks above it.
     */
    static boolean isFree(ServerLevel level, int x, int waterY, int z) {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos water = new BlockPos(x + dx, waterY, z + dz);
                if (!ReadyChunks.isReady(level, water) || !level.getBlockState(water).is(Blocks.WATER)
                        || !level.getBlockState(water).getFluidState().isSource()) {
                    return false;
                }
                for (int up = 1; up <= CLEARANCE; up++) {
                    BlockPos above = water.above(up);
                    BlockState state = level.getBlockState(above);
                    if (!state.getFluidState().isEmpty() || !state.getCollisionShape(level, above).isEmpty()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    WaterRoute.Point point() {
        return new WaterRoute.Point(berth.getX(), berth.getZ());
    }
}
