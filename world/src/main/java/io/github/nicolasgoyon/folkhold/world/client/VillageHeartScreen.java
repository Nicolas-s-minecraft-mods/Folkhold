package io.github.nicolasgoyon.folkhold.world.client;

import io.github.nicolasgoyon.folkhold.core.client.ui.UiButton;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiDraw;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiKeyValueList;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiRect;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiReputation;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiScreen;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTabs;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiText;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTheme;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTone;
import io.github.nicolasgoyon.folkhold.core.sim.reputation.ReputationTier;
import io.github.nicolasgoyon.folkhold.world.faction.FactionVisuals;
import io.github.nicolasgoyon.folkhold.world.network.QuestBoardRequestPayload;
import io.github.nicolasgoyon.folkhold.world.network.VillageHeartPayload;
import io.github.nicolasgoyon.folkhold.world.network.VillageHeartPayload.Service;
import io.github.nicolasgoyon.folkhold.world.network.VillageInfoPayload.Section;
import io.github.nicolasgoyon.folkhold.world.village.AlertState;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Screen of the village heart: the player first, then the village (see {@link VillageHeartPayload}).
 *
 * <ul>
 *   <li>Header: banner, village name, faction and culture, level badge, alert badge.</li>
 *   <li>Player part, on parchment: the welcome for the tier of the player, the reputation (chip, bar, village and
 *       faction values), "Here you can" (quests with a link to the quest board, trade, shelter, inn), and an
 *       advice. A hostile player sees the welcome in a red band.</li>
 *   <li>Village part, on wood: one tab for each section, with label-value rows and meters. The tabs use 2 rows
 *       when the labels do not fit in one row. The left and right arrow keys change the tab. The screen keeps the
 *       last tab for the next opening.</li>
 *   <li>A small panel shows the player part as a short list, and buttons for the village sections. A section opens
 *       in the same panel, with a back button.</li>
 * </ul>
 */
public class VillageHeartScreen extends UiScreen {
    private static final String KEY = "screen.folkhold_world.village_heart.";
    private static final int COLUMN_WIDTH = 184;
    private static final int TALL_CARD = 52;
    private static final int SHORT_CARD = 19;
    private static final int CHIP_AREA = 100;
    private static final int BAND_COLOR = 0xFF5A1E18;
    private static final int ADVICE_BACKGROUND = 0xFFF1DCD3;
    private static final int ADVICE_TEXT = 0xFF5A1E18;
    private static final int ICON = 11;
    /** The space between the edge of a card and its texts. */
    static final int CARD_INSET = 5;
    /** The Y of the second line of a card title, from the top of the card. */
    private static final int STATE_BELOW_Y = CARD_INSET + UiTheme.LINE + 1;
    /** The most lines of the state of a card, below its name. */
    static final int MAX_STATE_LINES = 2;
    /** The most lines of the details of a card. */
    static final int MAX_DETAIL_LINES = 3;
    /** The space between the "Here you can" label and the reputation line on the same row. */
    private static final int LABEL_GAP = 6;
    /** The space on each side of a tab label. */
    static final int TAB_PADDING = 3;
    /** The maximum number of rows of the section tabs. */
    static final int MAX_TAB_ROWS = 2;

    /** One service on the current layout, with its rectangle and the layout of its texts. */
    private record Card(Service service, UiRect rect, CardLayout layout) {
    }

    /**
     * The layout of the texts of a service card in the wide layout.
     *
     * @param stateBelow  true when the state goes on the lines below the name
     * @param stateLines  the lines of the state below the name (0 when the state is on the line of the name)
     * @param detailLines the lines of the details
     * @param height      the height of the card
     */
    record CardLayout(boolean stateBelow, int stateLines, int detailLines, int height) {
        /** The Y of the details, from the top of the card. */
        int detailsY() {
            return CARD_INSET + 12 + (stateBelow ? stateLines * UiTheme.LINE + 2 : 0);
        }

        /** The Y of the item icons, from the top of the card. */
        int itemsY() {
            return detailsY() + (detailLines > 0 ? detailLines * UiTheme.LINE + 2 : 0);
        }
    }

