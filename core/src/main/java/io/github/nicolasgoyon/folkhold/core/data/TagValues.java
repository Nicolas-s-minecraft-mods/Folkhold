package io.github.nicolasgoyon.folkhold.core.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Reads and writes the save data of an entity or a block entity as one {@link CompoundTag}. Use it for save data
 * that has many entries in the tag format.
 */
public final class TagValues {
    private TagValues() {
    }

    /**
     * Writes all the entries of a tag into the save data.
     *
     * @param output the save data
     * @param tag    the entries to write
     */
    public static void write(ValueOutput output, CompoundTag tag) {
        for (String key : tag.keySet()) {
            Tag value = tag.get(key);
            if (value != null) {
                output.store(key, ExtraCodecs.NBT, value);
            }
        }
    }

    /**
     * Reads all the entries of the save data.
     *
     * @param input the save data
     * @return a tag with all the entries, empty if the save data cannot be read
     */
    public static CompoundTag read(ValueInput input) {
        CompoundTag tag = new CompoundTag();
        for (String key : input.keySet()) {
            input.read(key, ExtraCodecs.NBT).ifPresent(value -> tag.put(key, value));
        }
        return tag;
    }
}
