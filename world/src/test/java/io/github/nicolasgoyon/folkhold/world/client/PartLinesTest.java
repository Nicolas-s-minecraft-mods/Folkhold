package io.github.nicolasgoyon.folkhold.world.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.client.ui.UiText;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import org.junit.jupiter.api.Test;

/** A text of parts goes on a new line between two parts, not in a part (see {@link UiText#splitParts}). */
class PartLinesTest {
    private static List<String> lines(Component text, int width) {
        return UiText.splitParts(TestFont.SPLITTER, text, width).stream().map(FormattedText::getString)
                .map(String::strip).toList();
    }

    @Test
    void aLineEndsBetweenTwoParts() {
        int width = TestFont.width("15 émeraudes · +20");
        assertEquals(List.of("15 émeraudes ·", "+20 rép. · +10 XP ·", "384 Pierres"),
                lines(Component.literal("15 émeraudes · +20 rép. · +10 XP · 384 Pierres"),
                        Math.max(width, TestFont.width("+20 rép. · +10 XP · "))));
    }

    @Test
    void aTextThatFitsStaysOnOneLine() {
        assertEquals(List.of("0 / 32 · Baelgorge"), lines(Component.literal("0 / 32 · Baelgorge"), 500));
    }

    @Test
    void aWidePartGoesOnMoreLines() {
        int width = 60;
        List<FormattedText> lines = UiText.splitParts(TestFont.SPLITTER,
                Component.literal("9 em. · a part that is wider than one line"), width);
        assertTrue(lines.size() > 2, "The wide part must go on more lines: " + lines.size());
        lines.forEach(line -> assertTrue(TestFont.width(line.getString().stripTrailing()) <= width,
                "A line is too wide: " + line.getString()));
    }

    @Test
    void theLinesKeepTheStyles() {
        Component text = Component.empty().append(Component.literal("0 / 32").withColor(0x9AD07E))
                .append(Component.literal(" · ")).append(Component.literal("Baelgorge"));
        FormattedText first = UiText.splitParts(TestFont.SPLITTER, text, 60).getFirst();
        Optional<TextColor> color = first.visit((style, string) -> Optional.ofNullable(style.getColor()), Style.EMPTY);
        assertEquals(Optional.of(TextColor.fromRgb(0x9AD07E)), color);
    }
}
