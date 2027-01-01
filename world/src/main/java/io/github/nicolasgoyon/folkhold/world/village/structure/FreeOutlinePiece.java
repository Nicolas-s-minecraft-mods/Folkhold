package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.BuildingType;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Facing;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Gate;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Plaza;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.VillageOutline;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.WallSurface;
import io.github.nicolasgoyon.folkhold.world.registry.ModStructures;
import io.github.nicolasgoyon.folkhold.world.village.VillageGround;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.neoforged.neoforge.common.world.PieceBeardifierModifier;

/**
 * The ground of a village with a free outline. The builders read it for the next wall of the village (see
 * {@link FreeRings}).
 *
 * <p>The piece has no blocks of its own. It covers the lava at the surface of the ground, as the walls of the plan of
 * street pieces (see {@link LavaCoverPiece}): the noise of the terrain does not show a lava lake, thus the plan can put
 * a house next to it.
 */
public final class FreeOutlinePiece extends StructurePiece implements PieceBeardifierModifier {
    /** The values of a gate in the save: cell, direction, height, length of the span and 1 for a bridge. */
    private static final int GATE_VALUES = 5;
    /** The saved values of the kinds of a gate. A gate with no kind is a land gate, or a pier when it has a span. */
    private static final int NO_KIND = 0;
    private static final int BRIDGE = 1;
    private static final int PORT = 2;
    /** The piece covers the lava at this number of blocks above or below the plaza, at most. */
    private static final int LAVA_RANGE = 48;

    private final int minX;
    private final int minZ;
    private final VillageOutline outline;
    private final Style style;

    /**
     * The values of the village for its next wall.
     *
     * @param walls     the number of its walls
     * @param home      the footprint of its new homes
     * @param materials the blocks of its streets
     */
    public record Style(int walls, BuildingType.Footprint home, FreeStreetPiece.Materials materials) {
        /** The values of the village with one more wall. */
        Style grown() {
            return new Style(walls + 1, home, materials);
        }
    }

    /**
     * Makes a piece.
     *
     * @param site    the site of the plan
     * @param outline the ground of the village on this site
     * @param style   the values for the next wall
     */
    public FreeOutlinePiece(VillageSiteGrid site, VillageOutline outline, Style style) {
        this(site.minX(), site.minZ(), outline, style);
    }

    private FreeOutlinePiece(int minX, int minZ, VillageOutline outline, Style style) {
        super(ModStructures.FREE_OUTLINE.get(), 0, box(minX, minZ, outline));
        this.minX = minX;
        this.minZ = minZ;
        this.outline = outline;
        this.style = style;
    }

    /** Loads a piece. */
    public FreeOutlinePiece(CompoundTag tag) {
        super(ModStructures.FREE_OUTLINE.get(), tag);
        this.minX = tag.getIntOr("X", 0);
        this.minZ = tag.getIntOr("Z", 0);
        int size = tag.getIntOr("Size", 1);
        int[] plaza = tag.getIntArray("Plaza").orElse(new int[3]);
        int[] values = tag.getIntArray("Gates").orElse(new int[0]);
        List<WallSurface.Gateway> gates = new ArrayList<>();
        for (int i = 0; i + GATE_VALUES <= values.length; i += GATE_VALUES) {
            Direction side = Direction.from2DDataValue(values[i + 1]);
            Facing out = Arrays.stream(Facing.values()).filter(facing -> FreeStreetPiece.direction(facing) == side)
                    .findFirst().orElseThrow();
            int cell = values[i];
            gates.add(new WallSurface.Gateway(cell, out, values[i + 2], IntStream.rangeClosed(1, values[i + 3])
                    .mapToObj(k -> cell + k * (out.dz() * size + out.dx())).toList(),
                    kind(values[i + 4], values[i + 3])));
        }
        this.outline = new VillageOutline(size, BitSet.valueOf(tag.getLongArray("Cells").orElse(new long[0])),
                new Plaza(plaza[0], plaza[1], plaza[2]), gates);
        int[] home = tag.getIntArray("Home").orElse(new int[] {1, 1});
        this.style = new Style(tag.getIntOr("Walls", 1), new BuildingType.Footprint(home[0], home[1]),
                FreeStreetPiece.Materials.load(tag));
    }

    private static Gate.Kind kind(int value, int span) {
        return switch (value) {
            case BRIDGE -> Gate.Kind.BRIDGE;
            case PORT -> Gate.Kind.PORT;
            default -> span == 0 ? Gate.Kind.LAND : Gate.Kind.PIER;
        };
    }

    private static BoundingBox box(int minX, int minZ, VillageOutline outline) {
        int size = outline.size();
        BitSet cells = outline.cells();
        int lowX = cells.stream().map(cell -> cell % size).min().orElse(0);
        int highX = cells.stream().map(cell -> cell % size).max().orElse(0);
        int y = outline.plaza().height();
        return new BoundingBox(minX + lowX, y, minZ + cells.nextSetBit(0) / size, minX + highX, y,
                minZ + (cells.length() - 1) / size);
    }

    /** The X of the first cell of the outline. */
    int minX() {
        return minX;
    }

    /** The Z of the first cell of the outline. */
    int minZ() {
        return minZ;
    }

    /** The ground of the village. */
    public VillageOutline outline() {
        return outline;
    }

    /** The ground of the village in the coordinates of the level. */
    public VillageGround ground() {
        return new VillageGround(minX, minZ, outline);
    }

    /** The values for the next wall. */
    public Style style() {
        return style;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("X", minX);
        tag.putInt("Z", minZ);
        tag.putInt("Size", outline.size());
        tag.putIntArray("Plaza", new int[] {outline.plaza().x(), outline.plaza().z(), outline.plaza().height()});
        tag.putIntArray("Gates", outline.gates().stream().flatMapToInt(gate -> IntStream.of(gate.cell(),
                FreeStreetPiece.direction(gate.out()).get2DDataValue(), gate.height(), gate.span().size(),
                switch (gate.kind()) {
                    case BRIDGE -> BRIDGE;
                    case PORT -> PORT;
                    default -> NO_KIND;
                })).toArray());
        tag.putLongArray("Cells", outline.cells().toLongArray());
        tag.putInt("Walls", style.walls());
        tag.putIntArray("Home", new int[] {style.home().width(), style.home().depth()});
        style.materials().save(tag);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
            RandomSource random, BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
        BoundingBox area = new BoundingBox(boundingBox.minX(), boundingBox.minY() - LAVA_RANGE, boundingBox.minZ(),
                boundingBox.maxX(), boundingBox.maxY() + LAVA_RANGE, boundingBox.maxZ());
        LavaCoverPiece.cover(level, box, area, ground()::contains, true);
    }

    @Override
    public BoundingBox getBeardifierBox() {
        return boundingBox;
    }

    @Override
    public TerrainAdjustment getTerrainAdjustment() {
        return TerrainAdjustment.NONE;
    }

    @Override
    public int getBeardifierGroundLevelDelta() {
        return 0;
    }

    /** The interface requires this method. The game reads {@link #getBeardifierGroundLevelDelta()}. */
    @Override
    @SuppressWarnings("removal")
    public int getGroundLevelDelta() {
        return getBeardifierGroundLevelDelta();
    }
}
