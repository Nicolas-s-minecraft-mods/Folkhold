package io.github.nicolasgoyon.folkhold.core.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * A list of {@link UiRow}: the label in a muted color on the left, the value on the right, one row of two on a
 * lighter stripe. A row with a meter is higher. A heading row is a gold title.
 *
 * <p>When the label and the value fit on one line at the normal size, the row has one line. Else the label wraps on up
 * to {@link #MAX_LABEL_LINES} lines, and the value goes on the next line, at the right. A text that does not fit in
 * these lines ends with "…".
 */
public class UiKeyValueList extends UiList<UiRow> {
    private static final int METER_HEIGHT = 3;
    /** The space between the label and the value on one line. */
    public static final int LABEL_GAP = 6;
    /** The most lines of a label. */
    public static final int MAX_LABEL_LINES = 2;
    /** The space between 2 lines of text of a row. */
    private static final int LINE_STEP = UiTheme.ROW - 2;
    /** The space between the edge of a row and its texts. */
    static final int TEXT_INSET = 3;

    public UiKeyValueList(UiRect rect) {
        super(rect);
    }

    /**
     * The lines of text of a row: 1 when the label and the value fit on one line, else the lines of the label and
     * one line for the value.
     *
     * @param textWidth  the width of the texts of the row
     * @param labelWidth the width of the label
     * @param valueWidth the width of the value
     * @param labelLines the lines of the label when it wraps in the text width
     * @return the lines of text
     */
    public static int textLines(int textWidth, int labelWidth, int valueWidth, int labelLines) {
        if (labelWidth + LABEL_GAP + valueWidth <= textWidth) {
            return 1;
        }
        return Math.clamp(labelLines, 1, MAX_LABEL_LINES) + 1;
    }

    /**
     * The width of the texts of the rows of a list. The width keeps the place of the scroll bar, so that the height
     * of a row does not depend on the scroll bar.
     *
     * @param listWidth the width of the list
     * @return the width of the texts
     */
    public static int textWidth(int listWidth) {
        return listWidth - UiTheme.SCROLL_BAR - 1 - 2 * TEXT_INSET;
    }

    /**
     * The height of a row.
     *
     * @param lines the lines of text of the row (see {@link #textLines})
     * @param meter true when the row has a meter
     * @return the height in pixels
     */
    public static int rowHeight(int lines, boolean meter) {
        int text = UiTheme.ROW + (lines - 1) * LINE_STEP;
        return meter ? text + METER_HEIGHT + 3 : text;
    }

    private int textLines(UiRow row) {
        Font font = Minecraft.getInstance().font;
        int textWidth = textWidth(width);
        return textLines(textWidth, font.width(row.label()), font.width(row.value()),
                font.split(row.label(), textWidth).size());
    }

    @Override
    protected int rowHeight(UiRow row, int index) {
        if (row.heading()) {
            return UiTheme.ROW + 2;
        }
        return rowHeight(textLines(row), row.meter() != null);
    }

    @Override
    protected void renderRow(GuiGraphicsExtractor graphics, UiRow row, int index, UiRect rect, boolean hovered,
            boolean selected, int mouseX, int mouseY) {
        Font font = Minecraft.getInstance().font;
        UiRect text = rect.top(UiTheme.ROW).inset(TEXT_INSET, 0);
        if (row.heading()) {
            UiText.drawLeft(graphics, font, row.label(), new UiRect(text.x(), text.y() + 2, text.width(),
                    UiTheme.ROW), UiTheme.GOLD);
            return;
        }
        if (index % 2 == 0) {
            UiDraw.fill(graphics, rect, UiTheme.WOOD_ROW);
        }
        int y = UiText.textY(text);
        int lines = textLines(row);
        if (lines > 1) {
            int lineY = y;
            for (FormattedCharSequence line : UiText.wrap(font, row.label(), text.width(), lines - 1)) {
                graphics.text(font, line, text.x(), lineY, UiTheme.TEXT_MUTED, false);
                lineY += LINE_STEP;
            }
            UiText.drawRight(graphics, font, row.value(), text.right(), y + (lines - 1) * LINE_STEP, text.width(),
                    UiTheme.TEXT);
        } else {
            int valueWidth = UiText.drawRight(graphics, font, row.value(), text.right(), y,
                    text.width() - Math.min(font.width(row.label()), text.width() * 3 / 5) - LABEL_GAP, UiTheme.TEXT);
            UiText.draw(graphics, font, row.label(), text.x(), y, text.width() - valueWidth - LABEL_GAP,
                    UiTheme.TEXT_MUTED);
        }
        UiMeter meter = row.meter();
        if (meter != null) {
            UiRect bar = new UiRect(text.x(), rect.y() + rowHeight(lines, false) + 1, text.width(),
                    METER_HEIGHT);
            if (meter.segmented()) {
                UiDraw.segments(graphics, bar, meter.max(), meter.value(), meter.lost(), meter.color(),
                        UiTheme.WOOD_INPUT);
            } else {
                UiDraw.bar(graphics, bar, meter.fraction(), UiTheme.WOOD_INPUT, meter.color());
            }
        }
    }

    @Override
    protected Component narration(UiRow row) {
        return Component.empty().append(row.label()).append(" ").append(row.value());
    }
}
