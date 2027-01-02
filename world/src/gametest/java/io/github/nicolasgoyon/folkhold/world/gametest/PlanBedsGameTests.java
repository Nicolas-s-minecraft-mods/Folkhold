package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.core.sim.level.Tier;
import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlan;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillagePlanVersion;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;

/**
 * In-game measure of the home beds of the plan at the natural sites of 2 seeds, on the vanilla Overworld noise (see
 * {@link PlotTerrainGameTests} for the method). The tests place no block and generate no chunk.
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class PlanBedsGameTests {
    /** The seeds of the measure: the seed of the village measure, and the seed {@code sqnew} of the surveys. */
    private static final List<Long> SEEDS = List.of(783L, (long) "sqnew".hashCode());
    /** The placement of the faction villages (see {@code data/folkhold_world/worldgen/structure_set}). */
    private static final RandomSpreadStructurePlacement PLACEMENT = new RandomSpreadStructurePlacement(40, 16,
            RandomSpreadType.LINEAR, 74219536);
    /** The number of natural sites of each seed. */
    private static final int SITES = 2;
    /** The search of the sites tries the regions in this number of rings around the region (0, 0). */
    private static final int RINGS = 8;
    /** The size of a region of the placement, in chunks. */
    private static final int REGION = 40;

    private PlanBedsGameTests() {
    }

    /**
     * The plan of a new village gives a home bed to each villager of the maximum population of its tier, the builders
     * and the handymen included. The measure takes the first {@link #SITES} natural sites of each seed: the start
     * chunks of the placement where the check of the site accepts a village. At each site, it makes the village of
     * the top level of each tier in each style. Each plan with no missing plot must have the home beds of the maximum
     * population. Each tier and style must have one plan with no missing plot at least. A plan with missing plots is a
     * narrow village: its homes have more storeys, and one narrow village at least has more home beds than with no new
     * storey. No narrow village has fewer home beds than with no new storey, up to the maximum population. One narrow
     * village at least has a home with a cellar. The log has a line {@code Plan beds |} for each
     * village.
     */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "plan_beds_sites")
    public static void planOfEachTierAndStyleHasABedForEachVillager(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<String> problems = new ArrayList<>();
        Map<String, Integer> checked = new LinkedHashMap<>();
        int narrow = 0;
        int cellars = 0;
        List<Tier> tiers = LevelTables.get().tiers();
        for (long seed : SEEDS) {
            Terrain terrain = new Terrain(level, seed);
            Map<String, FortifiedVillageStructure.Variant> styles = styles(terrain.structure);
            List<Structure.GenerationContext> sites = sites(terrain);
            helper.assertTrue(sites.size() == SITES, "The seed " + seed + " must have " + SITES + " sites: "
                    + sites.size());
            for (Structure.GenerationContext context : sites) {
                for (Map.Entry<String, FortifiedVillageStructure.Variant> style : styles.entrySet()) {
                    for (Tier tier : tiers) {
                        String key = tier.id() + " " + style.getKey();
                        checked.putIfAbsent(key, 0);
                        FortifiedVillageStructure.Variant variant = style.getValue();
                        Optional<FortifiedVillageStructure.Layout> layout = terrain.structure.layout(context,
                                variant, variant.maritime(), tier.maxLevel());
                        if (layout.isEmpty()) {
                            continue;
                        }
                        int population = LevelTables.get().traits(tier.maxLevel()).maxPopulation();
                        int beds = VillagePlanGameTests.homeBeds(level, layout.get());
                        int missing = layout.get().plans().stream().mapToInt(VillagePlan::missingPlots).sum();
                        FolkholdWorld.LOGGER.info("Plan beds | {} | {} | {} | {} | {} | home beds {} | maximum "
                                + "population {} | missing plots {} |", seed, context.chunkPos(), tier.id(),
                                style.getKey(), tier.maxLevel(), beds, population, missing);
                        if (missing > 0) {
                            int flat = bedsWithNoStorey(level, terrain, context,
                                    variant.maritime() ? styles.get("base") : variant, tier);
                            narrow += beds > flat ? 1 : 0;
                            long homes = cellars(level, layout.get());
                            cellars += homes > 0 ? 1 : 0;
                            FolkholdWorld.LOGGER.info("Narrow village | {} | {} | {} | {} | home beds {} | with no new"
                                    + " storey {} | cellars {} | maximum population {} |", seed, context.chunkPos(),
                                    tier.id(), style.getKey(), beds, flat, homes, population);
                            if (beds < Math.min(flat, population)) {
                                problems.add("seed " + seed + " chunk " + context.chunkPos() + " " + key + ": " + beds
                                        + " home beds, and " + flat + " with no new storey");
                            }
                            continue;
                        }
                        checked.merge(key, 1, Integer::sum);
                        if (beds < population) {
                            problems.add("seed " + seed + " chunk " + context.chunkPos() + " " + key + ": " + beds
                                    + " home beds for a maximum population of " + population);
                        }
                    }
                }
            }
        }
        if (narrow == 0) {
            problems.add("no narrow village has more home beds with the new storeys");
        }
        if (cellars == 0) {
            problems.add("no narrow village has a home with a cellar");
        }
        checked.forEach((key, count) -> {
            if (count == 0) {
                problems.add(key + ": no plan with all its plots");
            }
        });
        helper.assertTrue(problems.isEmpty(), "Each plan must have a home bed for each villager: " + problems);
        helper.succeed();
    }

    /** The number of homes with a cellar of a village (see {@link BuildingCatalogue#cellarOfTemplate}). */
    private static long cellars(ServerLevel level, FortifiedVillageStructure.Layout layout) {
        Set<Identifier> templates = BuildingCatalogue.packs().values().stream()
                .flatMap(meta -> Stream.concat(Stream.of(meta.structure()), meta.variants().values().stream()))
                .flatMap(id -> BuildingCatalogue.cellarOfTemplate(id).stream()).collect(Collectors.toSet());
        return layout.buildings().stream()
                .flatMap(piece -> VillageReference.templateOf(level, piece.getElement()).stream())
                .filter(templates::contains).count();
    }

    /**
     * The home beds of the village of a site in a world of the plan version before the new storeys. A maritime village
     * has street pieces in this version, thus its comparison is the village on land with the same buildings.
     */
    private static int bedsWithNoStorey(ServerLevel level, Terrain terrain, Structure.GenerationContext context,
            FortifiedVillageStructure.Variant variant, Tier tier) {
        VillagePlanVersion.set(PlanVersion.NARROW_STOREYS - 1);
        try {
            return VillagePlanGameTests.homeBeds(level, terrain.structure.layout(context, variant, variant.maritime(),
                    tier.maxLevel()).orElseThrow());
        } finally {
            VillagePlanVersion.set(PlanVersion.LATEST);
        }
    }

    /** The variant of each style with no biome: the base style, the styles of the cultures and the maritime style. */
    private static Map<String, FortifiedVillageStructure.Variant> styles(FortifiedVillageStructure structure) {
        Map<String, FortifiedVillageStructure.Variant> styles = new LinkedHashMap<>();
        styles.put("base", new FortifiedVillageStructure.Variant(HolderSet.direct(), structure.startPool(),
                structure.wall(), structure.homes(), Optional.empty()));
        for (FortifiedVillageStructure.Variant variant : structure.variants()) {
            if (variant.biomes().size() != 0) {
                continue;
            }
            String name = variant.maritime() ? "maritime" : variant.culture().orElse("base");
            styles.putIfAbsent(name, variant);
        }
        return styles;
    }

    /**
     * The first natural sites of a seed: the start chunks of the placement, region after region in rings around the
     * region (0, 0), where the check of the site accepts a village.
     */
    private static List<Structure.GenerationContext> sites(Terrain terrain) {
        List<Structure.GenerationContext> sites = new ArrayList<>();
        for (int ring = 0; ring < RINGS && sites.size() < SITES; ring++) {
            for (int rx = -ring; rx <= ring && sites.size() < SITES; rx++) {
                for (int rz = -ring; rz <= ring && sites.size() < SITES; rz++) {
                    if (Math.max(Math.abs(rx), Math.abs(rz)) != ring) {
                        continue;
                    }
                    ChunkPos chunk = PLACEMENT.getPotentialStructureChunk(terrain.seed, rx * REGION, rz * REGION);
                    Structure.GenerationContext context = terrain.context(chunk);
                    if (terrain.structure.findValidGenerationPoint(context).isPresent()) {
                        sites.add(context);
                    }
                }
            }
        }
        return sites;
    }

    /** The vanilla Overworld noise of a seed. */
    private static final class Terrain {
        private final ServerLevel level;
        private final FortifiedVillageStructure structure;
        private final NoiseBasedChunkGenerator generator;
        private final RandomState random;
        private final RegistryAccess registries;
        private final long seed;

        Terrain(ServerLevel level, long seed) {
            this.level = level;
            this.seed = seed;
            this.registries = level.registryAccess();
            this.structure = (FortifiedVillageStructure) registries.lookupOrThrow(Registries.STRUCTURE)
                    .getOrThrow(Settlements.VILLAGE_STRUCTURE).value();
            Holder<NoiseGeneratorSettings> settings = registries.lookupOrThrow(Registries.NOISE_SETTINGS)
                    .getOrThrow(NoiseGeneratorSettings.OVERWORLD);
            this.generator = new NoiseBasedChunkGenerator(MultiNoiseBiomeSource.createFromPreset(
                    registries.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                            .getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD)), settings);
            this.random = RandomState.create(settings.value(), registries.lookupOrThrow(Registries.NOISE), seed);
        }

        Structure.GenerationContext context(ChunkPos chunk) {
            return new Structure.GenerationContext(registries, generator, generator.getBiomeSource(), random,
                    level.getStructureManager(), seed, chunk, level, structure.biomes()::contains);
        }
    }
}
