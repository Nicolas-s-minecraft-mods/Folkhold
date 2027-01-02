package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Bridge;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Facing;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.FreePlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Gate;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.GroundPlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Tower;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.WallSurface;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * The walls of a plan with a free outline: the palisade, the gates, the towers, the bridges and the piers (see
 * {@link WallSurface}).
 *
 * <ul>
 *   <li>The palisade is in straight segments of {@link PalisadePiece}, along X where 2 columns or more touch there,
 *       else along Z. A natural barrier has no segment.</li>
 *   <li>A gate is the gate template of the wall, with its first row out of the village. The processors of the wall make
 *       its foundation.</li>
 *   <li>A tower is the tower template of the wall on its flat ground (see {@link FreeStreetPiece}).</li>
 *   <li>A bridge and a pier are a {@link PierPiece} at the level of the gate. A bridge goes to the last cell in front
 *       of the other bank. The deck starts after the outer row of the gate. The bridges and the piers come before the
 *       palisade: a column at the side of a deck replaces the rail there.</li>
 *   <li>A port is a {@link PortPiece} at the level of its gate.</li>
 *   <li>The bridge of a village on 2 banks is a wide {@link PierPiece} in the main street (see {@link #bridge}).</li>
 * </ul>
 */
public final class FreeWalls {
    /** The longest space at a natural barrier that gets columns, in cells. */
    private static final int SHORT_SPACE = 12;

    private FreeWalls() {
    }

    /** The longest space between 2 columns that gets columns in this world, 0 for none (see {@link FreePlan#walls}). */
    static int shortSpace() {
        return VillagePlanVersion.atLeast(PlanVersion.CLOSED_PALISADE) ? SHORT_SPACE : 0;
    }

    /**
     * Makes the pieces of a wall.
     *
     * @param templates the structure templates of the server
     * @param site      the site of the plan
     * @param wall      the wall
     * @param settings  the templates and the blocks of the wall
     * @return the pieces
     */
    public static List<StructurePiece> of(StructureTemplateManager templates, VillageSiteGrid site, WallSurface wall,
            WallSettings settings) {
        List<StructurePiece> pieces = new ArrayList<>();
        for (WallSurface.Gateway gateway : wall.gateways()) {
            deck(site, gateway, settings.pier()).ifPresent(pieces::add);
        }
        pieces.addAll(palisades(site, wall.columns(), settings.palisade()));
        for (WallSurface.Gateway gateway : wall.gateways()) {
            pieces.add(gate(templates, site, gateway, settings));
        }
        for (Tower tower : wall.towers()) {
            pieces.add(template(templates, settings, settings.tower(), new BlockPos(site.x(tower.cell()),
                    tower.height() - 1, site.z(tower.cell())), tower.out()));
        }
        return pieces;
    }

    /** The segments of the palisade: each column is in one segment. */
    private static List<PalisadePiece> palisades(VillageSiteGrid site, Map<Integer, Integer> columns,
            PalisadeBlocks blocks) {
        int size = site.grid().size();
        List<PalisadePiece> pieces = new ArrayList<>();
        Set<Integer> done = new HashSet<>();
        for (int step : new int[] {1, size}) {
            for (int cell : columns.keySet()) {
                List<Integer> run = new ArrayList<>();
                // A run along X stops at the end of the row.
                for (int next = cell; columns.containsKey(next) && !done.contains(next)
                        && (step == size || next / size == cell / size); next += step) {
                    run.add(next);
                }
                if (run.size() > 1 || (step == size && !run.isEmpty())) {
                    done.addAll(run);
                    // The base of a column is the block under the first free block.
                    int[] bases = run.stream().mapToInt(next -> columns.get(next) - 1).toArray();
                    pieces.add(new PalisadePiece(site.x(cell), site.z(cell), step == 1 ? 1 : 0,
                            step == 1 ? 0 : 1, bases,
                            blocks));
                }
            }
        }
        return pieces;
    }

    private static StructurePiece gate(StructureTemplateManager templates, VillageSiteGrid site,
            WallSurface.Gateway gateway, WallSettings settings) {
        Facing out = gateway.out();
        int half = WallSurface.GATE_WIDTH / 2;
        // The X axis of the template goes to the right of the way out.
        BlockPos origin = new BlockPos(site.x(gateway.cell()) + out.dx() + half * out.dz(), gateway.height() - 1,
                site.z(gateway.cell()) + out.dz() - half * out.dx());
        return template(templates, settings, settings.gate(), origin, out);
    }

    private static StructurePiece template(StructureTemplateManager templates, WallSettings settings, Identifier id,
            BlockPos origin, Facing out) {
        StructurePoolElement element = StructurePoolElement.single(id.toString(), settings.processors())
                .apply(StructureTemplatePool.Projection.RIGID);
        return new CavePiece(templates, element, origin, rotation(out));
    }

    private static Rotation rotation(Facing out) {
        return switch (out) {
            case NORTH -> Rotation.NONE;
            case EAST -> Rotation.CLOCKWISE_90;
            case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90;
        };
    }

    /**
     * The bridge in a village on the 2 banks of a river.
     *
     * @param site   the site of the plan
     * @param ground the ground of the plan
     * @param blocks the blocks of the bridge
     * @return the piece, empty for a village on one bank
     */
    public static Optional<PierPiece> bridge(VillageSiteGrid site, GroundPlan ground, PierBlocks blocks) {
        return ground.bridge().map(bridge -> PierPiece.street(site.x(bridge.cell()), site.z(bridge.cell()),
                bridge.out().dx(), bridge.out().dz(), bridge.rows(), bridge.height() - 1, blocks, Bridge.WIDTH / 2));
    }

    /** The Y of the lowest step to the water of a cell: one block under the top block of the water. */
    private static int lowestStep(VillageSiteGrid site, int cell) {
        return site.grid().height(cell) - (site.grid().stilts(cell) ? 3 : 2);
    }

    /**
     * The deck of a bridge, of a pier or of a port, empty for a land gate. The outer row of the gate is on the first
     * cell.
     */
    private static Optional<StructurePiece> deck(VillageSiteGrid site, WallSurface.Gateway gateway, PierBlocks blocks) {
        int length = gateway.span().size() - 1;
        if (length < 1) {
            return Optional.empty();
        }
        int first = gateway.span().get(1);
        // The steps go down to the water in the middle of the span. A crevasse has no steps.
        int middle = gateway.span().get(gateway.span().size() / 2);
        int lowest = site.grid().water(middle) ? lowestStep(site, middle) : PierPiece.NO_STEPS;
        if (gateway.kind() == Gate.Kind.PORT) {
            return Optional.of(new PortPiece(site.x(gateway.cell()), site.z(gateway.cell()), gateway.out().dx(),
                    gateway.out().dz(), gateway.height() - 1, lowest, blocks));
        }
        return Optional.of(new PierPiece(site.x(first), site.z(first), gateway.out().dx(), gateway.out().dz(), length,
                gateway.height() - 1, blocks, lowest, gateway.bridge()));
    }
}
