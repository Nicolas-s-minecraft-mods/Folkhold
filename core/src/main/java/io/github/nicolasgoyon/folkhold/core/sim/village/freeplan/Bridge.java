package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.List;
import java.util.stream.IntStream;

/**
 * A bridge in a village, from the bank of the plaza to the other bank of a river: a straight and flat deck of
 * {@link #WIDTH} cells. The 2 border cells of a row have the rails. A street goes on the other cells.
 *
 * @param cell   the middle cell of the first row
 * @param out    the direction from a row to the next one
 * @param rows   the number of rows, at least one
 * @param height the height of the deck, in the unit of the heights of the site: the height of the first bank,
 *               or of the water when it is higher
 */
public record Bridge(int cell, Facing out, int rows, int height) {
    /** The width of the deck, in cells. */
    public static final int WIDTH = 5;

    /** Checks the number of rows. */
    public Bridge {
        if (rows < 1) {
            throw new IllegalArgumentException("A bridge needs at least one row");
        }
    }

    /** The cells of the deck on a site with a number of cells of a side. */
    public List<Integer> cells(int size) {
        int across = out.dx() * size + out.dz();
        return IntStream.range(0, rows * WIDTH)
                .mapToObj(k -> cell + k / WIDTH * step(size) + (k % WIDTH - WIDTH / 2) * across).toList();
    }

    /** The cell of the first bank in front of the deck. */
    int near(int size) {
        return cell - step(size);
    }

    /** The cell of the other bank in front of the deck. */
    int far(int size) {
        return cell + rows * step(size);
    }

    private int step(int size) {
        return out.dz() * size + out.dx();
    }
}
