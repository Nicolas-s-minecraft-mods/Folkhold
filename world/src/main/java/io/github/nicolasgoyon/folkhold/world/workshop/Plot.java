package io.github.nicolasgoyon.folkhold.world.workshop;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * The data of a plot of the workshop: the building that it has, and the state of its blocks when the workshop placed
 * them. The world keeps the plots in {@link WorkshopData}.
 */
public final class Plot {
    private static final int NO_DOOR = -1;

    private final int index;
    private Definition definition;
    /** True for a building that the catalogue does not have: a player made it. */
    private boolean created;
    /** The box of the building at the last look, relative to the plot. */
    private Optional<BoundingBox> box = Optional.empty();
    /** The hash of the blocks and the door marker when the workshop placed the building. */
    private long baseHash;
    private OptionalInt baseDoor = OptionalInt.empty();
    /** The door marker at the last look. */
    private OptionalInt door = OptionalInt.empty();
    /** The checksum of the structure file that the workshop placed. */
    private long template;
    /** The hash of the blocks at the last export, or 0. */
    private long exportHash;
    /** True if the plot was different from the catalogue at the last look. */
    private boolean changed;
    /** The warnings of the last look. The world does not save them. */
    private List<PlotStatus.Warning> warnings = List.of();

    public Plot(int index, Definition definition, boolean created) {
        this.index = index;
        this.definition = definition;
        this.created = created;
        this.changed = created;
    }

    public int index() {
        return index;
    }

    public Definition definition() {
        return definition;
    }

    public void setDefinition(Definition value) {
        definition = value;
    }

    public boolean isCreated() {
        return created;
    }

    public Optional<BoundingBox> box() {
        return box;
    }

    public void setBox(Optional<BoundingBox> value) {
        box = value;
    }

    public boolean isChanged() {
        return changed;
    }

    void setChanged(boolean value) {
        changed = value;
    }

    public List<PlotStatus.Warning> warnings() {
        return warnings;
    }

    void setWarnings(List<PlotStatus.Warning> value) {
        warnings = List.copyOf(value);
    }

    /** The door marker at the last look. */
    public OptionalInt door() {
        return door;
    }

    void setDoor(OptionalInt value) {
        door = value;
    }

    long template() {
        return template;
    }

    long exportHash() {
        return exportHash;
    }

    void setExportHash(long value) {
        exportHash = value;
    }

    /** Makes the current blocks the blocks of the catalogue building. */
    void setBase(PlotArea.Content content, long templateChecksum) {
        baseHash = content.hash();
        baseDoor = content.door();
        door = content.door();
        warnings = List.of();
        template = templateChecksum;
        exportHash = 0;
        created = false;
        changed = false;
    }

    /** True if the blocks and the door are the ones of the catalogue building. */
    boolean isBase(PlotArea.Content content) {
        return !created && content.hash() == baseHash && content.door().equals(baseDoor);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Index", index);
        tag.put("Definition", definition.save());
        tag.putBoolean("Created", created);
        box.ifPresent(value -> tag.putIntArray("Box", new int[] {value.minX(), value.minY(), value.minZ(),
                value.maxX(), value.maxY(), value.maxZ()}));
        tag.putLong("Hash", baseHash);
        tag.putInt("Door", baseDoor.orElse(NO_DOOR));
        tag.putLong("Template", template);
        tag.putLong("Exported", exportHash);
        tag.putBoolean("Changed", changed);
        return tag;
    }

    public static Plot load(CompoundTag tag) {
        Plot plot = new Plot(tag.getIntOr("Index", 0), Definition.load(tag.getCompoundOrEmpty("Definition")),
                tag.getBooleanOr("Created", false));
        int[] corners = tag.getIntArray("Box").orElse(new int[0]);
        if (corners.length == 6) {
            plot.box = Optional.of(new BoundingBox(corners[0], corners[1], corners[2], corners[3], corners[4],
                    corners[5]));
        }
        plot.baseHash = tag.getLongOr("Hash", 0L);
        int door = tag.getIntOr("Door", NO_DOOR);
        plot.baseDoor = door == NO_DOOR ? OptionalInt.empty() : OptionalInt.of(door);
        plot.door = plot.baseDoor;
        plot.template = tag.getLongOr("Template", 0L);
        plot.exportHash = tag.getLongOr("Exported", 0L);
        plot.changed = tag.getBooleanOr("Changed", false);
        return plot;
    }
}
