package io.github.nicolasgoyon.folkhold.core.sim.village;

import java.util.OptionalInt;

/**
 * The version of the rules that make the plan of a faction village: its streets, its plots, its buildings and its
 * walls.
 *
 * <ul>
 *   <li>Each world keeps one version from its creation. All the villages of the world use the rules of this version,
 *       for their core and for their ring districts. Thus a ring district that generates later than its core uses the
 *       rules of its core.</li>
 *   <li>A world with no saved version has the version {@link #FIRST}. A new world gets {@link #LATEST}.</li>
 *   <li>A rule of the plan applies only from its version: the rule reads {@link #atLeast}.</li>
 *   <li>The flags of the heart search and of the rings are separate. They keep their own rules.</li>
 * </ul>
 *
 * <p>The versions:
 *
 * <ol>
 *   <li>The rules of a world with no saved version.</li>
 *   <li>{@link #STREET_RAMP}: each street of the core has a ramp profile, with a cut and a fill on each side.</li>
 *   <li>{@link #HOUSE_LEVEL}: each house on a street of the core stands at the level of the profile at its plot.</li>
 *   <li>{@link #ARM_WIDTH}: the path from a gate to the plaza stops at the first row with a building in its width,
 *       not only on its middle. A gate off the axis of its street gives a path off this axis.</li>
 *   <li>{@link #STREET_FILL}: each street of a ring band has a ramp profile, as a street of the core. Each path of a
 *       street or of a gate also fills the open holes on its 2 sides.</li>
 *   <li>{@link #BAND_PATHS}: the plan of a ring band keeps the rows of its real paths across the band free, also off
 *       the axes. The ring street starts at the 2 sides of each path.</li>
 *   <li>{@link #SHORT_SEGMENT}: the core of a Valeholm village puts a short segment where a segment does not fit.</li>
 *   <li>{@link #KEEP_BUILDINGS}: each path of a street or of a gate keeps the blocks of the buildings next to it. It
 *       does not change a block in the box of a building piece.</li>
 *   <li>{@link #LAVA_COVER}: each wall covers the lava at the surface inside it with the ground. The terrain outside
 *       the wall does not change.</li>
 *   <li>{@link #CATALOGUE}: the plots get their buildings from the building files of the catalogue, with a fallback to
 *       the template pools.</li>
 *   <li>{@link #PLAN_BUILDINGS}: the plots also get the buildings of the rows {@code plan} of the building table: for
 *       example a chapel, a church, a tavern, or a market hall in place of the open market square.</li>
 *   <li>{@link #PLOT_CLASSES}: the plan of the core also has the plot classes of the large buildings (see
 *       {@link StreetStyle#CLASSES}): for example the church with a tower, the inn and the stone market hall.</li>
 *   <li>{@link #POST_CLASSES}: a job post of a row {@code plan} can take a plot of a class, and the class
 *       {@link StreetStyle#PLOT_L_DEEP_EDGE} is at the edge of the plan: for example the large stables.</li>
 *   <li>{@link #PLAZA_PLOT}: the building of the plaza (a row {@code plan} with {@code plaza}, the church) takes a plot
 *       on the first piece of an axis street, next to the plaza (see {@link StreetStyle.Place#PLAZA}).</li>
 *   <li>{@link #LARGE_PLOT_ROOM}: the plan adds {@link VillagePlan#LARGE_PLOT_PIECES} pieces at most to get a wide
 *       plot. A large building with no plot of its class gets the next smaller building of its row: for example the
 *       stable barn in place of the large stables.</li>
 *   <li>{@link #HOLE_FILL}: the flat terrain near the wall, and the space under a tower or a gate, fill the open
 *       holes under their ground: for example a cave that the terrain adaptation opens to the sky.</li>
 *   <li>{@link #OPEN_LAVA}: each wall also covers the open lava under an overhang of the terrain inside it: a lava
 *       block with air above it, near the surface.</li>
 *   <li>{@link #HIGH_GROUND}: the terrain next to a building is not level with its roof. The terrain near the
 *       building goes up 1 block at most for each block away from it: for example a slope at the height of the eave
 *       of a low house.</li>
 *   <li>{@link #HOUSE_HOLE_FILL}: the fill of the holes and the cut of the high terrain next to a building start from
 *       the ground of the building after the ramp profile of the streets moves it up or down. Thus no bank of 2
 *       blocks stays between the door of a house that goes down and its street.</li>
 *   <li>{@link #PATH_COLUMNS}: the fill of the holes next to a building or a street does not change the columns of a
 *       path. Thus the fill does not bury the ramp of a path that goes down from a street to a gate.</li>
 *   <li>{@link #GROUND_TRAPS}: the heart of a new village fills the ground traps inside the outer wall.</li>
 *   <li>{@link #WATER_CURRENTS}: the fill also removes the currents and the leaks of water.</li>
 *   <li>{@link #PLAZA_WATER}: the fill first makes the plaza dry.</li>
 *   <li>{@link #COVER_COLUMNS}: the cover of a water cell fills its column.</li>
 *   <li>{@link #GARRISON_KIND}: the plan does not count the beds of a garrison building in the home beds. A garrison
 *       building is a building with the type {@code barracks} in its building file, also a catalogue barracks with
 *       another name. A plan of an earlier version takes a template with a name that ends with {@code barracks} as
 *       the garrison building.</li>
 *   <li>{@link #FULL_BEDS}: the plan gives the home beds of the maximum population of the level, the builders and the
 *       handymen included. A plan of an earlier version gives the maximum population minus the builders and the
 *       handymen.</li>
 *   <li>{@link #SOLID_COVERS}: a block of the fill with no support below it is a block that does not fall: for
 *       example sandstone in place of sand. Thus the covers of a village on sand stay in place.</li>
 *   <li>{@link #GROUND_EXITS}: the check of the fill finds a low place of dry ground with no walk out on dry ground,
 *       for example a bank next to a wide pond. A dry trap next to a template piece gets a stair out at its far
 *       end.</li>
 *   <li>{@link #FISHING_PORTS}: a maritime village gets the buildings of the fishing port of its culture in place of
 *       the maritime pieces of the same use (the fishing hut, the fish market and the storehouse).</li>
 *   <li>{@link #HANGING_GROUND}: before the fill, the heart holds the natural sand and gravel with no support below:
 *       the lowest block of the column becomes a block that does not fall.</li>
 *   <li>{@link #FREE_OUTLINE}: a village gets a free outline that follows its site.</li>
 *   <li>{@link #CULTURE_LANDMARKS}: a village of Valeholm or of Sunreach gets the church, the tavern and the market
 *       hall of its culture. A village of an earlier version gets no church, no tavern and an open market square.</li>
 *   <li>{@link #TOWN_HALLS}: a city and a capital get the town hall of their culture.</li>
 *   <li>{@link #GRAND_TOWN_HALLS}: a capital gets the grand town hall of its culture, of 17 x 21.</li>
 *   <li>{@link #COACHING_INNS}: a city and a capital get the coaching inn of their culture, of 17 x 21.</li>
 *   <li>{@link #NARROW_STOREYS}: in a village whose ground does not hold all its buildings, the homes have more
 *       storeys.</li>
 *   <li>{@link #CLOSED_PALISADE}: the palisade of a free outline has no short space on a steep side.</li>
 *   <li>{@link #CULTURE_CHAPELS}: a village of Valeholm or of Sunreach below the level of a town gets the chapel of its
 *       culture in place of the church.</li>
 *   <li>{@link #WATERMILLS}: a town, a city and a capital next to water get the watermill of their culture.</li>
 *   <li>{@link #GREAT_CHURCHES}: a capital gets the great church of its culture, of 17 x 25.</li>
 *   <li>{@link #CELLARS}: in a village whose ground does not hold all its buildings, the homes that get no more storey
 *       have a cellar with beds.</li>
 *   <li>{@link #WINDMILLS}: a town, a city and a capital get the windmill of their culture, the home of a miller.</li>
 * </ol>
 */