    /**
     * The layout of a service card: the name and the state on one line when they fit at the normal size, else the
     * state on up to {@link #MAX_STATE_LINES} lines below the name. The details wrap on up to
     * {@link #MAX_DETAIL_LINES} lines. The card is as high as its texts, its item icons and its button.
     *
     * @param width       the width of the card
     * @param nameWidth   the width of the name
     * @param stateWidth  the width of the state
     * @param stateLines  the lines of the state at the text width of the card
     * @param detailLines the lines of the details at the text width of the card (0 for no details)
     * @param items       true when the card shows item icons
     * @param button      true when the card has a button
     * @return the layout
     */
    static CardLayout cardLayout(int width, int nameWidth, int stateWidth, int stateLines, int detailLines,
            boolean items, boolean button) {
        boolean stateBelow = nameWidth + 4 + stateWidth > cardTextWidth(width);
        int below = stateBelow ? Math.clamp(stateLines, 1, MAX_STATE_LINES) : 0;
        int lines = Math.min(detailLines, MAX_DETAIL_LINES);
        CardLayout layout = new CardLayout(stateBelow, below, lines, 0);
        if (lines == 0 && !items && !button) {
            return new CardLayout(stateBelow, below, 0, SHORT_CARD + below * UiTheme.LINE + (stateBelow ? 2 : 0));
        }
        int bottom = layout.itemsY();
        if (items) {
            bottom += ICON + (button ? 3 : 0);
        }
        if (button) {
            bottom += 3 + UiTheme.CONTROL;
        }
        return new CardLayout(stateBelow, below, lines, Math.max(TALL_CARD, bottom + CARD_INSET));
    }

    /** The width of the texts of a card. */
    static int cardTextWidth(int cardWidth) {
        return cardWidth - 2 * CARD_INSET;
    }

    /**
     * The player part of the wide layout: the column at the left of the village sections.
     *
     * @param body the body of the screen
     * @return the area
     */
    static UiRect playerArea(UiRect body) {
        return body.inset(1, 0).beforeRight(COLUMN_WIDTH, 0);
    }

    /**
     * The width of a card: the player part has 2 columns of cards.
     *
     * @param playerArea the player part
     * @return the width of one card
     */
    static int cardWidth(UiRect playerArea) {
        return playerArea.inset(7, 6).column(0, 2, 4).width();
    }

    /**
     * Tells if the "Here you can" label and the reputation line share one row.
     *
     * @param innerWidth the width of the player part, less its margins
     * @param labelWidth the width of the label
     * @param lineWidth  the width of the reputation line
     * @return true when the two texts fit on one row
     */
    static boolean labelSharesRow(int innerWidth, int labelWidth, int lineWidth) {
        return labelWidth + LABEL_GAP + lineWidth <= innerWidth;
    }

    private static int lastTab;

    private final VillageHeartPayload heart;
    private int tab;
    private boolean detailsView;
    private final List<Card> cards = new ArrayList<>();
    private UiRect playerRect = new UiRect(0, 0, 0, 0);
    private UiRect overviewRect = new UiRect(0, 0, 0, 0);

    public VillageHeartScreen(VillageHeartPayload heart) {
        super(heart.title());
        this.heart = heart;
        this.tab = heart.sections().isEmpty() ? 0 : Mth.clamp(lastTab, 0, heart.sections().size() - 1);
    }

    /** Opens the screen. Called by the network handler on the client thread. */
    public static void open(VillageHeartPayload heart) {
        Minecraft.getInstance().setScreen(new VillageHeartScreen(heart));
    }

    private ReputationTier tier() {
        return ReputationTier.fromSerializedName(heart.playerTier()).orElse(ReputationTier.NEUTRAL);
    }

    private boolean hostile() {
        return !heart.services().isEmpty() && tier().isHostile();
    }

    // ------------------------------------------------------------------ header

