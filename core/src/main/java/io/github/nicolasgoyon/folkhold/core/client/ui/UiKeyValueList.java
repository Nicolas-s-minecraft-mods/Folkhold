package io.github.nicolasgoyon.folkhold.core.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * A list of {@link UiRow}: the label in a muted color on the left, the value on the right, one row of two on a
 * lighter stripe. A row with a meter is higher. A heading row is a gold title.
 *
 * <p>When the label and the value fit on one line at the normal size, the row has one line. Else the value goes on a
 * second line, at the right. A text that does not fit in the full width ends with "…".
 */
public class UiKeyValueList extends UiList<UiRow> {
    private static final int METER_HEIGHT = 3;
    /** The space between the label and the value on one line. */
    public static final int LABEL_GAP = 6;
    /** The space between the edge of a row and its texts. */
    static final int TEXT_INSET = 3;

    public UiKeyValueList(UiRect rect) {
        super(rect);
    }

    /**
     * Tells if a row needs 2 lines: the label and the value do not fit on one line.
     *
     * @param textWidth  the width of the texts of the row
     * @param labelWidth the width of the label
     * @param valueWidth the width of the value
     * @return true when the value goes on a second line
     */
    public static boolean twoLines(int textWidth, int labelWidth, int valueWidth) {
        return labelWidth + LABEL_GAP + valueWidth > textWidth;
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
     * @param twoLines true when the row has 2 lines (see {@link #twoLines})
     * @param meter    true when the row has a meter
     * @return the height in pixels
     */
    public static int rowHeight(boolean twoLines, boolean meter) {
        int text = twoLines ? 2 * UiTheme.ROW - 2 : UiTheme.ROW;
        return meter ? text + METER_HEIGHT + 3 : text;
    }

    private boolean twoLines(UiRow row) {
        Font font = Minecraft.getInstance().font;
        return twoLines(textWidth(width), font.width(row.label()), font.width(row.value()));
    }

    @Override
    protected int rowHeight(UiRow row, int index) {
        if (row.heading()) {
            return UiTheme.ROW + 2;
        }
        return rowHeight(twoLines(row), row.meter() != null);
    }

    @Override
    protected void renderRow(GuiGraphics graphics, UiRow row, int index, UiRect rect, boolean hovered,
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
        boolean twoLines = twoLines(row);
        if (twoLines) {
            UiText.draw(graphics, font, row.label(), text.x(), y, text.width(), UiTheme.TEXT_MUTED);
            UiText.drawRight(graphics, font, row.value(), text.right(), y + UiTheme.ROW - 2, text.width(),
                    UiTheme.TEXT);
        } else {
            int valueWidth = UiText.drawRight(graphics, font, row.value(), text.right(), y,
                    text.width() - Math.min(font.width(row.label()), text.width() * 3 / 5) - LABEL_GAP, UiTheme.TEXT);
            UiText.draw(graphics, font, row.label(), text.x(), y, text.width() - valueWidth - LABEL_GAP,
                    UiTheme.TEXT_MUTED);
        }
        UiMeter meter = row.meter();
        if (meter != null) {
            UiRect bar = new UiRect(text.x(), rect.y() + rowHeight(twoLines, false) + 1, text.width(),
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
