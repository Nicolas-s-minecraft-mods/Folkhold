package io.github.nicolasgoyon.folkhold.world.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.client.ui.UiRect;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiScreen;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiStrings;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTheme;
import io.github.nicolasgoyon.folkhold.core.sim.quest.QuestKind;
import io.github.nicolasgoyon.folkhold.core.sim.reputation.ReputationTier;
import io.github.nicolasgoyon.folkhold.world.network.QuestDetail;
import io.github.nicolasgoyon.folkhold.world.quest.QuestOfferDetails;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The detail panel and the column of the active quests of the quest board ({@link QuestBoardScreen}) cut no text:
 * the reward, the failure and the second text of a quest go on more lines. The texts are the English and French texts
 * of the mod, with the widths of the vanilla font ({@link TestFont}), at the sizes of {@link GuiSizes}.
 */
class QuestBoardLayoutTest {
    private static final String QUEST = "quest.folkhold_world.";

    /** The names of the items in the language of the test: the tests have no French texts of the game. */
    private static Component item(String language, String english, String french) {
        return Component.literal(language.equals("fr_fr") ? french : english);
    }

    /** A long reward: emeralds, reputation, experience and 2 items. */
    private static Component reward(String language) {
        MutableComponent text = Component.translatable(QUEST + "reward", 172, 20);
        List<Component> parts = List.of(Component.translatable(QUEST + "reward.experience", 10),
                Component.translatable(QUEST + "reward.item", 4, item(language, "Bread", "Pain")),
                Component.translatable(QUEST + "reward.item", 2, item(language, "Iron Ingot", "Lingot de fer")));
        for (Component part : parts) {
            text = Component.translatable(QUEST + "reward.more", text, part);
        }
        return text;
    }

    private static List<QuestDetail> details(String language, QuestKind kind) {
        List<QuestDetail> lines = new ArrayList<>(QuestOfferDetails.lines(new QuestOfferDetails.Facts(kind, 60, 1200,
                48, Component.literal("Dagscar"), 2, 3, ReputationTier.FRIEND, reward(language), Optional.empty(),
                10)));
        if (kind == QuestKind.DELIVERY) {
            lines.add(new QuestDetail(Component.translatable("screen.folkhold_world.quest_board.detail.have"),
                    Component.translatable(QUEST + "have", 0, 32)));
        }
        return lines;
    }