    @Override
    @Nullable
    protected Component subtitle() {
        boolean hasFaction = !heart.faction().getString().isEmpty();
        boolean hasCulture = !heart.culture().getString().isEmpty();
        if (hasFaction && hasCulture) {
            return Component.translatable(KEY + "subtitle", heart.faction(), heart.culture());
        }
        return hasFaction ? heart.faction() : null;
    }

    @Override
    protected int bannerColor() {
        return heart.bannerColor();
    }

    @Override
    protected List<Badge> badges() {
        List<Badge> badges = new ArrayList<>();
        if (heart.level() > 0) {
            badges.add(Badge.of(Component.translatable(KEY + "level_badge", heart.level(), heart.tier()),
                    UiTone.GOLD));
        }
        AlertState alert = AlertState.fromSerializedName(heart.alert()).orElse(AlertState.CALM);
        badges.add(Badge.of(Component.translatable(KEY + "alert." + alert.serializedName()),
                AdminScreen.alertTone(alert)));
        return badges;
    }

    // ------------------------------------------------------------------ widgets

    @Override
    protected void initBody(UiRect body) {
        cards.clear();
        playerRect = new UiRect(body.x(), body.y(), 0, 0);
        overviewRect = playerRect;
        if (isCompact()) {
            if (detailsView) {
                initDetails(body.inset(UiTheme.PADDING, 4), true);
            } else {
                initOverview(body);
            }
            return;
        }
        playerRect = playerArea(body);
        initPlayer(playerRect);
        initDetails(detailsArea(body), false);
    }

    /** The tabs and the rows of the village sections. */
    private void initDetails(UiRect area, boolean withBack) {
        Component back = Component.translatable(KEY + "back");
        int backWidth = withBack ? font.width(back) + 12 : 0;
        List<Section> sections = heart.sections();
        List<Component> headings = sections.stream().map(Section::heading).toList();
        UiRect tabsRect = tabsRect(area, backWidth, UiTabs.rows(font, headings,
                tabsRect(area, backWidth, 1).width(), TAB_PADDING, MAX_TAB_ROWS));
        if (withBack) {
            addRenderableWidget(UiButton.normal(area.top(UiTheme.CONTROL).left(backWidth), back, button -> {
                detailsView = false;
                rebuildWidgets();
            }));
        }
        if (!sections.isEmpty()) {
            UiTabs tabs = addRenderableWidget(new UiTabs(tabsRect, headings, tab, index -> {
                tab = index;
                lastTab = index;
                rebuildWidgets();
            }).setPadding(TAB_PADDING));
            setSectionTabs(tabs);
        }
        UiKeyValueList rows = addRenderableWidget(new UiKeyValueList(area.belowTop(tabsRect.height(), 4)
                .inset(withBack ? 0 : UiTheme.PADDING, 0)));
        if (!sections.isEmpty()) {
            rows.setItems(InfoRows.of(sections.get(tab).rows()));
        }
    }

    /**
     * The tab bar of the village sections, at the top of its area and at the right of the back button.
     *
     * @param area      the area of the sections
     * @param backWidth the width of the back button, or 0 for no back button
     * @param rows      the rows of tabs
     * @return the tab bar
     */
    static UiRect tabsRect(UiRect area, int backWidth, int rows) {
        UiRect top = area.top(rows * UiTheme.CONTROL);
        return backWidth > 0 ? top.afterLeft(backWidth, UiTheme.GAP) : top;
    }

    /**
     * The area of the village sections in the wide layout: the column at the right of the player part.
     *
     * @param body the body of the screen
     * @return the area
     */
    static UiRect detailsArea(UiRect body) {
        return body.inset(1, 0).rightPart(COLUMN_WIDTH);
    }

