package io.github.nicolasgoyon.folkhold.world.workshop;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * The state of a plot after a look at its blocks.
 *
 * @param box      the box of the building, relative to the plot, or empty for an empty plot
 * @param door     the x of the door marker
 * @param changed  true if the plot is different from the catalogue
 * @param warnings the points that the player must check before the export
 */
public record PlotStatus(Optional<BoundingBox> box, OptionalInt door, boolean changed, List<Warning> warnings) {
    public PlotStatus {
        warnings = List.copyOf(warnings);
    }

    /** A point that the player must check before the export. */
    public enum Warning {
        /** The plot has no building: the export has no file for it. */
        EMPTY,
        /** Some blocks are out of the area of the plot: the export does not have them. */
        OUTSIDE,
        /** The street has no door marker: the export puts the entrance at the middle of the front. */
        NO_DOOR,
        /** The building has no sign of its job or of its type: the village does not find its job post or its kind. */
        NO_SIGN,
        /** The building has blocks of another mod. */
        OTHER_MODS,
        /** The building has another width or depth than in the catalogue: a smaller plot cannot hold it. */
        LARGER,
        /** The other steps of the building have another width or depth. */
        STEPS,
        /** The building has no author, no source or no license that the mod accepts. */
        LICENSE,
        /** The building is higher than the limit of a building file: the game does not load it. */
        TOO_HIGH;

        /** The name of the warning in the export. */
        public String serializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The text of the warning. */
        public Component text() {
            return Component.translatable("folkhold_world.workshop.warning." + serializedName());
        }
    }
}
