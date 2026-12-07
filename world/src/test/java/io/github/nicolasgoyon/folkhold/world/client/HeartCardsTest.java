package io.github.nicolasgoyon.folkhold.world.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.nicolasgoyon.folkhold.core.client.ui.UiRect;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiScreen;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTheme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The player part of the heart screen ({@link VillageHeartScreen}) in the wide layout, in English and in French, at
 * the sizes of {@link GuiSizes}: each card shows its name, its state and its details at the normal size with no "…",
 * the label "Here you can" does not overlap the reputation line, and the cards stay above the advice.
 */
class HeartCardsTest {
    private static final String KEY = "screen.folkhold_world.village_heart.";
    /** The height of the advice box at the bottom of the player part. */
    private static final int ADVICE = 24;

    /** The texts of one card, as the server makes them ({@code VillageInfo}). */
    private record CardText(String id, Component name, Component state, Component details, boolean items,
            boolean button) {
    }

    private static Component available(Component text) {
        return Component.literal("✓ ").append(text);
    }

    private static Component refused(Component text) {
        return Component.literal("✕ ").append(text);
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable(KEY + key, args);
    }

    /** The texts of each card that the server can send, with large numbers. */
    private static List<CardText> cards() {
        List<CardText> cards = new ArrayList<>();
        Component quests = tr("service.quests");
        cards.add(new CardText("quests friends", quests, available(tr("quests.offers", 12)),
                tr("quests.details_friends", 12, 10, 10), false, true));
        cards.add(new CardText("quests", quests, available(tr("quests.offers", 12)), tr("quests.details", 10, 10),
                false, true));
        cards.add(new CardText("quests none", quests, tr("quests.none"), tr("quests.details", 10, 10), false,
                true));
        cards.add(new CardText("quests refused", quests, refused(tr("quests.refused")), Component.empty(), false,
                false));
        Component trade = tr("service.trade");
        cards.add(new CardText("trade discount", trade, available(tr("trade.discount", "0.85")),
                tr("trade.jobs", 12), true, false));
        cards.add(new CardText("trade normal", trade, available(tr("trade.normal")), tr("trade.job", 1), true,
                false));
        cards.add(new CardText("trade refused", trade, refused(tr("trade.refused",
                Component.translatable("folkhold_world.reputation_tier.neutral"))), Component.empty(), false, false));
        Component shelter = tr("service.shelter");
        cards.add(new CardText("shelter open", shelter, available(tr("shelter.open")), Component.empty(), false,
                false));
        cards.add(new CardText("shelter closed", shelter, refused(tr("shelter.closed")), Component.empty(), false,
                false));
        cards.add(new CardText("shelter night", shelter, Component.literal("– ").append(tr("shelter.night")),
                Component.empty(), false, false));
        Component inn = tr("service.inn");
        cards.add(new CardText("inn town", inn, Component.literal("✕ ").append(tr("inn.town",
                Component.translatable("folkhold_world.settlement_tier.town"), 9)), Component.empty(), false, false));
        cards.add(new CardText("inn soon", inn, Component.literal("– ").append(tr("inn.soon")), Component.empty(),
                false, false));
        return cards;
    }

    private static List<UiScreen.Frame> wideFrames() {
        List<UiScreen.Frame> frames = new ArrayList<>();
        for (GuiSizes.Size size : GuiSizes.ALL) {
            UiScreen.Frame frame = UiScreen.frame(size.width(), size.height(), 468, 258, true, true);
            if (!frame.compact()) {
                frames.add(frame);
            }
        }
        return frames;
    }

