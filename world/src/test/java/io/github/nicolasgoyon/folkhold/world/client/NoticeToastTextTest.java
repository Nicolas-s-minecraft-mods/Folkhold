package io.github.nicolasgoyon.folkhold.world.client;

import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.client.ui.UiToast;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The texts of the notices fit in the lines of a toast ({@link UiToast}) in English and in French: the toast cuts no
 * text. The toast has the same size at each window size and GUI scale.
 */
class NoticeToastTextTest {
    private static final String KEY = "message.folkhold_world.";

    /** A title and a second text of a notice, as the server sends them. */
    private record Notice(Component title, Component details) {
    }

    private static List<Notice> notices() {
        List<Notice> notices = new ArrayList<>();
        for (String place : List.of("market", "plaza")) {
            Component where = Component.translatable(KEY + "trade_place." + place);
            Component hours = Component.translatable(KEY + "market_hours", where, "11:00", "14:00");
            notices.add(new Notice(Component.translatable(KEY + "market_closed.title", where), hours));
            notices.add(new Notice(Component.translatable(KEY + "market_away.title", where), hours));
        }
        notices.add(new Notice(Component.translatable(KEY + "warning", "Guard Captain"),
                Component.translatable(KEY + "warning.details")));
        notices.add(new Notice(Component.translatable(KEY + "bank_pillaged", "Dagscar"),
                Component.translatable(KEY + "bank_pillaged.details")));
        notices.add(new Notice(Component.translatable(KEY + "bank_warning"),
                Component.translatable(KEY + "bank_warning.details")));
        notices.add(new Notice(Component.translatable(KEY + "caravan_mule"),
                Component.translatable(KEY + "caravan_mule.details")));
        notices.add(new Notice(Component.translatable(KEY + "caravan_raided", "Harrspur"), Component.empty()));
        notices.add(new Notice(Component.translatable(KEY + "trade_canceled"),
                Component.translatable(KEY + "trade_canceled.details")));
        notices.add(new Notice(Component.translatable(KEY + "quest_failed", "Deliver 32 × Stone Bricks"),
                Component.empty()));
        return notices;
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void noticesFitInTheToast(String language) {
        TestFont.use(language);
        for (Notice notice : notices()) {
            int titleLines = TestFont.wrap(notice.title(), UiToast.TEXT_WIDTH).size();
            int detailLines = notice.details().getString().isEmpty() ? 0
                    : TestFont.wrap(notice.details(), UiToast.TEXT_WIDTH).size();
            assertTrue(titleLines <= UiToast.TITLE_LINES, language + ": the title has " + titleLines
                    + " lines: " + notice.title().getString());
            assertTrue(detailLines <= UiToast.DETAIL_LINES, language + ": the text has " + detailLines
                    + " lines: " + notice.details().getString());
        }
    }
}
