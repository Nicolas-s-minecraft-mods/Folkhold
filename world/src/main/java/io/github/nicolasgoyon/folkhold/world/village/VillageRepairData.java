package io.github.nicolasgoyon.folkhold.world.village;

import io.github.nicolasgoyon.folkhold.core.data.TagSavedData;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * The blocks of the villages that the repairs keep (see {@link VillageRepairs}), in one level. Saved in the data of
 * the level ({@code folkhold_village_repairs.dat}).
 *
 * <ul>
 *   <li>The blocks that the players placed in a village. When a player breaks such a block, the position is not kept
 *       any more. The construction sites of the builders also keep these blocks.</li>
 *   <li>The boxes of the construction sites of the builders: the new buildings of the village.</li>
 *   <li>The surface blocks of the streets (see {@link StreetBlocks}): the heart records them once.</li>
 *   <li>The content of the template of each piece, and the positions with a block of another content of a template
 *       (see {@link TemplateChanges}).</li>
 * </ul>
 */
public final class VillageRepairData extends SavedData {
    private static final String FILE_ID = "folkhold_village_repairs";
    private static final SavedDataType<VillageRepairData> TYPE =
            TagSavedData.type(FolkholdWorld.MOD_ID, FILE_ID, VillageRepairData::new, VillageRepairData::load,
                    VillageRepairData::save);

    /** The positions of the blocks of the players, for each village heart. */
    private final Map<Long, LongSet> playerBlocks = new HashMap<>();
    /** The boxes of the construction sites, for each village heart. */
    private final Map<Long, List<BoundingBox>> constructions = new HashMap<>();
    /** The surface blocks of the streets, for each village heart. */
    private final Map<Long, Map<BlockPos, BlockState>> streets = new HashMap<>();

    /** The content of the template of each piece, for each village heart. */
    private final Map<Long, Map<VillageReference.Piece, Integer>> contents = new HashMap<>();
    /** The positions with a block of another content of a template, for each village heart. */
    private final Map<Long, LongSet> oldBlocks = new HashMap<>();

    private VillageRepairData() {
    }

    /** The data of a level. The method makes the data when the level has none. */
    public static VillageRepairData get(ServerLevel level) {
        return TagSavedData.get(level, TYPE);
    }

    /**
     * True if the repairs of a village keep a position: a block of a player, or a block of a construction site.
     *
     * @param heart the position of the village heart
     * @param pos   the position
     * @return true if the repairs do not change the position
     */
    public boolean keeps(BlockPos heart, BlockPos pos) {
        LongSet blocks = playerBlocks.get(heart.asLong());
        if (blocks != null && blocks.contains(pos.asLong())) {
            return true;
        }
        List<BoundingBox> boxes = constructions.get(heart.asLong());
        return boxes != null && boxes.stream().anyMatch(box -> box.isInside(pos));
    }

    /**
     * True if a player placed the block at a position of a village. The builders never change such a block.
     *
     * @param heart the position of the village heart
     * @param pos   the position
     * @return true for a block of a player
     */
    public boolean isPlayerBlock(BlockPos heart, BlockPos pos) {
        LongSet blocks = playerBlocks.get(heart.asLong());
        return blocks != null && blocks.contains(pos.asLong());
    }

    /** Records a block that a player placed in a village. */
    public void addPlayerBlock(BlockPos heart, BlockPos pos) {
        if (playerBlocks.computeIfAbsent(heart.asLong(), key -> new LongOpenHashSet()).add(pos.asLong())) {
            setDirty();
        }
    }

    /** Forgets a block of a player: the player broke it. */
    public void removePlayerBlock(BlockPos heart, BlockPos pos) {
        LongSet blocks = playerBlocks.get(heart.asLong());
        if (blocks != null && blocks.remove(pos.asLong())) {
            if (blocks.isEmpty()) {
                playerBlocks.remove(heart.asLong());
            }
            setDirty();
        }
    }

    /** Records the box of a construction site of a village. */
    public void addConstruction(BlockPos heart, BoundingBox box) {
        List<BoundingBox> boxes = constructions.computeIfAbsent(heart.asLong(), key -> new ArrayList<>());
        if (!boxes.contains(box)) {
            boxes.add(box);
            setDirty();
        }
    }