    /** The second texts of active quests: a delivery, a hunt and an escort in an ambush, with a failure. */
    private static List<Component> infos() {
        List<Component> infos = new ArrayList<>();
        for (Component last : List.of(Component.translatable(QUEST + "active.done",
                Component.translatable(QUEST + "active.progress", 32, 32)),
                Component.translatable(QUEST + "active.progress", 3, 5),
                Component.translatable(QUEST + "caravan.ambush", 3))) {
            infos.add(Component.translatable(QUEST + "active.info", "Aldermoorstead", 172).append(UiStrings.separator())
                    .append(Component.translatable(QUEST + "failure", 10)).append(UiStrings.separator())
                    .append(last));
        }
        return infos;
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void detailPanelCutsNoText(String language) {
        TestFont.use(language);
        Component name = Component.translatable(QUEST + "delivery", 32, item(language, "Iron Ingot", "Lingot de fer"));
        Component story = Component.translatable(QUEST + "story.baker", name);
        for (GuiSizes.Size screen : GuiSizes.ALL) {
            UiScreen.Frame frame = UiScreen.frame(screen.width(), screen.height(), 468, 258, true, true);
            UiRect panel = QuestBoardScreen.panelRect(QuestBoardScreen.boardRect(frame.body(), frame.compact()));
            UiRect button = QuestBoardScreen.panelButtonRect(panel);
            int width = QuestBoardScreen.panelTextWidth(panel);
            String where = language + " " + screen + ", panel " + panel;
            List<FormattedText> title = TestFont.wrap(name, QuestBoardScreen.panelTitleWidth(panel));
            assertTrue(title.size() <= 2, "The objective is cut: " + where);
            for (QuestKind kind : QuestKind.values()) {
                for (boolean withStory : new boolean[] {false, true}) {
                    int top = QuestBoardScreen.storyTop(panel, title.size());
                    int storyLines = withStory ? Math.min(3, TestFont.wrap(story, width).size()) : 0;
                    int shownStory = QuestBoardScreen.fittingLines(top, button.y(), storyLines);
                    int rowsTop = QuestBoardScreen.rowsTop(top, shownStory, withStory);
                    List<QuestBoardScreen.PanelRow> rows = QuestBoardScreen.panelRows(TestFont.SPLITTER,
                            details(language, kind), width);
                    int shown = QuestBoardScreen.fittingRows(rowsTop, button.y(), rows);
                    for (QuestBoardScreen.PanelRow row : rows.subList(0, shown)) {
                        String text = where + ", " + row.label().getString();
                        assertTrue(TestFont.width(row.label()) <= row.labelWidth(), "The label is cut: " + text);
                        for (FormattedText line : row.value()) {
                            assertTrue(TestFont.width(line) <= width - row.labelWidth() - 6,
                                    "The value is cut: " + text + ": " + line.getString());
                        }
                    }
                    if (!frame.compact() && !withStory) {
                        assertEquals(rows.size(), shown, "A row does not show in the wide layout: " + where);
                    }
                }
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void activeQuestsCutNoText(String language) {
        TestFont.use(language);
        for (GuiSizes.Size screen : GuiSizes.ALL) {
            UiScreen.Frame frame = UiScreen.frame(screen.width(), screen.height(), 468, 258, true, true);
            UiRect column = QuestBoardScreen.activeList(QuestBoardScreen.columnRect(frame.body(), frame.compact()));
            int listHeight = column.height();
            List<Integer> heights = new ArrayList<>();
            for (Component info : infos()) {
                List<FormattedText> lines = QuestBoardScreen.infoLines(TestFont.SPLITTER, info, column.width());
                for (FormattedText line : lines) {
                    assertTrue(TestFont.width(line) <= column.width() - 8, language + " " + screen
                            + ": the second text is cut: " + line.getString());
                }
                int height = QuestBoardScreen.activeHeight(lines.size());
                assertTrue(height <= listHeight, language + " " + screen + ": an entry is higher than the list");
                heights.add(height);
            }
            List<Integer> starts = QuestBoardScreen.pageStarts(heights, listHeight);
            for (int page = 0; page < starts.size(); page++) {
                int end = page + 1 < starts.size() ? starts.get(page + 1) : heights.size();
                int used = 0;
                for (int i = starts.get(page); i < end; i++) {
                    used += (used > 0 ? UiTheme.GAP : 0) + heights.get(i);
                }
                assertTrue(used <= listHeight, language + " " + screen + ": page " + page + " is too high");
            }
        }
    }

    /** The pages keep the order of the quests, and a page has one quest at least. */
    @Test
    void pagesKeepTheOrder() {
        assertEquals(List.of(0), QuestBoardScreen.pageStarts(List.of(), 100));
        assertEquals(List.of(0), QuestBoardScreen.pageStarts(List.of(40, 40), 100));
        assertEquals(List.of(0, 2), QuestBoardScreen.pageStarts(List.of(40, 40, 40), 100));
        assertEquals(List.of(0, 1, 2), QuestBoardScreen.pageStarts(List.of(120, 120, 10), 100));
    }

    /** A value that fits stays on one line. A long value goes on more lines, and the row needs more space. */
    @Test
    void longValueGoesOnMoreLines() {
        TestFont.use("en_us");
        List<QuestBoardScreen.PanelRow> rows = QuestBoardScreen.panelRows(TestFont.SPLITTER, List.of(
                new QuestDetail(Component.literal("Time"), Component.literal("60 min")),
                new QuestDetail(Component.literal("Reward"), reward("en_us"))), 150);
        assertEquals(1, rows.get(0).value().size());
        assertTrue(rows.get(1).value().size() >= 2, "The reward needs 2 lines in 150 pixels");
        int top = 0;
        int lines = 1 + rows.get(1).value().size();
        int buttonTop = top + (lines - 1) * QuestBoardScreen.PANEL_STEP + UiTheme.LINE + QuestBoardScreen.BUTTON_GAP;
        assertEquals(2, QuestBoardScreen.fittingRows(top, buttonTop, rows));
        assertEquals(1, QuestBoardScreen.fittingRows(top, buttonTop - 1, rows), "A row shows with all its lines");
    }
}
