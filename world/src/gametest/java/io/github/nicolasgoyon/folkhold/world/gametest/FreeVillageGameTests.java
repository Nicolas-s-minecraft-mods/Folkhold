package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Building;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.FreePlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Gate;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Plot;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.SiteGrid;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.WallSurface;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.economy.Economies;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageBeds;
import io.github.nicolasgoyon.folkhold.world.village.VillageLayout;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.VillageSizes;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingPools;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeBuildings;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeNeeds;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeStreetPiece;
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeWalls;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageSiteGrid;
import io.github.nicolasgoyon.folkhold.world.village.structure.WallSettings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.pathfinder.Path;

/** In-game tests of a village with a free outline and the building files of the mod. */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class FreeVillageGameTests {
    /** The distance of the site from the chunk (0, 0), in chunks. */
    private static final int DISTANCE = 1060;
    private static final int SIZE = 160;
    /** The start level of each tier. */
    private static final List<Integer> LEVELS = List.of(1, 5, 9, 13, 17);
    /** The start levels of a village and of a town. */
    private static final int VILLAGE = 5;
    private static final int TOWN = 9;
    /** The start level of a city. */
    private static final int CITY = 13;
    /** The start level of a capital. */
    private static final int CAPITAL = 17;
    private static final int TOWERS = 4;
    /** The height of the coast above the base of the test, with a sea 3 blocks deep. */
    private static final int SEA_DEPTH = 5;
    /** The first X of the river, and its width: it is on the east side of the middle of the site. */
    private static final int RIVER = VillageSiteGrid.MAX_RADIUS + 26;
    private static final int RIVER_WIDTH = 8;
    /** The largest distance of the house of the fisher to the river. */
    private static final int FISHER_REACH = 12;

    /** The first X of the sea of a village on the coast. */
    private static final int SHORE = VillageSiteGrid.MAX_RADIUS + 14;
    /** The reach of the ground on stilts from the shore. */
    private static final int STILTS = 20;

    private FreeVillageGameTests() {
    }

    /** A style of the villages: the folder of its pools and its culture. */
    private record Style(String folder, String culture) {
        private Identifier pool(String name) {
            return Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "village/" + folder + name);
        }
    }

    private static final List<Style> STYLES = List.of(new Style("", "ashmark"), new Style("valeholm/", "valeholm"),
            new Style("sunreach/", "sunreach"));

    private static FreeNeeds needs(ServerLevel level, Style style, int villageLevel,
            Optional<FreeNeeds.WaterJob> water) {
        return needs(level, BuildingPools.of(level.registryAccess(), style.pool("homes"), Optional.of(style.culture))
                .orElseThrow(), style, villageLevel, water);
    }

    private static FreeNeeds needs(ServerLevel level, BuildingPools pools, Style style, int villageLevel,
            Optional<FreeNeeds.WaterJob> water) {
        List<String> jobs = Economies.eligibleJobs(level.registryAccess().lookupOrThrow(Registries.BIOME)
                .getOrThrow(Biomes.PLAINS), villageLevel, style.culture).stream().map(job -> job.id())
                .limit(LevelTables.get().traits(villageLevel).jobSlots()).toList();
        return FreeNeeds.of(pools, villageLevel, VillageSizes.forLevel(villageLevel),
                given -> new FreeNeeds.Jobs(Stream.concat(given.stream(),
                        jobs.stream().filter(job -> !given.contains(job))).limit(Math.max(given.size(), jobs.size()))
                        .map(job -> water.filter(other -> other.dry().equals(job))
                                .map(FreeNeeds.WaterJob::job).orElse(job)).toList(), water),
                VillageBeds.planBeds(LevelTables.get().traits(villageLevel).maxPopulation()), RandomSource.create(1));
    }

    /**
     * Each building that a level needs has a building file and a plot on flat ground, in each culture and each tier.
     */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "free_village")
    public static void eachBuildingFileGetsAPlot(GameTestHelper helper) {
        int size = 2 * VillageSiteGrid.MAX_RADIUS;
        SiteGrid flat = new SiteGrid(size, new int[size * size], new boolean[size * size], new boolean[size * size]);
        List<String> problems = new ArrayList<>();
        for (Style style : STYLES) {
            for (int villageLevel : LEVELS) {
                FreeNeeds needs = needs(helper.getLevel(), style, villageLevel, Optional.empty());
                FreePlan plan = FreePlan.of(flat, needs.catalogue(), needs.level());
                String name = style.culture + " " + villageLevel + ": ";
                needs.missing().forEach(kind -> problems.add(name + "no file of " + kind));
                plan.counts().forEach((type, count) -> {
                    long placed = plan.buildings().stream()
                            .filter(building -> building.plot().type().equals(type)).count();
                    if (placed < count) {
                        problems.add(name + placed + " of " + count + " " + type + " "
                                + needs.catalogue().type(type).footprint());
                    }
                });
                for (Building building : plan.buildings()) {
                    if (needs.element(building).isEmpty()) {
                        problems.add(name + "no file for the plot " + building.plot());
                    }
                }
            }
        }
        helper.assertTrue(problems.isEmpty(), problems.size() + " problems: " + problems.stream().limit(20).toList());
        helper.succeed();
    }

    /** Each workshop has the building of its job, in each culture and each tier: no village gets the plain house. */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "free_village")
    public static void eachWorkshopHasTheBuildingOfItsJob(GameTestHelper helper) {
        List<String> plain = new ArrayList<>();
        for (Style style : STYLES) {
            for (int villageLevel : LEVELS) {
                FreeNeeds needs = needs(helper.getLevel(), style, villageLevel, Optional.empty());
                needs.files().values().stream().flatMap(List::stream).filter(file -> file.job().isPresent())
                        .map(file -> file.element().toString()).filter(name -> name.contains(":village/"))
                        .forEach(name -> plain.add(style.culture + " " + villageLevel + ": " + name));
            }
        }
        helper.assertTrue(plain.isEmpty(), plain.size() + " plain workshops: " + plain.stream().limit(20).toList());
        helper.succeed();
    }

    /**
     * Each culture has its own landmarks: a church and a tavern from the level of a village, a market hall from the
     * level of a town, and a town hall from the level of a city. A village of Valeholm or Sunreach of an earlier plan
     * version has no landmark.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "free_village")
    public static void eachCultureHasItsLandmarks(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        for (Style style : STYLES) {
            for (int villageLevel : LEVELS) {
                List<String> expected = new ArrayList<>();
                if (villageLevel >= VILLAGE) {
                    expected.addAll(List.of("church", "tavern"));
                }
                if (villageLevel >= TOWN) {
                    expected.add("market");
                }
                if (villageLevel >= CITY) {
                    expected.add("town_hall");
                }
                compareLandmarks(helper.getLevel(), style, villageLevel, expected, problems);
                if (!style.folder.isEmpty()) {
                    BuildingPlanGameTests.atVersion(PlanVersion.CULTURE_LANDMARKS - 1, () -> {
                        compareLandmarks(helper.getLevel(), style, villageLevel, List.of(), problems);
                        return problems;
                    });
                }
            }
        }
        helper.assertTrue(problems.isEmpty(), "Problems of the landmarks: " + problems);
        helper.succeed();
    }

    /**
     * The capital of each culture has the grand town hall. A city, and a capital of an earlier plan version, have not.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "free_village")
    public static void onlyACapitalHasTheGrandTownHall(GameTestHelper helper) {
        Map<String, String> grand = Map.of("ashmark", "belfry_hall", "valeholm", "high_hall", "sunreach",
                "crown_palace");
        List<String> problems = new ArrayList<>();
        for (Style style : STYLES) {
            for (int villageLevel : new int[] {CITY, CAPITAL}) {
                compareKind(helper.getLevel(), style, villageLevel, "town_hall", grand,
                        villageLevel == CAPITAL, problems);
                BuildingPlanGameTests.atVersion(PlanVersion.GRAND_TOWN_HALLS - 1, () -> {
                    compareKind(helper.getLevel(), style, villageLevel, "town_hall", grand, false, problems);
                    return problems;
                });
            }
        }
        helper.assertTrue(problems.isEmpty(), "Problems of the grand town halls: " + problems);
        helper.succeed();
    }

    /** The capital of each culture has the great church. A city, and a capital of an earlier plan version, have not. */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "free_village")
    public static void onlyACapitalHasTheGreatChurch(GameTestHelper helper) {
        Map<String, String> great = Map.of("ashmark", "twin_cathedral", "valeholm", "great_stave_church", "sunreach",
                "great_dome");
        List<String> problems = new ArrayList<>();
        for (Style style : STYLES) {
            for (int villageLevel : new int[] {CITY, CAPITAL}) {
                compareKind(helper.getLevel(), style, villageLevel, "church", great, villageLevel == CAPITAL, problems);
                BuildingPlanGameTests.atVersion(PlanVersion.GREAT_CHURCHES - 1, () -> {
                    compareKind(helper.getLevel(), style, villageLevel, "church", great, false, problems);
                    return problems;
                });
            }
        }
        helper.assertTrue(problems.isEmpty(), "Problems of the great churches: " + problems);
        helper.succeed();
    }

    /**
     * A city and a capital have the coaching inn of their culture. A town, and a city of an earlier version, have not.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "free_village")
    public static void aCityHasTheCoachingInn(GameTestHelper helper) {
        Map<String, String> inns = Map.of("ashmark", "post_house", "valeholm", "guest_hall", "sunreach",
                "caravanserai");
        List<String> problems = new ArrayList<>();
        for (Style style : STYLES) {
            for (int villageLevel : new int[] {TOWN, CITY, CAPITAL}) {
                compareKind(helper.getLevel(), style, villageLevel, "tavern", inns, villageLevel != TOWN, problems);
                BuildingPlanGameTests.atVersion(PlanVersion.COACHING_INNS - 1, () -> {
                    compareKind(helper.getLevel(), style, villageLevel, "tavern", inns, false, problems);
                    return problems;
                });
            }
        }
        helper.assertTrue(problems.isEmpty(), "Problems of the coaching inns: " + problems);
        helper.succeed();
    }

    /**
     * A village of Valeholm and of Sunreach has the chapel of its culture. A town, and a village of an earlier version,
     * have the church.
     */
    @GameTest(template = "empty", timeoutTicks = 40, batch = "free_village")
    public static void aVillageHasTheChapelOfItsCulture(GameTestHelper helper) {
        Map<String, String> chapels = Map.of("ashmark", "chapel_", "valeholm", "turf_chapel", "sunreach",
                "blue_chapel");
        Map<String, String> churches = Map.of("ashmark", "chapel_", "valeholm", "stave_church", "sunreach",
                "dome_temple");
        List<String> problems = new ArrayList<>();
        for (Style style : STYLES) {
            compareKind(helper.getLevel(), style, VILLAGE, "church", chapels, true, problems);
            BuildingPlanGameTests.atVersion(PlanVersion.CULTURE_CHAPELS - 1, () -> {
                compareKind(helper.getLevel(), style, VILLAGE, "church", churches, true, problems);
                return problems;
            });
            if (!style.culture.equals("ashmark")) {
                compareKind(helper.getLevel(), style, TOWN, "church", churches, true, problems);
            }
        }
        helper.assertTrue(problems.isEmpty(), "Problems of the chapels: " + problems);
        helper.succeed();
    }

    /**
     * Adds a problem if the needs of a level have the building of the culture for a kind, or not, against the expected
     * value.
     */
    private static void compareKind(ServerLevel level, Style style, int villageLevel, String kind,
            Map<String, String> buildings, boolean expected, List<String> problems) {
        List<String> files = needs(level, style, villageLevel, Optional.empty()).files().getOrDefault(kind, List.of())
                .stream().map(file -> file.element().toString()).toList();
        boolean found = files.stream().anyMatch(file -> file.contains(buildings.get(style.culture)));
        if (files.isEmpty() || found != expected) {
            problems.add(style.culture + " " + villageLevel + ": " + files);
        }
    }

    /**
     * Adds a problem if the kinds of the landmarks of the culture in the needs of a level are not the expected kinds.
     */
    private static void compareLandmarks(ServerLevel level, Style style, int villageLevel, List<String> expected,
            List<String> problems) {
        FreeNeeds needs = needs(level, style, villageLevel, Optional.empty());
        List<String> found = Stream.of("church", "tavern", "market", "town_hall").filter(kind -> needs.files()
                .getOrDefault(kind, List.of()).stream().anyMatch(file -> file.element().toString()
                        .contains("catalogue/" + style.culture + "/" + kind + "/"))).toList();
        if (!found.equals(expected)) {
            problems.add(style.culture + " " + villageLevel + ": " + found + " in place of " + expected);
        }
    }

    /**
     * A village next to a river has the house of the fisher near the water, in each culture and in each tier with more
     * than one job post. On dry ground, the house of the farmer takes its place.
     */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "free_village_water")
    public static void fisherGetsAPlotNearTheWater(GameTestHelper helper) {
        int size = 2 * VillageSiteGrid.MAX_RADIUS;
        boolean[] river = new boolean[size * size];
        for (int cell = 0; cell < river.length; cell++) {
            river[cell] = cell % size >= RIVER && cell % size < RIVER + RIVER_WIDTH;
        }
        Optional<FreeNeeds.WaterJob> fisher = Optional.of(new FreeNeeds.WaterJob("folkhold_world:fisher",
                "folkhold_world:farmer"));
        List<String> problems = new ArrayList<>();
        for (Style style : STYLES) {
            for (int villageLevel : LEVELS.subList(1, LEVELS.size())) {
                FreeNeeds needs = needs(helper.getLevel(), style, villageLevel, fisher);
                for (boolean[] water : List.of(river, new boolean[river.length])) {
                    FreePlan plan = FreePlan.of(new SiteGrid(size, new int[river.length], water,
                            new boolean[river.length]), needs.catalogue(), needs.level());
                    List<Plot> plots = plan.buildings().stream().map(Building::plot)
                            .filter(plot -> plot.type().equals("job_fisher")).toList();
                    long farmers = plan.buildings().stream().filter(building -> building.plot().type()
                            .equals("job_farmer")).count();
                    boolean wet = water == river;
                    if (plots.size() != (wet ? 1 : 0) || farmers != (wet ? 0 : 1) || plots.stream()
                            .anyMatch(plot -> Math.max(RIVER - plot.x() - plot.sizeX(), plot.x() - RIVER - RIVER_WIDTH)
                                    > FISHER_REACH)) {
                        problems.add(style.culture + " " + villageLevel + (wet ? " river" : " dry") + ": "
                                + plots + ", "
                                + farmers + " farmers");
                    }
                }
            }
        }
        helper.assertTrue(problems.isEmpty(), problems.size() + " problems: " + problems.stream().limit(20).toList());
        helper.succeed();
    }

    /**
     * A town, a city and a capital next to a river have the watermill of their culture near the water. A village, a
     * town on dry ground and a town of an earlier plan version have not.
     */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "free_village_water")
    public static void aTownNextToARiverHasAWatermill(GameTestHelper helper) {
        int size = 2 * VillageSiteGrid.MAX_RADIUS;
        boolean[] river = new boolean[size * size];
        for (int cell = 0; cell < river.length; cell++) {
            river[cell] = cell % size >= RIVER && cell % size < RIVER + RIVER_WIDTH;
        }
        Map<String, String> mills = Map.of("ashmark", "timber_watermill", "valeholm", "turf_watermill", "sunreach",
                "noria_mill");
        List<String> problems = new ArrayList<>();
        for (Style style : STYLES) {
            for (int villageLevel : LEVELS) {
                for (boolean[] water : List.of(river, new boolean[river.length])) {
                    compareMills(helper.getLevel(), style, villageLevel, water, mills,
                            villageLevel >= TOWN && water == river ? 1 : 0, problems);
                }
            }
            BuildingPlanGameTests.atVersion(PlanVersion.WATERMILLS - 1, () -> {
                compareMills(helper.getLevel(), style, TOWN, river, mills, 0, problems);
                return problems;
            });
        }
        helper.assertTrue(problems.isEmpty(), problems.size() + " problems: " + problems.stream().limit(20).toList());
        helper.succeed();
    }

    /**
     * A town, a city and a capital have one windmill of their culture, and its miller is one of the job posts. A
     * village and a town of an earlier plan version have not.
     */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "free_village_water")
    public static void aTownHasAWindmill(GameTestHelper helper) {
        int size = 2 * VillageSiteGrid.MAX_RADIUS;
        boolean[] dry = new boolean[size * size];
        Map<String, String> mills = Map.of("ashmark", "smock_windmill", "valeholm", "red_windmill", "sunreach",
                "white_windmill");
        List<String> problems = new ArrayList<>();
        for (Style style : STYLES) {
            for (int villageLevel : LEVELS) {
                compareWindmills(helper.getLevel(), style, villageLevel, dry, mills, villageLevel >= TOWN ? 1 : 0,
                        problems);
            }
            BuildingPlanGameTests.atVersion(PlanVersion.WINDMILLS - 1, () -> {
                compareWindmills(helper.getLevel(), style, TOWN, dry, mills, 0, problems);
                return problems;
            });
        }
        helper.assertTrue(problems.isEmpty(), problems.size() + " problems: " + problems.stream().limit(20).toList());
        helper.succeed();
    }

    /** Adds a problem if the plan of a level on a flat site has not the expected number of windmills. */
    private static void compareWindmills(ServerLevel level, Style style, int villageLevel, boolean[] dry,
            Map<String, String> mills, int expected, List<String> problems) {
        FreeNeeds needs = needs(level, style, villageLevel, Optional.empty());
        FreePlan plan = FreePlan.of(new SiteGrid(2 * VillageSiteGrid.MAX_RADIUS, new int[dry.length], dry,
                new boolean[dry.length]), needs.catalogue(), needs.level());
        List<Building> found = plan.buildings().stream()
                .filter(building -> building.plot().type().equals("windmill")).toList();
        boolean own = found.stream().allMatch(building -> needs.element(building)
                .filter(element -> element.toString().contains(mills.get(style.culture))).isPresent());
        long millers = needs.jobs().posts().stream().filter("folkhold_world:miller"::equals).count();
        if (found.size() != expected || !own || (expected == 1 && millers != 1)) {
            problems.add(style.culture + " " + villageLevel + ": " + found + ", millers " + millers);
        }
    }

    /**
     * A village on the coast has the buildings of its culture on land, a part of them on stilts. It has the fish market
     * and the smokehouse of its culture near the water, and the gate of a port.
     */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "free_village_water")
    public static void aVillageOnTheCoastHasAFishingPort(GameTestHelper helper) {
        int size = 2 * VillageSiteGrid.MAX_RADIUS;
        boolean[] sea = new boolean[size * size];
        for (int cell = 0; cell < sea.length; cell++) {
            sea[cell] = cell % size >= SHORE;
        }
        SiteGrid site = new SiteGrid(size, new int[sea.length], sea, new boolean[sea.length]).withStilts(STILTS);
        List<String> problems = new ArrayList<>();
        for (Style style : STYLES) {
            BuildingPools pools = BuildingPools.ofCoast(helper.getLevel().registryAccess(),
                    new Style("maritime/", style.culture).pool("homes"), style.culture).orElseThrow();
            for (int villageLevel : LEVELS.subList(1, LEVELS.size())) {
                FreeNeeds needs = needs(helper.getLevel(), pools, style, villageLevel, Optional.empty());
                FreePlan plan = FreePlan.of(site, needs.catalogue(), needs.level());
                List<String> files = plan.buildings().stream().map(needs::element).flatMap(Optional::stream)
                        .map(Object::toString).toList();
                String port = style.culture + "/fishing_port/";
                long stilts = plan.buildings().stream().map(Building::plot)
                        .filter(plot -> site.stilts(plot.z() * size + plot.x())).count();
                if (!needs.missing().isEmpty() || files.stream().filter(file -> file.contains(port)).count() != 2
                        || files.stream().anyMatch(file -> file.contains("village/maritime/")) || stilts == 0
                        || plan.ground().gates().stream().noneMatch(gate -> gate.kind() == Gate.Kind.PORT)) {
                    problems.add(style.culture + " " + villageLevel + ": " + stilts + " buildings on stilts, "
                            + plan.ground().gates().stream().map(Gate::kind).toList() + ", " + files);
                }
            }
        }
        helper.assertTrue(problems.isEmpty(), problems.size() + " problems: " + problems.stream().limit(20).toList());
        helper.succeed();
    }

    /**
     * Adds a problem if the plan of a level on a flat site has not the expected number of watermills near the water.
     */
    private static void compareMills(ServerLevel level, Style style, int villageLevel, boolean[] water,
            Map<String, String> mills, int expected, List<String> problems) {
        FreeNeeds needs = needs(level, style, villageLevel, Optional.empty());
        FreePlan plan = FreePlan.of(new SiteGrid(2 * VillageSiteGrid.MAX_RADIUS, new int[water.length], water,
                new boolean[water.length]), needs.catalogue(), needs.level());
        List<Building> found = plan.buildings().stream()
                .filter(building -> building.plot().type().equals("watermill")).toList();
        boolean near = found.stream().map(Building::plot).allMatch(plot -> Math.max(RIVER - plot.x() - plot.sizeX(),
                plot.x() - RIVER - RIVER_WIDTH) <= FISHER_REACH);
        boolean own = found.stream().allMatch(building -> needs.element(building)
                .filter(element -> element.toString().contains(mills.get(style.culture))).isPresent());
        if (found.size() != expected || !near || !own) {
            problems.add(style.culture + " " + villageLevel + ": " + found);
        }
    }

    /**
     * A village of each culture on a hill: the heart in the middle of the plaza finds the beds, the job signs, the bank
     * and the gates. A villager walks from the plaza to each door, and from the door to each bed.
     */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "free_village_hill")
    public static void heartFindsTheBuildingsOfAVillage(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        for (int i = 0; i < STYLES.size(); i++) {
            Style style = STYLES.get(i);
            check(helper.getLevel(), style, FreeSites.hill(helper.getLevel(),
                    TestSupport.villageStart(DISTANCE + i * 16, DISTANCE), SIZE, x -> x / 12),
                    BuildingPools.of(helper.getLevel().registryAccess(), style.pool("homes"),
                            Optional.of(style.culture)).orElseThrow(), FreeSites.MATERIALS, problems);
        }
        helper.assertTrue(problems.isEmpty(), problems.size() + " problems: " + problems.stream().limit(12).toList());
        helper.succeed();
    }

    /** As {@link #heartFindsTheBuildingsOfAVillage}, for a village on the coast with streets on stilts. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "free_village_coast")
    public static void heartFindsTheBuildingsOfAVillageOnTheCoast(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FreeStreetPiece.Materials land = FreeSites.MATERIALS;
        FreeStreetPiece.Materials decks = new FreeStreetPiece.Materials(land.stairs(), land.post(), land.lantern(),
                Optional.of(wall(level).pier()));
        List<String> problems = new ArrayList<>();
        for (int i = 0; i < STYLES.size(); i++) {
            Style style = STYLES.get(i);
            VillageSiteGrid site = FreeSites.river(level, TestSupport.villageStart(DISTANCE + i * 16, DISTANCE + 16),
                    SIZE, x -> SEA_DEPTH, x -> x >= SIZE / 2 + 12).withStilts();
            check(level, style, site, BuildingPools.ofCoast(level.registryAccess(),
                    new Style("maritime/", style.culture).pool("homes"), style.culture).orElseThrow(), decks, problems);
        }
        helper.assertTrue(problems.isEmpty(), problems.size() + " problems: " + problems.stream().limit(12).toList());
        helper.succeed();
    }

    private static WallSettings wall(ServerLevel level) {
        return ((FortifiedVillageStructure) level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(Settlements.VILLAGE_STRUCTURE).value()).wall();
    }

    /** True if a path goes to a bed: to the floor next to it, or to its top when no floor is next to its head. */
    private static boolean walksTo(ServerLevel level, BlockPos from, BlockPos bed) {
        BlockPos foot = bed.relative(level.getBlockState(bed).getValue(BedBlock.FACING).getOpposite());
        return Stream.of(bed, foot).flatMap(part -> Direction.Plane.HORIZONTAL.stream().map(part::relative))
                .anyMatch(side -> {
            Path path = level.getBlockState(side).isAir() ? FreeSites.path(level, from, side) : null;
            return path != null && path.canReach();
        });
    }

    private static void check(ServerLevel level, Style style, VillageSiteGrid site, BuildingPools pools,
            FreeStreetPiece.Materials materials, List<String> problems) {
        FreeNeeds needs = needs(level, pools, style, 5, Optional.empty());
        FreePlan plan = FreePlan.of(site.grid(), needs.catalogue(), needs.level());
        List<WallSurface> walls = plan.walls(plan.surface(), TOWERS, 12);
        var templates = level.getServer().getStructureManager();
        StructurePoolElement plaza = level.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL)
                .getOrThrow(ResourceKey.create(Registries.TEMPLATE_POOL, style.pool("plaza"))).value()
                .getRandomTemplate(level.getRandom());
        FreeBuildings.Result village = FreeBuildings.of(templates, site, plan, walls, materials,
                needs::element);
        village.missing().forEach(building -> problems.add(style.culture + ": no piece for " + building.plot()));
        List<StructurePiece> pieces = new ArrayList<>(village.pieces());
        pieces.add(FreeBuildings.plaza(templates, site, plan, plaza));
        walls.forEach(wall -> pieces.addAll(FreeWalls.of(templates, site, wall, wall(level))));
        pieces.forEach(piece -> FreeSites.build(level, piece));

        int middle = plan.ground().plaza().centerZ() * SIZE + plan.ground().plaza().centerX();
        BlockPos heart = FreeSites.feet(site, middle, plan.ground().plaza().height());
        VillageLayout layout = new VillageLayout();
        layout.scan(level, VillageLayout.area(heart, VillageReference.of(level, pieces).orElseThrow()));
        long jobs = needs.level().counts().keySet().stream().filter(type -> type.startsWith("job_")).count();
        int beds = needs.level().counts().entrySet().stream().mapToInt(entry -> entry.getValue()
                * needs.files().get(entry.getKey()).stream().mapToInt(FreeNeeds.File::beds).min().orElse(0)).sum();
        if (layout.beds().size() < beds || layout.jobSigns().size() < jobs || layout.bankChests().isEmpty()
                || layout.gates().isEmpty()) {
            problems.add(style.culture + ": " + layout.beds().size() + " beds of " + beds + ", "
                    + layout.jobSigns().size()
                    + " job signs of " + jobs + ", " + layout.bankChests().size() + " bank chests, "
                    + layout.gates().size() + " gates");
        }
        for (int i = 0; i < village.buildings().size(); i++) {
            PoolElementStructurePiece piece = village.buildings().get(i);
            BoundingBox box = piece.getBoundingBox();
            BlockPos door = FreeSites.feet(site, plan.buildings().get(i).plot().entrance(),
                    box.minY() + piece.getGroundLevelDelta());
            Path path = FreeSites.path(level, heart.south(2), door);
            if (path == null || !path.canReach()) {
                problems.add(style.culture + ": no path from the plaza to the door of " + piece.getElement()
                        + " " + box);
            }
            layout.beds().stream().filter(bed -> box.isInside(bed) && !walksTo(level, door, bed))
                    .forEach(bed -> problems.add(style.culture + ": no path from the door to the bed at "
                            + bed.toShortString() + " of " + piece.getElement() + " " + box));
        }
    }
}
