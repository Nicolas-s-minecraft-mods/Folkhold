package io.github.nicolasgoyon.folkhold.core.client.ui;

import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * A bar of tabs. The active tab is lighter, with a gold line on top and a gold text.
 *
 * <ul>
 *   <li>A click on a tab selects it. The left and right arrow keys select the previous or the next tab (see
 *       {@link UiScreen#setSectionTabs(UiTabs)}).</li>
 *   <li>Each tab is as wide as its label. If the labels do not fit in one row, the tabs go on more rows (see
 *       {@link #rows(int[], int, int, int)}): the caller gives the height of these rows. Then each row fills the
 *       width.</li>
 *   <li>If the labels do not fit in the rows, the tabs share the width of one row. A label that does not fit is
 *       smaller or ends with "…", and the pointer on its tab shows the full label.</li>
 * </ul>
 */
public class UiTabs extends AbstractWidget {
    private static final int DEFAULT_PADDING = 6;

    private int padding = DEFAULT_PADDING;
    private List<Component> labels;
    private int selected;
    private final IntConsumer onSelect;

    /**
     * Makes a tab bar.
     *
     * @param rect     the position and the size
     * @param labels   the labels of the tabs
     * @param selected the index of the selected tab
     * @param onSelect called with the index of a newly selected tab
     */
    public UiTabs(UiRect rect, List<Component> labels, int selected, IntConsumer onSelect) {
        super(rect.x(), rect.y(), rect.width(), rect.height(), Component.empty());
        this.labels = List.copyOf(labels);
        this.selected = labels.isEmpty() ? 0 : Math.max(0, Math.min(selected, labels.size() - 1));
        this.onSelect = onSelect;
    }

    /** Sets the space on each side of a label, for a narrow tab bar. */
    public UiTabs setPadding(int padding) {
        this.padding = Math.max(1, padding);
        return this;
    }

    /** The index of the selected tab. */
    public int selected() {
        return selected;
    }

    /** Changes the labels, for example a count in a label. */
    public void setLabels(List<Component> labels) {
        this.labels = List.copyOf(labels);
        this.selected = labels.isEmpty() ? 0 : Math.min(selected, labels.size() - 1);
    }

    /**
     * Selects a tab. Nothing changes for an index out of the tabs.
     *
     * @param index the index of the tab
     * @return true if the selection changed
     */
    public boolean select(int index) {
        if (index < 0 || index >= labels.size() || index == selected) {
            return false;
        }
        selected = index;
        onSelect.accept(index);
        return true;
    }

    /** Selects the next tab (+1) or the previous tab (-1). */
    public boolean move(int delta) {
        return select(selected + delta);
    }

    /**
     * The number of rows for the labels: the fewest rows, up to a maximum, where each label fits at its full size.
     *
     * @param labelWidths the width of each label, in pixels
     * @param width       the width of the tab bar
     * @param padding     the space on each side of a label
     * @param maxRows     the maximum number of rows (1 or more)
     * @return the number of rows, or 1 if the labels do not fit in the maximum number of rows
     */
    public static int rows(int[] labelWidths, int width, int padding, int maxRows) {
        for (int rows = 1; rows <= Math.min(maxRows, Math.max(1, labelWidths.length)); rows++) {
            if (widest(split(labelWidths, padding, rows), labelWidths, padding) <= width) {
                return rows;
            }
        }
        return 1;
    }

    /**
     * The rectangles of the tabs. The labels go in order on the rows. With one row, each tab is as wide as its label.
     * With more rows, each row fills the width: the tabs of a row share its free space. A row that does not fit gives
     * the same width to each tab.
     *
     * @param labelWidths the width of each label, in pixels
     * @param area        the tab bar
     * @param padding     the space on each side of a label
     * @param rows        the number of rows (see {@link #rows(int[], int, int, int)})
     * @return the rectangle of each tab
     */
    public static List<UiRect> layout(int[] labelWidths, UiRect area, int padding, int rows) {
        int count = Math.max(1, Math.min(rows, labelWidths.length));
        int[] starts = split(labelWidths, padding, count);
        List<UiRect> rects = new ArrayList<>();
        for (int row = 0; row < count; row++) {
            int start = starts[row];
            int end = row + 1 < count ? starts[row + 1] : labelWidths.length;
            UiRect line = area.row(row, count, 0);
            int natural = 0;
            for (int i = start; i < end; i++) {
                natural += labelWidths[i] + 2 * padding;
            }
            int tabs = end - start;
            if (natural > line.width()) {
                for (int i = 0; i < tabs; i++) {
                    rects.add(line.column(i, tabs, 0));
                }
                continue;
            }
            // One row keeps the labels at their width. More rows fill the width, so the rows make one block.
            int free = count > 1 ? line.width() - natural : 0;
            int x = line.x();
            for (int i = 0; i < tabs; i++) {
                int extra = free / tabs + (i < free % tabs ? 1 : 0);
                int tabWidth = labelWidths[start + i] + 2 * padding + extra;
                rects.add(new UiRect(x, line.y(), tabWidth, line.height()));
                x += tabWidth;
            }
        }
        return rects;
    }

    /** The first label of each row: the split with the narrowest widest row. */
    private static int[] split(int[] labelWidths, int padding, int rows) {
        int[] best = new int[rows];
        int[] current = new int[rows];
        int[] bestWidth = {Integer.MAX_VALUE};
        split(labelWidths, padding, rows, 1, 0, current, best, bestWidth);
        return best;
    }

    private static void split(int[] labelWidths, int padding, int rows, int row, int start, int[] current,
            int[] best, int[] bestWidth) {
        if (row == rows) {
            int widest = widest(current, labelWidths, padding);
            if (widest < bestWidth[0]) {
                bestWidth[0] = widest;
                System.arraycopy(current, 0, best, 0, rows);
            }
            return;
        }
        for (int next = start + 1; next <= labelWidths.length - (rows - row); next++) {
            current[row] = next;
            split(labelWidths, padding, rows, row + 1, next, current, best, bestWidth);
        }
    }

    /** The width of the widest row of a split. */
    private static int widest(int[] starts, int[] labelWidths, int padding) {
        int widest = 0;
        for (int row = 0; row < starts.length; row++) {
            int end = row + 1 < starts.length ? starts[row + 1] : labelWidths.length;
            int sum = 0;
            for (int i = starts[row]; i < end; i++) {
                sum += labelWidths[i] + 2 * padding;
            }
            widest = Math.max(widest, sum);
        }
        return widest;
    }

    /**
     * The number of rows for labels in a font (see {@link #rows(int[], int, int, int)}).
     *
     * @param font    the font
     * @param labels  the labels
     * @param width   the width of the tab bar
     * @param padding the space on each side of a label
     * @param maxRows the maximum number of rows
     * @return the number of rows
     */
    public static int rows(Font font, List<Component> labels, int width, int padding, int maxRows) {
        return rows(widths(font, labels), width, padding, maxRows);
    }

    private static int[] widths(Font font, List<Component> labels) {
        return labels.stream().mapToInt(font::width).toArray();
    }

    /** The rectangle of each tab. */
    private List<UiRect> tabs(Font font) {
        int[] widths = widths(font, labels);
        int rows = Math.max(1, height / UiTheme.CONTROL);
        return layout(widths, new UiRect(getX(), getY(), width, height), padding, rows(widths, width, padding, rows));
    }

    private UiRect tab(int index, Font font) {
        return tabs(font).get(index);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        Font font = Minecraft.getInstance().font;
        List<UiRect> rects = tabs(font);
        for (int i = 0; i < labels.size(); i++) {
            if (rects.get(i).contains(event.x(), event.y())) {
                select(i);
                return;
            }
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_LEFT) {
            return move(-1);
        }
        if (event.key() == GLFW.GLFW_KEY_RIGHT) {
            return move(1);
        }
        return false;
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        Font font = Minecraft.getInstance().font;
        UiDraw.fill(graphics, new UiRect(getX(), getY(), width, height), UiTheme.WOOD_DARK);
        List<UiRect> rects = tabs(font);
        for (int i = 0; i < labels.size(); i++) {
            UiRect rect = rects.get(i);
            boolean active = i == selected;
            boolean hovered = rect.contains(mouseX, mouseY);
            if (active) {
                UiDraw.fill(graphics, rect, UiTheme.WOOD_TAB);
                UiDraw.hLine(graphics, rect.x(), rect.y(), rect.width(), UiTheme.GOLD);
            } else if (hovered) {
                UiDraw.fill(graphics, rect, UiTheme.WOOD_ROW);
            }
            UiText.drawCentered(graphics, font, labels.get(i), rect.inset(2, 0),
                    active ? UiTheme.GOLD : hovered ? UiTheme.TEXT : UiTheme.TEXT_MUTED);
            if (hovered && UiText.isCut(font, labels.get(i), rect.width() - 4)) {
                graphics.setTooltipForNextFrame(labels.get(i), mouseX, mouseY);
            }
        }
        if (isFocused() && Minecraft.getInstance().getLastInputType().isKeyboard() && !labels.isEmpty()) {
            UiDraw.dashedOutline(graphics, tab(selected, font).inset(-1), UiTheme.GOLD);
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        if (!labels.isEmpty()) {
            output.add(NarratedElementType.TITLE, labels.get(selected));
        }
    }
}
