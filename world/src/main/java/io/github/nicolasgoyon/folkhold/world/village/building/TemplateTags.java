package io.github.nicolasgoyon.folkhold.world.village.building;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Changes of a structure tag: the NBT of a vanilla structure file, with {@code size}, {@code palette}, {@code blocks}
 * and {@code entities}. The building files of another source than the structure script get these changes before the
 * game uses them (see {@link BuildingTemplates}).
 *
 * <ul>
 *   <li>{@link #clean}: the forbidden blocks become air, and the entities go. A door connector stays.</li>
 *   <li>{@link #markers}: the structure blocks in the mode DATA with a text {@code folkhold:<marker>} give the
 *       positions of the markers. They become air.</li>
 *   <li>{@link #addConnector}: the door connector of the building at its entrance (see {@link BuildingChecks}).</li>
 *   <li>{@link #setBlock}: a block at a position, for example a sign.</li>
 * </ul>
 *
 * <p>A structure with a list {@code palettes} (more than one palette) uses the first palette.
 */
public final class TemplateTags {
    /** The blocks that a building file cannot have. They become air. */
    public static final Set<String> FORBIDDEN = Set.of("minecraft:command_block", "minecraft:chain_command_block",
            "minecraft:repeating_command_block", "minecraft:structure_block", "minecraft:jigsaw", "minecraft:spawner",
            "minecraft:trial_spawner", "minecraft:barrier", "minecraft:light");
    /** The start of the text of a marker in a structure block. */
    public static final String MARKER = "folkhold:";
    private static final String STRUCTURE_BLOCK = "minecraft:structure_block";
    private static final String JIGSAW = "minecraft:jigsaw";
    private static final String AIR = "minecraft:air";

    private TemplateTags() {
    }

    /**
     * An empty structure tag.
     *
     * @param width       the size along x
     * @param height      the size along y
     * @param depth       the size along z
     * @param dataVersion the data version of the blocks
     * @return the tag, with an empty palette, no block and no entity
     */
    public static CompoundTag empty(int width, int height, int depth, int dataVersion) {
        CompoundTag tag = new CompoundTag();
        ListTag size = new ListTag();
        size.add(IntTag.valueOf(width));
        size.add(IntTag.valueOf(height));
        size.add(IntTag.valueOf(depth));
        tag.put("size", size);
        tag.put("palette", new ListTag());
        tag.put("blocks", new ListTag());
        tag.put("entities", new ListTag());
        tag.putInt("DataVersion", dataVersion);
        return tag;
    }

    /** The size of a structure. */
    public static Vec3i size(CompoundTag tag) {
        ListTag size = tag.getList("size", Tag.TAG_INT);
        return new Vec3i(size.getInt(0), size.getInt(1), size.getInt(2));
    }

    /** True if a structure has a palette that this class can change. */
    public static boolean hasPalette(CompoundTag tag) {
        return tag.contains("palette", Tag.TAG_LIST) || tag.contains("palettes", Tag.TAG_LIST);
    }

    /**
     * Makes the forbidden blocks air and removes the entities.
     *
     * @param tag the structure tag, changed in place
     * @return one warning for each kind of change, with the count
     */
    public static List<String> clean(CompoundTag tag) {
        List<String> warnings = new ArrayList<>();
        Map<String, Integer> removed = new TreeMap<>();
        for (CompoundTag block : blocks(tag)) {
            String name = palette(tag).getCompound(block.getInt("state")).getString("Name");
            boolean connector = name.equals(JIGSAW)
                    && block.getCompound("nbt").getString("name").equals(BuildingChecks.HOUSE_FRONT.toString());
            if (FORBIDDEN.contains(name) && !isMarker(tag, block) && !connector) {
                setBlock(tag, pos(block), state(AIR, Map.of()), null);
                removed.merge(name, 1, Integer::sum);
            }
        }
        removed.forEach((name, count) -> warnings.add("removed " + count + " forbidden blocks " + name));
        ListTag entities = tag.getList("entities", Tag.TAG_COMPOUND);
        if (!entities.isEmpty()) {
            warnings.add("removed " + entities.size() + " entities");
            tag.put("entities", new ListTag());
        }
        return warnings;
    }

    /**
     * The markers of a structure: the structure blocks in the mode DATA with a text that starts with {@value #MARKER}.
     * Each marker becomes air.
     *
     * @param tag the structure tag, changed in place
     * @return the position of each marker, by its name with no {@value #MARKER} (for example {@code entrance}). For 2
     *         markers with the same name, the first marker in the order of the blocks.
     */
    public static Map<String, BlockPos> markers(CompoundTag tag) {
        Map<String, BlockPos> markers = new LinkedHashMap<>();
        for (CompoundTag block : blocks(tag)) {
            if (isMarker(tag, block)) {
                String text = block.getCompound("nbt").getString("metadata").trim();
                markers.putIfAbsent(text.substring(MARKER.length()), pos(block));
                setBlock(tag, pos(block), state(AIR, Map.of()), null);
            }
        }
        return markers;
    }

    /**
     * True if a structure has a jigsaw block with a name.
     *
     * @param tag  the structure tag
     * @param name the name of the connector
     */
    public static boolean hasConnector(CompoundTag tag, String name) {
        for (CompoundTag block : blocks(tag)) {
            if (palette(tag).getCompound(block.getInt("state")).getString("Name").equals(JIGSAW)
                    && block.getCompound("nbt").getString("name").equals(name)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Puts a door connector at the entrance of a building: a jigsaw block that faces the side of the entrance. The
     * jigsaw becomes the block of the position after the placement.
     *
     * @param tag  the structure tag, changed in place
     * @param pos  the position of the entrance
     * @param side the side of the entrance
     * @param name the name of the connector
     */
    public static void addConnector(CompoundTag tag, BlockPos pos, Direction side, String name) {
        CompoundTag nbt = new CompoundTag();
        nbt.putString("id", JIGSAW);
        nbt.putString("name", name);
        nbt.putString("target", "minecraft:empty");
        nbt.putString("pool", "minecraft:empty");
        nbt.putString("final_state", stateString(blockState(tag, pos)));
        nbt.putString("joint", "rollable");
        nbt.putInt("placement_priority", 0);
        nbt.putInt("selection_priority", 0);
        setBlock(tag, pos, state(JIGSAW, Map.of("orientation", side.getSerializedName() + "_up")), nbt);
    }

    /**
     * The block state at a position: an entry of the palette, or air for a position with no block.
     *
     * @param tag the structure tag
     * @param pos the position
     * @return the state, with {@code Name} and maybe {@code Properties}
     */
    public static CompoundTag blockState(CompoundTag tag, BlockPos pos) {
        for (CompoundTag block : blocks(tag)) {
            if (pos(block).equals(pos)) {
                return palette(tag).getCompound(block.getInt("state")).copy();
            }
        }
        return state(AIR, Map.of());
    }

    /**
     * True if the block at a position has a name.
     *
     * @param tag  the structure tag
     * @param pos  the position
     * @param name the block id
     */
    public static boolean isBlock(CompoundTag tag, BlockPos pos, String name) {
        return blockState(tag, pos).getString("Name").equals(name);
    }

    /**
     * The positions of the blocks with a name.
     *
     * @param tag  the structure tag
     * @param name the block id
     * @return the positions, in the order of the blocks
     */
    public static List<BlockPos> find(CompoundTag tag, String name) {
        List<BlockPos> found = new ArrayList<>();
        for (CompoundTag block : blocks(tag)) {
            if (palette(tag).getCompound(block.getInt("state")).getString("Name").equals(name)) {
                found.add(pos(block));
            }
        }
        return found;
    }

    /**
     * Sets a block at a position: the state goes into the palette, and the block entry of the position changes. A
     * position with no entry gets one.
     *
     * @param tag   the structure tag, changed in place
     * @param pos   the position, in the box of the structure
     * @param state the block state, with {@code Name} and maybe {@code Properties}
     * @param nbt   the data of the block entity, or null for no block entity
     */
    public static void setBlock(CompoundTag tag, BlockPos pos, CompoundTag state, @Nullable CompoundTag nbt) {
        ListTag palette = palette(tag);
        int index = -1;
        for (int i = 0; i < palette.size(); i++) {
            if (palette.getCompound(i).equals(state)) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            palette.add(state.copy());
            index = palette.size() - 1;
            ListTag palettes = tag.getList("palettes", Tag.TAG_LIST);
            for (int i = 1; i < palettes.size(); i++) {
                palettes.getList(i).add(state.copy());
            }
        }
        ListTag blocks = tag.getList("blocks", Tag.TAG_COMPOUND);
        CompoundTag entry = null;
        for (int i = 0; i < blocks.size(); i++) {
            if (pos(blocks.getCompound(i)).equals(pos)) {
                entry = blocks.getCompound(i);
                break;
            }
        }
        if (entry == null) {
            entry = new CompoundTag();
            ListTag position = new ListTag();
            position.add(IntTag.valueOf(pos.getX()));
            position.add(IntTag.valueOf(pos.getY()));
            position.add(IntTag.valueOf(pos.getZ()));
            entry.put("pos", position);
            blocks.add(entry);
            tag.put("blocks", blocks);
        }
        entry.putInt("state", index);
        if (nbt == null) {
            entry.remove("nbt");
        } else {
            entry.put("nbt", nbt.copy());
        }
    }

    /**
     * Sets a property of the block state at a position. The block keeps its block entity data. A position with no
     * block does not change.
     *
     * @param tag   the structure tag, changed in place
     * @param pos   the position
     * @param key   the name of the property
     * @param value the value of the property
     */
    public static void setProperty(CompoundTag tag, BlockPos pos, String key, String value) {
        for (CompoundTag block : blocks(tag)) {
            if (pos(block).equals(pos)) {
                CompoundTag state = palette(tag).getCompound(block.getInt("state")).copy();
                CompoundTag properties = state.getCompound("Properties");
                properties.putString(key, value);
                state.put("Properties", properties);
                setBlock(tag, pos, state, block.contains("nbt") ? block.getCompound("nbt") : null);
                return;
            }
        }
    }

    /**
     * A block state tag.
     *
     * @param name       the block id
     * @param properties the properties
     * @return the tag, with {@code Name} and {@code Properties} when there are properties
     */
    public static CompoundTag state(String name, Map<String, String> properties) {
        CompoundTag state = new CompoundTag();
        state.putString("Name", name);
        if (!properties.isEmpty()) {
            CompoundTag values = new CompoundTag();
            new TreeMap<>(properties).forEach(values::putString);
            state.put("Properties", values);
        }
        return state;
    }

    /** The text of a block state, as in a command: {@code name[key=value,...]}. */
    public static String stateString(CompoundTag state) {
        StringBuilder text = new StringBuilder(state.getString("Name"));
        CompoundTag properties = state.getCompound("Properties");
        if (!properties.isEmpty()) {
            List<String> values = properties.getAllKeys().stream().sorted()
                    .map(key -> key + "=" + properties.getString(key)).toList();
            text.append('[').append(String.join(",", values)).append(']');
        }
        return text.toString();
    }

    /**
     * The side of the box that has a position on its edge, or empty for a position inside the box. The north side
     * comes first, then the south, the west and the east.
     *
     * @param pos  the position
     * @param size the size of the box
     */
    public static Optional<Direction> edge(BlockPos pos, Vec3i size) {
        for (Direction side : List.of(Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST)) {
            if (BuildingFiles.onSide(pos, side, size.getX(), size.getZ())) {
                return Optional.of(side);
            }
        }
        return Optional.empty();
    }

    private static boolean isMarker(CompoundTag tag, CompoundTag block) {
        if (!palette(tag).getCompound(block.getInt("state")).getString("Name").equals(STRUCTURE_BLOCK)) {
            return false;
        }
        CompoundTag nbt = block.getCompound("nbt");
        return nbt.getString("mode").equals("DATA") && nbt.getString("metadata").trim().startsWith(MARKER);
    }

    private static List<CompoundTag> blocks(CompoundTag tag) {
        ListTag blocks = tag.getList("blocks", Tag.TAG_COMPOUND);
        List<CompoundTag> list = new ArrayList<>();
        for (int i = 0; i < blocks.size(); i++) {
            list.add(blocks.getCompound(i));
        }
        return list;
    }

    private static ListTag palette(CompoundTag tag) {
        if (tag.contains("palettes", Tag.TAG_LIST)) {
            return tag.getList("palettes", Tag.TAG_LIST).getList(0);
        }
        if (!tag.contains("palette", Tag.TAG_LIST)) {
            tag.put("palette", new ListTag());
        }
        return tag.getList("palette", Tag.TAG_COMPOUND);
    }

    private static BlockPos pos(CompoundTag block) {
        ListTag pos = block.getList("pos", Tag.TAG_INT);
        return new BlockPos(pos.getInt(0), pos.getInt(1), pos.getInt(2));
    }
}
