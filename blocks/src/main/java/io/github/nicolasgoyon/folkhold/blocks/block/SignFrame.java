package io.github.nicolasgoyon.folkhold.blocks.block;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/**
 * The style of the frame of a sign ({@link BuildingSignBlock#FRAME}): the materials of the culture of the village. The
 * models come from {@code tools/pixvox/sign_frames.py}.
 */
public enum SignFrame implements StringRepresentable {
    /** Dark oak and black wrought iron, with a green field. The plaque has a point at its bottom. */
    ASHMARK,
    /** Spruce with carved dragon heads, with a blue field. The plaque has 3 planks. */
    VALEHOLM,
    /** Light birch and brass, with a light field. The plaque has round corners. */
    SUNREACH;

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
