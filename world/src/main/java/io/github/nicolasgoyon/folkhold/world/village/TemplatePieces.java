package io.github.nicolasgoyon.folkhold.world.village;

import io.github.nicolasgoyon.folkhold.world.construction.GhostPlacement;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * The template pieces of a village that a change of the ground must keep. A piece holds the positions of its template
 * with a block, air included. A position of its box with no block (a structure void, for example next to the stair of
 * a tower) has the terrain: it is not a part of the piece.
 *
 * @param boxes  the boxes of the pieces
 * @param blocks the positions of the blocks of all the pieces (see {@link BlockPos#asLong}), or empty when the pieces
 *               hold their full boxes
 */
public record TemplatePieces(List<BoundingBox> boxes, Optional<LongSet> blocks) {
    private static final String STRUCTURE_VOID = "minecraft:structure_void";

    public TemplatePieces {
        boxes = List.copyOf(boxes);
    }

    /** Pieces that hold their full boxes. */
    public static TemplatePieces full(List<BoundingBox> boxes) {
        return new TemplatePieces(boxes, Optional.empty());
    }

    /**
     * The template pieces of a village.
     *
     * @param templates the templates of the level
     * @param reference the reference of the village
     * @return the pieces
     */
    public static TemplatePieces of(StructureTemplateManager templates, VillageReference reference) {
        Map<Identifier, List<BlockPos>> positions = new HashMap<>();
        List<BoundingBox> boxes = new ArrayList<>();
        LongSet blocks = new LongOpenHashSet();
        for (VillageReference.Piece piece : reference.pieces()) {
            Optional<StructureTemplate> template = templates.get(piece.template());
            if (template.isEmpty()) {
                continue;
            }
            StructurePlaceSettings settings = GhostPlacement.settings(piece.rotation(), Mirror.NONE);
            boxes.add(template.get().getBoundingBox(settings, piece.origin()));
            for (BlockPos pos : positions.computeIfAbsent(piece.template(), _ -> positions(template.get()))) {
                blocks.add(StructureTemplate.calculateRelativePosition(settings, pos).offset(piece.origin()).asLong());
            }
        }
        return new TemplatePieces(boxes, Optional.of(blocks));
    }

    /** The positions of a template with a block. */
    private static List<BlockPos> positions(StructureTemplate template) {
        CompoundTag saved = template.save(new CompoundTag());
        ListTag palette = saved.contains("palette") ? saved.getListOrEmpty("palette")
                : saved.getListOrEmpty("palettes").getListOrEmpty(0);
        ListTag blocks = saved.getListOrEmpty("blocks");
        List<BlockPos> positions = new ArrayList<>(blocks.size());
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag block = blocks.getCompoundOrEmpty(i);
            if (!palette.getCompoundOrEmpty(block.getIntOr("state", 0)).getStringOr("Name", "")
                    .equals(STRUCTURE_VOID)) {
                ListTag pos = block.getListOrEmpty("pos");
                positions.add(new BlockPos(pos.getIntOr(0, 0), pos.getIntOr(1, 0), pos.getIntOr(2, 0)));
            }
        }
        return positions;
    }

    /** True if a position is a part of a piece. */
    public boolean contains(BlockPos pos) {
        if (blocks.isPresent()) {
            return blocks.get().contains(pos.asLong());
        }
        for (BoundingBox box : boxes) {
            if (box.isInside(pos)) {
                return true;
            }
        }
        return false;
    }
}
