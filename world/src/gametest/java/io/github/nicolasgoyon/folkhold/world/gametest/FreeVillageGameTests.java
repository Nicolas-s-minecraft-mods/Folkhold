package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Building;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.FreePlan;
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
import io.github.nicolasgoyon.folkhold.world.village.structure.FreeWalls;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageSiteGrid;
import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.world.level.ChunkPos;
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
    private static final int TOWERS = 4;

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

    private static FreeNeeds needs(ServerLevel level, Style style, int villageLevel) {
        BuildingPools pools = BuildingPools.of(level.registryAccess(), style.pool("homes"), Optional.of(style.culture))
                .orElseThrow();
        List<String> jobs = Economies.eligibleJobs(level.registryAccess().lookupOrThrow(Registries.BIOME)
                .getOrThrow(Biomes.PLAINS), villageLevel, style.culture).stream().map(job -> job.id())
                .limit(LevelTables.get().traits(villageLevel).jobSlots()).toList();
        return FreeNeeds.of(pools, villageLevel, VillageSizes.forLevel(villageLevel), given -> Stream.concat(given.stream(),
                        jobs.stream().filter(job -> !given.contains(job))).limit(Math.max(given.size(), jobs.size())).toList(),
                VillageBeds.planBeds(LevelTables.get().traits(villageLevel).maxPopulation()), RandomSource.create(1));
    }

    /** Each building that a level needs has a building file and a plot on flat ground, in each culture and each tier. */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "free_village")
    public static void eachBuildingFileGetsAPlot(GameTestHelper helper) {
        int size = 2 * VillageSiteGrid.MAX_RADIUS;
        SiteGrid flat = new SiteGrid(size, new int[size * size], new boolean[size * size], new boolean[size * size]);
        List<String> problems = new ArrayList<>();
        for (Style style : STYLES) {
            for (int villageLevel : LEVELS) {
                FreeNeeds needs = needs(helper.getLevel(), style, villageLevel);
                FreePlan plan = FreePlan.of(flat, needs.catalogue(), needs.level());
                String name = style.culture + " " + villageLevel + ": ";
                needs.missing().forEach(kind -> problems.add(name + "no file of " + kind));
                needs.level().counts().forEach((type, count) -> {
                    long placed = plan.buildings().stream().filter(building -> building.plot().type().equals(type)).count();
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

    /**
     * A village of each culture on a hill: the heart in the middle of the plaza finds the beds, the job signs, the bank and
     * the gates. A villager walks from the plaza to each door, and from the door to each bed.
     */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "free_village_hill")
    public static void heartFindsTheBuildingsOfAVillage(GameTestHelper helper) {
        List<String> problems = new ArrayList<>();
        for (int i = 0; i < STYLES.size(); i++) {
            check(helper.getLevel(), STYLES.get(i), new ChunkPos(DISTANCE + i * 16, DISTANCE), problems);
        }
        helper.assertTrue(problems.isEmpty(), problems.size() + " problems: " + problems.stream().limit(12).toList());
        helper.succeed();
    }

    /** True if a path goes to a bed: to the floor next to it, or to its top when no floor is next to its head. */
    private static boolean walksTo(ServerLevel level, BlockPos from, BlockPos bed) {
        BlockPos foot = bed.relative(level.getBlockState(bed).getValue(BedBlock.FACING).getOpposite());
        return Stream.of(bed, foot).flatMap(part -> Direction.Plane.HORIZONTAL.stream().map(part::relative)).anyMatch(side -> {
            Path path = level.getBlockState(side).isAir() ? FreeSites.path(level, from, side) : null;
            return path != null && path.canReach();
        });
    }

    private static void check(ServerLevel level, Style style, ChunkPos chunk, List<String> problems) {
        VillageSiteGrid site = FreeSites.hill(level, TestSupport.villageStart(chunk.x(), chunk.z()), SIZE, x -> x / 12);
        FreeNeeds needs = needs(level, style, 5);
        FreePlan plan = FreePlan.of(site.grid(), needs.catalogue(), needs.level());
        List<WallSurface> walls = plan.walls(plan.surface(), TOWERS);
        var templates = level.getServer().getStructureManager();
        FortifiedVillageStructure structure = (FortifiedVillageStructure) level.registryAccess()
                .lookupOrThrow(Registries.STRUCTURE).getOrThrow(Settlements.VILLAGE_STRUCTURE).value();
        StructurePoolElement plaza = level.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL)
                .getOrThrow(ResourceKey.create(Registries.TEMPLATE_POOL, style.pool("plaza"))).value()
                .getRandomTemplate(level.getRandom());
        FreeBuildings.Result village = FreeBuildings.of(templates, site, plan, walls, FreeSites.MATERIALS, needs::element);
        village.missing().forEach(building -> problems.add(style.culture + ": no piece for " + building.plot()));
        List<StructurePiece> pieces = new ArrayList<>(village.pieces());
        pieces.add(FreeBuildings.plaza(templates, site, plan, plaza));
        walls.forEach(wall -> pieces.addAll(FreeWalls.of(templates, site, wall, structure.wall())));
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
            problems.add(style.culture + ": " + layout.beds().size() + " beds of " + beds + ", " + layout.jobSigns().size()
                    + " job signs of " + jobs + ", " + layout.bankChests().size() + " bank chests, " + layout.gates().size() + " gates");
        }
        for (int i = 0; i < village.buildings().size(); i++) {
            PoolElementStructurePiece piece = village.buildings().get(i);
            BoundingBox box = piece.getBoundingBox();
            BlockPos door = FreeSites.feet(site, plan.buildings().get(i).plot().entrance(), box.minY() + piece.getGroundLevelDelta());
            Path path = FreeSites.path(level, heart.south(2), door);
            if (path == null || !path.canReach()) {
                problems.add(style.culture + ": no path from the plaza to the door of " + piece.getElement() + " " + box);
            }
            layout.beds().stream().filter(bed -> box.isInside(bed) && !walksTo(level, door, bed))
                    .forEach(bed -> problems.add(style.culture + ": no path from the door to the bed at "
                            + bed.toShortString() + " of " + piece.getElement() + " " + box));
        }
    }
}
