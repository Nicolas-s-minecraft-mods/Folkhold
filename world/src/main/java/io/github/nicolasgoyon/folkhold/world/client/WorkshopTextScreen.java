package io.github.nicolasgoyon.folkhold.world.client;

import io.github.nicolasgoyon.folkhold.core.client.ui.UiButton;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiDraw;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiOverlay;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiRect;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiStrings;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiText;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTextField;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTheme;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** A dialog with text fields, above the screen of the building workshop: the name or the origin of a building. */
final class WorkshopTextScreen extends UiOverlay {
    private static final int WIDTH = 260;
    private static final int HEAD = 16;
    private static final int LABEL = 11;
    private static final int MAX_LENGTH = 200;
    private static final int BUTTON = 70;

    /**
     * A text field.
     *
     * @param label the label above the field
     * @param value the text when the dialog opens
     */
    record Field(Component label, String value) {
    }

    private final List<Component> labels;
    private final List<String> values;
    private final Consumer<List<String>> apply;
    private final List<UiRect> rows = new ArrayList<>();
    private UiRect box = new UiRect(0, 0, 0, 0);

    private WorkshopTextScreen(Screen parent, Component title, List<Field> fields, Consumer<List<String>> apply) {
        super(title, parent, 0x60000000);
        this.labels = fields.stream().map(Field::label).toList();
        this.values = new ArrayList<>(fields.stream().map(Field::value).toList());
        this.apply = apply;
    }

    /**
     * Opens a dialog.
     *
     * @param parent the screen behind the dialog
     * @param title  the title
     * @param fields the fields
     * @param apply  gets the texts of the fields, in the same order
     */
    static void open(Screen parent, Component title, List<Field> fields, Consumer<List<String>> apply) {
        Minecraft.getInstance().setScreen(new WorkshopTextScreen(parent, title, fields, apply));
    }

    @Override
    protected void initOverlay() {
        int fieldHeight = LABEL + UiTheme.CONTROL + UiTheme.GAP;
        box = new UiRect(0, 0, width, height).centered(Math.min(WIDTH, width - 2 * UiTheme.SCREEN_MARGIN),
                HEAD + 2 * UiTheme.PADDING + labels.size() * fieldHeight + UiTheme.CONTROL);
        UiRect inner = box.inset(UiTheme.PADDING);
        rows.clear();
        for (int i = 0; i < labels.size(); i++) {
            int index = i;
            UiRect row = new UiRect(inner.x(), box.y() + HEAD + UiTheme.GAP + i * fieldHeight, inner.width(),
                    LABEL + UiTheme.CONTROL);
            rows.add(row);
            UiTextField field = new UiTextField(row.bottomPart(UiTheme.CONTROL), labels.get(i), null);
            field.setMaxLength(MAX_LENGTH);
            field.setValue(values.get(i));
            field.setResponder(text -> values.set(index, text));
            addRenderableWidget(field);
            if (i == 0) {
                setInitialFocus(field);
            }
        }
        UiRect buttons = inner.bottomPart(UiTheme.CONTROL);
        addRenderableWidget(UiButton.primary(buttons.rightPart(BUTTON), UiStrings.OK,
                button -> confirm()));
        addRenderableWidget(UiButton.normal(buttons.beforeRight(BUTTON, UiTheme.GAP).rightPart(BUTTON),
                CommonComponents.GUI_CANCEL, button -> onClose()));
    }

    private void confirm() {
        onClose();
        apply.accept(List.copyOf(values));
    }

    /** Enter in a field is the button OK. */
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isConfirmation() && getFocused() instanceof UiTextField) {
            confirm();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    protected void renderPanel(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        UiDraw.panel(graphics, box);
        UiText.drawLeft(graphics, font, getTitle(), box.inset(UiTheme.PADDING, 2).top(HEAD - 2), UiTheme.GOLD);
        for (int i = 0; i < rows.size(); i++) {
            UiText.draw(graphics, font, labels.get(i), rows.get(i).x(), rows.get(i).y() + 1, rows.get(i).width(),
                    UiTheme.TEXT_MUTED);
        }
    }
}
