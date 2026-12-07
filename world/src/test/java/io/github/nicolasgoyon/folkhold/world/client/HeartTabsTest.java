package io.github.nicolasgoyon.folkhold.world.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.client.ui.UiRect;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiScreen;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTabs;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTheme;
import java.util.List;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The section tabs of the heart screen ({@link VillageHeartScreen}) show each label at its full size, in English and
 * in French, at the sizes of {@link GuiSizes}: in the wide layout, and in the short layout with the back button.
 */
class HeartTabsTest {
    private static final List<String> SECTIONS = List.of("village", "garrison", "economy", "jobs", "growth",
            "territory");

    private static int[] labelWidths() {
        return SECTIONS.stream().mapToInt(section -> TestFont.width(
                Component.translatable("screen.folkhold_world.village_heart." + section))).toArray();
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void tabsShowTheFullLabels(String language) {
        TestFont.use(language);
        int[] widths = labelWidths();
        int backWidth = TestFont.width(Component.translatable("screen.folkhold_world.village_heart.back")) + 12;
        for (GuiSizes.Size screen : GuiSizes.ALL) {
            UiScreen.Frame frame = UiScreen.frame(screen.width(), screen.height(), 468, 258, true, true);
            UiRect area = frame.compact() ? frame.body().inset(UiTheme.PADDING, 4)
                    : VillageHeartScreen.detailsArea(frame.body());
            int back = frame.compact() ? backWidth : 0;
            int rows = UiTabs.rows(widths, VillageHeartScreen.tabsRect(area, back, 1).width(),
                    VillageHeartScreen.TAB_PADDING, VillageHeartScreen.MAX_TAB_ROWS);
            UiRect bar = VillageHeartScreen.tabsRect(area, back, rows);
            List<UiRect> tabs = UiTabs.layout(widths, bar, VillageHeartScreen.TAB_PADDING, rows);
            for (int i = 0; i < widths.length; i++) {
                String where = language + " " + screen + ", tab " + SECTIONS.get(i) + " " + tabs.get(i);
                // The tab draws its label in its width less 2 pixels on each side.
                assertTrue(widths[i] <= tabs.get(i).width() - 4, "The label is cut: " + where);
                assertTrue(tabs.get(i).x() >= bar.x() && tabs.get(i).right() <= bar.right()
                        && tabs.get(i).y() >= bar.y() && tabs.get(i).bottom() <= bar.bottom(),
                        "The tab is out of the bar: " + where);
                assertTrue(tabs.get(i).height() >= UiTheme.CONTROL, "The tab is too low: " + where);
            }
        }
    }

    /** One row when the labels fit, 2 rows in order when they do not fit, and shared widths at the end. */
    @Test
    void rowsGrowWhenTheLabelsDoNotFit() {
        int[] widths = {30, 40, 40, 20, 30, 20};
        int natural = 180 + 6 * 6;
        assertEquals(1, UiTabs.rows(widths, natural, 3, 2));
        assertEquals(2, UiTabs.rows(widths, natural - 1, 3, 2));
        assertEquals(1, UiTabs.rows(widths, 50, 3, 2), "No split fits: one row with shared widths");
        List<UiRect> two = UiTabs.layout(widths, new UiRect(0, 0, 130, 32), 3, 2);
        assertEquals(0, two.get(0).y());
        assertEquals(16, two.get(5).y());
        assertEquals(0, two.get(0).x());
        for (int i = 1; i < widths.length; i++) {
            UiRect previous = two.get(i - 1);
            UiRect tab = two.get(i);
            assertTrue(tab.y() > previous.y() || tab.x() == previous.right(), "The tabs keep their order: " + i);
        }
        List<UiRect> one = UiTabs.layout(widths, new UiRect(0, 0, natural + 20, 16), 3, 1);
        assertEquals(36, one.get(0).width(), "One row keeps the width of each label");
        List<UiRect> shared = UiTabs.layout(widths, new UiRect(0, 0, 60, 16), 3, 1);
        assertEquals(10, shared.get(0).width(), "Shared widths when nothing fits");
    }
}
