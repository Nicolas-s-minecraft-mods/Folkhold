package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementDiscovery;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

/**
 * Keeps the other structures and features away from the faction villages.
 *
 * <ul>
 *   <li>A structure set of the tag {@link #AWAY_FROM_VILLAGES} has no start near a possible start of a faction village.
 *   <li>A feature with the placement modifier {@link AwayFromVillagesFilter} does not generate in a faction village or
 *       in a chunk beside it.
 * </ul>
 */
public final class VillageClearance {
    /** The structure sets that have no start near a faction village. */
    public static final TagKey<StructureSet> AWAY_FROM_VILLAGES = TagKey.create(Registries.STRUCTURE_SET,
            Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "away_from_villages"));
    /**
     * The distance in chunks, on the two axes, between a start of these sets and a possible village start. A maritime
     * city goes about 126 blocks from its middle, and the middle can be 15 blocks from the start chunk. The remaining
     * 50 blocks are for the other structure.
     */
    public static final int CHUNKS = 12;
    /** A feature writes blocks in its chunk and in the chunks beside it. */
    private static final int FEATURE_REACH = 1;

    private VillageClearance() {
    }

    /**
     * True if the placement is the placement of a set of {@link #AWAY_FROM_VILLAGES} and a faction village can start
     * at {@link #CHUNKS} chunks or nearer. The check reads the seed only. It gives false when the chunk generator does
     * not generate the faction villages.
     */
    public static boolean isTooClose(ChunkGeneratorStructureState state, StructurePlacement placement, int x, int z) {
        Holder<StructureSet> villages = null;
        boolean away = false;
        for (Holder<StructureSet> set : state.possibleStructureSets()) {
            if (set.is(SettlementDiscovery.VILLAGE_SET)) {
                villages = set;
            } else if (set.value().placement() == placement) {
                away = set.is(AWAY_FROM_VILLAGES);
            }
        }
        return away && villages != null && state.hasStructureChunkInRange(villages, x, z, CHUNKS);
    }

    /** True if a faction village or one of its ring districts is in the chunk or in a chunk beside it. */
    public static boolean touchesVillage(WorldGenLevel level, ChunkPos chunk) {
        Registry<Structure> structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        Structure village = structures.getValue(Settlements.VILLAGE_STRUCTURE);
        Structure ring = structures.getValue(VillageRings.STRUCTURE);
        for (int dx = -FEATURE_REACH; dx <= FEATURE_REACH; dx++) {
            for (int dz = -FEATURE_REACH; dz <= FEATURE_REACH; dz++) {
                ChunkAccess near = level.getChunk(chunk.x() + dx, chunk.z() + dz);
                if (hasReference(near, village) || hasReference(near, ring)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasReference(ChunkAccess chunk, Structure structure) {
        return structure != null && !chunk.getReferencesForStructure(structure).isEmpty();
    }
}
