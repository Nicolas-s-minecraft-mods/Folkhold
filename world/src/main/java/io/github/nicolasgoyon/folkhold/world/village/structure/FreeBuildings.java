package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Building;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Entry;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.FreePlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Plaza;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Plot;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.StreetSurface;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.WallSurface;
import io.github.nicolasgoyon.folkhold.world.village.VillagePlots;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingChecks;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * The buildings of a plan with a free outline on their plots, with their streets (see {@link FreeStreetPiece}). The
 * generation of the game does not use these pieces.
 *
 * <ul>
 *   <li>A building of any size goes on a plot of its size or larger. Its connector
 *       {@link BuildingChecks#HOUSE_FRONT} is on the entrance side, against the edge of the plot. On a larger plot, the
 *       building is in the middle of this side.</li>
 *   <li>The floor is at the height of the street at the end of the path of the door (see {@link Entry}).</li>
 *   <li>The processor {@link FoundationProcessor} of the building makes a base down to the ground on the low side of a
 *       slope. On the high side, the building clears its box and the ground next to it goes down in steps (see
 *       {@link FreePlan#cuts}).</li>
 *   <li>A spare plot is a terrace for the growth of the village (see {@link FreePlotPiece}).</li>
 *   <li>A building has no terrain adaptation (see {@link CavePiece}).</li>
 * </ul>
 */
public final class FreeBuildings {
    private FreeBuildings() {
    }

    /**
     * The pieces of a plan.
     *
     * @param buildings the buildings, in the order of the plan
     * @param spare     the terraces of the spare plots
     * @param streets   the streets, the paths of the doors and the lamps
     * @param missing   the buildings of the plan with no piece: no building file, or no file that fits the plot
     */
    public record Result(List<PoolElementStructurePiece> buildings, List<FreePlotPiece> spare,
            List<FreeStreetPiece> streets, List<Building> missing) {
        public Result {
            buildings = List.copyOf(buildings);
            spare = List.copyOf(spare);
            streets = List.copyOf(streets);
            missing = List.copyOf(missing);
        }

        /** All the pieces in the order of the generation: the ground first, then the buildings. */
        public List<StructurePiece> pieces() {
            List<StructurePiece> pieces = new ArrayList<>(streets);
            pieces.addAll(spare);
            pieces.addAll(buildings);
            return pieces;
        }
    }

    /**
     * Makes the pieces of the buildings and of the streets of a plan.
     *
     * @param templates the structure templates of the server
     * @param site      the site of the plan
     * @param plan      the plan
     * @param walls     the walls of the plan (see {@link FreeWalls})
     * @param materials the blocks of the streets
     * @param elements  gives the building file of a building, or empty for none
     * @return the pieces
     */
    public static Result of(StructureTemplateManager templates, VillageSiteGrid site, FreePlan plan,
            List<WallSurface> walls, FreeStreetPiece.Materials materials, Function<Building, Optional<StructurePoolElement>> elements) {
        StreetSurface surface = plan.surface();
        List<PoolElementStructurePiece> pieces = new ArrayList<>();
        List<Entry> entries = new ArrayList<>();
        List<Building> missing = new ArrayList<>();
        for (Building building : plan.buildings()) {
            Optional<StructurePoolElement> element = elements.apply(building);
            Plot plot = building.plot();
            Optional<Integer> door = element.flatMap(value -> area(plot, site, 0).door(templates, value, inward(plot),
                    BuildingChecks.HOUSE_FRONT));
            if (door.isEmpty()) {
                missing.add(building);
                continue;
            }
            Entry entry = plan.entry(surface, plot, door.get());
            VillagePlots.Placement placement = VillagePlots.place(templates, element.get(), VillagePlots.Plot.free(
                    area(plot, site, entry.height()), inward(plot), BuildingChecks.HOUSE_FRONT), entry.height())
                    .orElseThrow();
            entries.add(entry);
            pieces.add(new CavePiece(templates, element.get(), placement.origin(), placement.rotation()));
        }
        List<FreePlotPiece> spare = new ArrayList<>();
        for (Plot plot : plan.sparePlots(walls)) {
            Entry entry = plan.spareEntry(surface, plot);
            entries.add(entry);
            spare.add(new FreePlotPiece(area(plot, site, entry.height()), inward(plot), BuildingChecks.HOUSE_FRONT));
        }
        return new Result(pieces, spare, FreeStreetPiece.of(site, plan, surface, entries, walls, materials), missing);
    }

    /**
     * Makes the piece of the plaza, with the heart of the village in its middle. Its floor is at the height of the plaza
     * of the plan.
     *
     * @param templates the structure templates of the server
     * @param site      the site of the plan
     * @param plan      the plan
     * @param plaza     the plaza of the style
     * @return the piece
     */
    public static PoolElementStructurePiece plaza(StructureTemplateManager templates, VillageSiteGrid site, FreePlan plan,
            StructurePoolElement plaza) {
        Plaza place = plan.ground().plaza();
        return new CavePiece(templates, plaza, new BlockPos(site.minX() + place.x(), place.height() - 1,
                site.minZ() + place.z()), Rotation.NONE);
    }

    private static VillagePlots.Area area(Plot plot, VillageSiteGrid site, int floor) {
        int minX = site.minX() + plot.x();
        int minZ = site.minZ() + plot.z();
        return new VillagePlots.Area(minX, minZ, minX + plot.sizeX() - 1, minZ + plot.sizeZ() - 1, floor);
    }

    /** The direction from the street to a plot. */
    private static Direction inward(Plot plot) {
        return FreeStreetPiece.direction(plot.facing()).getOpposite();
    }
}
