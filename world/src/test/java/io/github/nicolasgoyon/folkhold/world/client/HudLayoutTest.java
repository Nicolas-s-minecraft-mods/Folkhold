package io.github.nicolasgoyon.folkhold.world.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.client.ui.UiRect;
import io.github.nicolasgoyon.folkhold.core.sim.reputation.ReputationTier;
import io.github.nicolasgoyon.folkhold.world.faction.FactionVisuals;
import io.github.nicolasgoyon.folkhold.world.network.QuestLogPayload;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The HUD panels at the top of the screen ({@link HudLayout}): the territory panel, the territory title and the quest
 * panel do not overlap. The texts are the English and French texts of the mod, with the widths of the vanilla font
 * ({@link TestFont}), at the window sizes and GUI scales of {@link GuiSizes}.
 */
class HudLayoutTest {
    private static final List<String> FACTIONS = List.of("Harrspur", "Ashmark", "Valdmarsholmen");
    private static final List<String> VILLAGES = List.of("Dagscar", "Aldermoorstead");

    /** The sizes of the territory panel for 1, 2 and 3 lines, with the texts of a language. */
    private static List<HudLayout.Size> territories() {
        List<HudLayout.Size> sizes = new ArrayList<>();
        for (String faction : FACTIONS) {
            for (ReputationTier tier : ReputationTier.values()) {
                Component first = TerritoryHud.factionLine(Component.literal(faction), tier.serializedName());
                for (String village : VILLAGES) {
                    Component second = Component.translatable("hud.folkhold_world.territory.village", village,
                            HudDirections.distanceText(1234), "↗");
                    for (int days : new int[] {0, 1, 5}) {
                        Component third = MarketDayText.of(days).orElseThrow();
                        sizes.add(TerritoryHud.size(TestFont::width, List.of(first), true));
                        sizes.add(TerritoryHud.size(TestFont::width, List.of(first, second), true));
                        sizes.add(TerritoryHud.size(TestFont::width, List.of(first, second, third), true));
                    }
                }
            }
        }
        sizes.add(TerritoryHud.size(TestFont::width,
                List.of(Component.translatable("message.folkhold_world.unclaimed_territory")), false));
        return sizes;
    }

    /** The sizes of the territory title: a faction, the pillagers and the unclaimed land. */
    private static List<HudLayout.Size> titles() {
        List<HudLayout.Size> sizes = new ArrayList<>();
        for (ReputationTier tier : ReputationTier.values()) {
            Optional<Component> entry = Optional.of(Component.translatable("message.folkhold_world.territory_entry",
                    FactionVisuals.tierTitle(tier)));
            for (String faction : FACTIONS) {
                String key = "message.folkhold_world.territory_title" + (faction.startsWith("A") ? ".vowel" : "");
                sizes.add(TerritoryTitleHud.size(TestFont::width, Component.translatable(key, faction), entry,
                        true));
            }
            sizes.add(TerritoryTitleHud.size(TestFont::width,
                    Component.translatable("message.folkhold_world.pillager_territory_title"), entry, true));
        }
        sizes.add(TerritoryTitleHud.size(TestFont::width,
                Component.translatable("message.folkhold_world.unclaimed_territory"), Optional.empty(), false));
        return sizes;
    }

    private static QuestLogPayload.Entry delivery() {
        return new QuestLogPayload.Entry("q", "minecraft:stone_bricks", Component.literal("Deliver"), 32, 600,
                Optional.empty(), Optional.empty(), QuestLogPayload.NO_ENTITY);
    }

    /** The sizes of the quest panel: 1 to 3 deliveries, at the minimum and at the maximum width. */
    private static List<HudLayout.Size> quests(int screenWidth) {
        List<HudLayout.Size> sizes = new ArrayList<>();
        for (int count = 1; count <= 3; count++) {
            int height = QuestHud.panelHeight(Collections.nCopies(count, delivery()));
            for (int width : new int[] {150, 1000}) {
                sizes.add(QuestHud.screenSize(QuestHud.clampWidth(width, screenWidth), height));
            }
        }
        return sizes;
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void panelsDoNotOverlap(String language) {
        TestFont.use(language);
        List<HudLayout.Size> territories = territories();
        List<HudLayout.Size> titles = titles();
        int layouts = 0;
        for (GuiSizes.Size screen : GuiSizes.ALL) {
            for (int effects : new int[] {0, HudLayout.EFFECT_ROW, 2 * HudLayout.EFFECT_ROW}) {
                for (HudLayout.Size territory : territories) {
                    for (HudLayout.Size title : titles) {
                        for (HudLayout.Size quests : quests(screen.width())) {
                            HudLayout.Layout layout = HudLayout.of(screen.width(), screen.height(), effects,
                                    Optional.of(territory), Optional.of(title), Optional.of(quests));
                            check(language + " " + screen + ", effects " + effects, screen, effects, layout);
                            layouts++;
                        }
                    }
                }
            }
        }
        assertTrue(layouts > 1000, "Layouts: " + layouts);
    }

    private static void check(String where, GuiSizes.Size screen, int effects, HudLayout.Layout layout) {
        UiRect territory = layout.territory().orElseThrow();
        UiRect title = layout.title().orElseThrow();
        UiRect quests = layout.quests().orElseThrow();
        Supplier<String> rects = () -> where + ": territory " + territory + ", title " + title
                + ", quests " + quests;
        assertFalse(HudLayout.overlaps(territory, quests), () -> "Quest panel on the territory panel: " + rects.get());
        assertFalse(HudLayout.overlaps(title, quests), () -> "Quest panel on the title: " + rects.get());
        assertFalse(HudLayout.overlaps(title, territory), () -> "Title on the territory panel: " + rects.get());
        assertTrue(quests.y() >= territory.bottom(), () -> "Quest panel above the territory bottom: " + rects.get());
        assertTrue(territory.y() >= HudLayout.MARGIN + effects, () -> "Territory panel on the effects: " + rects.get());
        for (UiRect rect : List.of(territory, title, quests)) {
            assertTrue(rect.x() >= 0 && rect.right() <= screen.width(), () -> "Out of the screen: " + rects.get());
        }
    }

    /** With no title and no territory, the quest panel is at the top right, below the effects. */
    @Test
    void questPanelIsAtTheTopRightWithNoOtherPanel() {
        HudLayout.Layout layout = HudLayout.of(427, 240, 26, Optional.empty(), Optional.empty(),
                Optional.of(new HudLayout.Size(120, 40)));
        assertEquals(new UiRect(427 - 4 - 120, 4 + 26, 120, 40), layout.quests().orElseThrow());
        assertTrue(layout.territory().isEmpty() && layout.title().isEmpty());
    }

    /** A title that does not touch the territory panel stays at the center, at 1/5 of the height. */
    @Test
    void titleStaysAtTheCenterWhenItHasSpace() {
        HudLayout.Layout layout = HudLayout.of(854, 480, 0, Optional.of(new HudLayout.Size(100, 40)),
                Optional.of(new HudLayout.Size(160, 38)), Optional.empty());
        assertEquals(new UiRect((854 - 160) / 2, 480 / 5, 160, 38), layout.title().orElseThrow());
    }
}
