package io.github.nicolasgoyon.folkhold.world.village;

import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * The gates of the walls of a village, from its structure pieces (see {@link VillageReference.Piece}). A gate is a
 * template piece with the name {@value #GATE}. The outside of this template is to the north. A wall can be near the
 * heart, and its gate can be on each side of the heart: the piece gives the way out.
 *
 * <p>The fence gates of the other template pieces are yard gates: the stalls of a stable, the pens, the fields. They
 * are not gates of a wall (see {@link #isYardGate}).
 */
public final class WallGates {
    /** The name of the template of a gate, the last part of its id. */
    public static final String GATE = "gate";
    /** No gate: a village with no structure pieces. */
    public static final WallGates NONE = new WallGates(List.of(), Set.of());
    /** A pier starts at this horizontal distance from the box of its gate or nearer, in blocks. */
    private static final int PIER_DISTANCE = 2;

    private final List<Gate> gates;
    private final Set<BlockPos> yardGates;

    private record Gate(BoundingBox box, Direction out) {
    }

    private WallGates(List<Gate> gates, Set<BlockPos> yardGates) {
        this.gates = List.copyOf(gates);
        this.yardGates = Set.copyOf(yardGates);
    }

    /**
     * The gates of a village.
     *
     * @param level     the level: it gives the templates
     * @param reference the reference of the village
     * @return the gates
     */
    public static WallGates of(ServerLevel level, VillageReference reference) {
        StructureTemplateManager templates = level.getStructureManager();
        List<Gate> gates = new ArrayList<>();
        List<VillageReference.Piece> others = new ArrayList<>();
        for (VillageReference.Piece piece : reference.pieces()) {
            if (isGate(piece.template())) {
                templates.get(piece.template()).ifPresent(template -> gates.add(new Gate(template.getBoundingBox(
                        new StructurePlaceSettings().setRotation(piece.rotation()), piece.origin()),
                        piece.rotation().rotate(Direction.NORTH))));
            } else {
                others.add(piece);
            }
        }
        Set<BlockPos> yardGates = new HashSet<>();
        VillageRepairs.expectedBlocks(level, new VillageReference(others)).forEach((pos, state) -> {
            if (state.getBlock() instanceof FenceGateBlock) {
                yardGates.add(pos);
            }
        });
        return new WallGates(gates, yardGates);
    }

    /** The gates of the village of a heart, {@link #NONE} with no heart at the position. */
    static WallGates of(ServerLevel level, BlockPos heart) {
        return level.getBlockEntity(heart) instanceof VillageHeartBlockEntity entity ? entity.wallGates(level) : NONE;
    }

    /** True if a template is a gate of a wall: the last part of its id is {@value #GATE}. */
    static boolean isGate(Identifier template) {
        String path = template.getPath();
        return path.equals(GATE) || path.endsWith("/" + GATE);
    }

    /**
     * The direction out of the village at a position in a gate.
     *
     * @param pos the position of a fence gate
     * @return the direction, or empty for a position that is not in a gate of a wall
     */
    public Optional<Direction> out(BlockPos pos) {
        return gates.stream().filter(gate -> gate.box().isInside(pos)).map(Gate::out).findFirst();
    }

    /**
     * True if a position is a fence gate of a piece that is not a gate of a wall, for example a stall of a stable.
     *
     * @param pos the position of a fence gate
     * @return true for a yard gate
     */
    public boolean isYardGate(BlockPos pos) {
        return yardGates.contains(pos) && out(pos).isEmpty();
    }

    /**
     * The direction of a pier: the direction out of the village at the gate where the pier starts.
     *
     * @param pier the box of the pier or of the port
     * @return the direction, or empty for a pier that does not start at a gate of a wall
     */
    public Optional<Direction> outOf(BoundingBox pier) {
        return gates.stream().filter(gate -> gate.box().inflatedBy(PIER_DISTANCE).intersects(pier))
                .filter(gate -> pier.getCenter().subtract(gate.box().getCenter()).get(gate.out().getAxis())
                        * gate.out().getAxisDirection().getStep() > 0)
                .map(Gate::out).findFirst();
    }
}