    /**
     * Forgets the box of a construction site of a village: the repairs then cover its blocks, for example a home that
     * grows in place and is a piece of the reference of the village (see {@link VillageGrowth}).
     *
     * @param heart the position of the village heart
     * @param box   the box of the site
     */
    public void removeConstruction(BlockPos heart, BoundingBox box) {
        List<BoundingBox> boxes = constructions.get(heart.asLong());
        if (boxes != null && boxes.remove(box)) {
            if (boxes.isEmpty()) {
                constructions.remove(heart.asLong());
            }
            setDirty();
        }
    }

    /**
     * The box of a construction site of a village that holds a position.
     *
     * @param heart the position of the village heart
     * @param pos   the position
     * @return the first box that holds the position, or empty
     */
    public Optional<BoundingBox> constructionAt(BlockPos heart, BlockPos pos) {
        return constructions.getOrDefault(heart.asLong(), List.of()).stream()
                .filter(box -> box.isInside(pos))
                .findFirst();
    }

    /**
     * The surface blocks of the streets of a village.
     *
     * @param heart the position of the village heart
     * @return the blocks, or empty before the record of the streets
     */
    public Optional<Map<BlockPos, BlockState>> streets(BlockPos heart) {
        return Optional.ofNullable(streets.get(heart.asLong()));
    }

    /** Records the surface blocks of the streets of a village. */
    public void setStreets(BlockPos heart, Map<BlockPos, BlockState> blocks) {
        streets.put(heart.asLong(), Map.copyOf(blocks));
        setDirty();
    }

    /** The saved content of the template of each piece of a village (see {@link VillageRepairs#content}). */
    public Map<VillageReference.Piece, Integer> contents(BlockPos heart) {
        return Collections.unmodifiableMap(contents.getOrDefault(heart.asLong(), Map.of()));
    }

    /** Records the content of the templates of some pieces of a village. */
    public void addContents(BlockPos heart, Map<VillageReference.Piece, Integer> pieces) {
        contents.computeIfAbsent(heart.asLong(), key -> new HashMap<>()).putAll(pieces);
        setDirty();
    }

    /**
     * True if a position of a village has a block of another content of its template (see {@link TemplateChanges}).
     *
     * @param heart the position of the village heart
     * @param pos   the position
     * @return true if the repairs do not change the position
     */
    public boolean isOldBlock(BlockPos heart, BlockPos pos) {
        LongSet blocks = oldBlocks.get(heart.asLong());
        return blocks != null && blocks.contains(pos.asLong());
    }

    /** Records the positions of a village with a block of another content of a template. */
    public void addOldBlocks(BlockPos heart, Set<BlockPos> positions) {
        if (!positions.isEmpty()) {
            LongSet blocks = oldBlocks.computeIfAbsent(heart.asLong(), key -> new LongOpenHashSet());
            positions.forEach(pos -> blocks.add(pos.asLong()));
            setDirty();
        }
    }

    /** Forgets the positions of a new piece of a village: its blocks are the blocks of its template. */
    public void removeOldBlocks(BlockPos heart, Set<BlockPos> positions) {
        LongSet blocks = oldBlocks.get(heart.asLong());
        if (blocks != null && blocks.removeIf(pos -> positions.contains(BlockPos.of(pos)))) {
            if (blocks.isEmpty()) {
                oldBlocks.remove(heart.asLong());
            }
            setDirty();
        }
    }

