package io.github.nicolasgoyon.folkhold.world.client;

import java.util.Optional;
import net.minecraft.network.chat.Component;

/**
 * The text of the next market day of a village: "Market: today", "Market: tomorrow" or "Market: in 3 days". The
 * territory HUD and the quest board show it. The server gives the number of days.
 */
public final class MarketDayText {
    private static final String KEY = "hud.folkhold_world.next_market.";

    private MarketDayText() {
    }

    /**
     * The translation key of the text for a number of days.
     *
     * @param days the days to the next market day: 0 on a market day, -1 for no market schedule
     * @return the key, or empty for no market schedule
     */
    static Optional<String> key(int days) {
        if (days < 0) {
            return Optional.empty();
        }
        return Optional.of(KEY + (days == 0 ? "today" : days == 1 ? "tomorrow" : "days"));
    }

    /**
     * The text for a number of days.
     *
     * @param days the days to the next market day: 0 on a market day, -1 for no market schedule
     * @return the text, or empty for no market schedule
     */
    public static Optional<Component> of(int days) {
        return key(days).map(key -> Component.translatable(key, days));
    }
}
