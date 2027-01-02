package io.github.nicolasgoyon.folkhold.world.network;

import io.github.nicolasgoyon.folkhold.world.workshop.Definition;
import io.github.nicolasgoyon.folkhold.world.workshop.Plot;
import io.github.nicolasgoyon.folkhold.world.workshop.PlotStatus.Warning;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * A plot of the building workshop, for the client.
 *
 * @param index      the index of the plot
 * @param definition the definition of the building
 * @param created    true for a building that the catalogue does not have
 * @param changed    true if the plot is different from the catalogue
 * @param box        the box of the building, relative to the plot
 * @param door       the x of the door marker, relative to the plot
 * @param warnings   the points to check before the export
 */
public record WorkshopEntry(int index, Definition definition, boolean created, boolean changed,
        Optional<BoundingBox> box, OptionalInt door, List<Warning> warnings) {
    public WorkshopEntry {
        warnings = List.copyOf(warnings);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, WorkshopEntry> STREAM_CODEC = StreamCodec.of(
            WorkshopEntry::write, WorkshopEntry::read);

    /** The state of a plot at its last look. */
    public static WorkshopEntry of(Plot plot) {
        return new WorkshopEntry(plot.index(), plot.definition(), plot.isCreated(), plot.isChanged(), plot.box(),
                plot.door(), plot.warnings());
    }

    /** The width of the building, or 0 for an empty plot. */
    public int width() {
        return box.map(BoundingBox::getXSpan).orElse(0);
    }

    /** The depth of the building, or 0 for an empty plot. */
    public int depth() {
        return box.map(BoundingBox::getZSpan).orElse(0);
    }

    /** The height of the building, or 0 for an empty plot. */
    public int height() {
        return box.map(BoundingBox::getYSpan).orElse(0);
    }

    private static void write(RegistryFriendlyByteBuf buf, WorkshopEntry entry) {
        buf.writeVarInt(entry.index);
        buf.writeNbt(entry.definition.save());
        buf.writeBoolean(entry.created);
        buf.writeBoolean(entry.changed);
        buf.writeBoolean(entry.box.isPresent());
        entry.box.ifPresent(box -> {
            buf.writeVarInt(box.minX());
            buf.writeVarInt(box.minY());
            buf.writeVarInt(box.minZ());
            buf.writeVarInt(box.maxX());
            buf.writeVarInt(box.maxY());
            buf.writeVarInt(box.maxZ());
        });
        buf.writeVarInt(entry.door.orElse(-1));
        buf.writeCollection(entry.warnings, (out, warning) -> out.writeEnum(warning));
    }

    private static WorkshopEntry read(RegistryFriendlyByteBuf buf) {
        int index = buf.readVarInt();
        CompoundTag tag = buf.readNbt();
        Definition definition = Definition.load(tag == null ? new CompoundTag() : tag);
        boolean created = buf.readBoolean();
        boolean changed = buf.readBoolean();
        Optional<BoundingBox> box = buf.readBoolean() ? Optional.of(new BoundingBox(buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()))
                : Optional.empty();
        int door = buf.readVarInt();
        List<Warning> warnings = buf.readList(in -> in.readEnum(Warning.class));
        return new WorkshopEntry(index, definition, created, changed, box, door < 0 ? OptionalInt.empty()
                : OptionalInt.of(door), warnings);
    }
}
