package io.github.nicolasgoyon.folkhold.world.faction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.client.ui.UiContrast;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTheme;
import io.github.nicolasgoyon.folkhold.world.pillager.PillagerFaction;
import java.util.stream.IntStream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** The names of the factions are readable on all the dark backgrounds of the texts. */
class FactionTextColorTest {
    private static final int SNOW = 0xFFFFFF;
    /** The background of a tooltip of the game. */
    private static final int TOOLTIP = 0x100010;

    /** The colors of all the cultures and of the pillagers, and black: the darkest color of a data file. */
    static IntStream colors() {
        return IntStream.concat(Cultures.ALL.stream().mapToInt(Culture::color),
                IntStream.of(PillagerFaction.COLOR, 0x000000));
    }

    @ParameterizedTest
    @MethodSource("colors")
    void theNameIsReadable(int color) {
        int text = FactionVisuals.textColor(color);
        for (int background : new int[] {UiTheme.WOOD_DARK, UiTheme.WOOD_RAISED, TOOLTIP,
                UiContrast.over(UiTheme.HUD, SNOW)}) {
            double ratio = UiContrast.ratio(text, background);
            assertTrue(ratio >= UiContrast.TEXT, () -> "The color %06X gives %06X, with a contrast of %.2f on %06X"
                    .formatted(color, text, ratio, background & 0xFFFFFF));
        }
    }

    @ParameterizedTest
    @MethodSource("colors")
    void aReadableColorDoesNotChange(int color) {
        int text = FactionVisuals.textColor(color);
        assertEquals(text, FactionVisuals.textColor(text));
    }
}
