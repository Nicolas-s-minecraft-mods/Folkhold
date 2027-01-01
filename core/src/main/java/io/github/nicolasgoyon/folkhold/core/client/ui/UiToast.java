package io.github.nicolasgoyon.folkhold.core.client.ui;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * A toast: a small parchment note at the top right of the screen for some seconds, in place of a chat message for
 * an important event (a warning of a guard, the result of a quest).
 *
 * <p>A mark at the left gives the tone with its color and its glyph. The title has at most {@link #TITLE_LINES} lines,
 * the second text at most {@link #DETAIL_LINES} lines. The texts of the notices fit in these lines in each language of
 * the mod.
 */
public class UiToast implements Toast {
    private static final int WIDTH = 194;
    private static final int TEXT_LEFT = 20;
    /** The size of the mark of the tone. */
    private static final int MARK = 11;
    /** The width of the lines of text, in pixels. */
    public static final int TEXT_WIDTH = WIDTH - TEXT_LEFT - 6;
    /** The maximum number of lines of the title. */
    public static final int TITLE_LINES = 2;
    /** The maximum number of lines of the second text. */
    public static final int DETAIL_LINES = 3;
    private static final long DEFAULT_MILLIS = 5000L;

    private final Component title;
    @Nullable
    private final Component details;
    private final UiTone tone;
    private final long millis;
    private Visibility visibility = Visibility.SHOW;

    /**
     * Makes a toast.
     *
     * @param title   the main text
     * @param details the second text, or null
     * @param tone    the tone of the mark
     * @param millis  the display time, in milliseconds
     */
    public UiToast(Component title, @Nullable Component details, UiTone tone, long millis) {
        this.title = title;
        this.details = details;
        this.tone = tone;
        this.millis = millis;
    }

    /** Shows a toast for 5 seconds. */
    public static void show(Component title, @Nullable Component details, UiTone tone) {
        Minecraft.getInstance().getToastManager().addToast(new UiToast(title, details, tone, DEFAULT_MILLIS));
    }

    private List<FormattedCharSequence> titleLines(Font font) {
        return UiText.wrap(font, title, TEXT_WIDTH, TITLE_LINES);
    }

    private List<FormattedCharSequence> detailLines(Font font) {
        return details == null ? List.of() : UiText.wrap(font, details, TEXT_WIDTH, DETAIL_LINES);
    }

    @Override
    public int width() {
        return WIDTH;
    }

    @Override
    public int height() {
        Font font = Minecraft.getInstance().font;
        return 10 + (titleLines(font).size() + detailLines(font).size()) * UiTheme.LINE;
    }

    @Override
    public Visibility getWantedVisibility() {
        return visibility;
    }

    @Override
    public void update(ToastManager manager, long fullyVisibleForMs) {
        visibility = fullyVisibleForMs >= millis * manager.getNotificationDisplayTimeMultiplier()
                ? Visibility.HIDE : Visibility.SHOW;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, Font font, long fullyVisibleForMs) {
        UiRect rect = new UiRect(0, 0, width(), height());
        UiDraw.box(graphics, rect, UiTheme.PARCHMENT, UiTheme.GILT, false);
        UiRect mark = new UiRect(5, 5, MARK, MARK);
        UiDraw.box(graphics, mark, tone.background(), tone.border(), false);
        graphics.text(font, tone.glyph(), mark.x() + (MARK - font.width(tone.glyph()) + 1) / 2, mark.y() + 2,
                tone.text(), false);
        int y = 5;
        for (FormattedCharSequence line : titleLines(font)) {
            graphics.text(font, line, TEXT_LEFT, y, UiTheme.INK, false);
            y += UiTheme.LINE;
        }
        for (FormattedCharSequence line : detailLines(font)) {
            graphics.text(font, line, TEXT_LEFT, y, UiTheme.INK_MUTED, false);
            y += UiTheme.LINE;
        }
    }
}
