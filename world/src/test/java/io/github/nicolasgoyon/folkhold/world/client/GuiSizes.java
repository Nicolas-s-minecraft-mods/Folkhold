package io.github.nicolasgoyon.folkhold.world.client;

import java.util.ArrayList;
import java.util.List;

/**
 * The GUI sizes of the layout tests: the windows 854 × 480 at the GUI scales 1 to 3, 1280 × 720 at the scale auto and
 * 1920 × 1080 at the scales 1 to 4.
 *
 * <p>The game limits the GUI scale: the GUI must have 320 × 240 pixels or more. At 854 × 480, the scale 3 gives the
 * scale 2. The scale 0 is the scale auto: the largest scale in this limit.
 */
final class GuiSizes {
    /**
     * A GUI size.
     *
     * @param window the window size, for example "854x480"
     * @param scale  the GUI scale that the game uses
     * @param width  the width in GUI pixels
     * @param height the height in GUI pixels
     */
    record Size(String window, int scale, int width, int height) {
        @Override
        public String toString() {
            return window + " scale " + scale + " (" + width + " × " + height + ")";
        }
    }

    /** All the sizes of the tests. */
    static final List<Size> ALL = all();

    private GuiSizes() {
    }

    private static List<Size> all() {
        List<Size> sizes = new ArrayList<>();
        for (int scale = 1; scale <= 3; scale++) {
            sizes.add(of(854, 480, scale));
        }
        sizes.add(of(1280, 720, 0));
        for (int scale = 1; scale <= 4; scale++) {
            sizes.add(of(1920, 1080, scale));
        }
        return sizes;
    }

    /**
     * The GUI size of a window with the rule of the game ({@code Window#calculateScale}).
     *
     * @param width  the width of the window
     * @param height the height of the window
     * @param option the GUI scale option (0 for auto)
     * @return the GUI size
     */
    static Size of(int width, int height, int option) {
        int scale = 1;
        while (scale != option && scale < width && scale < height && width / (scale + 1) >= 320
                && height / (scale + 1) >= 240) {
            scale++;
        }
        return new Size(width + "x" + height, scale, (int) Math.ceil((double) width / scale),
                (int) Math.ceil((double) height / scale));
    }
}
