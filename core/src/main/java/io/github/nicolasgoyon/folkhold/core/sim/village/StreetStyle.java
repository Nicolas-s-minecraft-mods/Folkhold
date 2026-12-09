package io.github.nicolasgoyon.folkhold.core.sim.village;

import java.util.ArrayList;
import java.util.List;

/**
 * The dimensions of the planned street pieces and of the homes of a style, for {@link VillagePlan}.
 *
 * <p>Each street piece is {@link #WIDTH} blocks wide (x = 0 to 4) and goes along z. The plots are on the 2 edges of a
 * piece: x = 0 faces west, x = 4 faces east. A home is centered on its plot along the street, and it is outside the
 * box of the piece. The structure script ({@code tools/structures/village.py}) writes the pieces with these values.
 *
 * <p>Each plot holds {@link #home()}. Only the wide homes of {@link #wide()} take a wide plot: a home that is larger
 * than {@link #home()} goes only on a plot that the plan marks for it. For example, the 13 x 13 Sunreach courtyard
 * houses (the cottage, the barracks, the storehouse) and the Valeholm side long houses ({@code house_cottage_side}
 * and {@code house_storehouse_side}) never go on a plot that is not wide.
 *
 * <p>The plot classes ({@link #CLASSES}) are wide homes for the large buildings of the catalogue: a church, an inn, a
 * market hall, a manor. {@link #withClasses()} adds them to the wide homes of a style, with the count 0. Thus a plan
 * marks a plot of a class only for a building of the level that needs it (see {@link PlotUses#withWide}).
 *
 * @param name          the name of the style
 * @param segment       the length of the piece {@code street_next}
 * @param segmentPlots  the z of the plots of the piece {@code street_next}, on each side
 * @param crossArm      the length of an arm of the piece {@code street_cross}: the crossing is at z = arm to arm + 4
 * @param crossPlots    the z of the plots of the piece {@code street_cross}, on each side
 * @param side          the length of the piece {@code street_side} (no plot)
 * @param home          the home that fits each plot: the box around the homes and the house-workshops of the style
 * @param wide          the wide homes: each one needs a plot that the plan marks for it. The counts are start values:
 *                      the tuning of the village sizes (#788) sets them
 * @param endOverflow   the number of blocks that a wide home can go past the end of its piece when a piece with plots
 *                      comes after it
 * @param shortSegment  the length of the short segment {@code street_short} for small ground, or 0 for a style with
 *                      no short segment. The plan of the core puts it where the segment does not fit
 * @param shortPlots    the z of the plots of the short segment, on each side
 */