    /** The cards of the services, in two columns. */
    private void initPlayer(UiRect area) {
        UiRect inner = area.inset(7, 6);
        int y = inner.y() + 36 + (hostile() ? 4 : 0) + (hereLabelBelow(inner) ? UiTheme.LINE + 1 : 0);
        int width = cardWidth(area);
        List<Service> services = heart.services();
        for (int i = 0; i < services.size(); i += 2) {
            Service left = services.get(i);
            Service right = i + 1 < services.size() ? services.get(i + 1) : null;
            CardLayout leftLayout = cardLayout(left, width);
            CardLayout rightLayout = right == null ? null : cardLayout(right, width);
            int height = Math.max(leftLayout.height(), rightLayout == null ? 0 : rightLayout.height());
            UiRect row = new UiRect(inner.x(), y, inner.width(), height);
            addCard(left, row.column(0, 2, 4), leftLayout);
            if (right != null) {
                addCard(right, row.column(1, 2, 4), rightLayout);
            }
            y += height + 4;
        }
    }

    /** True when the "Here you can" label goes on its own row, below the reputation line. */
    private boolean hereLabelBelow(UiRect inner) {
        return !hostile() && !labelSharesRow(inner.width(),
                font.width(Component.translatable(KEY + "here_you_can")), font.width(reputationLine()));
    }

    private Component reputationLine() {
        return Component.translatable(KEY + "reputation_line", heart.villageValue(), heart.villageWeight(),
                heart.factionValue(), 100 - heart.villageWeight());
    }

    private CardLayout cardLayout(Service service, int width) {
        int detailLines = service.details().getString().isEmpty() ? 0
                : font.split(service.details(), cardTextWidth(width)).size();
        return cardLayout(width, font.width(service.name()), font.width(service.state()),
                font.split(service.state(), cardTextWidth(width)).size(), detailLines, !service.items().isEmpty(),
                hasQuestButton(service));
    }

    private static boolean hasQuestButton(Service service) {
        return service.action() == VillageHeartPayload.ACTION_QUEST_BOARD
                && service.status() != VillageHeartPayload.REFUSED;
    }

    private void addCard(Service service, UiRect rect, CardLayout layout) {
        cards.add(new Card(service, rect, layout));
        if (hasQuestButton(service)) {
            Component label = Component.translatable(KEY + "quest_board");
            UiRect button = new UiRect(rect.x() + 5, rect.bottom() - 5 - UiTheme.CONTROL,
                    Math.min(font.width(label) + 14, rect.width() - 10), UiTheme.CONTROL);
            addRenderableWidget(UiButton.primary(button, label, this::openQuestBoard).onParchment());
        }
    }

    /** The short layout: the services as a list, and buttons for the village sections. */
    private void initOverview(UiRect body) {
        overviewRect = body;
        UiRect inner = body.inset(UiTheme.PADDING, 0);
        int rowsTop = inner.y() + 32 + 12;
        boolean questButton = false;
        for (int i = 0; i < heart.services().size(); i++) {
            Service service = heart.services().get(i);
            UiRect row = new UiRect(inner.x(), rowsTop + i * 14, inner.width(), 14);
            cards.add(new Card(service, row, null));
            questButton |= service.action() == VillageHeartPayload.ACTION_QUEST_BOARD
                    && service.status() != VillageHeartPayload.REFUSED;
        }
        int after = rowsTop + heart.services().size() * 14 + 4;
        if (questButton) {
            Component label = Component.translatable(KEY + "quest_board");
            addRenderableWidget(UiButton.primary(new UiRect(inner.x(), after, font.width(label) + 14,
                    UiTheme.CONTROL), label, this::openQuestBoard));
        }
        List<Section> sections = heart.sections();
        if (sections.isEmpty()) {
            return;
        }
        UiRect buttons = new UiRect(inner.x(), body.bottom() - 4 - UiTheme.CONTROL, inner.width(), UiTheme.CONTROL);
        for (int i = 0; i < sections.size(); i++) {
            int index = i;
            addRenderableWidget(UiButton.normal(buttons.column(i, sections.size(), 2), sections.get(i).heading(),
                    button -> {
                        tab = index;
                        lastTab = index;
                        detailsView = true;
                        rebuildWidgets();
                    }));
        }
    }

    private void openQuestBoard(UiButton button) {
        button.setPending(true);
        ClientPacketDistributor.sendToServer(new QuestBoardRequestPayload(heart.settlementId()));
    }

