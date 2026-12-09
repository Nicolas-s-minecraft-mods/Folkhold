package io.github.nicolasgoyon.folkhold.blocks.block;

import java.util.Locale;
import java.util.Optional;
import net.minecraft.util.StringRepresentable;

/**
 * The size of a sign ({@link BuildingSignBlock#SIZE}). The game scales the frame and the emblem of the sign by
 * {@link #scale()} (see {@link SignGeometry}).
 *
 * <ul>
 *   <li>{@link #SMALL}: one block. A saved sign with no size has this size.</li>
 *   <li>{@link #STANDARD}: the sign of a job building or of a home, about 1.5 blocks.</li>
 *   <li>{@link #LARGE}: the sign of a large facade (tavern, inn, church, market hall, barracks, stables, town hall),
 *       about 2.5 blocks, with a lantern that gives light.</li>
 * </ul>
 */
public enum SignSize implements StringRepresentable {
    SMALL(1.0F, 0),
    STANDARD(1.6F, 0),
    LARGE(2.5F, 13);

    private final float scale;
    private final int light;

    SignSize(float scale, int light) {
        this.scale = scale;
        this.light = light;
    }

    /** The scale of the frame and of the emblem. */
    public float scale() {
        return scale;
    }

    /** The light level of the sign block: the light of the lantern of a large sign. */
    public int light() {
        return light;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The size of a name, or empty for an unknown name. */
    public static Optional<SignSize> byName(String name) {
        for (SignSize size : values()) {
            if (size.getSerializedName().equals(name)) {
                return Optional.of(size);
            }
        }
        return Optional.empty();
    }
}
