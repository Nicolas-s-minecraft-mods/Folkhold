package io.github.nicolasgoyon.folkhold.world.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiKeyValueList;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiRect;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiScreen;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTheme;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The rows of the skill of the jobs in the Economy tab of the heart screen ({@link VillageHeartScreen}), in the wide
 * layout, in English and in French, at the sizes of {@link GuiSizes}: the label and the value of each row show at
 * the normal size with no "…", on one line or on 2 lines.
 */
class HeartRowsTest {
    private static final String KEY = "screen.folkhold_world.village_heart.";

    /** The ids of the jobs of the mod, from the English file of the translations. */
    private static List<String> jobKeys() throws IOException {
        try (InputStream in = HeartRowsTest.class.getClassLoader()
                .getResourceAsStream("assets/folkhold_world/lang/en_us.json")) {
            JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            return json.keySet().stream().filter(key -> key.matches("job\\.folkhold_world\\.[a-z_]+")).toList();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void skillRowsAreNotCut(String language) throws IOException {
        TestFont.use(language);
        List<String> jobs = jobKeys();
        assertFalse(jobs.isEmpty(), "No job in the translations");
        Component level = Component.translatableWithFallback("merchant.level.3", "Journeyman");
        Component value = Component.translatable(KEY + "skill_value", level, 999, 1000);
        int valueWidth = TestFont.width(value);
        List<UiRect> lists = new ArrayList<>();
        for (GuiSizes.Size size : GuiSizes.ALL) {
            UiScreen.Frame frame = UiScreen.frame(size.width(), size.height(), 468, 258, true, true);
            if (!frame.compact()) {
                // The list of the rows: the same rectangle as VillageHeartScreen.initDetails.
                lists.add(VillageHeartScreen.detailsArea(frame.body()).inset(UiTheme.PADDING, 0));
            }
        }
        assertFalse(lists.isEmpty(), "No size has the wide layout");
        for (UiRect list : lists) {
            int textWidth = UiKeyValueList.textWidth(list.width());
            for (String job : jobs) {
                for (Component label : List.of(Component.translatable(job),
                        Component.translatable(KEY + "skill.slot", Component.translatable(job)))) {
                    int labelWidth = TestFont.width(label);
                    String where = language + " width " + list.width() + ", row " + label.getString();
                    int labelLines = TestFont.wrap(label, textWidth).size();
                    int lines = UiKeyValueList.textLines(textWidth, labelWidth, valueWidth, labelLines);
                    if (lines > 1) {
                        assertTrue(labelLines <= lines - 1, "The label is cut: " + where);
                        assertTrue(valueWidth <= textWidth, "The value is cut: " + where);
                    } else {
                        assertTrue(labelWidth + UiKeyValueList.LABEL_GAP + valueWidth <= textWidth,
                                "The label or the value is small or cut: " + where);
                    }
                }
            }
        }
    }
}
