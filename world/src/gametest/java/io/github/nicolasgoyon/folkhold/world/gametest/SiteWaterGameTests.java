package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.sim.village.VillageSite;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.level.TerrainCache;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import io.github.nicolasgoyon.folkhold.world.village.structure.HeartSearch;
import io.github.nicolasgoyon.folkhold.world.village.structure.SiteWater;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageRings;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * In-game tests of the water rule of the heart (see {@link SiteWater} and {@link VillageSite}) on the vanilla Overworld
 * terrain. The GameTest server has a flat world: the tests make a noise chunk generator of the Overworld with the
 * seeds of the playtests ({@code vlqa} and {@code sqnew}). They place no block and generate no chunk.
 *
 * <p>The measure {@link #measureSiteWater} gives the share of the wet points at the hearts of the playtests and the
 * number of the natural villages that the rule removes in a square of placement regions. It runs only with the
 * environment variable {@link #MEASURE_VARIABLE}.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SiteWaterGameTests {
    /** The seed {@code vlqa} of the playtests: the hash of the text, as the game reads a seed that is not a number. */
    private static final long VLQA = "vlqa".hashCode();
    /** The seed {@code sqnew} of the playtests. */
    private static final long SQNEW = "sqnew".hashCode();
    /** The start chunk of the town of the command in the lake (seed {@code vlqa}, heart 23 62 4169). */
    private static final ChunkPos LAKE_START = new ChunkPos(0, 259);
    /** The distance between the points of the fine grid and of the wide grid of the water rule. */
    private static final int FINE = VillageSite.WET_STEP;
    private static final int WIDE = VillageSite.WIDE_STEP;
    /** The highest start level of a town: the level of the town of the command. */
    private static final int TOWN_LEVEL = 12;
    /** The environment variable of the measure. */
    private static final String MEASURE_VARIABLE = "FOLKHOLD_SITE_WATER_MEASURE";
    /** The placement of the natural faction villages: as the structure set {@code folkhold_world:villages}. */
    private static final RandomSpreadStructurePlacement PLACEMENT = new RandomSpreadStructurePlacement(40, 16,
            RandomSpreadType.LINEAR, 74219536);
    /** The number of placement regions on each side of the square of the count. */
    private static final int REGIONS = 24;

    private SiteWaterGameTests() {
    }

    /**
     * The town of the command in the lake (seed {@code vlqa}, start chunk [0, 259], heart 23 62 4169). With no water
     * rule, the search of the heart moves the plaza into the lake: 13 of the 25 points of the fine grid are wet. With
     * the rule, the wide grid around the start (14 of 25 wet points) refuses the site: the generation has no start there
     * and the command gets no plan (see {@link VillageRings#planOfLevel}).
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "site_water")
    public static void lakeTownSiteIsRefused(GameTestHelper helper) {
        Terrain terrain = new Terrain(helper.getLevel(), VLQA);
        Structure.GenerationContext context = terrain.context(LAKE_START);
        FortifiedVillageStructure structure = terrain.structure;
        Optional<FortifiedVillageStructure.Start> before = withRule(false,
                () -> structure.generatedStart(context, TOWN_LEVEL));
        helper.assertTrue(before.isPresent(), "With no water rule, the lake site must accept a town");
        BlockPos heart = before.get().center();
        helper.assertTrue(heart.getX() == 23 && heart.getZ() == 4169, "The heart of the lake town must be at 23 4169,"
                + " not " + heart);
        int wet = FortifiedVillageStructure.wetPoints(TerrainCache.of(context), heart.getX(), heart.getZ(), FINE);
        helper.assertTrue(100 * wet > VillageSite.MAX_WET_PERCENT * 25, "The lake heart must have more than "
                + VillageSite.MAX_WET_PERCENT + " percent of wet points, not " + wet + " of 25");
        assertRefused(helper, structure, context, TOWN_LEVEL);
        helper.succeed();
    }

    /**
     * A natural hamlet in a lake (seed {@code vlqa}, start chunk [221, 181], start level 2): 13 of the 25 points of the
     * fine grid around the plaza are wet. With no water rule, the village starts. With the rule, the site check refuses
     * it.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "site_water")
    public static void siteInALakeIsRefused(GameTestHelper helper) {
        Terrain terrain = new Terrain(helper.getLevel(), VLQA);
        Structure.GenerationContext context = terrain.context(new ChunkPos(221, 181));
        FortifiedVillageStructure structure = terrain.structure;
        int level = Settlements.startLevel(VLQA, context.chunkPos());
        Optional<FortifiedVillageStructure.Start> before = withRule(false, () -> structure.generatedStart(context));
        helper.assertTrue(before.isPresent() && withRule(false, () -> structure.findValidGenerationPoint(context))
                .isPresent(), "With no water rule, the lake site must accept a village");
        BlockPos heart = before.get().center();
        int wet = FortifiedVillageStructure.wetPoints(TerrainCache.of(context), heart.getX(), heart.getZ(), FINE);
        helper.assertTrue(100 * wet > VillageSite.MAX_WET_PERCENT * 25, "The lake site must have more than "
                + VillageSite.MAX_WET_PERCENT + " percent of wet points, not " + wet + " of 25");
        assertRefused(helper, structure, context, level);
        helper.succeed();
    }

    /** Asserts that the site check of a world with the water rule refuses a site. */
    private static void assertRefused(GameTestHelper helper, FortifiedVillageStructure structure,
            Structure.GenerationContext context, int level) {
        helper.assertTrue(withRule(true, () -> structure.site(context)).equals(
                Optional.of(VillageSite.Result.WET_HEART)), "The site check must refuse the lake site");
        helper.assertTrue(withRule(true, () -> structure.generatedStart(context, level)).isEmpty(),
                "With the water rule, the lake site must have no start");
        helper.assertTrue(withRule(true, () -> structure.findValidGenerationPoint(context)).isEmpty(),
                "With the water rule, the structure check must find no village at the lake site");
        helper.assertTrue(withRule(true, () -> VillageRings.planOfLevel(structure, context, level,
                variant -> true)).isEmpty(), "With the water rule, the command must get no plan at the lake site");
    }

    /**
     * The sites of the playtests on dry ground and 2 shore sites keep their start and their heart with the water rule.
     * Each site has fewer wet points than the limits. The shore sites have 6 wet points of 25 on the fine grid (24
     * percent).
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "site_water")
    public static void dryAndShoreSitesAreAccepted(GameTestHelper helper) {
        Terrain terrain = new Terrain(helper.getLevel(), VLQA);
        FortifiedVillageStructure structure = terrain.structure;
        List<String> problems = new ArrayList<>();
        int shores = 0;
        for (Site site : Site.ACCEPTED) {
            Structure.GenerationContext context = terrain.context(site.start());
            Optional<FortifiedVillageStructure.Start> before = withRule(false,
                    () -> structure.generatedStart(context, site.level()));
            Optional<FortifiedVillageStructure.Start> after = withRule(true,
                    () -> structure.generatedStart(context, site.level()));
            if (before.isEmpty() || after.isEmpty()) {
                problems.add(site.name() + ": no start (before " + before.isPresent() + ", after " + after.isPresent()
                        + ")");
                continue;
            }
            BlockPos heart = after.get().center();
            if (!heart.equals(before.get().center()) || heart.getX() != site.heartX()
                    || heart.getZ() != site.heartZ()) {
                problems.add(site.name() + ": heart " + before.get().center() + " before, " + heart + " after");
                continue;
            }
            TerrainCache cache = TerrainCache.of(context);
            int fine = FortifiedVillageStructure.wetPoints(cache, heart.getX(), heart.getZ(), FINE);
            int wide = FortifiedVillageStructure.wetPoints(cache, heart.getX(), heart.getZ(), WIDE);
            if (100 * fine > VillageSite.MAX_WET_PERCENT * 25 || 100 * wide > VillageSite.MAX_WIDE_WET_PERCENT * 25) {
                problems.add(site.name() + ": " + fine + " and " + wide + " wet points");
            }
            shores += fine == 6 ? 1 : 0;
        }
        helper.assertTrue(problems.isEmpty(), "Sites: " + problems);
        helper.assertTrue(shores == 2, "The 2 shore sites must have 6 wet points, not " + shores + " sites");
        helper.succeed();
    }

    /**
     * The layout of an accepted site does not change with the water rule: the Valeholm town of the playtests (1 wet
     * point) and a shore village (6 wet points), with the plan of the command (all the rings of the tier).
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "site_water_layout")
    public static void layoutOfAnAcceptedSiteDoesNotChange(GameTestHelper helper) {
        Terrain terrain = new Terrain(helper.getLevel(), VLQA);
        FortifiedVillageStructure structure = terrain.structure;
        for (Site site : List.of(Site.VALEHOLM, Site.SHORE_VILLAGE)) {
            Structure.GenerationContext context = terrain.context(site.start());
            List<BoundingBox> before = boxes(withRule(false, () -> VillageRings.planOfLevel(structure, context,
                    site.level(), variant -> true)).orElseThrow().layout().pieces());
            List<BoundingBox> after = boxes(withRule(true, () -> VillageRings.planOfLevel(structure, context,
                    site.level(), variant -> true)).orElseThrow().layout().pieces());
            helper.assertTrue(!before.isEmpty() && before.equals(after), "The layout of " + site.name()
                    + " must not change: " + before.size() + " pieces before, " + after.size() + " after");
        }
        helper.succeed();
    }

    /**
     * The measure of the water rule: see {@link SiteWaterGameTests}. The log lines {@code Site water heart:} give the
     * wet points at each heart of the playtests on the natural terrain, on the fine grid of the rule and on wider
     * grids. The log lines {@code Site water count |} give the natural villages in a square of placement regions of
     * each seed: the starts with no rule, the starts that the rule removes, and the starts that each limit removes.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "site_water_measure", required = false)
    public static void measureSiteWater(GameTestHelper helper) {
        if (System.getenv(MEASURE_VARIABLE) == null) {
            helper.succeed();
            return;
        }
        Terrain vlqa = new Terrain(helper.getLevel(), VLQA);
        Terrain sqnew = new Terrain(helper.getLevel(), SQNEW);
        measureHeart(vlqa, "lake town", 23, 4169, TOWN_LEVEL);
        measureHeart(vlqa, "hamlet", 2361, 2521, 4);
        measureHeart(vlqa, "village", 2329, 2457, 8);
        measureHeart(vlqa, "town B", 2297, 2457, TOWN_LEVEL);
        measureHeart(vlqa, "city", 2279, 2503, 16);
        measureHeart(vlqa, "capital", 2151, 2535, 20);
        measureHeart(vlqa, "Sunreach", 7, 4121, TOWN_LEVEL);
        measureHeart(vlqa, "Valeholm", -87, 1015, TOWN_LEVEL);
        measureHeart(sqnew, "town A", 263, -7, TOWN_LEVEL);
        for (ChunkPos chunk : List.of(new ChunkPos(221, 181), new ChunkPos(-426, 0), new ChunkPos(-320, 324),
                new ChunkPos(124, -221), new ChunkPos(169, -184), new ChunkPos(-467, 130), new ChunkPos(-431, 447))) {
            measureStart(vlqa, chunk);
        }
        count(vlqa, "vlqa");
        count(sqnew, "sqnew");
        helper.succeed();
    }

    /** Logs the wet points around a heart, and the start chunk that gives this heart. */
    private static void measureHeart(Terrain terrain, String name, int x, int z, int level) {
        TerrainCache cache = TerrainCache.of(terrain.context(new ChunkPos(x >> 4, z >> 4)));
        int fine = FortifiedVillageStructure.wetPoints(cache, x, z, FINE);
        String start = "none";
        String after = "none";
        String middle = "";
        ChunkPos heartChunk = new ChunkPos(x >> 4, z >> 4);
        for (int dx = -4; dx <= 4 && start.equals("none"); dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                Structure.GenerationContext context = terrain.context(new ChunkPos(heartChunk.x + dx,
                        heartChunk.z + dz));
                Optional<FortifiedVillageStructure.Start> plain = withRule(false, () -> {
                    boolean search = HeartSearch.enabled();
                    HeartSearch.setEnabled(false);
                    try {
                        return terrain.structure.generatedStart(context, level);
                    } finally {
                        HeartSearch.setEnabled(search);
                    }
                });
                if (plain.isEmpty() || Math.abs(plain.get().center().getX() - x) > HeartSearch.MAX_SHIFT
                        || Math.abs(plain.get().center().getZ() - z) > HeartSearch.MAX_SHIFT) {
                    continue;
                }
                Optional<FortifiedVillageStructure.Start> before = withRule(false,
                        () -> terrain.structure.generatedStart(context, level));
                if (before.isPresent() && before.get().center().getX() == x && before.get().center().getZ() == z) {
                    start = context.chunkPos().toString();
                    BlockPos origin = plain.get().center();
                    middle = "(start middle " + origin.toShortString() + ": fine grid "
                            + FortifiedVillageStructure.wetPoints(cache, origin.getX(), origin.getZ(), FINE)
                            + ", wide grid " + FortifiedVillageStructure.wetPoints(cache, origin.getX(), origin.getZ(),
                                    WIDE) + ")";
                    after = withRule(true, () -> terrain.structure.generatedStart(context, level))
                            .map(found -> found.center().toShortString() + " (fine grid "
                                    + FortifiedVillageStructure.wetPoints(cache, found.center().getX(),
                                            found.center().getZ(), FINE)
                                    + " of 25 wet, wide grid " + FortifiedVillageStructure.wetPoints(cache,
                                            found.center().getX(), found.center().getZ(), WIDE)
                                    + " of 25 wet, radius 16 " + share(cache, found.center().getX(),
                                            found.center().getZ(), 4, 4)
                                    + ", radius 32 " + share(cache, found.center().getX(), found.center().getZ(), 4,
                                            8) + ")")
                            .orElse("refused");
                    break;
                }
            }
        }
        FolkholdWorld.LOGGER.info("Site water heart: {} at {} {}: fine grid {} of 25 wet ({} percent), wide grid {} of"
                + " 25 wet, radius 16 {}, radius 24 {}, radius 32 {} | start chunk {} {} | with the rule: {}", name, x,
                z, fine, 4 * fine, FortifiedVillageStructure.wetPoints(cache, x, z, WIDE), share(cache, x, z, 4, 4),
                share(cache, x, z, 6, 4), share(cache, x, z, 4, 8), start, middle, after);
    }

    /** Logs the wet points at the start of a natural village, and its heart with and without the rule. */
    private static void measureStart(Terrain terrain, ChunkPos chunk) {
        Structure.GenerationContext context = terrain.context(chunk);
        TerrainCache cache = TerrainCache.of(context);
        int level = Settlements.startLevel(terrain.seed, chunk);
        Optional<FortifiedVillageStructure.Start> off = withRule(false,
                () -> terrain.structure.generatedStart(context));
        Optional<FortifiedVillageStructure.Start> on = withRule(true, () -> terrain.structure.generatedStart(context));
        FolkholdWorld.LOGGER.info("Site water start: chunk {} level {} | with no rule {} | with the rule {} | site with"
                + " the rule {}", chunk, level, off.map(start -> describe(cache, start)).orElse("none"),
                on.map(start -> describe(cache, start)).orElse("none"),
                withRule(true, () -> terrain.structure.site(context)));
    }

    /** The heart of a start and its wet points. */
    private static String describe(TerrainCache cache, FortifiedVillageStructure.Start start) {
        BlockPos heart = start.center();
        return heart.toShortString() + " " + FortifiedVillageStructure.styleOf(start.variant()).name()
                + (start.maritime() ? " maritime" : "") + " (fine " + FortifiedVillageStructure.wetPoints(cache,
                        heart.getX(), heart.getZ(), FINE) + ", wide " + FortifiedVillageStructure.wetPoints(cache,
                                heart.getX(), heart.getZ(), WIDE) + ")";
    }

    /** The share of the wet points on a square grid of {@code 2 * half + 1} points on each side, in percent. */
    private static int share(TerrainCache cache, int x, int z, int half, int step) {
        int wet = 0;
        int all = 0;
        for (int i = -half; i <= half; i++) {
            for (int j = -half; j <= half; j++) {
                all++;
                if (cache.point(x + i * step, z + j * step).surface() > cache.point(x + i * step, z + j * step)
                        .floor()) {
                    wet++;
                }
            }
        }
        return 100 * wet / all;
    }

    /**
     * Counts the natural villages of a seed in a square of placement regions around the origin. The count uses the
     * structure check of the game (start and biome, see {@code Structure.findValidGenerationPoint}). It does not use
     * the exclusion zone of the vanilla villages: it is the same with and without the rule.
     */
    private static void count(Terrain terrain, String name) {
        int[] limits = {10, 15, 20, 25, 30, 40, 50};
        int[] removed = new int[limits.length];
        int[] wetHistogram = new int[25];
        Map<VillageSite.Result, Integer> results = new EnumMap<>(VillageSite.Result.class);
        int starts = 0;
        int startsWithRule = 0;
        int maritime = 0;
        int maritimeRemoved = 0;
        int wideOver = 0;
        int moved = 0;
        int[] wideHistogram = new int[25];
        List<String> refused = new ArrayList<>();
        List<String> shores = new ArrayList<>();
        long time = System.nanoTime();
        for (int rx = -REGIONS / 2; rx < REGIONS / 2; rx++) {
            for (int rz = -REGIONS / 2; rz < REGIONS / 2; rz++) {
                ChunkPos chunk = PLACEMENT.getPotentialStructureChunk(terrain.seed, rx * 40, rz * 40);
                Structure.GenerationContext context = terrain.context(chunk);
                boolean before = withRule(false, () -> terrain.structure.findValidGenerationPoint(context))
                        .isPresent();
                boolean after = withRule(true, () -> terrain.structure.findValidGenerationPoint(context))
                        .isPresent();
                withRule(true, () -> terrain.structure.site(context)).ifPresent(
                        result -> results.merge(result, 1, Integer::sum));
                if (!before) {
                    continue;
                }
                starts++;
                startsWithRule += after ? 1 : 0;
                boolean coast = withRule(false, () -> terrain.structure.site(context))
                        .equals(Optional.of(VillageSite.Result.MARITIME));
                maritime += coast ? 1 : 0;
                maritimeRemoved += coast && !after ? 1 : 0;
                FortifiedVillageStructure.Start start = withRule(false, () -> {
                    boolean search = HeartSearch.enabled();
                    HeartSearch.setEnabled(false);
                    try {
                        return terrain.structure.generatedStart(context);
                    } finally {
                        HeartSearch.setEnabled(search);
                    }
                }).orElseThrow();
                TerrainCache cache = TerrainCache.of(context);
                int x = start.center().getX();
                int z = start.center().getZ();
                int wet = start.cave().isPresent() ? 0 : FortifiedVillageStructure.wetPoints(cache, x, z, FINE);
                wetHistogram[wet]++;
                if (!after) {
                    refused.add(chunk + " " + wet);
                } else if (wet > 0) {
                    shores.add(chunk + " " + wet + " wide " + FortifiedVillageStructure.wetPoints(cache, x, z, WIDE)
                            + " heart " + x + " " + z);
                }
                if (after && start.cave().isEmpty()) {
                    Optional<FortifiedVillageStructure.Start> off = withRule(false,
                            () -> terrain.structure.generatedStart(context));
                    Optional<FortifiedVillageStructure.Start> on = withRule(true,
                            () -> terrain.structure.generatedStart(context));
                    if (off.isPresent() && on.isPresent() && !off.get().center().equals(on.get().center())) {
                        moved++;
                        FolkholdWorld.LOGGER.info("Site water moved heart: seed {} chunk {}: {} ({} wet) with no"
                                + " rule, {} ({} wet) with the rule", name, chunk, off.get().center().toShortString(),
                                FortifiedVillageStructure.wetPoints(cache, off.get().center().getX(),
                                        off.get().center().getZ(), FINE), on.get().center().toShortString(),
                                FortifiedVillageStructure.wetPoints(cache, on.get().center().getX(),
                                        on.get().center().getZ(), FINE));
                    }
                }
                for (int i = 0; i < limits.length; i++) {
                    removed[i] += start.cave().isEmpty() && 100 * wet > limits[i] * 25 ? 1 : 0;
                }
                if (after && start.cave().isEmpty() && share(cache, x, z, 4, 8) > 50) {
                    wideOver++;
                }
                if (after && start.cave().isEmpty() && !start.maritime()) {
                    wideHistogram[FortifiedVillageStructure.wetPoints(cache, x, z, WIDE)]++;
                }
            }
        }
        StringBuilder byLimit = new StringBuilder();
        for (int i = 0; i < limits.length; i++) {
            byLimit.append(limits[i]).append("%: ").append(removed[i]).append(", ");
        }
        FolkholdWorld.LOGGER.info("Site water count | seed {} | {} regions | starts with no rule {} | starts with the"
                + " rule {} | maritime {} ({} removed) | removed by limit {}| wet points of the starts {} | site"
                + " results with the rule {} | kept starts with more than 50 percent wet at radius 32: {} | kept starts"
                + " with another heart: {} | wide grid wet points of the kept land starts {} | {} s | refused {} | kept"
                + " with wet points {} |", name, REGIONS * REGIONS, starts, startsWithRule, maritime, maritimeRemoved,
                byLimit, Arrays.toString(wetHistogram), results, wideOver, moved, Arrays.toString(wideHistogram),
                (System.nanoTime() - time) / 1_000_000_000L, refused, shores);
    }

    /** The boxes of some pieces, in their order. */
    private static List<BoundingBox> boxes(List<StructurePiece> pieces) {
        return pieces.stream().map(StructurePiece::getBoundingBox).toList();
    }

    /** Calls a supplier with the water rule on or off, and sets the flag back. */
    private static <T> T withRule(boolean rule, Supplier<T> call) {
        boolean enabled = SiteWater.enabled();
        SiteWater.setEnabled(rule);
        HeartSearch.clear();
        try {
            return call.get();
        } finally {
            SiteWater.setEnabled(enabled);
            HeartSearch.clear();
        }
    }

    /**
     * A site of the playtests: the name, the start chunk, the start level and the heart.
     *
     * @param name   the name of the site
     * @param start  the start chunk
     * @param level  the start level
     * @param heartX the X of the heart
     * @param heartZ the Z of the heart
     */
    private record Site(String name, ChunkPos start, int level, int heartX, int heartZ) {
        /** The Valeholm town of the playtests: 1 wet point of 25. */
        static final Site VALEHOLM = new Site("Valeholm town", new ChunkPos(-5, 63), TOWN_LEVEL, -87, 1015);
        /** A natural village on a shore: 6 wet points of 25, at the start level of the chunk. */
        static final Site SHORE_VILLAGE = new Site("shore village", new ChunkPos(169, -184), 5, 2711, -2937);
        /** The sites that the rule accepts. */
        static final List<Site> ACCEPTED = List.of(
                new Site("hamlet", new ChunkPos(146, 160), 4, 2361, 2521),
                new Site("village", new ChunkPos(146, 154), 8, 2329, 2457),
                new Site("town B", new ChunkPos(144, 154), TOWN_LEVEL, 2297, 2457),
                new Site("city", new ChunkPos(140, 158), 16, 2279, 2503),
                new Site("capital", new ChunkPos(136, 160), 20, 2151, 2535),
                VALEHOLM,
                SHORE_VILLAGE,
                new Site("shore city", new ChunkPos(-320, 324), 16, -5127, 5191));
    }

    /** The noise terrain of a seed. */
    private static final class Terrain {
        private final ServerLevel level;
        private final RegistryAccess registries;
        private final FortifiedVillageStructure structure;
        private final NoiseBasedChunkGenerator generator;
        private final RandomState random;
        private final long seed;

        Terrain(ServerLevel level, long seed) {
            this.level = level;
            this.seed = seed;
            this.registries = level.registryAccess();
            this.structure = (FortifiedVillageStructure) registries.registryOrThrow(Registries.STRUCTURE)
                    .getOrThrow(Settlements.VILLAGE_STRUCTURE);
            Holder<NoiseGeneratorSettings> settings = registries.registryOrThrow(Registries.NOISE_SETTINGS)
                    .getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD);
            this.generator = new NoiseBasedChunkGenerator(MultiNoiseBiomeSource.createFromPreset(
                    registries.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                            .getHolderOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD)), settings);
            this.random = RandomState.create(settings.value(), registries.lookupOrThrow(Registries.NOISE), seed);
        }

        Structure.GenerationContext context(ChunkPos chunk) {
            return new Structure.GenerationContext(registries, generator, generator.getBiomeSource(), random,
                    level.getStructureManager(), seed, chunk, level, structure.biomes()::contains);
        }
    }
}
