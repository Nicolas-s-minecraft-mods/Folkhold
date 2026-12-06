package io.github.nicolasgoyon.folkhold.world.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

class MarketDayTextTest {
    private static final String KEY = "hud.folkhold_world.next_market.";

    @Test
    void keyOfEachNumberOfDays() {
        assertEquals(Optional.of(KEY + "today"), MarketDayText.key(0));
        assertEquals(Optional.of(KEY + "tomorrow"), MarketDayText.key(1));
        assertEquals(Optional.of(KEY + "days"), MarketDayText.key(2));
        assertEquals(Optional.of(KEY + "days"), MarketDayText.key(6));
    }

    @Test
    void noMarketScheduleGivesNoText() {
        assertTrue(MarketDayText.key(-1).isEmpty());
        assertTrue(MarketDayText.of(-1).isEmpty());
    }

    @Test
    void textGivesTheNumberOfDays() {
        Component text = MarketDayText.of(3).orElseThrow();
        TranslatableContents contents = (TranslatableContents) text.getContents();
        assertEquals(KEY + "days", contents.getKey());
        assertArrayEquals(new Object[] {3}, contents.getArgs());
    }
}
