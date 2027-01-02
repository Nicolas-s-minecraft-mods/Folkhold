package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.BuildingType;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Catalogue;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.FreePlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.StreetSurface;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.VillageOutline;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.WallSurface;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.IntBinaryOperator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * The next wall of a village with a free outline (see {@link FreePlan#around}): the wall, its gates and its towers, the
 * streets from the gates of the village to the new gates, and the spare plots between the 2 walls.
 */
public final class FreeRings {
    /** The free cells around the band on the site. */
    private static final int MARGIN = 8;
    private static final String HOME = "home";

    private FreeRings() {
    }

    /**
     * Plans the next wall.
     *
     * @param templates the structure templates of the server
     * @param village   the ground of the village
     * @param settings  the templates and the blocks of the wall
     * @param band      the largest walk from the village to the new wall, in blocks
     * @param towers    the number of new towers. Each new gate has a tower also when this number is lower.
     * @param height    the Y of the top block of the terrain at a position (X, Z), water included
     * @param water     true for a position (X, Z) with water at the top
     * @return the pieces, with the new ground of the village, or empty when the ground has no place for the wall
     */
    public static Optional<List<StructurePiece>> next(StructureTemplateManager templates, FreeOutlinePiece village,
            WallSettings settings, int band, int towers, IntBinaryOperator height,
            BiPredicate<Integer, Integer> water) {
        BoundingBox box = village.getBoundingBox();
        int reach = band + MARGIN;
        VillageSiteGrid site = VillageSiteGrid.of(box.minX() - reach, box.minZ() - reach,
                Math.max(box.getXSpan(), box.getZSpan()) + 2 * reach, height, water);
        VillageOutline outline = village.outline().onto(site.grid().size(), village.minX() - site.minX(),
                village.minZ() - site.minZ());
        FreeOutlinePiece.Style style = village.style();
        Catalogue homes = new Catalogue(List.of(new BuildingType(HOME, style.home(), Optional.empty(), 1, 3,
                BuildingType.Preference.PLAZA, BuildingType.Distances.FREE, BuildingType.Avoid.NONE, Optional.empty(),
                List.of(new BuildingType.Tier(0, 0)))), HOME);
        return FreePlan.around(site.grid(), outline, homes, Map.of(), band).map(plan -> {
            StreetSurface surface = plan.surface();
            List<WallSurface> walls = plan.walls(surface, towers, FreeWalls.shortSpace());
            List<StructurePiece> pieces = new ArrayList<>(FreeBuildings.of(templates, site, plan, walls,
                    style.materials(), _ -> Optional.empty()).pieces());
            walls.forEach(wall -> pieces.addAll(FreeWalls.of(templates, site, wall, settings)));
            pieces.add(new FreeOutlinePiece(site, plan.outline(walls.getLast()), style.grown()));
            return pieces;
        });
    }
}
