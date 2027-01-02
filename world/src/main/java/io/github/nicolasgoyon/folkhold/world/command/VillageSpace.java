package io.github.nicolasgoyon.folkhold.world.command;

import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementData;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementDiscovery;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.structure.FortifiedVillageStructure;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageReach;
import io.github.nicolasgoyon.folkhold.world.village.structure.VillageRings;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/**
 * The space between a new village of a command and the other villages. The reach of a village is the largest distance
 * of its blocks from its start (see {@link VillageReach}). A start chunk is free when these conditions are true:
 *
 * <ul>
 *   <li>The new village and each settlement are {@link #GAP} blocks apart at least.</li>
 *   <li>In a world that generates structures, the new village and each natural faction village are {@link #GAP} blocks
 *       apart at least. A possible start chunk with no village, for example in the sea, does not count.</li>
 *   <li>In a world that generates structures, no vanilla village can start (placement and biome, see
 *       {@link VillageRings#vanillaBiome}) near enough to touch the new village. A vanilla village stays in
 *       {@link VillageRings#VANILLA_REACH} blocks around its start chunk.</li>
 * </ul>
 *
 * <p>An object keeps the reach of the other villages for one search. All the methods run on the server thread.
 */
final class VillageSpace {
    /** The free blocks between 2 villages. */
    static final int GAP = 16;

    private final ServerLevel level;
    private final FortifiedVillageStructure structure;
    private final Map<String, Village> settled = new HashMap<>();
    private final Map<ChunkPos, OptionalInt> natural = new HashMap<>();

    /** The middle and the reach of a village, in blocks. */
    private record Village(int x, int z, int reach) {
    }

    /**
     * Makes the space of a search.
     *
     * @param level     the Overworld
     * @param structure the village structure
     */
    VillageSpace(ServerLevel level, FortifiedVillageStructure structure) {
        this.level = level;
        this.structure = structure;
    }

    /**
     * True if a village can start in a chunk.
     *
     * @param chunk the start chunk
     * @param reach the reach of the new village, in blocks
     */
    boolean isFree(ChunkPos chunk, int reach) {
        return isFarFromSettlements(chunk, reach) && (!level.structureManager().shouldGenerateStructures()
                || (isFarFromVanilla(chunk, reach) && isFarFromNatural(chunk, reach)));
    }

    private boolean isFarFromSettlements(ChunkPos chunk, int reach) {
        int largest = largestReach();
        for (Settlement settlement : SettlementData.get(level.getServer()).registry().all()) {
            // The reach of a village needs a search on its terrain: only the near settlements have this search. The
            // heart of a village is in the reach of its start.
            if (!isNear(settlement.x() - chunk.getMiddleBlockX(), settlement.z() - chunk.getMiddleBlockZ(), reach,
                    2 * largest)) {
                continue;
            }
            Village other = settled.computeIfAbsent(settlement.id(), _ -> village(settlement));
            if (isNear(other.x() - chunk.getMiddleBlockX(), other.z() - chunk.getMiddleBlockZ(), reach,
                    other.reach())) {
                return false;
            }
        }
        return true;
    }

    /** The place of a settlement. A settlement with no village start can have the rings of its level. */
    private Village village(Settlement settlement) {
        ChunkPos start = new ChunkPos(settlement.startChunkX(), settlement.startChunkZ());
        OptionalInt reach = VillageReach.at(structure, context(start), settlement.level());
        return reach.isPresent() ? new Village(start.getMiddleBlockX(), start.getMiddleBlockZ(), reach.getAsInt())
                : new Village(settlement.x(), settlement.z(), VillageReach.of(structure, settlement.level(), true));
    }

    private boolean isFarFromVanilla(ChunkPos chunk, int reach) {
        Optional<StructureSet> set = sets().getOptional(BuiltinStructureSets.VILLAGES);
        if (set.isEmpty()) {
            return true;
        }
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
        int range = Math.ceilDiv(reach + VillageRings.VANILLA_REACH, 16);
        return ChunkPos.rangeClosed(chunk, range)
                .filter(other -> touchesVanilla(chunk, other, reach))
                .filter(other -> set.get().placement().isStructureChunk(state, other.x(), other.z()))
                .noneMatch(other -> VillageRings.vanillaBiome(set.get(), generator, generator.getBiomeSource(),
                        level.getChunkSource().randomState(), other));
    }

    /** True if the circle of the new village touches the square of a vanilla village. */
    private static boolean touchesVanilla(ChunkPos chunk, ChunkPos vanilla, int reach) {
        long dx = Math.max(0, 16L * Math.abs(vanilla.x() - chunk.x()) - VillageRings.VANILLA_REACH);
        long dz = Math.max(0, 16L * Math.abs(vanilla.z() - chunk.z()) - VillageRings.VANILLA_REACH);
        return dx * dx + dz * dz < (long) reach * reach;
    }

    private boolean isFarFromNatural(ChunkPos chunk, int reach) {
        Optional<StructureSet> set = sets().getOptional(SettlementDiscovery.VILLAGE_SET);
        if (set.isEmpty()) {
            return true;
        }
        ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
        int range = Math.ceilDiv(reach + largestReach() + GAP, 16);
        return ChunkPos.rangeClosed(chunk, range)
                .filter(other -> set.get().placement().isStructureChunk(state, other.x(), other.z()))
                .noneMatch(other -> {
                    OptionalInt found = natural.computeIfAbsent(other, pos -> VillageReach.at(structure, context(pos),
                            Settlements.startLevel(level.getSeed(), pos)));
                    return found.isPresent() && isNear(16L * (other.x() - chunk.x()), 16L * (other.z() - chunk.z()),
                            reach, found.getAsInt());
                });
    }

    /** The largest reach of a village of the world. */
    private int largestReach() {
        int top = LevelTables.get().maxLevel();
        return Math.max(VillageReach.of(structure, top, true), VillageReach.of(structure, top, false));
    }

    private static boolean isNear(long dx, long dz, int reach, int other) {
        long distance = (long) reach + other + GAP;
        return dx * dx + dz * dz < distance * distance;
    }

    private Registry<StructureSet> sets() {
        return level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET);
    }

    /** The context of the generation of a village at a start chunk. */
    Structure.GenerationContext context(ChunkPos chunk) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        return new Structure.GenerationContext(level.registryAccess(), generator, generator.getBiomeSource(),
                level.getChunkSource().randomState(), level.getStructureManager(), level.getSeed(), chunk, level,
                structure.biomes()::contains);
    }
}
