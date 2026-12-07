package io.github.nicolasgoyon.folkhold.blocks.block;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/**
 * The style of the frame of a sign ({@link BuildingSignBlock#FRAME}): the materials of the culture of the village. The
 * models come from {@code tools/pixvox/sign_frames.py}.
 */
public enum SignFrame implements StringRepresentable {
    /** A dark oak post and a black wrought iron arm with a scroll. */
    ASHMARK,
    /** A spruce post and a spruce arm with a carved dragon head. */
    VALEHOLM,
    /** A light birch post and a brass arm with a round end, under a striped awning. */
    SUNREACH;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