    // ------------------------------------------------------------------ rendering

    @Override
    protected void renderBody(GuiGraphicsExtractor graphics, UiRect body, int mouseX, int mouseY, float partialTick) {
        if (playerRect.width() > 0) {
            renderPlayer(graphics);
            UiDraw.vLine(graphics, playerRect.right(), body.y(), body.height(), UiTheme.GILT);
        } else if (overviewRect.width() > 0) {
            renderOverview(graphics);
        }
    }

    private void renderPlayer(GuiGraphicsExtractor graphics) {
        UiDraw.fill(graphics, playerRect, UiTheme.PARCHMENT);
        UiRect inner = playerRect.inset(7, 6);
        if (heart.services().isEmpty()) {
            UiText.drawCentered(graphics, font, Component.translatable(KEY + "no_faction"), inner.top(20),
                    UiTheme.INK_MUTED);
            return;
        }
        ReputationTier tier = tier();
        if (hostile()) {
            UiRect band = new UiRect(playerRect.x(), playerRect.y(), playerRect.width(), 41);
            UiDraw.fill(graphics, band, BAND_COLOR);
            UiRect text = band.inset(7, 5);
            // The welcome wraps next to the chip, and the warning has the full width: the player reads all of it.
            UiText.drawWrapped(graphics, font, heart.welcome(), text.beforeRight(CHIP_AREA, 4).top(2 * UiTheme.LINE),
                    UiTheme.DANGER_TEXT);
            UiText.draw(graphics, font, Component.translatable(KEY + "hostile_warning"), text.x(),
                    text.y() + 2 * UiTheme.LINE + 3, text.width(), 0xFFF2B8AC);
            renderChip(graphics, tier, band.inset(7, 5).rightPart(CHIP_AREA).x(), band.y() + 5, false);
        } else {
            UiRect welcome = new UiRect(inner.x(), inner.y(), inner.width() - CHIP_AREA - 4, 2 * UiTheme.LINE);
            UiText.drawWrapped(graphics, font, heart.welcome(), welcome, UiTheme.INK);
            renderChip(graphics, tier, inner.right() - CHIP_AREA, inner.y(), true);
            UiText.drawRight(graphics, font, reputationLine(), inner.right(), inner.y() + 21, inner.width(),
                    UiTheme.INK_MUTED);
        }
        int labelY = inner.y() + 34 + (hostile() ? 4 : 0) - UiTheme.LINE - 1
                + (hereLabelBelow(inner) ? UiTheme.LINE + 1 : 0);
        if (!hostile()) {
            graphics.text(font, Component.translatable(KEY + "here_you_can"), inner.x(), labelY,
                    UiTheme.INK_MUTED, false);
        }
        for (Card card : cards) {
            renderCard(graphics, card);
        }
        renderAdvice(graphics, inner);
    }

    /** The reputation chip of the player, with a bar below on parchment. */
    private void renderChip(GuiGraphicsExtractor graphics, ReputationTier tier, int x, int y, boolean withBar) {
        Component text = Component.translatable(KEY + "chip", FactionVisuals.tierTitle(tier), heart.reputation());
        int width = Math.min(font.width(text) + 8, CHIP_AREA);
        int chipX = x + CHIP_AREA - width;
        UiRect chip = new UiRect(chipX, y, width, UiTheme.BADGE);
        UiDraw.fill(graphics, chip, UiReputation.background(tier));
        UiText.drawCentered(graphics, font, text, chip.inset(3, 0), UiReputation.text(tier));
        if (withBar) {
            double fraction = (heart.reputation() + 1000) / 2000.0;
            UiDraw.bar(graphics, new UiRect(x, y + UiTheme.BADGE + 3, CHIP_AREA, 3), fraction, UiTheme.PARCHMENT_EDGE,
                    UiReputation.background(tier));
        }
    }