    private static VillageHeartScreen.CardLayout layout(CardText card, int width) {
        int textWidth = VillageHeartScreen.cardTextWidth(width);
        int detailLines = card.details().getString().isEmpty() ? 0 : TestFont.wrap(card.details(), textWidth).size();
        return VillageHeartScreen.cardLayout(width, TestFont.width(card.name()), TestFont.width(card.state()),
                TestFont.wrap(card.state(), textWidth).size(), detailLines, card.items(), card.button());
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void cardTextsAreNotCut(String language) {
        TestFont.use(language);
        List<UiScreen.Frame> frames = wideFrames();
        assertFalse(frames.isEmpty(), "No size has the wide layout");
        for (UiScreen.Frame frame : frames) {
            int width = VillageHeartScreen.cardWidth(VillageHeartScreen.playerArea(frame.body()));
            int textWidth = VillageHeartScreen.cardTextWidth(width);
            for (CardText card : cards()) {
                String where = language + " " + frame.panel() + ", card " + card.id();
                VillageHeartScreen.CardLayout layout = layout(card, width);
                int name = TestFont.width(card.name());
                int state = TestFont.width(card.state());
                if (layout.stateBelow()) {
                    assertTrue(name <= textWidth, "The name is cut: " + where);
                    assertTrue(TestFont.wrap(card.state(), textWidth).size() <= layout.stateLines(),
                            "The state is cut: " + where);
                } else {
                    // The card draws the state at the right and the name in the rest, 4 pixels apart.
                    assertTrue(name + 4 + state <= textWidth, "The name or the state is small or cut: " + where);
                }
                int lines = card.details().getString().isEmpty() ? 0
                        : TestFont.wrap(card.details(), textWidth).size();
                assertTrue(lines <= layout.detailLines(), "The details are cut: " + where);
                int textBottom = layout.itemsY() + (card.items() ? 11 : 0);
                int buttonTop = card.button() ? layout.height() - VillageHeartScreen.CARD_INSET - UiTheme.CONTROL
                        : layout.height();
                assertTrue(textBottom <= buttonTop, "The texts go below the button: " + where);
                if (lines > 0 || card.items()) {
                    assertTrue(textBottom + VillageHeartScreen.CARD_INSET <= layout.height(),
                            "The texts go out of the card: " + where);
                }
                int stateBottom = VillageHeartScreen.CARD_INSET + UiTheme.LINE
                        + (layout.stateBelow() ? 1 + layout.stateLines() * UiTheme.LINE : 0);
                assertTrue(stateBottom + VillageHeartScreen.CARD_INSET - 1 <= layout.height(),
                        "The title goes out of the card: " + where);
            }
        }
    }

    /** The 4 cards of a friendly player, with the longest texts, stay above the advice. */
    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void cardsStayAboveTheAdvice(String language) {
        TestFont.use(language);
        List<CardText> all = cards();
        List<CardText> shown = List.of(all.get(0), all.get(4), all.get(9), all.get(10));
        for (UiScreen.Frame frame : wideFrames()) {
            UiRect area = VillageHeartScreen.playerArea(frame.body());
            UiRect inner = area.inset(7, 6);
            int width = VillageHeartScreen.cardWidth(area);
            int y = inner.y() + 36 + UiTheme.LINE + 1;
            for (int i = 0; i < shown.size(); i += 2) {
                y += Math.max(layout(shown.get(i), width).height(), layout(shown.get(i + 1), width).height()) + 4;
            }
            assertTrue(y - 4 <= inner.bottom() - ADVICE, language + " " + frame.panel()
                    + ": the cards go to " + (y - 4) + ", the advice starts at " + (inner.bottom() - ADVICE));
        }
    }

    /** The label "Here you can" and the reputation line share a row only when they fit. */
    @ParameterizedTest
    @ValueSource(strings = {"en_us", "fr_fr"})
    void hereLabelDoesNotOverlapTheReputationLine(String language) {
        TestFont.use(language);
        int label = TestFont.width(Component.translatable(KEY + "here_you_can"));
        int line = TestFont.width(Component.translatable(KEY + "reputation_line", -1000, 100, -1000, 0));
        for (UiScreen.Frame frame : wideFrames()) {
            int innerWidth = VillageHeartScreen.playerArea(frame.body()).inset(7, 6).width();
            if (VillageHeartScreen.labelSharesRow(innerWidth, label, line)) {
                assertTrue(label + 1 < innerWidth - line, language + ": the texts overlap");
            }
            assertTrue(line <= innerWidth, language + ": the reputation line is cut");
        }
    }
}