public final class PlanVersion {
    /** The version of a world with no saved version. */
    public static final int FIRST = 1;
    /** The version of the ramp profile of the streets (see {@link StreetRamp}). */
    public static final int STREET_RAMP = 2;
    /** The version of the houses at the level of their street (see {@link StreetRamp}). */
    public static final int HOUSE_LEVEL = 3;
    /** The version of the paths of the gates that stop at a building in their width. */
    public static final int ARM_WIDTH = 4;
    /** The version of the ramp profile of the streets of the bands and of the fill on the sides of the paths. */
    public static final int STREET_FILL = 5;
    /** The version of the band plans that keep the rows of their paths across the band free. */
    public static final int BAND_PATHS = 6;
    /** The version of the short segment of the Valeholm streets on small ground (see {@link StreetStyle}). */
    public static final int SHORT_SEGMENT = 7;
    /** The version of the paths that keep the blocks of the buildings next to them. */
    public static final int KEEP_BUILDINGS = 8;
    /** The version of the walls that cover the lava at the surface inside them. */
    public static final int LAVA_COVER = 9;
    /** The version of the buildings of the plots from the building files of the catalogue. */
    public static final int CATALOGUE = 10;
    /** The version of the buildings of the rows {@code plan} of the building table on the plots. */
    public static final int PLAN_BUILDINGS = 11;
    /** The version of the plot classes of the large buildings in the plan of the core. */
    public static final int PLOT_CLASSES = 12;
    /** The version of the job posts on the plots of a class and of the class at the edge of the plan. */
    public static final int POST_CLASSES = 13;
    /** The version of the plaza plot of the church. */
    public static final int PLAZA_PLOT = 14;
    /**
     * The version of the room for the large plots: the plan adds more pieces to get a wide plot, and a large building
     * with no plot of its class gets a smaller building of its row.
     */
    public static final int LARGE_PLOT_ROOM = 15;
    /** The version of the fill of the open holes in the flat terrain near the wall and under the towers and gates. */
    public static final int HOLE_FILL = 16;
    /** The version of the walls that also cover the open lava under an overhang inside them. */
    public static final int OPEN_LAVA = 17;
    /** The version of the cut of the high terrain next to the buildings. */
    public static final int HIGH_GROUND = 18;
    /** The version of the fill and the cut next to a building from its ground after the move to its street. */
    public static final int HOUSE_HOLE_FILL = 19;
    /** The version of the fill next to a template that keeps the columns of the paths. */
    public static final int PATH_COLUMNS = 20;
    /** The version of the fill of the ground traps of a new village at its first start. */
    public static final int GROUND_TRAPS = 21;
    /** The version of the fill that also removes the flowing water that a villager gets to, and the leaks of water. */
    public static final int WATER_CURRENTS = 22;
    /** The version of the fill that first makes the plaza dry: the water on the plaza and next to it gets a bank. */
    public static final int PLAZA_WATER = 23;
    /**
     * The version of the fill that fills the column of the cover of a water cell: no free block stays between the water
     * and the cover.
     */
    public static final int COVER_COLUMNS = 24;
    /**
     * The version of the count of the home beds of the plan: the beds of a building with the garrison type in its
     * building file are not home beds.
     */
    public static final int GARRISON_KIND = 25;
    /**
     * The version of the home beds of the full maximum population: the plan gives a home bed to each villager, the
     * builders and the handymen included.
     */
    public static final int FULL_BEDS = 26;
    /** The version of the blocks of the fill that do not fall: a block with no support below it does not fall. */
    public static final int SOLID_COVERS = 27;
    /** The version of the dry traps of the fill and of the stairs out of the low places next to a template piece. */
    public static final int GROUND_EXITS = 28;
    /** The version of the fishing port of the culture in a maritime village. */
    public static final int FISHING_PORTS = 29;
    /** The version of the hearts that hold the natural sand and gravel with no support. */
    public static final int HANGING_GROUND = 30;
    /** The version of the villages with a free outline. */
    public static final int FREE_OUTLINE = 31;
    /** The version of the church, the tavern and the market hall of the cultures Valeholm and Sunreach. */
    public static final int CULTURE_LANDMARKS = 32;
    /** The version of the town halls. */
    public static final int TOWN_HALLS = 33;
    /** The version of the grand town halls of the capitals. */
    public static final int GRAND_TOWN_HALLS = 34;
    /** The version of the coaching inns of the cities and of the capitals. */
    public static final int COACHING_INNS = 35;
    /** The version of the homes with more storeys in a village whose ground holds fewer plots than its level needs. */
    public static final int NARROW_STOREYS = 35;
    /** The version of the palisade with no short space at a natural barrier. */
    public static final int CLOSED_PALISADE = 35;
    /** The version of the chapels of the cultures Valeholm and Sunreach. */
    public static final int CULTURE_CHAPELS = 36;
    /** The version of the watermills. */
    public static final int WATERMILLS = 37;
    /** The version of the great churches of the capitals. */
    public static final int GREAT_CHURCHES = 38;
    /** The version of the homes with a cellar in a village whose homes with more storeys do not give all the beds. */
    public static final int CELLARS = 39;
    /** The version of the villages with ground on the 2 banks of a river and a bridge in the village. */
    public static final int TWO_BANKS = 40;
    /** The version of the workshops with the building of their job in place of the plain house of the job. */
    public static final int JOB_BUILDINGS = 41;
    /** The version of the villages that start only with flat and dry ground for their plaza and their buildings. */
    public static final int PLAZA_GROUND = 42;
    /** The version of the maritime villages with a free outline, with streets and homes on stilts. */
    public static final int FREE_COAST = 43;
    /** The version of the villages that start only with the flat ground for the plots of their tier. */
    public static final int TIER_GROUND = 44;
    /** The version of the windmills inside the villages, with the home and the job post of a miller. */
    public static final int WINDMILLS = 45;
    /** The version of a new world: the version of the last rule. */
    public static final int LATEST = WINDMILLS;

    private PlanVersion() {
    }

    /**
     * The version of a world.
     *
     * @param saved   the saved version of the world, or empty if the world has no saved version
     * @param created true if the world is new: it has no chunk and no saved data yet
     * @return the saved version in the range {@link #FIRST} to {@link #LATEST}, else {@link #LATEST} for a new world
     *         and {@link #FIRST} for a world with no saved version
     */
    public static int ofWorld(OptionalInt saved, boolean created) {
        if (saved.isPresent()) {
            return Math.max(FIRST, Math.min(LATEST, saved.getAsInt()));
        }
        return created ? LATEST : FIRST;
    }

    /**
     * True if a version has the rules of a version or of a later version.
     *
     * @param version the version of the world
     * @param rule    the first version of the rule
     * @return true if the rule applies
     */
    public static boolean atLeast(int version, int rule) {
        return version >= rule;
    }
}
