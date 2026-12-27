package io.github.nicolasgoyon.folkhold.core.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.sim.reputation.ReputationTier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class UiContrastTest {
    private static final int SNOW = 0xF9FEFE;

    private static void assertContrast(double minimum, int color, int background) {
        double ratio = UiContrast.ratio(color, background);
        assertTrue(ratio >= minimum, () -> String.format("%06X on %06X has a contrast of %.2f", color & 0xFFFFFF,
                background & 0xFFFFFF, ratio));
    }

    @Test
    void ratioGoesFromOneToTwentyOne() {
        assertEquals(21.0, UiContrast.ratio(0x000000, 0xFFFFFF), 0.01);
        assertEquals(1.0, UiContrast.ratio(0x5C4730, 0x5C4730), 0.01);
    }

    @Test
    void textsAreReadableOnWood() {
        for (int wood : new int[] {UiTheme.WOOD, UiTheme.WOOD_DARK, UiTheme.WOOD_ROW, UiTheme.WOOD_RAISED}) {
            assertContrast(UiContrast.TEXT, UiTheme.TEXT, wood);
            assertContrast(UiContrast.TEXT, UiTheme.TEXT_MUTED, wood);
            assertContrast(UiContrast.TEXT, UiTheme.GOLD, wood);
        }
    }

    @Test
    void textsAreReadableOnParchment() {
        assertContrast(UiContrast.TEXT, UiTheme.INK, UiTheme.PARCHMENT);
        assertContrast(UiContrast.TEXT, UiTheme.INK_MUTED, UiTheme.PARCHMENT);
    }

    /** The HUD is above the world: snow is the background with the lowest contrast. */
    @Test
    void textsAreReadableOnTheHudAboveSnow() {
        int hud = UiContrast.over(UiTheme.HUD, SNOW);

        assertContrast(UiContrast.TEXT, UiTheme.TEXT, hud);
        assertContrast(UiContrast.TEXT, UiTheme.TEXT_MUTED, hud);
    }

    @Test
    void edgeOfAControlIsVisible() {
        assertContrast(UiContrast.CONTROL, UiTheme.CONTROL_EDGE, UiTheme.WOOD);
        assertContrast(UiContrast.CONTROL, UiTheme.CONTROL_EDGE, UiTheme.WOOD_RAISED);
    }

    @ParameterizedTest
    @EnumSource(UiTone.class)
    void toneIsReadable(UiTone tone) {
        assertContrast(UiContrast.TEXT, tone.text(), tone.background());
    }

    @ParameterizedTest
    @EnumSource(ReputationTier.class)
    void reputationIsReadableOnWood(ReputationTier tier) {
        assertContrast(UiContrast.TEXT, UiReputation.color(tier), UiTheme.WOOD_RAISED);
    }

    @ParameterizedTest
    @ValueSource(ints = {0x000000, 0x9C2F2F, 0x2F4F9C, 0x1F6B3A})
    void readableMakesADarkColorLighter(int color) {
        assertContrast(UiContrast.TEXT, UiContrast.readable(color, UiTheme.WOOD_RAISED), UiTheme.WOOD_RAISED);
    }

    @Test
    void readableKeepsALightColor() {
        assertEquals(0xF2E6CC, UiContrast.readable(0xF2E6CC, UiTheme.WOOD_RAISED));
    }
}
