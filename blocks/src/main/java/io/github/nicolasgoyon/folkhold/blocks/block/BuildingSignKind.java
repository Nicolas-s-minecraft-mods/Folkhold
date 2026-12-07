package io.github.nicolasgoyon.folkhold.blocks.block;

import java.util.Locale;

/**
 * The kinds of building signs. Each kind has its own block ({@code building_sign_<name>}). The description
 * {@code tools/pixvox/building_signs.py} makes the resources of each kind: it must have the same kinds. Each sign is a
 * frame with the emblem of its kind ({@code models/emblem/<name>.json}, see {@code tools/pixvox/sign_emblems.py}).
 */
public enum BuildingSignKind {
    /** A house of the inhabitants. */
    HOUSE,
    /** The barracks of the garrison. */
    BARRACKS,
    /** The forge. */
    FORGE,
    /** The storehouse. */
    STOREHOUSE,
    /** The bank. */
    BANK,
    /** The village hall: the plaza of the village heart. */
    HALL,
    /** A farm. */
    FARM,
    /** A market. */
    MARKET,
    /** A windmill, outside the palisade. */
    MILL,
    /** A tavern. Its emblem, a tankard, is the largest emblem of the village. */
    TAVERN,
    /** A church or a chapel. */
    CHURCH,
    /** Stables with no job: a building of the horses of the village. */
    STABLES,
    /** The town hall. */
    TOWN_HALL;

    /** The name in the block id, for example {@code house}. */
    public String serializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The block id path, for example {@code building_sign_house}. */
    public String blockId() {
        return "building_sign_" + serializedName();
    }
}