    /** Forgets the data of a village: the village has no heart any more. */
    public void forget(BlockPos heart) {
        boolean changed = playerBlocks.remove(heart.asLong()) != null;
        changed |= constructions.remove(heart.asLong()) != null;
        changed |= streets.remove(heart.asLong()) != null;
        changed |= contents.remove(heart.asLong()) != null;
        changed |= oldBlocks.remove(heart.asLong()) != null;
        if (changed) {
            setDirty();
        }
    }

    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag villages = new ListTag();
        for (long heart : villageKeys()) {
            CompoundTag village = new CompoundTag();
            village.putLong("Heart", heart);
            LongSet blocks = playerBlocks.get(heart);
            if (blocks != null) {
                village.putLongArray("PlayerBlocks", blocks.toLongArray());
            }
            ListTag boxes = new ListTag();
            for (BoundingBox box : constructions.getOrDefault(heart, List.of())) {
                boxes.add(new IntArrayTag(new int[] {box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(),
                        box.maxZ()}));
            }
            village.put("Constructions", boxes);
            Map<BlockPos, BlockState> streetBlocks = streets.get(heart);
            if (streetBlocks != null) {
                ListTag streetList = new ListTag();
                streetBlocks.forEach((pos, state) -> {
                    CompoundTag street = new CompoundTag();
                    street.putLong("Pos", pos.asLong());
                    street.put("State", NbtUtils.writeBlockState(state));
                    streetList.add(street);
                });
                village.put("Streets", streetList);
            }
            LongSet old = oldBlocks.get(heart);
            if (old != null) {
                village.putLongArray("OldBlocks", old.toLongArray());
            }
            ListTag templates = new ListTag();
            contents.getOrDefault(heart, Map.of()).forEach((piece, content) -> {
                CompoundTag template = new CompoundTag();
                template.putString("Template", piece.template().toString());
                template.putLong("Origin", piece.origin().asLong());
                template.putString("Rotation", piece.rotation().name());
                template.putInt("Content", content);
                templates.add(template);
            });
            village.put("Templates", templates);
            villages.add(village);
        }
        tag.put("Villages", villages);
        return tag;
    }

    private List<Long> villageKeys() {
        Set<Long> keys = new LinkedHashSet<>(playerBlocks.keySet());
        keys.addAll(constructions.keySet());
        keys.addAll(streets.keySet());
        keys.addAll(contents.keySet());
        keys.addAll(oldBlocks.keySet());
        return new ArrayList<>(keys);
    }

    private static VillageRepairData load(CompoundTag tag, HolderLookup.Provider registries) {
        VillageRepairData data = new VillageRepairData();
        ListTag villages = tag.getListOrEmpty("Villages");
        for (int i = 0; i < villages.size(); i++) {
            CompoundTag village = villages.getCompoundOrEmpty(i);
            long heart = village.getLongOr("Heart", 0L);
            long[] blocks = village.getLongArray("PlayerBlocks").orElse(new long[0]);
            if (blocks.length > 0) {
                data.playerBlocks.put(heart, new LongOpenHashSet(blocks));
            }
            ListTag boxes = village.getListOrEmpty("Constructions");
            for (int j = 0; j < boxes.size(); j++) {
                int[] box = boxes.getIntArray(j).orElse(new int[0]);
                if (box.length == 6) {
                    data.constructions.computeIfAbsent(heart, key -> new ArrayList<>())
                            .add(new BoundingBox(box[0], box[1], box[2], box[3], box[4], box[5]));
                }
            }
            if (village.contains("Streets")) {
                Map<BlockPos, BlockState> streetBlocks = new HashMap<>();
                ListTag streetList = village.getListOrEmpty("Streets");
                for (int j = 0; j < streetList.size(); j++) {
                    CompoundTag street = streetList.getCompoundOrEmpty(j);
                    streetBlocks.put(BlockPos.of(street.getLongOr("Pos", 0L)), NbtUtils.readBlockState(
                            registries.lookupOrThrow(Registries.BLOCK), street.getCompoundOrEmpty("State")));
                }
                data.streets.put(heart, streetBlocks);
            }
            long[] old = village.getLongArray("OldBlocks").orElse(new long[0]);
            if (old.length > 0) {
                data.oldBlocks.put(heart, new LongOpenHashSet(old));
            }
            ListTag templates = village.getListOrEmpty("Templates");
            for (int j = 0; j < templates.size(); j++) {
                CompoundTag template = templates.getCompoundOrEmpty(j);
                Identifier id = Identifier.tryParse(template.getStringOr("Template", ""));
                if (id != null) {
                    data.contents.computeIfAbsent(heart, key -> new HashMap<>()).put(new VillageReference.Piece(id,
                            BlockPos.of(template.getLongOr("Origin", 0L)),
                            Rotation.valueOf(template.getStringOr("Rotation", Rotation.NONE.name()))),
                            template.getIntOr("Content", 0));
                }
            }
        }
        return data;
    }
}
