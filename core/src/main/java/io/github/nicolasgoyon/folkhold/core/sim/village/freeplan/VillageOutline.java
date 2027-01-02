package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.BitSet;
import java.util.List;

/**
 * The ground of a village that stands: the start of its next wall (see {@link FreePlan#around}).
 *
 * @param size  the number of cells of a side of the site
 * @param cells the cells of the village: the ground in its outer wall, its palisade and the rows of its gates
 * @param plaza the plaza
 * @param gates the gates of its outer wall
 */
public record VillageOutline(int size, BitSet cells, Plaza plaza, List<WallSurface.Gateway> gates) {
    /** Copies the cells and the gates. */
    public VillageOutline {
        cells = (BitSet) cells.clone();
        gates = List.copyOf(gates);
    }

    /** A copy of the cells. */
    @Override
    public BitSet cells() {
        return (BitSet) cells.clone();
    }

    /** True if a cell is in the village. */
    public boolean contains(int cell) {
        return cells.get(cell);
    }

    /**
     * The same village on another site. The new site must have all the cells of the village.
     *
     * @param newSize the number of cells of a side of the new site
     * @param dx      the added X of each cell
     * @param dz      the added Z of each cell
     * @return the village on the new site
     */
    public VillageOutline onto(int newSize, int dx, int dz) {
        BitSet moved = new BitSet(newSize * newSize);
        cells.stream().forEach(cell -> moved.set(move(cell, newSize, dx, dz)));
        return new VillageOutline(newSize, moved, new Plaza(plaza.x() + dx, plaza.z() + dz, plaza.height()),
                gates.stream().map(gate -> new WallSurface.Gateway(move(gate.cell(), newSize, dx, dz), gate.out(),
                        gate.height(), gate.span().stream()
                                .filter(cell -> inside(cell, newSize, dx, dz))
                                .map(cell -> move(cell, newSize, dx, dz)).toList(), gate.bridge())).toList());
    }

    private boolean inside(int cell, int newSize, int dx, int dz) {
        int x = cell % size + dx;
        int z = cell / size + dz;
        return x >= 0 && z >= 0 && x < newSize && z < newSize;
    }

    private int move(int cell, int newSize, int dx, int dz) {
        if (!inside(cell, newSize, dx, dz)) {
            throw new IllegalArgumentException("The new site does not have the cell " + cell);
        }
        return (cell / size + dz) * newSize + cell % size + dx;
    }

    /** The cell after the rows of a gate, out of the village, -1 out of the site. */
    int exit(WallSurface.Gateway gate) {
        int x = gate.cell() % size + 2 * gate.out().dx();
        int z = gate.cell() / size + 2 * gate.out().dz();
        return x < 0 || z < 0 || x >= size || z >= size ? -1 : z * size + x;
    }
}
