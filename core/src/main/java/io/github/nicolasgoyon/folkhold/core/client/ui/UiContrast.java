package io.github.nicolasgoyon.folkhold.core.client.ui;

/**
 * The contrast ratio of two colors, as WCAG defines it: from 1 (the same color) to 21 (black and white). A text needs
 * {@link #TEXT} or more, and the edge of a control needs {@link #CONTROL} or more.
 *
 * <p>This class has no dependency on the client: the server also uses it for the texts that it sends.
 */
public final class UiContrast {
    /** The smallest contrast of a text. */
    public static final double TEXT = 4.5;
    /** The smallest contrast of the edge of a control, and of a text that is not available. */
    public static final double CONTROL = 3.0;
    /** The part of white that each step of {@link #readable} adds. */
    private static final double STEP = 0.05;

    private UiContrast() {
    }

    /**
     * The contrast ratio of two opaque colors.
     *
     * @param first  an RGB color
     * @param second an RGB color
     * @return the ratio, from 1 to 21
     */
    public static double ratio(int first, int second) {
        double a = luminance(first);
        double b = luminance(second);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    /**
     * The color that the player sees when a color with an alpha is above an opaque background.
     *
     * @param argb       the color with its alpha
     * @param background the RGB color of the background
     * @return the RGB color
     */
    public static int over(int argb, int background) {
        double alpha = (argb >>> 24) / 255.0;
        return mix(background, argb, alpha);
    }

    /**
     * Makes a color lighter until a text of this color is readable on a dark background. The hue stays.
     *
     * @param rgb        the RGB color
     * @param background the RGB color of the dark background
     * @return the RGB color, with no change when it is readable
     */
    public static int readable(int rgb, int background) {
        int color = rgb & 0xFFFFFF;
        for (double white = STEP; white < 1.0 && ratio(color, background) < TEXT; white += STEP) {
            color = mix(rgb, 0xFFFFFF, white);
        }
        return color;
    }

    private static int mix(int from, int to, double part) {
        int mixed = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int a = (from >> shift) & 0xFF;
            int b = (to >> shift) & 0xFF;
            mixed |= (int) Math.round(a + (b - a) * part) << shift;
        }
        return mixed;
    }

    private static double luminance(int rgb) {
        return 0.2126 * linear(rgb >> 16) + 0.7152 * linear(rgb >> 8) + 0.0722 * linear(rgb);
    }

    private static double linear(int channel) {
        double value = (channel & 0xFF) / 255.0;
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }
}
