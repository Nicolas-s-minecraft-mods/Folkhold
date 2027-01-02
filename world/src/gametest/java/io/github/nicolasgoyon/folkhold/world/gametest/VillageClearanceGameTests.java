package io.github.nicolasgoyon.folkhold.world.gametest;

import io.github.nicolasgoyon.folkhold.core.gametest.GameTest;
import io.github.nicolasgoyon.folkhold.core.gametest.GameTestHolder;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementDiscovery;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageClearance;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageRings;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;

/**
 * In-game tests for the distance between the faction villages and the other structures and features
 * ({@link VillageClearance}).
 */
@GameTestHolder(FolkholdWorld.MOD_ID)
public final class VillageClearanceGameTests {
    /** The test checks the placement regions in a square of this size, in regions. */
    private static final int REGIONS = 16;
    private static final long[] SEEDS = {0L, 12345L, 2026101701L};

    private VillageClearanceGameTests() {
    }

    /** A desert pyramid starts in its candidate chunk only when no faction village can start near it. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "village_clearance_sets")
    public static void taggedStructuresStayAwayFromFactionVillages(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Holder<StructureSet> villages = set(level, SettlementDiscovery.VILLAGE_SET);
        Holder<StructureSet> pyramids = set(level, BuiltinStructureSets.DESERT_PYRAMIDS);
        int kept = 0;
        int removed = 0;
        for (long seed : SEEDS) {
            ChunkGeneratorStructureState state = state(level, seed, List.of(villages, pyramids));
            for (ChunkPos candidate : candidates(pyramids, seed)) {
                boolean near = state.hasStructureChunkInRange(villages, candidate.x(), candidate.z(),
                        VillageClearance.CHUNKS);
                boolean start = pyramids.value().placement().isStructureChunk(state, candidate.x(), candidate.z());
                helper.assertTrue(start != near, "Seed " + seed + ", chunk " + candidate + ": start " + start
                        + ", faction village near " + near);
                if (start) {
                    kept++;
                } else {
                    removed++;
                }
            }
        }
        helper.assertTrue(removed > 0 && kept > removed,
                "The rule must remove the smaller part of the candidates: " + removed + " of " + (kept + removed));
        helper.succeed();
    }

    /** The rule changes only the sets of the tag, and only when the generator has the faction villages. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "village_clearance_other_sets")
    public static void otherStructuresKeepTheirPlacement(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Holder<StructureSet> villages = set(level, SettlementDiscovery.VILLAGE_SET);
        Holder<StructureSet> pyramids = set(level, BuiltinStructureSets.DESERT_PYRAMIDS);
        Holder<StructureSet> portals = set(level, BuiltinStructureSets.RUINED_PORTALS);
        ChunkGeneratorStructureState withVillages = state(level, SEEDS[0], List.of(villages, portals));
        ChunkGeneratorStructureState noVillages = state(level, SEEDS[0], List.of(pyramids));
        for (ChunkPos candidate : candidates(portals, SEEDS[0])) {
            helper.assertTrue(portals.value().placement().isStructureChunk(withVillages, candidate.x(), candidate.z()),
                    "A set outside the tag must start in " + candidate);
        }
        for (ChunkPos candidate : candidates(pyramids, SEEDS[0])) {
            helper.assertTrue(pyramids.value().placement().isStructureChunk(noVillages, candidate.x(), candidate.z()),
                    "With no faction villages, the set must start in " + candidate);
        }
        helper.succeed();
    }

    /** A feature finds a village or a ring district in its chunk and in the chunks beside it, and not farther. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "village_clearance_features")
    public static void featuresFindTheVillageBesideTheirChunk(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos chunk = ChunkPos.containing(helper.absolutePos(BlockPos.ZERO));
        ChunkAccess access = level.getChunk(chunk.x(), chunk.z());
        Map<Structure, LongSet> references = new HashMap<>(access.getAllReferences());
        for (ResourceKey<Structure> key : Stream.of(Settlements.VILLAGE_STRUCTURE, VillageRings.STRUCTURE).toList()) {
            Structure structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(key).value();
            helper.assertFalse(VillageClearance.touchesVillage(level, chunk), "The test area must have no village");
            try {
                access.addReferenceForStructure(structure, chunk.pack());
                for (int distance = 0; distance <= 2; distance++) {
                    ChunkPos feature = new ChunkPos(chunk.x() + distance, chunk.z() - distance);
                    helper.assertTrue(VillageClearance.touchesVillage(level, feature) == distance <= 1,
                            "Wrong result for " + key + " at " + distance + " chunks");
                }
            } finally {
                access.setAllReferences(references);
            }
        }
        helper.succeed();
    }

    private static Holder<StructureSet> set(ServerLevel level, ResourceKey<StructureSet> key) {
        HolderLookup.RegistryLookup<StructureSet> sets = level.registryAccess()
                .lookupOrThrow(Registries.STRUCTURE_SET);
        return sets.getOrThrow(key);
    }

    /**
     * The structure state of a desert generator with these structure sets. The state keeps only the sets that accept
     * a biome of the generator.
     */
    private static ChunkGeneratorStructureState state(ServerLevel level, long seed,
            List<Holder<StructureSet>> sets) {
        HolderLookup.RegistryLookup<Biome> biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        return ChunkGeneratorStructureState.createForFlat(level.getChunkSource().randomState(), seed,
                new FixedBiomeSource(biomes.getOrThrow(Biomes.DESERT)), sets.stream());
    }

    /** The candidate chunks of a random spread placement in a square of {@link #REGIONS} regions. */
    private static Iterable<ChunkPos> candidates(Holder<StructureSet> set, long seed) {
        RandomSpreadStructurePlacement placement = (RandomSpreadStructurePlacement) set.value().placement();
        int spacing = placement.spacing();
        return Stream.iterate(0, i -> i + 1).limit((long) REGIONS * REGIONS)
                .map(i -> placement.getPotentialStructureChunk(seed, (i % REGIONS - REGIONS / 2) * spacing,
                        (i / REGIONS - REGIONS / 2) * spacing))
                .toList();
    }
}
