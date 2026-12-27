package io.github.nicolasgoyon.folkhold.world.village;

import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.VillageOutline;

/**
 * The ground of a village with a free outline inside one of its closed walls, in the coordinates of the level. A
 * natural barrier (a cliff, a crevasse or water) can close this ground in place of the palisade.
 *
 * @param minX    the X of the first cell of the outline
 * @param minZ    the Z of the first cell of the outline
 * @param outline the outline
 */
public record VillageGround(int minX, int minZ, VillageOutline outline) {
    /** The front of a gate is this number of blocks from its fence gate: after the row out of the wall. */
    private static final int GATE_FRONT = 2;

    /**
     * True if a column is in the ground. The palisade and the rows of the gates are in the ground.
     *
     * @param x the X of the column
     * @param z the Z of the column
     * @return true in the ground
     */
    public boolean contains(int x, int z) {
        int size = outline.size();
        int cellX = x - minX;
        int cellZ = z - minZ;
        return cellX >= 0 && cellZ >= 0 && cellX < size && cellZ < size && outline.contains(cellZ * size + cellX);
    }

    /**
     * True if the fence gate of a column is a gate of the wall of this ground: its front is out of the ground. A gate
     * of a wall in the ground is not.
     *
     * @param x the X of the fence gate
     * @param z the Z of the fence gate
     * @return true for a gate of the wall
     */
    public boolean isGate(int x, int z) {
        return contains(x, z) && !(contains(x + GATE_FRONT, z) && contains(x - GATE_FRONT, z)
                && contains(x, z + GATE_FRONT) && contains(x, z - GATE_FRONT));
    }
}
