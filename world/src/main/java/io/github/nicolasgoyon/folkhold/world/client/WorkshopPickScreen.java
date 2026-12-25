package io.github.nicolasgoyon.folkhold.world.client;

import io.github.nicolasgoyon.folkhold.core.client.ui.UiDraw;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiList;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiOverlay;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiRect;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiText;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTextField;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTheme;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * A choice in a long list, above the screen of the building workshop: a search field and a list that scrolls. A click
 * on a row selects it and closes the choice. A click out of the panel, or Escape, closes the choice with no change.
 *
 * @param <T> the type of the values
 */
final class WorkshopPickScreen<T> extends UiOverlay {
    private static final int WIDTH = 240;
    private static final int ROW = 14;
    private static final int HEAD = 16;

    /**
     * A value of the list.
     *
     * @param value   the value
     * @param label   the text of the row
     * @param current true for the current value
     */
    record Choice<T>(T value, Component label, boolean current) {
    }

    private final List<Choice<T>> choices;
    private final Component empty;
    private final Consumer<T> select;
    private String text = "";
    private UiRect box = new UiRect(0, 0, 0, 0);

    private WorkshopPickScreen(Screen parent, Component title, Component empty, List<Choice<T>> choices,
            Consumer<T> select) {
        super(title, parent, 0x60000000);
        this.choices = List.copyOf(choices);
        this.empty = empty;
        this.select = select;
    }

    /**
     * Opens a choice.
     *
     * @param parent  the screen behind the choice
     * @param title   the title
     * @param empty   the text of a list with no value
     * @param choices the values
     * @param select  gets the value that the player selects
     */
    static <T> void open(Screen parent, Component title, Component empty, List<Choice<T>> choices,
            Consumer<T> select) {
        Minecraft.getInstance().setScreen(new WorkshopPickScreen<>(parent, title, empty, choices, select));
    }

    @Override
    protected void initOverlay() {
        int most = height - 4 * UiTheme.SCREEN_MARGIN;
        int wanted = HEAD + UiTheme.CONTROL + 3 * UiTheme.PADDING + Math.max(3, choices.size()) * ROW;
        box = new UiRect(0, 0, width, height).centered(Math.min(WIDTH, width - 2 * UiTheme.SCREEN_MARGIN),
                Math.min(wanted, most));
        UiRect inner = box.inset(UiTheme.PADDING);
        UiRect searchRow = inner.belowTop(HEAD - UiTheme.PADDING, UiTheme.GAP).top(UiTheme.CONTROL);
        Component hint = Component.translatable("screen.folkhold_world.workshop.search");
        UiTextField search = new UiTextField(searchRow, hint, hint);
        ChoiceList list = new ChoiceList(new UiRect(inner.x(), searchRow.bottom() + UiTheme.GAP, inner.width(),
                inner.bottom() - searchRow.bottom() - UiTheme.GAP));
        search.setValue(text);
        search.setResponder(value -> {
            text = value;
            list.setItems(visible());
        });
        list.setSelectable(true);
        list.setEmptyText(empty);
        list.setItems(visible());
        addRenderableWidget(search);
        addRenderableWidget(list);
        setInitialFocus(search);
    }

    private List<Choice<T>> visible() {
        String part = text.trim().toLowerCase(Locale.ROOT);
        return choices.stream().filter(choice -> choice.label().getString().toLowerCase(Locale.ROOT).contains(part))
                .toList();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!box.contains(event.x(), event.y())) {
            onClose();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    protected void renderPanel(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        UiDraw.panel(graphics, box);
        UiText.drawLeft(graphics, font, getTitle(), box.inset(UiTheme.PADDING, 2).top(HEAD - 2), UiTheme.GOLD);
    }

    /** The list of the values. */
    private final class ChoiceList extends UiList<Choice<T>> {
        ChoiceList(UiRect rect) {
            super(rect);
        }

        @Override
        protected int rowHeight(Choice<T> item, int index) {
            return ROW;
        }

        @Override
        protected void renderRow(GuiGraphicsExtractor graphics, Choice<T> item, int index, UiRect rect,
                boolean hovered, boolean selected, int mouseX, int mouseY) {
            UiDraw.fill(graphics, rect, hovered ? UiTheme.WOOD_HOVER : index % 2 == 0 ? UiTheme.WOOD_ROW
                    : UiTheme.WOOD_DARK);
            UiText.drawLeft(graphics, font, item.label(), rect.inset(UiTheme.PADDING, 0),
                    item.current() ? UiTheme.GOLD : UiTheme.TEXT);
        }

        @Override
        protected boolean onRowClick(Choice<T> item, int index, UiRect rect, double mouseX, double mouseY) {
            WorkshopPickScreen.this.onClose();
            select.accept(item.value());
            return true;
        }

        @Override
        protected Component narration(Choice<T> item) {
            return item.label();
        }
    }
}
