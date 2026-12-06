package io.github.nicolasgoyon.folkhold.world.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.client.ui.UiRect;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiScreen;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiText;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTheme;
import java.util.List;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The status line of a screen ({@link UiScreen.Frame#statusLine()}) covers no part of the body: the buttons of the
 * body stay visible, for example the Accept button of the quest board. The results of the quest board fit in the
 * line, in English and in French, at the sizes of {@link GuiSizes}.
 */
class StatusLineTest {
    private static final String KEY = "message.folkhold_world.";

    private static List<Component> results() {
        Component deliver = Component.translatable("quest.folkhold_world.delivery", 32,
                Component.translatable("block.minecraft.stone_bricks"));
        return List.of(Component.translatable(KEY + "quest_accepted", deliver),
                Component.translatable(KEY + "quest_abandoned", deliver),
                Component.translatable(KEY + "quest_completed", deliver),
                Component.translatable(KEY + "quest_gone"));
    }

    private static boolean overlaps(UiRect a, UiRect b) {
        return a.x() < b.right() && b.x() < a.right() && a.y() < b.bottom() && b.y() < a.bottom();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void statusLineCoversNoPartOfTheBody(String language) {
        TestFont.use(language);
        for (GuiSizes.Size screen : GuiSizes.ALL) {
            for (boolean subtitle : new boolean[] {false, true}) {
                // The quest board and the heart screen use the preferred size of the base screen.
                UiScreen.Frame frame = UiScreen.frame(screen.width(), screen.height(), 468, 258, subtitle, true);
                UiRect line = frame.statusLine();
                String where = language + " " + screen + ": status " + line + ", body " + frame.body();
                assertFalse(overlaps(line, frame.body()), "The status line covers the body: " + where);
                assertTrue(line.x() >= frame.panel().x() && line.right() <= frame.panel().right()
                        && line.y() >= frame.panel().y() && line.bottom() <= frame.panel().bottom(),
                        "The status line is out of the panel: " + where);
                assertTrue(line.height() >= UiTheme.LINE, "The status line is lower than a line: " + where);
                int textWidth = line.width() - 2 * UiTheme.PADDING;
                for (Component text : results()) {
                    assertTrue(TestFont.width(text) * UiText.MIN_SCALE <= textWidth,
                            "The status line cuts \"" + text.getString() + "\": " + where);
                }
            }
        }
    }
}
