package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.world.village.VillageSizes;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.world.level.levelgen.structure.Structure;

/**
 * The largest distance of the blocks of a village from the middle of its start chunk, in blocks.
 *
 * <ul>
 *   <li>A village with a free outline has all its blocks in the ground that its plan reads (see
 *       {@link VillageSiteGrid#MAX_RADIUS}). It has no ring district.</li>
 *   <li>A village with the plan of street pieces has its first wall, then the rings of its tier with their flat terrain
 *       and their piers. The largest shift of its heart counts (see {@link HeartSearch}): the heart of a maritime
 *       village does not move.</li>
 *   <li>A cave village has no ring.</li>
 * </ul>
 */
public final class VillageReach {
    /** The palisade and the outer row of the gates go this number of blocks past the margin of the wall. */
    private static final int WALL_LINE = 2;

    private VillageReach() {
    }

    /**
     * The reach of the village that the world generation can start in a chunk. The method reads the noise of the
     * terrain at the points of the site check, and no chunk.
     *
     * @param structure the village structure
     * @param context   the context of the generation at the start chunk
     * @param level     the start level
     * @return the reach, or empty if no village starts there
     */
    public static OptionalInt at(FortifiedVillageStructure structure, Structure.GenerationContext context, int level) {
        Optional<FortifiedVillageStructure.Start> start = structure.possibleStart(context);
        if (start.isEmpty()) {
            return OptionalInt.empty();
        }
        if (start.get().cave().isPresent()) {
            return OptionalInt.of(firstWall(structure, level, 0));
        }
        return OptionalInt.of(FreeVillage.applies(context, start.get()) ? VillageSiteGrid.MAX_RADIUS
                : streetPlan(structure, level, start.get().maritime()));
    }

    /**
     * The reach of a new village with no known site, in the plan of the world.
     *
     * @param structure the village structure
     * @param level     the start level
     * @param maritime  true for a maritime village
     * @return the reach
     */
    public static int of(FortifiedVillageStructure structure, int level, boolean maritime) {
        return !maritime && VillagePlanVersion.atLeast(PlanVersion.FREE_OUTLINE) ? VillageSiteGrid.MAX_RADIUS
                : streetPlan(structure, level, maritime);
    }

    private static int streetPlan(FortifiedVillageStructure structure, int level, boolean maritime) {
        return firstWall(structure, level, maritime ? 0 : HeartSearch.shift()) + VillageRings.reach(level);
    }

    private static int firstWall(FortifiedVillageStructure structure, int level, int shift) {
        return Math.min(FortifiedVillageStructure.firstRadius(VillageSizes.forLevel(level)) + shift,
                structure.maxDistanceFromCenter()) + structure.wall().margin() + WALL_LINE;
    }
}
