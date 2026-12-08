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
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the plot classes of the large buildings in the plan of the core (see {@link StreetStyle#CLASSES}
 * and {@link PlanVersion#PLOT_CLASSES}): the church with a tower, the coaching inn and the stone market hall of the
 * catalogue in the towns, the cities and the capitals of the base variant.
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
        assertLargeBuildings(helper, layout, List.of(CHURCH_TOWER, INN), "town");
        helper.assertTrue(names(helper.getLevel(), layout.village()).stream().noneMatch(name -> name.endsWith(
                STONE_HALL)), "A town has no stone market hall");

        FortifiedVillageStructure.Layout old = BuildingPlanGameTests.atVersion(PlanVersion.PLAN_BUILDINGS,
                () -> layout(helper, DISTANCE, TOWN_LEVEL));
        List<String> oldNames = names(helper.getLevel(), old.village());
        helper.assertTrue(oldNames.stream().anyMatch(name -> name.endsWith("/chapel_bellcote"))
                && oldNames.stream().anyMatch(name -> name.endsWith("/tavern_alehouse"))
                && oldNames.stream().noneMatch(name -> name.endsWith(CHURCH_TOWER) || name.endsWith(INN)),
                "A town of the plan version " + PlanVersion.PLAN_BUILDINGS + " keeps its chapel and its alehouse: "
                        + oldNames);
        helper.assertTrue(old.style().wide().stream().noneMatch(StreetStyle.CLASSES::contains),
                "A town of the plan version " + PlanVersion.PLAN_BUILDINGS + " has no plot class");
        helper.succeed();
    }

    /** A city gets the church with a tower, the coaching inn and the stone market hall in its core. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plot_classes_city")
    public static void cityGetsTheStoneMarketHall(GameTestHelper helper) {
        assertLargeBuildings(helper, layout(helper, DISTANCE, CITY_LEVEL), List.of(CHURCH_TOWER, INN, STONE_HALL),
                "city");
        helper.succeed();
    }

    /** A capital gets the church with a tower, the coaching inn and the stone market hall in its core. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plot_classes_capital")
    public static void capitalGetsTheStoneMarketHall(GameTestHelper helper) {
        assertLargeBuildings(helper, layout(helper, DISTANCE, CAPITAL_LEVEL),
                List.of(CHURCH_TOWER, INN, STONE_HALL), "capital");
        helper.succeed();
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
     * Each large building is once in the core of a layout, inside the line of the first wall. Its box touches no
     * other piece of the core and of the first wall, and no path.
     */
    private static void assertLargeBuildings(GameTestHelper helper, FortifiedVillageStructure.Layout layout,
            List<String> large, String tier) {
        ServerLevel level = helper.getLevel();
        helper.assertTrue(layout.problems().isEmpty(), "Problems of the " + tier + ": " + layout.problems());
        List<StructurePiece> pieces = layout.pieces();
        for (String suffix : large) {
            List<PoolElementStructurePiece> found = layout.village().stream()
                    .filter(piece -> name(level, piece).endsWith(suffix)).toList();
            helper.assertTrue(found.size() == 1, "The core of the " + tier + " has one " + suffix + ": "
                    + names(level, layout.village()));
            BoundingBox box = found.get(0).getBoundingBox();
            WallLayout.Box flat = new WallLayout.Box(box.minX(), box.minZ(), box.maxX(), box.maxZ());
            helper.assertTrue(layout.firstWall().layout().holds(flat), "The " + suffix + " of the " + tier
                    + " is inside the first wall: " + box);
            List<String> touched = new ArrayList<>();
            for (StructurePiece other : pieces) {
                if (other == found.get(0)) {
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

    /** The layout of a village of the base variant on land, at a start level. */
    private static FortifiedVillageStructure.Layout layout(GameTestHelper helper, int distance, int startLevel) {
        ServerLevel level = helper.getLevel();
        FortifiedVillageStructure structure = structure(level);
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        Structure.GenerationContext context = new Structure.GenerationContext(level.registryAccess(), generator,
                generator.getBiomeSource(), level.getChunkSource().randomState(), level.getStructureManager(),
                level.getSeed(), start(helper, distance), level, biome -> true);
        FortifiedVillageStructure.Variant land = new FortifiedVillageStructure.Variant(HolderSet.direct(),
                structure.startPool(), structure.wall(), structure.homes(), Optional.empty());
        return structure.layout(context, land, false, startLevel).orElseThrow();
    }
}