public record StreetStyle(String name, int segment, List<Integer> segmentPlots, int crossArm, List<Integer> crossPlots,
        int side, Home home, List<Home> wide, int endOverflow, int shortSegment, List<Integer> shortPlots) {
    /** The width of a street piece, in blocks. */
    public static final int WIDTH = 5;
    /** The length of the piece {@code street_end}: the end of a street, with no plot. */
    public static final int END = 5;

    /** The pieces of all the cultures. */
    public static final StreetStyle BASE = new StreetStyle("base", 13, List.of(8), 11, List.of(6, 20), 11,
            new Home("house", 9, 9, 0), List.of(new Home("market", 15, 9, 1)), Integer.MAX_VALUE);
    /** The pieces of the maritime villages: the dimensions of the pieces of all the cultures. */
    public static final StreetStyle MARITIME = new StreetStyle("maritime", 13, List.of(8), 11, List.of(6, 20), 11,
            new Home("house", 9, 9, 0), List.of(new Home("market", 15, 9, 1)), Integer.MAX_VALUE);
    /** The Sunreach pieces: the house-workshops are 9 x 13, the courtyard houses 13 x 13. */
    public static final StreetStyle SUNREACH = new StreetStyle("sunreach", 13, List.of(8), 15, List.of(8, 26), 15,
            new Home("house", 9, 13, 0),
            List.of(new Home("market", 15, 9, 1), new Home("courtyard_house", 13, 13, 3)), Integer.MAX_VALUE);
    /**
     * The Valeholm pieces: the long houses are 9 x 17 (the market of 9 x 15 fits), the side long houses 17 x 10. A side
     * long house on the last plot of a segment goes 4 blocks past the end of the segment: only a street end can come
     * after it. The short segment of 13 blocks has 1 plot on each side, for small ground.
     */
    public static final StreetStyle VALEHOLM = new StreetStyle("valeholm", 21, List.of(6, 16), 19, List.of(10, 32),
            19, new Home("long_house", 9, 17, 0), List.of(new Home("side_long_house", 17, 10, 2)), 0, 13, List.of(8));

    /**
     * The name of the wide home of the plaza plot: the plot of one building of the level next to the plaza, for example
     * the church (see {@link Place#PLAZA} and {@link #withPlaza(Home)}).
     */
    public static final String PLAZA = "plaza";

    /** The plot class M: a townhouse. */
    public static final Home PLOT_M = new Home("plot_m", 9, 13, 0);
    /** The plot class M deep: a farmhouse with its byre, at the edge of the plan. */
    public static final Home PLOT_M_DEEP = new Home("plot_m_deep", 9, 17, 0, Place.EDGE);
    /** The plot class L: an inn, a market hall, a manor hall. Near the middle of the plan. */
    public static final Home PLOT_L = new Home("plot_l", 13, 17, 0, Place.CENTER);
    /** The plot class L deep: a church with a tower. Near the middle of the plan. */
    public static final Home PLOT_L_DEEP = new Home("plot_l_deep", 13, 21, 0, Place.CENTER);
    /**
     * The plot class L deep at the edge: a large building that belongs at the edge of the plan, for example the large
     * stables with a paddock.
     */
    public static final Home PLOT_L_DEEP_EDGE = new Home("plot_l_deep_edge", 13, 21, 0, Place.EDGE);
    /** The plot class XL: a manor with a tower, a villa. Near the middle of the plan. */
    public static final Home PLOT_XL = new Home("plot_xl", 17, 21, 0, Place.CENTER);
    /**
     * The plot classes, from the smallest to the largest (see {@link #withClasses()}). A building of a row with no plot
     * class takes the first class that it fits: {@link #PLOT_L_DEEP} comes before {@link #PLOT_L_DEEP_EDGE}.
     */
    public static final List<Home> CLASSES = List.of(PLOT_M, PLOT_M_DEEP, PLOT_L, PLOT_L_DEEP, PLOT_L_DEEP_EDGE,
            PLOT_XL);

    /** The styles of the village structure. */
    public static final List<StreetStyle> ALL = List.of(BASE, MARITIME, SUNREACH, VALEHOLM);

    /** A style with no short segment. */
    public StreetStyle(String name, int segment, List<Integer> segmentPlots, int crossArm, List<Integer> crossPlots,
            int side, Home home, List<Home> wide, int endOverflow) {
        this(name, segment, segmentPlots, crossArm, crossPlots, side, home, wide, endOverflow, 0, List.of());
    }

    public StreetStyle {
        shortPlots = List.copyOf(shortPlots);
        segmentPlots = List.copyOf(segmentPlots);
        crossPlots = List.copyOf(crossPlots);
        wide = List.copyOf(wide);
    }

    /** True if the style has a short segment for small ground. */
    public boolean hasShort() {
        return shortSegment > 0;
    }

    /** This style with no short segment: the style of a world of an earlier plan version. */
    public StreetStyle withoutShort() {
        return new StreetStyle(name, segment, segmentPlots, crossArm, crossPlots, side, home, wide, endOverflow);
    }

    /**
     * The plot classes of a plan version: all the classes from {@link PlanVersion#POST_CLASSES}, the classes with no
     * {@link #PLOT_L_DEEP_EDGE} from {@link PlanVersion#PLOT_CLASSES}, else no class.
     *
     * @param version the plan version of the world
     * @return the plot classes, from the smallest to the largest
     */
    public static List<Home> classes(int version) {
        if (PlanVersion.atLeast(version, PlanVersion.POST_CLASSES)) {
            return CLASSES;
        }
        return PlanVersion.atLeast(version, PlanVersion.PLOT_CLASSES)
                ? CLASSES.stream().filter(plot -> plot != PLOT_L_DEEP_EDGE).toList() : List.of();
    }

    /**
     * This style with the plot classes (see {@link #CLASSES}) after its wide homes, with the count 0. A class that fits
     * the home of the style is not a wide home: the style does not get it.
     *
     * @return the style with the plot classes
     */
    public StreetStyle withClasses() {
        return withClasses(CLASSES);
    }

    /**
     * This style with some plot classes after its wide homes, with the count 0 (see {@link #withClasses()}).
     *
     * @param classes the plot classes, for example {@link #classes(int)}
     * @return the style with the plot classes
     */
    public StreetStyle withClasses(List<Home> classes) {
        List<Home> all = new ArrayList<>(wide);
        for (Home plot : classes) {
            boolean larger = plot.frontage() > home.frontage() || plot.depth() > home.depth();
            if (larger && all.stream().noneMatch(other -> other.name().equals(plot.name()))) {
                all.add(plot);
            }
        }
        return new StreetStyle(name, segment, segmentPlots, crossArm, crossPlots, side, home, all, endOverflow,
                shortSegment, shortPlots);
    }

    /**
     * This style with the plaza plot after its wide homes, with the count 0: a wide home {@link #PLAZA} with the size of
     * a home of the style and the place {@link Place#PLAZA}.
     *
     * @param size the home of the building of the plaza: the home of the style or a wide home
     * @return the style with the plaza plot
     */
    public StreetStyle withPlaza(Home size) {
        List<Home> all = new ArrayList<>(wide);
        all.add(new Home(PLAZA, size.frontage(), size.depth(), 0, Place.PLAZA));
        return new StreetStyle(name, segment, segmentPlots, crossArm, crossPlots, side, home, all, endOverflow,
                shortSegment, shortPlots);
    }

    /** The length of the piece {@code street_cross}: 2 arms and the crossing. */
    public int cross() {
        return 2 * crossArm + WIDTH;
    }

    /**
     * The place of the plots of a wide home in the plan (see {@link VillagePlan}).
     */
    public enum Place {
        /**
         * The plan marks this plot first, on a good plot of the first piece of an axis street: the plot is next to the
         * plaza. The plot can take the place of home plots of other pieces. When no such plot fits, the plot is a
         * {@link #CENTER} plot. Thus the church stands at the plaza.
         */
        PLAZA,
        /**
         * The plan marks these plots before the other wide homes, the largest home first, on the good plots nearest
         * to the middle. Thus a church stands near the plaza.
         */
        CENTER,
        /** The plan marks these plots after the {@link #CENTER} homes, on the good plots nearest to the middle. */
        NEAR,
        /** The plan marks these plots last, on the good plots farthest from the middle: at the edge of the plan. */
        EDGE
    }

    /**
     * A home of the style.
     *
     * @param name     the name of the home
     * @param frontage the width along the street, in blocks
     * @param depth    the depth from the street, in blocks
     * @param count    for a wide home: the number of plots that the plan marks for it
     * @param place    for a wide home: the place of its plots in the plan
     */
    public record Home(String name, int frontage, int depth, int count, Place place) {
        /** A home with the place {@link Place#NEAR}. */
        public Home(String name, int frontage, int depth, int count) {
            this(name, frontage, depth, count, Place.NEAR);
        }

        /** This home with another count. */
        public Home withCount(int count) {
            return new Home(name, frontage, depth, count, place);
        }
    }
}
