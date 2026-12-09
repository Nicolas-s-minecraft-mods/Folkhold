package io.github.nicolasgoyon.folkhold.blocks.block;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/**
 * The form of the frame of a sign ({@link BuildingSignBlock#FORM}). The emblem of the sign hangs under the arm of the
 * frame. The models come from {@code tools/pixvox/sign_frames.py}.
 */
public enum SignForm implements StringRepresentable {
    /** A post on a foot with an arm at the top: a sign on the ground in front of a building. */
    POST,
    /**
     * An arm that comes out of a wall, as the sign of a shop. The facing of the block points away from the wall. The
     * emblem hangs across the wall.
     */
    WALL,
    /** A short bar under the block above. The emblem hangs under the bar. */
    HANGING,
    /**
     * A flat board on a wall, as the sign over the door of an inn. The facing of the block points away from the wall.
     * The emblem is on the front face of the board: a view from straight in front of the wall sees it.
     */
    BOARD;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
