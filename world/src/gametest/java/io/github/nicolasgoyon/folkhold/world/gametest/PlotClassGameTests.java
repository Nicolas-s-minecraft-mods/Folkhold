package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.core.sim.village.StreetStyle;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.WallLayout;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillagePathPiece;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the plot classes of the large buildings in the plan of the core (see {@link StreetStyle#CLASSES}
 * and {@link PlanVersion#PLOT_CLASSES}): the church with a tower, the coaching inn and the stone market hall of the
 * catalogue in the towns, the cities and the capitals of the base variant. The large homes: the farmhouse with a byre
 * from the village tier, the townhouses from the town tier and the manors in the cities and the capitals. The large
 * stables: a job post of the rancher on the edge plot L deep from the town tier (see
 * {@link PlanVersion#POST_CLASSES}). The church at the plaza: on the plaza plot from the plan version
 * {@link PlanVersion#PLAZA_PLOT}.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PlotClassGameTests {
    /** The first level of the town tier. */
    private static final int TOWN_LEVEL = 9;
    /** The first level of the city tier. */
    private static final int CITY_LEVEL = 13;
    /** The first level of the capital tier. */
    private static final int CAPITAL_LEVEL = 17;
    /** The start chunk of the village is this number of chunks east of the chunk (0, 0) (see {@link #start}). */
    private static final int DISTANCE = 60;
    /** The start chunk of the placed city is this number of chunks east of the chunk (0, 0). */
    private static final int PLACED_DISTANCE = 600;
    /**
     * The start chunk of the placed town is this number of chunks east of the chunk (0, 0). The placed villages of
     * the same batch do not touch.
     */
    private static final int PLACED_TOWN = 1040;
    /** The start chunk of the placed capital is this number of chunks east of the chunk (0, 0). */
    private static final int PLACED_CAPITAL = 1120;
    /**
     * A start chunk of a capital on flat ground with no plot of 17 x 21 for the manor with a tower in the plan version
     * {@link PlanVersion#PLAZA_PLOT}.
     */
    private static final ChunkPos NO_XL_CAPITAL = new ChunkPos(73416, -781321);
    private static final String CHURCH_TOWER = "/church_tower";
    private static final String INN = "/inn_courtyard";
    private static final String STONE_HALL = "/market_hall_stone";
    private static final String FARMHOUSE = "/farmhouse_byre";
    private static final String MANOR = "/manor_hall";
    private static final String MANOR_TOWER = "/manor_tower";
    private static final String STABLES = "/stables_yard";
    private static final String RANCHER = FolkholdWorld.MOD_ID + ":rancher";
    private static final List<String> TOWNHOUSES = List.of("/townhouse_jettied", "/townhouse_brick");
    /** The first level of the village tier. */
    private static final int VILLAGE_LEVEL = 5;
    /** A level of the hamlet tier: a village with no church. */
    private static final int HAMLET_LEVEL = 3;
    /** The chapels of a village. */
    private static final List<String> CHAPELS = List.of("/chapel_bellcote", "/chapel_wayside");
    /**
     * The largest gap between the box of the church at the plaza and the box of the plaza: the 4 blocks from the edge
     * of the plaza to the first plot of an axis street.
     */
    private static final int PLAZA_FRONT = 4;
    /** The smallest gap between the church and the stone market hall. */
    private static final int PLAZA_GAP = VillagePlan.PLAZA_GAP;

    private PlotClassGameTests() {
    }

    /**
     * A town gets the church with a tower and the coaching inn in its core, inside the first wall, with no problem.
     * Its market hall is not the stone hall. A town of the plan version {@link PlanVersion#PLAN_BUILDINGS} keeps the
     * chapel with a bell gable and the alehouse: an old world keeps its villages.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plot_classes_town")
    public static void townGetsTheChurchWithATowerAndTheInn(GameTestHelper helper) {
        FortifiedVillageStructure.Layout layout = layout(helper, DISTANCE, TOWN_LEVEL);
        assertLargeBuildings(helper, layout, List.of(CHURCH_TOWER, INN, FARMHOUSE, STABLES), "town");
        assertAtPlaza(helper, layout, List.of(CHURCH_TOWER), "town");
        assertStablesPost(helper, layout, "town");
        assertCount(helper, layout, TOWNHOUSES, 1, "town");
        assertCount(helper, layout, List.of(MANOR), 0, "town");
        helper.assertTrue(names(helper.getLevel(), layout.village()).stream().noneMatch(name -> name.endsWith(
                STONE_HALL)), "A town has no stone market hall");

        FortifiedVillageStructure.Layout old = BuildingPlanGameTests.atVersion(PlanVersion.PLAN_BUILDINGS,
                () -> layout(helper, DISTANCE, TOWN_LEVEL));
        List<String> oldNames = names(helper.getLevel(), old.village());
        helper.assertTrue(oldNames.stream().anyMatch(name -> name.endsWith("/chapel_bellcote"))
                && oldNames.stream().anyMatch(name -> name.endsWith("/tavern_alehouse"))
                && oldNames.stream().noneMatch(name -> name.endsWith(CHURCH_TOWER) || name.endsWith(INN)
                        || name.endsWith(FARMHOUSE) || TOWNHOUSES.stream().anyMatch(name::endsWith)),
                "A town of the plan version " + PlanVersion.PLAN_BUILDINGS + " keeps its chapel and its alehouse: "
                        + oldNames);
        helper.assertTrue(old.style().wide().stream().noneMatch(StreetStyle.CLASSES::contains),
                "A town of the plan version " + PlanVersion.PLAN_BUILDINGS + " has no plot class");
        helper.succeed();
    }

    /** A city gets the church with a tower, the coaching inn and the stone market hall in its core. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plot_classes_city")
    public static void cityGetsTheStoneMarketHall(GameTestHelper helper) {
        FortifiedVillageStructure.Layout layout = layout(helper, DISTANCE, CITY_LEVEL);
        assertLargeBuildings(helper, layout, List.of(CHURCH_TOWER, INN, STONE_HALL, MANOR, FARMHOUSE, STABLES), "city");
        assertAtPlaza(helper, layout, List.of(CHURCH_TOWER), "city");
        assertApart(helper, layout, "city");
        assertStablesPost(helper, layout, "city");
        assertCount(helper, layout, TOWNHOUSES, 2, "city");
        helper.succeed();
    }

    /**
     * A capital gets the church with a tower, the coaching inn and the stone market hall in its core. It also gets a
     * manor hall and the manor with a tower on its plot of 17 x 21, next to the other large plots: inside the first
     * wall, and it touches no other piece and no path. A capital of the plan version {@link PlanVersion#POST_CLASSES}
     * keeps its 2 manor halls and has no manor with a tower.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plot_classes_capital")
    public static void capitalGetsTheStoneMarketHall(GameTestHelper helper) {
        FortifiedVillageStructure.Layout layout = layout(helper, DISTANCE, CAPITAL_LEVEL);
        assertLargeBuildings(helper, layout, List.of(CHURCH_TOWER, INN, STONE_HALL, MANOR, MANOR_TOWER, FARMHOUSE,
                STABLES), "capital");
        assertAtPlaza(helper, layout, List.of(CHURCH_TOWER), "capital");
        assertApart(helper, layout, "capital");
        assertStablesPost(helper, layout, "capital");
        assertCount(helper, layout, List.of(MANOR), 1, "capital");
        assertCount(helper, layout, List.of(MANOR_TOWER), 1, "capital");
        assertCount(helper, layout, TOWNHOUSES, 2, "capital");
        FortifiedVillageStructure.Layout old = BuildingPlanGameTests.atVersion(PlanVersion.POST_CLASSES,
                () -> layout(helper, DISTANCE, CAPITAL_LEVEL));
        assertCount(helper, old, List.of(MANOR), 2, "capital of the plan version " + PlanVersion.POST_CLASSES);
        assertCount(helper, old, List.of(MANOR_TOWER), 0, "capital of the plan version " + PlanVersion.POST_CLASSES);
        helper.succeed();
    }

    /**
     * The layout of a capital is a function of its start chunk and its ground: 2 layouts of the same start chunk give
     * the same pieces, also with the layout of another village between them.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plot_classes_capital")
    public static void capitalLayoutIsTheSameForTheSameSite(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> first = pieces(level, layout(helper, DISTANCE, CAPITAL_LEVEL));
        pieces(level, layout(helper, NO_XL_CAPITAL, CITY_LEVEL));
        List<String> second = pieces(level, layout(helper, DISTANCE, CAPITAL_LEVEL));
        helper.assertTrue(first.equals(second), "2 layouts of the same capital give the same pieces: " + first
                + " / " + second);
        helper.succeed();
    }

    /**
     * A capital with no plot of 17 x 21 in its core gets the manor hall of the earlier row in place of the manor with
     * a tower: 2 manor halls. It keeps the church, the coaching inn, the stone market hall, the farmhouse and the large
     * stables.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plot_classes_capital")
    public static void capitalWithNoXlPlotGetsTwoManorHalls(GameTestHelper helper) {
        FortifiedVillageStructure.Layout layout = BuildingPlanGameTests.atVersion(PlanVersion.PLAZA_PLOT,
                () -> layout(helper, NO_XL_CAPITAL, CAPITAL_LEVEL));
        String tier = "capital with no plot of 17 x 21";
        assertLargeBuildings(helper, layout, List.of(CHURCH_TOWER, INN, STONE_HALL, MANOR, FARMHOUSE, STABLES), tier);
        assertCount(helper, layout, List.of(MANOR), 2, tier);
        assertCount(helper, layout, List.of(MANOR_TOWER), 0, tier);
        assertStablesPost(helper, layout, tier);
        helper.succeed();
    }

    /**
     * From the plan version {@link PlanVersion#LARGE_PLOT_ROOM}, the plan adds more pieces to get a wide plot: the
     * capital at the start chunk of {@link #capitalWithNoXlPlotGetsTwoManorHalls} gets the manor with a tower and all
     * its other large buildings.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plot_classes_capital")
    public static void largePlotRoomGivesTheManorTower(GameTestHelper helper) {
        FortifiedVillageStructure.Layout layout = layout(helper, NO_XL_CAPITAL, CAPITAL_LEVEL);
        String tier = "capital of the plan version " + PlanVersion.LARGE_PLOT_ROOM;
        assertLargeBuildings(helper, layout, List.of(CHURCH_TOWER, INN, STONE_HALL, MANOR, MANOR_TOWER, FARMHOUSE,
                STABLES), tier);
        assertCount(helper, layout, List.of(MANOR), 1, tier);
        assertCount(helper, layout, List.of(MANOR_TOWER), 1, tier);
        helper.succeed();
    }

    /**
     * A village gets the farmhouse with a byre at the edge of its plan: as far from the plaza as the middle home or
     * farther. It gets no townhouse and no manor.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plot_classes_village")
    public static void villageGetsTheFarmhouseAtTheEdge(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure.Layout layout = layout(helper, DISTANCE, VILLAGE_LEVEL);
        assertLargeBuildings(helper, layout, List.of(FARMHOUSE), "village");
        assertCount(helper, layout, TOWNHOUSES, 0, "village");
        assertCount(helper, layout, List.of(MANOR), 0, "village");
        assertCount(helper, layout, List.of(STABLES), 0, "village");
        BlockPos center = layout.center();
        List<Double> distances = layout.village().stream().skip(1)
                .filter(piece -> piece.getElement().getProjection() == StructureTemplatePool.Projection.RIGID)
                .map(piece -> distance(center, piece.getBoundingBox())).sorted().toList();
        double farmhouse = layout.village().stream().filter(piece -> name(level, piece).endsWith(FARMHOUSE))
                .map(piece -> distance(center, piece.getBoundingBox())).findFirst().orElseThrow();
        helper.assertTrue(farmhouse >= distances.get(distances.size() / 2), "The farmhouse of the village is at the"
                + " edge: " + farmhouse + " of " + distances);
        assertAtPlaza(helper, layout, CHAPELS, "village");
        helper.succeed();
    }

    /**
     * The plan version {@link PlanVersion#PLAZA_PLOT} changes no village with no church: a hamlet and a Valeholm town
     * get the same pieces as in the version {@link PlanVersion#POST_CLASSES}. A town of the version
     * {@link PlanVersion#POST_CLASSES} keeps its church at the first crossroads, away from the plaza: an old world
     * keeps its villages.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plot_classes_town")
    public static void plazaPlotKeepsTheVillagesWithNoChurch(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> hamlet = pieces(level, layout(helper, DISTANCE, HAMLET_LEVEL));
        List<String> oldHamlet = pieces(level, BuildingPlanGameTests.atVersion(PlanVersion.POST_CLASSES,
                () -> layout(helper, DISTANCE, HAMLET_LEVEL)));
        helper.assertTrue(hamlet.equals(oldHamlet), "A hamlet gets the same pieces in the plan versions "
                + PlanVersion.POST_CLASSES + " and " + PlanVersion.PLAZA_PLOT + ": " + hamlet + " / " + oldHamlet);
        List<String> valeholm = pieces(level, cultureLayout(helper, "valeholm", TOWN_LEVEL));
        List<String> oldValeholm = pieces(level, BuildingPlanGameTests.atVersion(PlanVersion.POST_CLASSES,
                () -> cultureLayout(helper, "valeholm", TOWN_LEVEL)));
        helper.assertTrue(valeholm.equals(oldValeholm), "A Valeholm town gets the same pieces in the plan versions "
                + PlanVersion.POST_CLASSES + " and " + PlanVersion.PLAZA_PLOT + ": " + valeholm + " / "
                + oldValeholm);
        FortifiedVillageStructure.Layout old = BuildingPlanGameTests.atVersion(PlanVersion.POST_CLASSES,
                () -> layout(helper, DISTANCE, TOWN_LEVEL));
        assertLargeBuildings(helper, old, List.of(CHURCH_TOWER), "town of the plan version "
                + PlanVersion.POST_CLASSES);
        helper.assertTrue(old.style().wide().stream().noneMatch(home -> home.name().equals(StreetStyle.PLAZA)),
                "A town of the plan version " + PlanVersion.POST_CLASSES + " has no plaza plot");
        BoundingBox church = box(level, old, CHURCH_TOWER);
        helper.assertTrue(gap(church, old.village().get(0).getBoundingBox()) > PLAZA_GAP, "The church of a town of"
                + " the plan version " + PlanVersion.POST_CLASSES + " stays away from the plaza: " + church);
        helper.succeed();
    }

    /**
     * The plan version {@link PlanVersion#POST_CLASSES} changes no village with no job post on a plot of a class: a
     * village gets the same pieces as in the version {@link PlanVersion#PLOT_CLASSES}. A town of the version
     * {@link PlanVersion#PLOT_CLASSES} has no edge plot L deep and no large stables: an old world keeps its villages.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plot_classes_town")
    public static void postClassesKeepTheVillagesWithNoPostOnAClassPlot(GameTestHelper helper) {
        List<String> latest = pieces(helper.getLevel(), BuildingPlanGameTests.atVersion(PlanVersion.POST_CLASSES,
                () -> layout(helper, DISTANCE, VILLAGE_LEVEL)));
        List<String> previous = pieces(helper.getLevel(), BuildingPlanGameTests.atVersion(PlanVersion.PLOT_CLASSES,
                () -> layout(helper, DISTANCE, VILLAGE_LEVEL)));
        helper.assertTrue(latest.equals(previous), "A village gets the same pieces in the plan versions "
                + PlanVersion.PLOT_CLASSES + " and " + PlanVersion.POST_CLASSES + ": " + latest + " / " + previous);
        FortifiedVillageStructure.Layout old = BuildingPlanGameTests.atVersion(PlanVersion.PLOT_CLASSES,
                () -> layout(helper, DISTANCE, TOWN_LEVEL));
        helper.assertTrue(old.style().wide().stream().noneMatch(StreetStyle.PLOT_L_DEEP_EDGE::equals),
                "A town of the plan version " + PlanVersion.PLOT_CLASSES + " has no edge plot L deep");
        assertCount(helper, old, List.of(STABLES), 0, "town of the plan version " + PlanVersion.PLOT_CLASSES);
        helper.assertTrue(old.problems().isEmpty(), "Problems of the town of the plan version "
                + PlanVersion.PLOT_CLASSES + ": " + old.problems());
        helper.succeed();
    }

    /**
     * A Sunreach town gets the stable court: a job post of the rancher at the edge of the core, inside the first wall,
     * that touches no street and no other piece. A Valeholm town gets no large stables: the row has no building of
     * this style.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plot_classes_town")
    public static void sunreachTownGetsTheStableCourt(GameTestHelper helper) {
        FortifiedVillageStructure.Layout sunreach = cultureLayout(helper, "sunreach", TOWN_LEVEL);
        assertLargeBuildings(helper, sunreach, List.of("/stables_court"), "sunreach town");
        helper.assertTrue(sunreach.posts().contains(RANCHER), "The stables of the sunreach town are a job post of"
                + " the rancher: " + sunreach.posts());
        assertCount(helper, cultureLayout(helper, "valeholm", TOWN_LEVEL), List.of("/stables_hall", STABLES), 0,
                "valeholm town");
        helper.succeed();
    }

    /** The layout of a village of the variant of a culture with no biome, on land, at a start level. */
    private static FortifiedVillageStructure.Layout cultureLayout(GameTestHelper helper, String culture,
            int startLevel) {
        FortifiedVillageStructure structure = structure(helper.getLevel());
        FortifiedVillageStructure.Variant variant = structure.variants().stream()
                .filter(other -> other.culture().equals(Optional.of(culture)))
                .filter(other -> other.biomes().size() == 0).findFirst().orElseThrow();
        return structure.layout(context(helper, DISTANCE), variant, false, startLevel).orElseThrow();
    }

    /**
     * The core of a city placed with its pieces: a walk from the heart gets to the front of each building, the church
     * at the plaza included.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plot_classes_reach")
    public static void cityBuildingsAreReachableFromThePlaza(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure.Layout layout = layout(helper, PLACED_DISTANCE, CITY_LEVEL);
        assertLargeBuildings(helper, layout, List.of(CHURCH_TOWER, INN, STONE_HALL), "city");
        assertAtPlaza(helper, layout, List.of(CHURCH_TOWER), "city");
        VillageStreetGameTests.assertEachBuildingIsReachable(helper, structure(level), start(PLACED_DISTANCE), layout,
                BuildingPlanGameTests.buildings(level, layout.village()).size());
        helper.succeed();
    }

    /**
     * The core of a town placed with its pieces: a walk from the heart gets to the front of each building, the church
     * at the plaza included.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plot_classes_reach")
    public static void townChurchIsReachableFromThePlaza(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure.Layout layout = layout(helper, PLACED_TOWN, TOWN_LEVEL);
        assertAtPlaza(helper, layout, List.of(CHURCH_TOWER), "town");
        VillageStreetGameTests.assertEachBuildingIsReachable(helper, structure(level), start(PLACED_TOWN), layout,
                BuildingPlanGameTests.buildings(level, layout.village()).size());
        helper.succeed();
    }

    /**
     * The core of a capital placed with its pieces: a walk from the heart gets to the front of each building, the
     * church at the plaza included.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plot_classes_reach")
    public static void capitalChurchIsReachableFromThePlaza(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure.Layout layout = layout(helper, PLACED_CAPITAL, CAPITAL_LEVEL);
        assertAtPlaza(helper, layout, List.of(CHURCH_TOWER), "capital");
        VillageStreetGameTests.assertEachBuildingIsReachable(helper, structure(level), start(PLACED_CAPITAL), layout,
                BuildingPlanGameTests.buildings(level, layout.village()).size());
        helper.succeed();
    }

    /**
     * The church of a layout (one of some template names) stands at the plaza: on the plaza plot of the plan, with a
     * gap of {@link #PLAZA_FRONT} blocks at most between its box and the box of the plaza. It is inside the first wall
     * and touches no other piece and no path (see {@link #assertLargeBuildings}).
     */
    private static void assertAtPlaza(GameTestHelper helper, FortifiedVillageStructure.Layout layout,
            List<String> churches, String tier) {
        ServerLevel level = helper.getLevel();
        helper.assertTrue(layout.plan().plots().stream().anyMatch(plot -> plot.wide()
                && plot.homes().get(1).name().equals(StreetStyle.PLAZA)), "The plan of the " + tier
                + " has the plaza plot: " + layout.style().wide());
        List<String> found = names(level, layout.village()).stream()
                .filter(name -> churches.stream().anyMatch(name::endsWith)).toList();
        helper.assertTrue(found.size() == 1, "The core of the " + tier + " has one of " + churches + ": " + found);
        String church = churches.stream().filter(found.get(0)::endsWith).findFirst().orElseThrow();
        assertLargeBuildings(helper, layout, List.of(church), tier);
        BoundingBox box = box(level, layout, church);
        BoundingBox plaza = layout.village().get(0).getBoundingBox();
        helper.assertTrue(gap(box, plaza) <= PLAZA_FRONT, "The " + church + " of the " + tier + " " + box
                + " stands at the plaza " + plaza + ": gap " + gap(box, plaza));
    }

    /**
     * The stone market hall of a city or a capital is not next to the church: they are in different quarters around
     * the middle of the plaza, with a gap of {@link #PLAZA_GAP} blocks or more.
     */
    private static void assertApart(GameTestHelper helper, FortifiedVillageStructure.Layout layout, String tier) {
        ServerLevel level = helper.getLevel();
        BoundingBox church = box(level, layout, CHURCH_TOWER);
        BoundingBox hall = box(level, layout, STONE_HALL);
        BlockPos center = layout.center();
        helper.assertTrue(gap(church, hall) >= PLAZA_GAP && quarter(center, church) != quarter(center, hall),
                "The stone market hall of the " + tier + " " + hall + " is not next to the church " + church);
    }

    /** The quarter of the middle of a box around a position: 0 to 3 (see {@link VillagePlan#quarter}). */
    private static int quarter(BlockPos center, BoundingBox box) {
        return VillagePlan.quarter((box.minX() + box.maxX()) / 2 - center.getX(),
                (box.minZ() + box.maxZ()) / 2 - center.getZ());
    }

    /** The box of the first building of a template name in the core of a layout. */
    private static BoundingBox box(ServerLevel level, FortifiedVillageStructure.Layout layout, String suffix) {
        return layout.village().stream().filter(piece -> name(level, piece).endsWith(suffix)).findFirst()
                .orElseThrow().getBoundingBox();
    }

    /** The number of blocks between 2 boxes on the horizontal plane, or 0 when they touch. */
    private static int gap(BoundingBox box, BoundingBox other) {
        return Math.max(0, Math.max(Math.max(other.minX() - box.maxX(), box.minX() - other.maxX()),
                Math.max(other.minZ() - box.maxZ(), box.minZ() - other.maxZ())) - 1);
    }

    /**
     * Each large building is once in the core of a layout, or more for a manor. Each large building and each townhouse
     * is inside the line of the first wall. Its box touches no other piece of the core and of the first wall, and no
     * path.
     */
    private static void assertLargeBuildings(GameTestHelper helper, FortifiedVillageStructure.Layout layout,
            List<String> large, String tier) {
        ServerLevel level = helper.getLevel();
        helper.assertTrue(layout.problems().isEmpty(), "Problems of the " + tier + ": " + layout.problems());
        for (String suffix : large) {
            long found = layout.village().stream().filter(piece -> name(level, piece).endsWith(suffix)).count();
            helper.assertTrue(found == 1 || (suffix.equals(MANOR) && found > 0), "The core of the " + tier
                    + " has one " + suffix + ": " + names(level, layout.village()));
        }
        List<String> checked = new ArrayList<>(large);
        checked.addAll(TOWNHOUSES);
        for (PoolElementStructurePiece building : layout.village()) {
            String suffix = checked.stream().filter(name(level, building)::endsWith).findFirst().orElse("");
            if (suffix.isEmpty()) {
                continue;
            }
            BoundingBox box = building.getBoundingBox();
            WallLayout.Box flat = new WallLayout.Box(box.minX(), box.minZ(), box.maxX(), box.maxZ());
            helper.assertTrue(layout.firstWall().layout().holds(flat), "The " + suffix + " of the " + tier
                    + " is inside the first wall: " + box);
            List<String> touched = new ArrayList<>();
            for (StructurePiece other : layout.pieces()) {
                if (other == building) {
                    continue;
                }
                Optional<String> column = other instanceof VillagePathPiece path ? onPath(path, box)
                        : other instanceof PoolElementStructurePiece ? onBox(other.getBoundingBox(), box)
                                : Optional.empty();
                column.ifPresent(at -> touched.add(name(level, other) + " " + other.getBoundingBox() + " at " + at));
            }
            helper.assertTrue(touched.isEmpty(), "The " + suffix + " of the " + tier + " " + box
                    + " touches other pieces: " + touched);
        }
    }

    /**
     * The large stables of a layout are a job post of the rancher, at the edge of the core: as far from the plaza as
     * the middle building, or farther.
     */
    private static void assertStablesPost(GameTestHelper helper, FortifiedVillageStructure.Layout layout, String tier) {
        ServerLevel level = helper.getLevel();
        helper.assertTrue(layout.posts().contains(RANCHER), "The stables of the " + tier + " are a job post of the"
                + " rancher: " + layout.posts());
        BlockPos center = layout.center();
        List<Double> distances = layout.village().stream().skip(1)
                .filter(piece -> piece.getElement().getProjection() == StructureTemplatePool.Projection.RIGID)
                .map(piece -> distance(center, piece.getBoundingBox())).sorted().toList();
        double stables = layout.village().stream().filter(piece -> name(level, piece).endsWith(STABLES))
                .map(piece -> distance(center, piece.getBoundingBox())).findFirst().orElseThrow();
        helper.assertTrue(stables >= distances.get(distances.size() / 2), "The stables of the " + tier + " are at"
                + " the edge: " + stables + " of " + distances);
    }

    /** The buildings of the core of a layout with one of some template names: the count must be a number. */
    private static void assertCount(GameTestHelper helper, FortifiedVillageStructure.Layout layout,
            List<String> suffixes, int count, String tier) {
        List<String> found = names(helper.getLevel(), layout.village()).stream()
                .filter(name -> suffixes.stream().anyMatch(name::endsWith)).toList();
        helper.assertTrue(found.size() == count, "The core of the " + tier + " has " + count + " of " + suffixes
                + ": " + found);
    }

    /** The distance on the horizontal plane from a position to the middle of a box. */
    private static double distance(BlockPos center, BoundingBox box) {
        return Math.hypot((box.minX() + box.maxX()) / 2.0 - center.getX(),
                (box.minZ() + box.maxZ()) / 2.0 - center.getZ());
    }

    /** The first column of a box on the path or the edges of a path, or empty. */
    private static Optional<String> onPath(VillagePathPiece path, BoundingBox box) {
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                if (path.levelAt(x, z).isPresent()) {
                    return Optional.of(x + " " + z);
                }
            }
        }
        return Optional.empty();
    }

    /** The first corner of the intersection of 2 boxes on the horizontal plane, or empty. */
    private static Optional<String> onBox(BoundingBox other, BoundingBox box) {
        int x = Math.max(other.minX(), box.minX());
        int z = Math.max(other.minZ(), box.minZ());
        return x <= Math.min(other.maxX(), box.maxX()) && z <= Math.min(other.maxZ(), box.maxZ())
                ? Optional.of(x + " " + z) : Optional.empty();
    }

    /** The template name and the box of each piece of a layout. */
    private static List<String> pieces(ServerLevel level, FortifiedVillageStructure.Layout layout) {
        return layout.pieces().stream().map(piece -> name(level, piece) + " " + piece.getBoundingBox()).toList();
    }

    private static List<String> names(ServerLevel level, List<? extends StructurePiece> pieces) {
        return pieces.stream().map(piece -> name(level, piece)).toList();
    }

    /** The path of the template of a piece, or an empty text. */
    private static String name(ServerLevel level, StructurePiece piece) {
        return piece instanceof PoolElementStructurePiece pool ? VillageReference.templateOf(level, pool.getElement())
                .map(id -> id.getPath()).orElse("") : "";
    }

    private static FortifiedVillageStructure structure(ServerLevel level) {
        return (FortifiedVillageStructure) level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                .getOrThrow(Settlements.VILLAGE_STRUCTURE);
    }

    /**
     * The start chunk of a village of the tests: a number of chunks east of the chunk (0, 0). The GameTest server puts
     * the tests at a random place in each run. The seed of a village comes from the seed of the world and its start
     * chunk. Thus a start chunk that does not depend on the place of the test gives the same village in each run.
     */
    private static ChunkPos start(int distance) {
        return new ChunkPos(distance, 0);
    }

    /** The context of the generation of a village with its start chunk at a distance east of the chunk (0, 0). */
    private static Structure.GenerationContext context(GameTestHelper helper, int distance) {
        return context(helper, start(distance));
    }

    /** The context of the generation of a village at a start chunk. */
    private static Structure.GenerationContext context(GameTestHelper helper, ChunkPos start) {
        ServerLevel level = helper.getLevel();
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        return new Structure.GenerationContext(level.registryAccess(), generator, generator.getBiomeSource(),
                level.getChunkSource().randomState(), level.getStructureManager(), level.getSeed(), start, level,
                biome -> true);
    }

    /** The layout of a village of the base variant on land, at a start level. */
    private static FortifiedVillageStructure.Layout layout(GameTestHelper helper, int distance, int startLevel) {
        return layout(helper, start(distance), startLevel);
    }

    /** The layout of a village of the base variant on land at a start chunk, at a start level. */
    private static FortifiedVillageStructure.Layout layout(GameTestHelper helper, ChunkPos start, int startLevel) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure structure = structure(level);
        Structure.GenerationContext context = context(helper, start);
        FortifiedVillageStructure.Variant land = new FortifiedVillageStructure.Variant(HolderSet.direct(),
                structure.startPool(), structure.wall(), structure.homes(), Optional.empty());
        return structure.layout(context, land, false, startLevel).orElseThrow();
    }
}
