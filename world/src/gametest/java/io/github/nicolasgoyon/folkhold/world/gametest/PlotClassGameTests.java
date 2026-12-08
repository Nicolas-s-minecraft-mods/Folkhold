package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.core.sim.village.StreetStyle;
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
 * {@link PlanVersion#POST_CLASSES}).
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
    /** The start chunk of the village is this number of chunks east of the test. */
    private static final int DISTANCE = 60;
    /** The start chunk of the placed city is this number of chunks east of the test. */
    private static final int PLACED_DISTANCE = 600;
    private static final String CHURCH_TOWER = "/church_tower";
    private static final String INN = "/inn_courtyard";
    private static final String STONE_HALL = "/market_hall_stone";
    private static final String FARMHOUSE = "/farmhouse_byre";
    private static final String MANOR = "/manor_hall";
    private static final String STABLES = "/stables_yard";
    private static final String RANCHER = FolkholdWorld.MOD_ID + ":rancher";
    private static final List<String> TOWNHOUSES = List.of("/townhouse_jettied", "/townhouse_brick");
    /** The first level of the village tier. */
    private static final int VILLAGE_LEVEL = 5;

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
        assertStablesPost(helper, layout, "city");
        assertCount(helper, layout, TOWNHOUSES, 2, "city");
        helper.succeed();
    }

    /** A capital gets the church with a tower, the coaching inn and the stone market hall in its core. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plot_classes_capital")
    public static void capitalGetsTheStoneMarketHall(GameTestHelper helper) {
        FortifiedVillageStructure.Layout layout = layout(helper, DISTANCE, CAPITAL_LEVEL);
        assertLargeBuildings(helper, layout, List.of(CHURCH_TOWER, INN, STONE_HALL, MANOR, FARMHOUSE, STABLES),
                "capital");
        assertStablesPost(helper, layout, "capital");
        assertCount(helper, layout, List.of(MANOR), 2, "capital");
        assertCount(helper, layout, TOWNHOUSES, 2, "capital");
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

    /** The core of a city placed with its pieces: a walk from the heart gets to the front of each building. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plot_classes_reach")
    public static void cityBuildingsAreReachableFromThePlaza(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure.Layout layout = layout(helper, PLACED_DISTANCE, CITY_LEVEL);
        assertLargeBuildings(helper, layout, List.of(CHURCH_TOWER, INN, STONE_HALL), "city");
        VillageStreetGameTests.assertEachBuildingIsReachable(helper, structure(level), start(helper,
                PLACED_DISTANCE), layout, BuildingPlanGameTests.buildings(level, layout.village()).size());
        helper.succeed();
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

    private static ChunkPos start(GameTestHelper helper, int distance) {
        BlockPos origin = helper.absolutePos(BlockPos.ZERO);
        return new ChunkPos((origin.getX() >> 4) + distance, origin.getZ() >> 4);
    }

    /** The context of the generation of a village with its start chunk at a distance east of the test. */
    private static Structure.GenerationContext context(GameTestHelper helper, int distance) {
        ServerLevel level = helper.getLevel();
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        return new Structure.GenerationContext(level.registryAccess(), generator, generator.getBiomeSource(),
                level.getChunkSource().randomState(), level.getStructureManager(), level.getSeed(),
                start(helper, distance), level, biome -> true);
    }

    /** The layout of a village of the base variant on land, at a start level. */
    private static FortifiedVillageStructure.Layout layout(GameTestHelper helper, int distance, int startLevel) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure structure = structure(level);
        Structure.GenerationContext context = context(helper, distance);
        FortifiedVillageStructure.Variant land = new FortifiedVillageStructure.Variant(HolderSet.direct(),
                structure.startPool(), structure.wall(), structure.homes(), Optional.empty());
        return structure.layout(context, land, false, startLevel).orElseThrow();
    }
}
