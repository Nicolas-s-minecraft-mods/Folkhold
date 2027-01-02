package io.github.nicolasgoyon.folkhold.world.village;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;

/**
 * The rings of the wall of a village: the first wall and the walls of the ring districts. The walls stand around the
 * heart, one in the other. The region of a position is the number of walls between the heart and the position: 0 in
 * the core, 1 in the band behind the first wall, and so on.
 *
 * <ul>
 *   <li>The region counts the walls on the straight line from the heart to the position. A wall is a run of cells
 *       with a column of the palisade, a tower or a fence gate of a gate of the village.</li>
 *   <li>The line goes in steps of {@value #STEP} blocks. At each step, the 4 cells around the point count. Thus the
 *       line does not go between 2 columns of a diagonal segment.</li>
 *   <li>The wall of a gate is the number of the walls on the line from the heart to the gate, the wall of the gate
 *       included. A gate of the wall {@code n} links the regions {@code n - 1} and {@code n}.</li>
 *   <li>In a village with a free outline, the region is the number of the grounds that do not contain the position (see
 *       {@link VillageGround}). A natural barrier closes a part of these grounds with no column, and 2 walls can have
 *       the same line. A wall between 2 streets of such a village has openings: it makes no region, and its gates have
 *       the wall 0.</li>
 * </ul>
 */
public final class WallRings {
    /** The length of a step of the line from the heart, in blocks. */
    static final double STEP = 0.5;
    /** The 4 cells around a point of the line are at this distance from the point or nearer, on each axis. */
    private static final double REACH = 0.45;

    /** The cells of the walls of a village. */
    @FunctionalInterface
    public interface Walls {
        /**
         * True if a column of the palisade or a tower stands at a horizontal position.
         *
         * @param x the X of the position
         * @param z the Z of the position
         * @return true on a wall
         */
        boolean isWall(int x, int z);
    }

    private final Walls walls;
    private final LongSet gateColumns = new LongOpenHashSet();
    private final BlockPos heart;
    private final List<VillageGround> grounds;

    /**
     * The rings of a village.
     *
     * @param walls the cells of the walls, for example {@link WallZones#isWall}
     * @param gates the fence gates of the gates of the village (see {@link BlockPos#asLong})
     * @param heart the position of the heart
     */
    public WallRings(Walls walls, LongSet gates, BlockPos heart) {
        this(walls, gates, heart, List.of());
    }

    /**
     * The rings of a village with a free outline.
     *
     * @param walls   the cells of the walls, for example {@link WallZones#isWall}
     * @param gates   the fence gates of the gates of the village (see {@link BlockPos#asLong})
     * @param heart   the position of the heart
     * @param grounds the ground in each closed wall, the inner wall first, or no ground for another village
     */
    public WallRings(Walls walls, LongSet gates, BlockPos heart, List<VillageGround> grounds) {
        this.grounds = List.copyOf(grounds);
        this.walls = walls;
        this.heart = heart;
        gates.forEach((long gate) -> gateColumns.add(ChunkPos.pack(BlockPos.getX(gate), BlockPos.getZ(gate))));
    }

    /**
     * The region of a position: the number of walls between the heart and the position. A position on a wall is in
     * the region on the side of the heart.
     *
     * @param pos the position
     * @return the region, 0 in the core
     */
    public int region(BlockPos pos) {
        if (!grounds.isEmpty()) {
            return freeRegion(pos);
        }
        int walls = walls(pos);
        return onWall(pos.getX() + 0.5, pos.getZ() + 0.5) ? walls - 1 : walls;
    }

    /**
     * The wall of a gate: the number of walls from the heart to the gate, the wall of the gate included.
     *
     * @param gate the position of a fence gate of the gate
     * @return the wall, 1 for the first wall, 0 for a gate of a wall with openings
     */
    public int wallOf(BlockPos gate) {
        if (!grounds.isEmpty()) {
            int region = freeRegion(gate);
            return region < grounds.size() && grounds.get(region).isGate(gate.getX(), gate.getZ()) ? region + 1 : 0;
        }
        return walls(gate);
    }

    /** The number of grounds that do not contain a position. */
    private int freeRegion(BlockPos pos) {
        int region = 0;
        while (region < grounds.size() && !grounds.get(region).contains(pos.getX(), pos.getZ())) {
            region++;
        }
        return region;
    }

    /** The number of runs of wall cells on the line from the heart to a position, the run at the position included. */
    private int walls(BlockPos pos) {
        double fromX = heart.getX() + 0.5;
        double fromZ = heart.getZ() + 0.5;
        double dx = pos.getX() + 0.5 - fromX;
        double dz = pos.getZ() + 0.5 - fromZ;
        int steps = Mth.ceil(Math.sqrt(dx * dx + dz * dz) / STEP);
        int runs = 0;
        boolean inWall = false;
        for (int i = 1; i <= steps; i++) {
            boolean wall = onWall(fromX + dx * i / steps, fromZ + dz * i / steps);
            if (wall && !inWall) {
                runs++;
            }
            inWall = wall;
        }
        return runs;
    }

    /** True if one of the 4 cells around a point is a cell of a wall. */
    private boolean onWall(double x, double z) {
        for (double offsetX : new double[] {-REACH, REACH}) {
            for (double offsetZ : new double[] {-REACH, REACH}) {
                int cellX = Mth.floor(x + offsetX);
                int cellZ = Mth.floor(z + offsetZ);
                if (walls.isWall(cellX, cellZ) || gateColumns.contains(ChunkPos.pack(cellX, cellZ))) {
                    return true;
                }
            }
        }
        return false;
    }
}
