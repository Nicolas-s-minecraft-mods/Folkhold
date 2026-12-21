package io.github.nicolasgoyon.folkhold.world.client;

import io.github.nicolasgoyon.folkhold.core.client.ui.UiDraw;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiRect;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiStrings;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiText;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTheme;
import io.github.nicolasgoyon.folkhold.world.config.ClientConfig;
import io.github.nicolasgoyon.folkhold.world.network.QuestLogPayload;
import io.github.nicolasgoyon.folkhold.world.network.QuestLogPayload.Entry;
import io.github.nicolasgoyon.folkhold.world.network.QuestLogPayload.Escort;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * The quest panel at the top right of the screen (client option {@link ClientConfig#showQuestHud}), below the
 * territory panel ({@link TerritoryHud}) and the vanilla icons of the status effects, and below the territory title
 * when the title is at its place ({@link HudLayout} gives its position). The minimap of Cartofold and the
 * coordinates are at the top left: the panel does not cover them. The panel has a scale of {@link #SCALE}.
 *
 * <ul>
 *   <li>A header with the number of active quests and the maximum.</li>
 *   <li>A row for each delivery: the item icon, what to do, the items of the player, the arrow and the distance
 *       to the village of the quest, and the time before the deadline. Under 2 minutes, the time is on a red
 *       badge.</li>
 *   <li>A tracker for each escort: the destination and the time, a progress bar, the blocks, the arrow and the
 *       distance to the merchant, the hearts of the merchant, and a warning with the time to come back when the
 *       player is too far.</li>
 * </ul>
 * The times go down with the game time, so they stop while the game is paused.
 * The panel shows nothing when the player has no active quest.
 */
public final class QuestHud {
    private static final String KEY = "hud.folkhold_world.quests.";
    private static final int PAD = 4;
    private static final int ROW = 13;
    private static final int ICON = 10;
    private static final int MIN_WIDTH = 150;
    private static final int MAX_WIDTH = 240;
    /** Under this time, the time of a quest is on a red badge. */
    private static final int URGENT_SECONDS = 120;
    private static final int HEARTS = 4;
    /** The scale of the text and of the icons of the panel. */
    static final float SCALE = 0.75F;

    private QuestHud() {
    }

    public static void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (minecraft.options.hideGui || minecraft.getDebugOverlay().showDebugScreen() || player == null) {
            return;
        }
        Optional<UiRect> rect = HudLayout.current(minecraft, graphics, player).quests();
        if (rect.isEmpty()) {
            return;
        }
        QuestLogPayload log = ClientQuestLog.get();
        Font font = minecraft.font;
        Inventory inventory = player.getInventory();
        long now = player.level().getGameTime();
        int width = panelWidth(font, player, log, graphics.guiWidth());
        graphics.pose().pushMatrix();
        graphics.pose().translate(rect.get().x(), rect.get().y());
        graphics.pose().scale(SCALE, SCALE);
        try {
            renderPanel(graphics, font, player, log, inventory, now,
                    new UiRect(0, 0, width, panelHeight(log.quests())));
        } finally {
            graphics.pose().popMatrix();
        }
    }

    /**
     * The size of the panel now, or empty when the panel does not show (client option off, or no active quest).
     *
     * @param font        the font
     * @param player      the player
     * @param screenWidth the width of the screen, in GUI pixels
     * @return the size, in pixels of the screen
     */
    static Optional<HudLayout.Size> size(Font font, LocalPlayer player, int screenWidth) {
        QuestLogPayload log = ClientQuestLog.get();
        if (!ClientConfig.get().showQuestHud || log.quests().isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(screenSize(panelWidth(font, player, log, screenWidth), panelHeight(log.quests())));
    }

    /**
     * The size on the screen of a panel with the {@link #SCALE}.
     *
     * @param width  the width of the panel, in pixels of the panel
     * @param height the height of the panel, in pixels of the panel
     * @return the size, in pixels of the screen
     */
    static HudLayout.Size screenSize(int width, int height) {
        return new HudLayout.Size(Math.round(width * SCALE), (int) Math.ceil(height * SCALE));
    }

    /** The width of the panel for its rows, in pixels of the panel. */
    private static int panelWidth(Font font, LocalPlayer player, QuestLogPayload log, int screenWidth) {
        Inventory inventory = player.getInventory();
        int width = MIN_WIDTH;
        for (Entry entry : log.quests()) {
            int toward = toward(player, entry).map(text -> font.width(text) + 6).orElse(0);
            if (entry.escort().isPresent()) {
                Escort escort = entry.escort().get();
                int title = ICON + 4 + font.width(entry.name()) + 8 + font.width("00:00");
                int blocks = font.width(blocks(escort)) + 8 + toward;
                int merchant = escort.maxHealth() > 0 ? font.width(merchant(escort)) : 0;
                merchant = Math.max(merchant, escort.attacked() ? font.width(attack(escort)) : 0);
                width = Math.max(width, Math.max(title, Math.max(blocks, merchant)) + 8 + 2 * PAD);
            } else {
                width = Math.max(width, ICON + 4 + font.width(rowText(entry, inventory)) + 6 + toward
                        + font.width("00:00") + 2 * PAD);
            }
        }
        return clampWidth(width, screenWidth);
    }

    /**
     * The width of the panel in its limits: {@link #MAX_WIDTH}, and half of the screen.
     *
     * @param width       the width for the rows, in pixels of the panel
     * @param screenWidth the width of the screen, in GUI pixels
     * @return the width, in pixels of the panel
     */
    static int clampWidth(int width, int screenWidth) {
        return Math.min(width, Math.min(MAX_WIDTH, (int) ((screenWidth / 2 - HudLayout.MARGIN) / SCALE)));
    }

    /**
     * The height of the panel: the header and a row for each quest, in pixels of the panel.
     *
     * @param quests the active quests
     * @return the height
     */
    static int panelHeight(List<Entry> quests) {
        int height = PAD + UiTheme.LINE + 3;
        for (Entry entry : quests) {
            height += entry.escort().map(escort -> escortHeight(escort) + 2).orElse(ROW);
        }
        return height + PAD - 2;
    }

    /** Draws the panel in its own scaled coordinates. */
    private static void renderPanel(GuiGraphicsExtractor graphics, Font font, LocalPlayer player, QuestLogPayload log,
            Inventory inventory, long now, UiRect panel) {
        UiDraw.fill(graphics, panel, UiTheme.HUD);
        UiRect inner = panel.inset(PAD);
        Component header = Component.translatable(KEY + "header", log.quests().size(), log.maxActive());
        UiText.draw(graphics, font, header, inner.x(), inner.y(), inner.width(), UiTheme.GOLD);
        int y = inner.y() + UiTheme.LINE + 3;
        for (Entry entry : log.quests()) {
            if (entry.escort().isPresent()) {
                int h = escortHeight(entry.escort().get());
                renderEscort(graphics, font, player, entry, entry.escort().get(),
                        new UiRect(inner.x(), y, inner.width(), h), now);
                y += h + 2;
            } else {
                renderDelivery(graphics, font, player, entry, inventory, new UiRect(inner.x(), y, inner.width(), ROW),
                        now);
                y += ROW;
            }
        }
    }

    /**
     * The arrow and the distance to the target of a quest: the merchant entity if the client has it, else the
     * position that the server sent.
     */
    private static Optional<Component> toward(LocalPlayer player, Entry entry) {
        Entity entity = entry.targetEntity() == QuestLogPayload.NO_ENTITY ? null
                : player.level().getEntity(entry.targetEntity());
        if (entity != null) {
            return Optional.of(HudDirections.toward(player, entity.getX(), entity.getZ()));
        }
        return entry.target().map(pos -> HudDirections.toward(player, pos.getX() + 0.5, pos.getZ() + 0.5));
    }

    private static Component blocks(Escort escort) {
        return Component.translatable(KEY + "blocks", Math.min(escort.progress(), escort.length()), escort.length());
    }

    private static Component merchant(Escort escort) {
        return Component.translatable(KEY + "merchant", hearts(escort));
    }

    private static Component rowText(Entry entry, Inventory inventory) {
        return rowText(entry, hasItems(entry) ? count(inventory, entry.itemId()) : 0);
    }

    /**
     * The text of a row: what to do, and for a delivery the items of the player. A quest with no items to give (a
     * hunt, an escort) has a count of 0: its row has no progress of items.
     *
     * @param entry the quest
     * @param have  the items of the player
     * @return the text
     */
    static Component rowText(Entry entry, int have) {
        if (!hasItems(entry)) {
            return entry.name();
        }
        boolean ready = have >= entry.count();
        MutableComponent progress = Component.translatable(KEY + "progress", Math.min(have, entry.count()),
                entry.count());
        if (ready) {
            progress = Component.translatable(KEY + "done", progress);
        }
        return Component.empty().append(entry.name()).append(UiStrings.separator().withColor(UiTheme.TEXT_FAINT))
                .append(progress.withColor(ready ? UiTheme.TEXT_GOOD : UiTheme.TEXT_MUTED));
    }

    /** True for a quest with items to give: a delivery. */
    private static boolean hasItems(Entry entry) {
        return entry.escort().isEmpty() && entry.count() > 0;
    }

    private static void renderDelivery(GuiGraphicsExtractor graphics, Font font, LocalPlayer player, Entry entry,
            Inventory inventory, UiRect row, long now) {
        ItemStack stack = UiDraw.stack(entry.itemId());
        if (!stack.isEmpty()) {
            UiDraw.item(graphics, stack, row.x(), row.y() + (row.height() - ICON) / 2, ICON);
        }
        int right = row.right() - renderTime(graphics, font, ClientQuestLog.secondsNow(entry.secondsLeft(), now),
                row.right(), row) - 6;
        Optional<Component> toward = toward(player, entry);
        if (toward.isPresent()) {
            right -= UiText.drawRight(graphics, font, toward.get(), right, UiText.textY(row), row.width() / 3,
                    UiTheme.TEXT_MUTED) + 6;
        }
        int x = row.x() + ICON + 4;
        UiText.draw(graphics, font, rowText(entry, inventory), x, UiText.textY(row), right - x, UiTheme.TEXT);
    }

    /** Draws a time at the right of a row. Returns its width. */
    private static int renderTime(GuiGraphicsExtractor graphics, Font font, int seconds, int right, UiRect row) {
        String time = UiText.clock(seconds);
        int w = font.width(time);
        if (seconds < URGENT_SECONDS) {
            UiRect badge = new UiRect(right - w - 6, row.y() + (row.height() - UiTheme.BADGE) / 2, w + 6,
                    UiTheme.BADGE);
            UiDraw.box(graphics, badge, UiTheme.DANGER, UiTheme.DANGER, false);
            graphics.text(font, time, badge.x() + 3, UiText.textY(badge), UiTheme.DANGER_TEXT, false);
            return w + 6;
        }
        graphics.text(font, time, right - w, UiText.textY(row), UiTheme.TEXT, false);
        return w;
    }

    private static int escortHeight(Escort escort) {
        // Padding, title, gap, bar, gap, blocks line, merchant line, warning line, attack line, padding.
        return 4 + ROW + 2 + 3 + 3 + UiTheme.LINE + (escort.maxHealth() > 0 ? 2 + UiTheme.LINE : 0)
                + (escort.away() ? 2 + UiTheme.LINE : 0) + (escort.attacked() ? 2 + UiTheme.LINE : 0) + 4;
    }

    private static void renderEscort(GuiGraphicsExtractor graphics, Font font, LocalPlayer player, Entry entry, Escort escort,
            UiRect box, long now) {
        boolean warning = escort.away();
        UiDraw.box(graphics, box, warning ? 0x803A1814 : 0x60241C13, warning ? UiTheme.DANGER_EDGE
                : UiTheme.WOOD_EDGE, false);
        UiRect inner = box.inset(4, 4);
        UiRect title = inner.top(ROW);
        ItemStack stack = UiDraw.stack(entry.itemId());
        if (!stack.isEmpty()) {
            UiDraw.item(graphics, stack, title.x(), title.y() + (ROW - ICON) / 2, ICON);
        }
        int timeWidth = renderTime(graphics, font, ClientQuestLog.secondsNow(entry.secondsLeft(), now),
                title.right(), title);
        int x = title.x() + ICON + 4;
        UiText.draw(graphics, font, entry.name(), x, UiText.textY(title), title.right() - timeWidth - 4 - x,
                UiTheme.TEXT);

        int y = title.bottom() + 2;
        double fraction = escort.length() <= 0 ? 0.0 : (double) escort.progress() / escort.length();
        UiDraw.bar(graphics, new UiRect(inner.x(), y, inner.width(), 3), fraction, UiTheme.WOOD_INPUT,
                UiTheme.GOLD);
        y += 3 + 3;
        int lineY = y;
        int towardWidth = toward(player, entry).map(text -> UiText.drawRight(graphics, font, text, inner.right(),
                lineY, inner.width() / 2, UiTheme.GOLD) + 6).orElse(0);
        UiText.draw(graphics, font, blocks(escort), inner.x(), y, inner.width() - towardWidth, UiTheme.TEXT_MUTED);
        if (escort.maxHealth() > 0) {
            y += UiTheme.LINE + 2;
            UiText.draw(graphics, font, merchant(escort), inner.x(), y, inner.width(), UiTheme.TEXT_MUTED);
        }
        if (warning) {
            y += UiTheme.LINE + 2;
            Component text = Component.translatable(KEY + "too_far", escort.distance(), escort.maxDistance(),
                    UiText.clock(ClientQuestLog.secondsNow(escort.awaySeconds(), now)));
            UiText.draw(graphics, font, text, inner.x(), y, inner.width(), UiTheme.TEXT_URGENT);
        }
        if (escort.attacked()) {
            y += UiTheme.LINE + 2;
            UiText.draw(graphics, font, attack(escort), inner.x(), y, inner.width(), UiTheme.TEXT_URGENT);
        }
    }

    /** The line of an attack on the caravan: the raiders that stay, and the wait of the merchant. */
    static Component attack(Escort escort) {
        return Component.translatable(KEY + "ambush", escort.raiders());
    }

    /** The hearts of the merchant: full hearts in red, empty hearts in grey. */
    private static Component hearts(Escort escort) {
        int full = (int) Math.ceil((double) escort.health() * HEARTS / escort.maxHealth());
        full = Math.max(0, Math.min(HEARTS, full));
        return Component.literal("♥".repeat(full)).withColor(UiTheme.TEXT_BAD)
                .append(Component.literal("♡".repeat(HEARTS - full)).withColor(UiTheme.TEXT_FAINT));
    }

    /** The number of items with an id in the inventory of the player. */
    private static int count(Inventory inventory, String itemId) {
        ItemStack wanted = UiDraw.stack(itemId);
        if (wanted.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(wanted.getItem())) {
                count += stack.getCount();
            }
        }
        return count;
    }
}
