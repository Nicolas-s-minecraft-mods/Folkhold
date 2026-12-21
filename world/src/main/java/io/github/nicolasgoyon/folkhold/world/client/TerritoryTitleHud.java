package io.github.nicolasgoyon.folkhold.world.client;

import io.github.nicolasgoyon.folkhold.core.client.ui.UiDraw;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiRect;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTheme;
import io.github.nicolasgoyon.folkhold.world.network.TerritoryTitlePayload;
import java.util.Optional;
import java.util.function.ToIntFunction;
import javax.annotation.Nullable;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * The territory banner: when the player enters a territory, a small banner at the top of the screen shows the
 * faction banner, the name of the territory and the tier of the player for some seconds, in place of the vanilla
 * title, which is too large for this information. {@link HudLayout} gives its position: it does not overlap the
 * territory panel and the quest panel.
 */
public final class TerritoryTitleHud {
    private static final long FADE_IN = 400L;
    private static final long STAY = 3000L;
    private static final long FADE_OUT = 900L;
    private static final float TITLE_SCALE = 1.5F;
    private static final int PAD = 6;
    private static final int BANNER_WIDTH = 10;
    private static final int BANNER_HEIGHT = 14;
    /** Under this opacity, the banner is not drawn. */
    private static final float MIN_OPACITY = 0.05F;

    @Nullable
    private static TerritoryTitlePayload current;
    private static long shownAt;

    private TerritoryTitleHud() {
    }

    /** Shows a territory banner. Called by the network handler on the client thread. */
    public static void show(TerritoryTitlePayload payload) {
        current = payload;
        shownAt = System.currentTimeMillis();
    }

    /** Removes the banner. */
    public static void clear() {
        current = null;
    }

    /** The opacity of the banner now, from 0 to 1. */
    private static float opacity(long elapsed) {
        if (elapsed < FADE_IN) {
            return (float) elapsed / FADE_IN;
        }
        if (elapsed < FADE_IN + STAY) {
            return 1.0F;
        }
        return Math.max(0.0F, 1.0F - (float) (elapsed - FADE_IN - STAY) / FADE_OUT);
    }

    private static int withOpacity(int argb, float opacity) {
        int alpha = Math.round(((argb >>> 24) & 0xFF) * opacity);
        return (alpha << 24) | (argb & 0xFFFFFF);
    }

    public static void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        TerritoryTitlePayload payload = current;
        Minecraft minecraft = Minecraft.getInstance();
        if (payload == null || minecraft.options.hideGui) {
            return;
        }
        long elapsed = System.currentTimeMillis() - shownAt;
        if (elapsed > FADE_IN + STAY + FADE_OUT) {
            current = null;
            return;
        }
        float opacity = opacity(elapsed);
        if (opacity < MIN_OPACITY || minecraft.player == null) {
            return;
        }
        Optional<UiRect> rect = HudLayout.current(minecraft, graphics, minecraft.player).title();
        if (rect.isEmpty()) {
            return;
        }
        Font font = minecraft.font;
        boolean banner = payload.factionColor() >= 0;
        int titleWidth = Math.round(font.width(payload.title()) * TITLE_SCALE);
        int titleHeight = Math.round(UiTheme.LINE * TITLE_SCALE);
        int rowWidth = titleWidth + (banner ? BANNER_WIDTH + PAD : 0);
        int rowHeight = Math.max(titleHeight, banner ? BANNER_HEIGHT : 0);
        Component subtitle = payload.subtitle().orElse(null);
        UiRect box = rect.get();

        UiDraw.fill(graphics, box, withOpacity(UiTheme.HUD, opacity));
        UiDraw.hLine(graphics, box.x(), box.bottom() - 1, box.width(), withOpacity(UiTheme.GILT, opacity));
        int x = box.x() + (box.width() - rowWidth) / 2;
        int y = box.y() + PAD;
        if (banner && opacity > 0.5F) {
            UiDraw.banner(graphics, x, y + (rowHeight - BANNER_HEIGHT) / 2, payload.factionColor());
        }
        if (banner) {
            x += BANNER_WIDTH + PAD;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y + (rowHeight - titleHeight) / 2.0F + 1.0F);
        graphics.pose().scale(TITLE_SCALE, TITLE_SCALE);
        graphics.text(font, payload.title(), 0, 0, withOpacity(0xFFFFFFFF, opacity), true);
        graphics.pose().popMatrix();
        if (subtitle != null) {
            int subtitleY = y + rowHeight + 3;
            graphics.text(font, subtitle, box.x() + (box.width() - font.width(subtitle)) / 2, subtitleY,
                    withOpacity(UiTheme.TEXT, opacity), true);
        }
    }

    /**
     * The size of the banner now, or empty when no banner shows.
     *
     * @param font the font
     * @return the size, in pixels of the screen
     */
    static Optional<HudLayout.Size> size(Font font) {
        TerritoryTitlePayload payload = current;
        if (payload == null) {
            return Optional.empty();
        }
        long elapsed = System.currentTimeMillis() - shownAt;
        if (elapsed > FADE_IN + STAY + FADE_OUT || opacity(elapsed) < MIN_OPACITY) {
            return Optional.empty();
        }
        return Optional.of(size(font::width, payload.title(), payload.subtitle(), payload.factionColor() >= 0));
    }

    /**
     * The size of a banner.
     *
     * @param width    the width of a text, in pixels
     * @param title    the name of the territory
     * @param subtitle the second line, if there is one
     * @param banner   true when the banner has the banner of a faction
     * @return the size, in pixels of the screen
     */
    static HudLayout.Size size(ToIntFunction<Component> width, Component title, Optional<Component> subtitle,
            boolean banner) {
        int titleWidth = Math.round(width.applyAsInt(title) * TITLE_SCALE);
        int titleHeight = Math.round(UiTheme.LINE * TITLE_SCALE);
        int rowWidth = titleWidth + (banner ? BANNER_WIDTH + PAD : 0);
        int rowHeight = Math.max(titleHeight, banner ? BANNER_HEIGHT : 0);
        int boxWidth = Math.max(rowWidth, subtitle.map(width::applyAsInt).orElse(0)) + 2 * PAD;
        int boxHeight = PAD + rowHeight + (subtitle.isEmpty() ? 0 : 3 + UiTheme.LINE) + PAD;
        return new HudLayout.Size(boxWidth, boxHeight);
    }
}