    private void renderCard(GuiGraphicsExtractor graphics, Card card) {
        Service service = card.service();
        UiRect rect = card.rect();
        boolean later = service.status() == VillageHeartPayload.LATER;
        UiDraw.box(graphics, rect, later ? UiTheme.PARCHMENT_OFF : UiTheme.PARCHMENT_LIGHT,
                later ? UiTheme.PARCHMENT_OFF_EDGE : UiTheme.PARCHMENT_EDGE, later);
        CardLayout layout = card.layout();
        UiRect top = new UiRect(rect.x() + CARD_INSET, rect.y() + CARD_INSET, cardTextWidth(rect.width()),
                UiTheme.LINE);
        int nameColor = later ? UiTheme.INK_FAINT : UiTheme.INK;
        if (layout.stateBelow()) {
            UiText.draw(graphics, font, service.name(), top.x(), top.y(), top.width(), nameColor);
            int stateY = rect.y() + STATE_BELOW_Y;
            for (FormattedCharSequence line : UiText.wrap(font, service.state(), top.width(), layout.stateLines())) {
                graphics.text(font, line, top.x(), stateY, UiTheme.INK, false);
                stateY += UiTheme.LINE;
            }
        } else {
            int stateWidth = UiText.drawRight(graphics, font, service.state(), top.right(), top.y(),
                    top.width() - font.width(service.name()) - 4, UiTheme.INK);
            UiText.draw(graphics, font, service.name(), top.x(), top.y(), top.width() - stateWidth - 4, nameColor);
        }
        int y = rect.y() + layout.detailsY();
        if (layout.detailLines() > 0) {
            List<FormattedCharSequence> wrapped = UiText.wrap(font, service.details(), top.width(),
                    layout.detailLines());
            for (FormattedCharSequence line : wrapped) {
                graphics.text(font, line, top.x(), y, UiTheme.INK_MUTED, false);
                y += UiTheme.LINE;
            }
        }
        y = rect.y() + layout.itemsY();
        if (!service.items().isEmpty()) {
            Component label = Component.translatable(KEY + "looks_for");
            graphics.text(font, label, top.x(), y + 1, UiTheme.INK_MUTED, false);
            int x = top.x() + font.width(label) + 3;
            for (String item : service.items()) {
                if (x + ICON > top.right()) {
                    break;
                }
                UiDraw.box(graphics, new UiRect(x, y, ICON, ICON), 0xFF8B8B8B, 0xFF4E4E4E, false);
                UiDraw.item(graphics, UiDraw.stack(item), x + 1, y + 1, 9);
                x += ICON + 2;
            }
        }
    }

    private void renderAdvice(GuiGraphicsExtractor graphics, UiRect inner) {
        if (heart.advice().getString().isEmpty()) {
            return;
        }
        UiRect box = inner.bottomPart(24);
        if (heart.adviceDanger()) {
            UiDraw.box(graphics, box, ADVICE_BACKGROUND, UiTheme.WAX, false);
            UiDraw.mark(graphics, box.x() + 5, box.y() + 8, 7, UiTheme.WAX);
            UiText.drawWrapped(graphics, font, heart.advice(), new UiRect(box.x() + 16, box.y() + 3,
                    box.width() - 21, 2 * UiTheme.LINE), ADVICE_TEXT);
        } else {
            UiText.drawWrapped(graphics, font, heart.advice(), box.inset(0, 3), UiTheme.INK_MUTED);
        }
    }

