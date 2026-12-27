package io.github.nicolasgoyon.folkhold.world.client;

import io.github.nicolasgoyon.folkhold.core.client.ui.UiDraw;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiRect;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiReputation;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiStrings;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiText;
import io.github.nicolasgoyon.folkhold.core.client.ui.UiTheme;
import io.github.nicolasgoyon.folkhold.core.sim.reputation.ReputationTier;
import io.github.nicolasgoyon.folkhold.world.config.ClientConfig;
import io.github.nicolasgoyon.folkhold.world.faction.FactionVisuals;
import io.github.nicolasgoyon.folkhold.world.network.TerritoryStatusPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.ToIntFunction;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * The territory panel at the top right of the screen (client option {@link ClientConfig#showTerritoryHud}).
 *
 * <ul>
 *   <li>The banner of the faction that owns the territory.</li>
 *   <li>Line 1: the faction name in its color, and the reputation tier of the player with its glyph and color. Out
 *       of the territories: "Unclaimed territory".</li>
 *   <li>Line 2: the village near the player, its distance and an arrow to it from the view of the player.</li>
 *   <li>Line 3: the days to the next market day of this village (see {@link MarketDayText}). A village with no
 *       market schedule has no line 3.</li>
 * </ul>
 * The panel goes below the vanilla icons of the status effects ({@link HudLayout} gives its position).
 */
public final class TerritoryHud {
    private static final String KEY = "hud.folkhold_world.territory.";
    private static final int PAD = 4;
    private static final int BANNER_WIDTH = 10;
    private static final int BANNER_HEIGHT = 14;

    private TerritoryHud() {
    }

    public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (minecraft.options.hideGui || minecraft.getDebugOverlay().showDebugScreen() || player == null) {
            return;
        }
        Optional<UiRect> rect = HudLayout.current(minecraft, graphics, player).territory();
        if (rect.isEmpty()) {
            return;
        }
        TerritoryStatusPayload status = ClientTerritory.get();
        List<Component> lines = lines(player, status);
        Font font = minecraft.font;
        boolean banner = status.factionColor() >= 0;
        UiRect panel = rect.get();
        UiDraw.fill(graphics, panel, UiTheme.HUD);
        int x = panel.x() + PAD;
        if (banner) {
            UiDraw.banner(graphics, x, panel.y() + PAD, status.factionColor());
            x += BANNER_WIDTH + PAD;
        }
        int y = panel.y() + PAD;
        for (int i = 0; i < lines.size(); i++) {
            UiText.drawRight(graphics, font, lines.get(i), panel.right() - PAD, y, panel.right() - PAD - x,
                    i == 0 ? UiTheme.TEXT : UiTheme.TEXT_MUTED);
            y += UiTheme.LINE + 2;
        }
    }

    /**
     * The size of the panel now, or empty when the panel does not show (client option off, no territory, or a
     * building workshop).
     *
     * @param font   the font
     * @param player the player
     * @return the size, in pixels of the screen
     */
    static Optional<HudLayout.Size> size(Font font, LocalPlayer player) {
        TerritoryStatusPayload status = ClientTerritory.get();
        if (!ClientConfig.get().showTerritoryHud || status.faction().isEmpty() || ClientWorkshop.isActive()) {
            return Optional.empty();
        }
        return Optional.of(size(font::width, lines(player, status), status.factionColor() >= 0));
    }

    /**
     * The size of the panel for its lines.
     *
     * @param width  the width of a text, in pixels
     * @param lines  the lines of the panel (1 to 3)
     * @param banner true when the panel has the banner of a faction
     * @return the size, in pixels of the screen
     */
    static HudLayout.Size size(ToIntFunction<Component> width, List<Component> lines, boolean banner) {
        int textWidth = 0;
        for (Component line : lines) {
            textWidth = Math.max(textWidth, width.applyAsInt(line));
        }
        return new HudLayout.Size(PAD + (banner ? BANNER_WIDTH + PAD : 0) + textWidth + PAD,
                PAD + Math.max(lines.size() * (UiTheme.LINE + 2) - 2, banner ? BANNER_HEIGHT : 0) + PAD);
    }

    /** The lines of the panel: the faction, then the village and the next market day when a village is near. */
    private static List<Component> lines(LocalPlayer player, TerritoryStatusPayload status) {
        List<Component> lines = new ArrayList<>();
        Component faction = status.faction().orElse(Component.empty());
        lines.add(status.tier().map(name -> factionLine(faction, name)).orElse(faction));
        status.village().ifPresent(village -> {
            lines.add(villageLine(player, village, status));
            MarketDayText.of(status.marketDays()).ifPresent(lines::add);
        });
        return lines;
    }

    /** The faction and the tier of the player: "Ashmark · ✓ Friend". */
    static Component factionLine(Component faction, String tierName) {
        ReputationTier tier = ReputationTier.fromSerializedName(tierName).orElse(ReputationTier.NEUTRAL);
        Component title = FactionVisuals.tierTitle(tier).withColor(UiReputation.textOnWood(tier));
        return Component.empty().append(faction).append(UiStrings.separator().withColor(UiTheme.TEXT_FAINT))
                .append(title);
    }

    /** The village, its distance and the arrow to it: "Holmstead · 120 m ↗". */
    private static Component villageLine(LocalPlayer player, Component village, TerritoryStatusPayload status) {
        if (status.villagePos().isEmpty()) {
            return village;
        }
        BlockPos pos = status.villagePos().get();
        double x = pos.getX() + 0.5;
        double z = pos.getZ() + 0.5;
        return Component.translatable(KEY + "village", village,
                HudDirections.distanceText(HudDirections.distance(player, x, z)), HudDirections.arrow(player, x, z));
    }
}
