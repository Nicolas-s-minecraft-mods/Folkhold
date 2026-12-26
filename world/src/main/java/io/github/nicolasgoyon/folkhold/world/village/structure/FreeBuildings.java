package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Building;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Entry;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Facing;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.FreePlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Plot;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.StreetSurface;
import io.github.nicolasgoyon.folkhold.world.village.VillagePlots;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingChecks;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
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
     * @param streets   the streets, the paths of the doors and the lamps
     * @param missing   the buildings of the plan with no piece: no building file, or no file that fits the plot
     */
    public record Result(List<PoolElementStructurePiece> buildings, List<FreeStreetPiece> streets,
            List<Building> missing) {
        public Result {
            buildings = List.copyOf(buildings);
            streets = List.copyOf(streets);
            missing = List.copyOf(missing);
        }

        /** All the pieces in the order of the generation: the ground first, then the buildings. */
        public List<StructurePiece> pieces() {
            List<StructurePiece> pieces = new ArrayList<>(streets);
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
     * @param materials the blocks of the streets
     * @param elements  gives the building file of a building, or empty for none
     * @return the pieces
     */
    public static Result of(StructureTemplateManager templates, VillageSiteGrid site, FreePlan plan,
            FreeStreetPiece.Materials materials, Function<Building, Optional<StructurePoolElement>> elements) {
        StreetSurface surface = plan.surface();
        List<PoolElementStructurePiece> pieces = new ArrayList<>();
        List<Entry> entries = new ArrayList<>();
        List<Building> missing = new ArrayList<>();
        for (Building building : plan.buildings()) {
            Optional<StructurePoolElement> element = elements.apply(building);
            Optional<Integer> door = element.flatMap(value -> door(templates, value, building.plot()));
            if (door.isEmpty()) {
                missing.add(building);
                continue;
            }
            Entry entry = plan.entry(surface, building.plot(), door.get());
            VillagePlots.Placement placement = VillagePlots.place(templates, element.get(),
                    connector(building.plot(), site, door.get()), entry.height()).orElseThrow();
            entries.add(entry);
            pieces.add(new CavePiece(templates, element.get(), placement.origin(), placement.rotation()));
        }
        return new Result(pieces, FreeStreetPiece.of(site, plan, surface, entries, plan.walls(surface), materials), missing);
    }

    /**
     * The position of the door of a building on the entrance side of a plot: the number of blocks from the smallest X or
     * Z of the plot. Empty for a building with no connector, or for a building that is larger than the plot.
     */
    private static Optional<Integer> door(StructureTemplateManager templates, StructurePoolElement element, Plot plot) {
        // The connector of the building goes at (0, 0): the box then gives the blocks on each side of the door.
        Direction out = FreeStreetPiece.direction(plot.facing());
        Optional<BoundingBox> box = VillagePlots.place(templates, element, new VillagePlots.Plot(
                BlockPos.ZERO.relative(out), out.getOpposite(), BuildingChecks.HOUSE_FRONT, false), 0)
                .map(VillagePlots.Placement::box);
        if (box.isEmpty() || box.get().getXSpan() > plot.sizeX() || box.get().getZSpan() > plot.sizeZ()) {
            return Optional.empty();
        }
        return Optional.of(plot.facing().dx() == 0 ? (plot.sizeX() - box.get().getXSpan()) / 2 - box.get().minX()
                : (plot.sizeZ() - box.get().getZSpan()) / 2 - box.get().minZ());
    }

    /** The connector of a plot on the world grid: the cell in front of the door. */
    private static VillagePlots.Plot connector(Plot plot, VillageSiteGrid site, int door) {
        Facing facing = plot.facing();
        int x = switch (facing) {
            case EAST -> plot.x() + plot.sizeX();
            case WEST -> plot.x() - 1;
            case NORTH, SOUTH -> plot.x() + door;
        };
        int z = switch (facing) {
            case SOUTH -> plot.z() + plot.sizeZ();
            case NORTH -> plot.z() - 1;
            case EAST, WEST -> plot.z() + door;
        };
        return new VillagePlots.Plot(new BlockPos(site.minX() + x, 0, site.minZ() + z),
                FreeStreetPiece.direction(facing).getOpposite(), BuildingChecks.HOUSE_FRONT, false);
    }
}
