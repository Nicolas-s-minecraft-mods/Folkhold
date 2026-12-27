package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.core.data.TagSavedData;
import io.github.nicolasgoyon.folkhold.core.sim.village.WallLayout;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.VillageSizes;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * The villages whose ring districts do not generate: their saved first wall is not the first wall of the layout of
 * the current version of the mod.
 *
 * <ul>
 *   <li>A ring district calculates the layout of its village from the world seed (see {@link VillageRings}). In a
 *       world with the rings, the start chunk of a village keeps the first wall of the version that generated it. When
 *       a later version gives the village another first wall, a district that the world does not have yet gets a ring
 *       around the new first wall: out of line with the saved first wall and with the districts that the world has.
 *   </li>
 *   <li>The reference of a village checks its first wall one time for each server run, before it reads its ring
 *       districts (see {@link #ringPieces}): the palisade columns of the saved start against the palisade columns of
 *       the layout. A village with another first wall goes into the list of the held villages (file
 *       {@code folkhold_ring_holds.dat}): from then on, no ring district of the village generates (see
 *       {@link VillageRingStructure}).</li>
 *   <li>A held village keeps the pieces of its ring districts in its reference only when each palisade column of
 *       these pieces is on a closed wall of the village (see {@link RingPlans#walls}). Else the reference has no
 *       piece of the districts: the builders build the missing rings around the saved first wall at runtime (see
 *       {@link io.github.nicolasgoyon.folkhold.world.village.RingWall}). The blocks of the districts that the world
 *       placed stay in the world.</li>
 *   <li>A village stays held: the check does not remove it from the list.</li>
 *   <li>A village of the command {@code /folkhold village generate} is held as a complete village (see
 *       {@link #holdComplete}). The command places all its ring districts, for its own level and style. The layout of
 *       its start chunk can have another level and another style: the check does not apply to it. Its reference keeps
 *       all the pieces of its districts.</li>
 * </ul>
 */
public final class RingDistrictHolds {
    private static final String FILE_ID = "folkhold_ring_holds";
    /** The start chunks of the held villages. Written on the server thread, read by the threads of the generation. */
    private static final Set<Long> HELD = ConcurrentHashMap.newKeySet();
    /** The start chunks of the held villages that have all their ring districts. Server thread only. */
    private static final Set<Long> COMPLETE = new HashSet<>();
    /** The start chunks that the check read in this server run. Server thread only. */
    private static final Set<Long> CHECKED = new HashSet<>();
    private static volatile Holds data;

    private RingDistrictHolds() {
    }

    /** True if the ring districts of the village of a start chunk do not generate. */
    public static boolean isHeld(ChunkPos start) {
        return HELD.contains(start.pack());
    }

    /** Reads the list of the held villages when the overworld loads. */
    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            data = TagSavedData.get(level,
                    TagSavedData.type(FolkholdWorld.MOD_ID, FILE_ID, Holds::new, Holds::load, Holds::save));
            HELD.clear();
            HELD.addAll(data.starts);
            COMPLETE.clear();
            COMPLETE.addAll(data.complete);
            CHECKED.clear();
        }
    }

    /** Clears the list. */
    public static void onServerStopped(ServerStoppedEvent event) {
        HELD.clear();
        COMPLETE.clear();
        CHECKED.clear();
        data = null;
    }

    /**
     * Holds the village of a start chunk: no ring district of the village generates from now on.
     *
     * @param start the start chunk of the village
     */
    public static void hold(ChunkPos start) {
        HELD.add(start.pack());
        Holds saved = data;
        if (saved != null && saved.starts.add(start.pack())) {
            saved.setDirty();
        }
    }

    /**
     * Holds a village that has all its ring districts: no other ring district of the village generates, and the
     * reference of the village keeps the pieces of its districts with no check of its walls.
     *
     * @param start the start chunk of the village
     */
    public static void holdComplete(ChunkPos start) {
        hold(start);
        COMPLETE.add(start.pack());
        Holds saved = data;
        if (saved != null && saved.complete.add(start.pack())) {
            saved.setDirty();
        }
    }

    /** True if a held village has all its ring districts (see {@link #holdComplete}). */
    public static boolean isComplete(ChunkPos start) {
        return COMPLETE.contains(start.pack());
    }

    /** Removes a village from the list, for the tests. */
    public static void release(ChunkPos start) {
        HELD.remove(start.pack());
        COMPLETE.remove(start.pack());
        CHECKED.remove(start.pack());
        Holds saved = data;
        if (saved != null) {
            boolean held = saved.starts.remove(start.pack());
            boolean complete = saved.complete.remove(start.pack());
            if (held || complete) {
                saved.setDirty();
            }
        }
    }

    /**
     * The pieces of the ring districts of a village for its reference (see the rules of the class). The method
     * checks the first wall of the village one time for each server run.
     *
     * @param level   the level
     * @param start   the start chunk of the village
     * @param village the saved pieces of the village structure
     * @return the pieces of the districts, or no piece
     */
    public static List<StructurePiece> ringPieces(ServerLevel level, ChunkPos start, List<StructurePiece> village) {
        if (VillageRings.enabled() && !isHeld(start) && CHECKED.add(start.pack())
                && VillageSizes.forLevel(Settlements.startLevel(level.getSeed(), start)).rings() > 0
                && !firstWallInLine(level, start, village)) {
            FolkholdWorld.LOGGER.warn("The village in the start chunk {} has another first wall than the layout of this"
                    + " version: its ring districts do not generate", start);
            hold(start);
        }
        List<StructurePiece> rings = VillageRings.generatedPieces(level, start);
        if (rings.isEmpty() || !isHeld(start) || isComplete(start) || onClosedWalls(level, village, rings)) {
            return rings;
        }
        FolkholdWorld.LOGGER.warn("The ring districts of the village in the start chunk {} are not closed walls: the"
                + " reference does not keep them", start);
        return List.of();
    }

    /**
     * True if the saved first wall of a village has the palisade columns of the first wall of its layout in this
     * version. A village that does not start in this version has another first wall.
     *
     * @param level   the level
     * @param start   the start chunk of the village
     * @param village the saved pieces of the village structure
     * @return true when the two first walls have the same palisade columns
     */
    public static boolean firstWallInLine(ServerLevel level, ChunkPos start, List<StructurePiece> village) {
        Optional<Structure> structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .getOptional(Settlements.VILLAGE_STRUCTURE);
        if (structure.isEmpty() || !(structure.get() instanceof FortifiedVillageStructure fortified)) {
            return true;
        }
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        Structure.GenerationContext context = new Structure.GenerationContext(level.registryAccess(), generator,
                generator.getBiomeSource(), level.getChunkSource().randomState(), level.getStructureManager(),
                level.getSeed(), start, level, fortified.biomes()::contains);
        Optional<FortifiedVillageStructure.Start> site = fortified.generatedStart(context);
        if (site.isEmpty()) {
            return false;
        }
        FortifiedVillageStructure.Layout layout = VillageRings.layout(fortified, context, site.get(),
                Settlements.startLevel(level.getSeed(), start));
        return columns(layout.wall()).equals(columns(village));
    }

    /**
     * True if each palisade column of the ring pieces is on a closed wall of the village with these pieces.
     *
     * @param level   the level
     * @param village the saved pieces of the village structure
     * @param rings   the pieces of the ring districts
     * @return true when the rings are closed walls
     */
    public static boolean onClosedWalls(ServerLevel level, List<StructurePiece> village, List<StructurePiece> rings) {
        List<StructurePiece> all = new ArrayList<>(village);
        all.addAll(rings);
        Optional<VillageReference> reference = VillageReference.of(level, all);
        Optional<Structure> structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .getOptional(Settlements.VILLAGE_STRUCTURE);
        if (reference.isEmpty() || structure.isEmpty()
                || !(structure.get() instanceof FortifiedVillageStructure fortified)) {
            return false;
        }
        int spacing = fortified.variantOf(level, village).wall().towerSpacing();
        Set<Long> lines = new LongOpenHashSet();
        for (VillageWall.Wall wall : RingPlans.walls(reference.get(), spacing, RingPlans.worldHeight(level),
                level.getChunkSource().getGenerator().getSeaLevel())) {
            WallLayout layout = wall.layout();
            for (int i = 0; i < layout.ringSize(); i++) {
                WallLayout.Cell cell = layout.ringCell(i);
                lines.add(ChunkPos.pack(cell.x(), cell.z()));
            }
        }
        return lines.containsAll(columns(rings));
    }

    /** The horizontal positions of the palisade columns of some pieces, as {@link ChunkPos#pack(int, int)} values. */
    public static Set<Long> columns(List<StructurePiece> pieces) {
        Set<Long> columns = new HashSet<>();
        for (StructurePiece piece : pieces) {
            if (piece instanceof PalisadePiece palisade) {
                for (int i = 0; i < palisade.bases().length; i++) {
                    columns.add(ChunkPos.pack(palisade.startX() + palisade.stepX() * i,
                            palisade.startZ() + palisade.stepZ() * i));
                }
            }
        }
        return columns;
    }

    /** The list of the held villages in the overworld data ({@code folkhold_ring_holds.dat}). */
    private static final class Holds extends SavedData {
        private final Set<Long> starts = new HashSet<>();
        private final Set<Long> complete = new HashSet<>();

        static Holds load(CompoundTag tag, HolderLookup.Provider registries) {
            Holds holds = new Holds();
            for (long start : tag.getLongArray("Held").orElse(new long[0])) {
                holds.starts.add(start);
            }
            for (long start : tag.getLongArray("Complete").orElse(new long[0])) {
                holds.complete.add(start);
            }
            return holds;
        }

        CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putLongArray("Held", starts.stream().mapToLong(Long::longValue).toArray());
            tag.putLongArray("Complete", complete.stream().mapToLong(Long::longValue).toArray());
            return tag;
        }
    }
}
