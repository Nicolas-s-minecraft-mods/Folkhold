package io.github.nicolasgoyon.folkhold.blocks.block;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/**
 * The form of a sign ({@link BuildingSignBlock#FORM}): the stand or the bar that holds its plaque. The models come from
 * {@code tools/pixvox/sign_frames.py}.
 */
public enum SignForm implements StringRepresentable {
    /** A stand on the ground in front of a building: 2 posts and a bar between them. The plaque hangs from the bar. */
    POST,
    /**
     * A bar that comes out of a wall, as the sign of a shop. The facing of the block points away from the wall. The
     * plaque hangs across the wall.
     */
    WALL,
    /** A bar under the block above. The plaque hangs under the bar. */
    HANGING,
    /**
     * A bar that is flat on a wall, as the sign over the door of an inn. The facing of the block points away from the
     * wall. The front of the plaque has the same facing: a view from straight in front of the wall sees it.
     */
    BOARD;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