    private void renderOverview(GuiGraphicsExtractor graphics) {
        UiRect inner = overviewRect.inset(UiTheme.PADDING, 0);
        if (heart.services().isEmpty()) {
            UiText.drawCentered(graphics, font, Component.translatable(KEY + "no_faction"),
                    new UiRect(inner.x(), inner.y() + 8, inner.width(), 12), UiTheme.TEXT_MUTED);
        } else {
            ReputationTier tier = tier();
            UiRect band = new UiRect(overviewRect.x() + 1, overviewRect.y(), overviewRect.width() - 2, 32);
            boolean hostile = hostile();
            UiDraw.fill(graphics, band, hostile ? BAND_COLOR : UiTheme.PARCHMENT);
            UiRect text = band.inset(UiTheme.PADDING, 4).beforeRight(CHIP_AREA, 4);
            UiText.draw(graphics, font, heart.welcome(), text.x(), text.y(), text.width(),
                    hostile ? UiTheme.DANGER_TEXT : UiTheme.INK);
            Component second = hostile ? Component.translatable(KEY + "hostile_warning")
                    : Component.translatable(KEY + "reputation_line", heart.villageValue(), heart.villageWeight(),
                            heart.factionValue(), 100 - heart.villageWeight());
            UiText.draw(graphics, font, second, text.x(), text.y() + 12, text.width(),
                    hostile ? 0xFFF2B8AC : UiTheme.INK_MUTED);
            renderChip(graphics, tier, band.inset(UiTheme.PADDING, 4).rightPart(CHIP_AREA).x(), band.y() + 9, false);
            graphics.text(font, Component.translatable(KEY + "here_for_you"), inner.x(), band.bottom() + 3,
                    UiTheme.TEXT_MUTED, false);
            for (int i = 0; i < cards.size(); i++) {
                Card card = cards.get(i);
                UiRect row = card.rect();
                if (i % 2 == 0) {
                    UiDraw.fill(graphics, row, UiTheme.WOOD_ROW);
                }
                Service service = card.service();
                int color = switch (service.status()) {
                    case VillageHeartPayload.AVAILABLE -> UiTheme.TEXT_GOOD;
                    case VillageHeartPayload.REFUSED -> UiTheme.TEXT_BAD;
                    case VillageHeartPayload.LATER -> UiTheme.TEXT_FAINT;
                    default -> UiTheme.TEXT_MUTED;
                };
                int y = UiText.textY(row);
                int stateWidth = UiText.drawRight(graphics, font, Component.literal(service.state().getString()),
                        row.right() - 3, y, row.width() * 3 / 5, color);
                UiText.draw(graphics, font, service.name(), row.x() + 3, y, row.width() - stateWidth - 10,
                        UiTheme.TEXT);
            }
            int adviceY = cards.isEmpty() ? band.bottom() + 16 : cards.get(cards.size() - 1).rect().bottom() + 4;
            boolean questButton = heart.services().stream().anyMatch(service -> service.action()
                    == VillageHeartPayload.ACTION_QUEST_BOARD && service.status() != VillageHeartPayload.REFUSED);
            if (questButton) {
                adviceY += UiTheme.CONTROL + 4;
            }
            UiText.drawWrapped(graphics, font, heart.advice(), new UiRect(inner.x(), adviceY, inner.width(),
                    2 * UiTheme.LINE), 0xFFD8CFBD);
        }
        if (!heart.sections().isEmpty()) {
            UiRect bottom = new UiRect(overviewRect.x() + 1, overviewRect.bottom() - 4 - UiTheme.CONTROL - 13,
                    overviewRect.width() - 2, 13 + UiTheme.CONTROL + 4);
            UiDraw.hLine(graphics, bottom.x(), bottom.y(), bottom.width(), UiTheme.WOOD_RAISED);
            graphics.text(font, Component.translatable(KEY + "details_title"), inner.x(), bottom.y() + 3,
                    UiTheme.TEXT_MUTED, false);
        }
    }

    @Override
    protected void renderOverlay(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (playerRect.width() <= 0) {
            return;
        }
        for (Card card : cards) {
            if (card.service().items().isEmpty() || card.layout() == null) {
                continue;
            }
            int x = card.rect().x() + CARD_INSET + font.width(Component.translatable(KEY + "looks_for")) + 3;
            int y = card.rect().y() + card.layout().itemsY();
            for (String item : card.service().items()) {
                UiRect icon = new UiRect(x, y, ICON, ICON);
                if (icon.contains(mouseX, mouseY)) {
                    ItemStack stack = UiDraw.stack(item);
                    if (!stack.isEmpty()) {
                        graphics.setTooltipForNextFrame(font, stack, mouseX, mouseY);
                    }
                    return;
                }
                x += ICON + 2;
            }
        }
    }
}
