package io.github.nicolasgoyon.folkhold.world.client;

import io.github.nicolasgoyon.folkhold.core.client.ui.UiRect;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * The positions of the HUD panels at the top of the screen. The territory panel ({@link TerritoryHud}), the quest
 * panel ({@link QuestHud}) and the territory title ({@link TerritoryTitleHud}) use this one computation with the
 * real size of each panel. Thus the panels do not overlap, for all numbers of lines and all text lengths.
 *
 * <ul>
 *   <li>The territory panel is at the top right, below the vanilla icons of the status effects.</li>
 *   <li>The title is at the center, at 1/5 of the screen height. If it overlaps the territory panel, it goes to the
 *       left of the territory panel. If the screen has no space at the left, it goes below the territory panel.</li>
 *   <li>The quest panel is at the top right, below the territory panel. If it overlaps the title, it goes below the
 *       title.</li>
 * </ul>
 */
final class HudLayout {
    /** The space between the panels and the edges of the screen. */
    static final int MARGIN = 4;
    /** The space between two panels. */
    static final int GAP = 2;
    /** The height of a row of vanilla effect icons, with its gap. */
    static final int EFFECT_ROW = 26;

    /**
     * The size of a panel, in pixels of the screen.
     *
     * @param width  the width
     * @param height the height
     */
    record Size(int width, int height) {
    }

    /**
     * The positions of the panels that show, in pixels of the screen.
     *
     * @param territory the territory panel
     * @param title     the territory title
     * @param quests    the quest panel
     */
    record Layout(Optional<UiRect> territory, Optional<UiRect> title, Optional<UiRect> quests) {
    }

    private HudLayout() {
    }

    /**
     * The positions of the panels.
     *
     * @param screenWidth  the width of the screen, in GUI pixels
     * @param screenHeight the height of the screen, in GUI pixels
     * @param effects      the height of the vanilla icons of the status effects (0, 1 or 2 rows)
     * @param territory    the size of the territory panel, if it shows
     * @param title        the size of the territory title, if it shows
     * @param quests       the size of the quest panel, if it shows
     * @return the positions
     */
    static Layout of(int screenWidth, int screenHeight, int effects, Optional<Size> territory, Optional<Size> title,
            Optional<Size> quests) {
        int top = MARGIN + effects;
        Optional<UiRect> territoryRect = territory.map(size -> new UiRect(screenWidth - MARGIN - size.width(), top,
                size.width(), size.height()));
        Optional<UiRect> titleRect = title.map(size -> titleRect(screenWidth, screenHeight, size, territoryRect));
        Optional<UiRect> questRect = quests.map(size -> {
            int y = territoryRect.map(rect -> rect.bottom() + GAP).orElse(top);
            UiRect rect = new UiRect(screenWidth - MARGIN - size.width(), y, size.width(), size.height());
            if (titleRect.isPresent() && overlaps(rect, titleRect.get())) {
                rect = new UiRect(rect.x(), titleRect.get().bottom() + GAP, rect.width(), rect.height());
            }
            return rect;
        });
        return new Layout(territoryRect, titleRect, questRect);
    }

    private static UiRect titleRect(int screenWidth, int screenHeight, Size size, Optional<UiRect> territory) {
        UiRect rect = new UiRect((screenWidth - size.width()) / 2, screenHeight / 5, size.width(), size.height());
        if (territory.isEmpty() || !overlaps(rect, territory.get())) {
            return rect;
        }
        int left = territory.get().x() - GAP - size.width();
        if (left >= MARGIN) {
            return new UiRect(left, rect.y(), rect.width(), rect.height());
        }
        return new UiRect(rect.x(), territory.get().bottom() + GAP, rect.width(), rect.height());
    }

    /** True if two rectangles have a common area. */
    static boolean overlaps(UiRect a, UiRect b) {
        return a.x() < b.right() && b.x() < a.right() && a.y() < b.bottom() && b.y() < a.bottom();
    }

    /** The positions of the panels now, from the state of the 3 panels. */
    static Layout current(Minecraft minecraft, GuiGraphicsExtractor graphics, LocalPlayer player) {
        int width = graphics.guiWidth();
        return of(width, graphics.guiHeight(), effectsHeight(player), TerritoryHud.size(minecraft.font, player),
                TerritoryTitleHud.size(minecraft.font), QuestHud.size(minecraft.font, player, width));
    }

    /** The height of the vanilla icons of the status effects: one row for good effects, one row for bad effects. */
    static int effectsHeight(LocalPlayer player) {
        boolean beneficial = false;
        boolean harmful = false;
        for (MobEffectInstance effect : player.getActiveEffects()) {
            if (!effect.showIcon()) {
                continue;
            }
            if (effect.getEffect().value().isBeneficial()) {
                beneficial = true;
            } else {
                harmful = true;
            }
        }
        return harmful ? 2 * EFFECT_ROW : beneficial ? EFFECT_ROW : 0;
    }
}
