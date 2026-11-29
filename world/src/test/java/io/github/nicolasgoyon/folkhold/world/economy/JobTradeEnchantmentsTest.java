package io.github.nicolasgoyon.folkhold.world.economy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.electronwill.nightconfig.core.CommentedConfig;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The blocked enchantment list of the mod Clean Market in the job trades. */
class JobTradeEnchantmentsTest {
    /** The world mod reads the config of the mod id {@code cleanmarket} at the path of the Clean Market list. */
    @Test
    void readsTheListOfTheModIdCleanmarket() {
        assertEquals("cleanmarket", JobTradeEnchantments.CLEAN_MARKET);
        assertEquals("blockedEnchantments.enchantments", JobTradeEnchantments.CLEAN_MARKET_LIST);
    }

    /** The ids and the tags of the list are the blocked entries. An entry that is not text is ignored. */
    @Test
    void blockedEntriesComeFromTheList() {
        CommentedConfig values = CommentedConfig.inMemory();
        values.set("blockedEnchantments.enchantments", List.of("minecraft:mending", "#c:curses", 3));
        assertEquals(List.of("minecraft:mending", "#c:curses"), JobTradeEnchantments.blockedEntries(values));
    }

    /** A config with no list at the path gives no blocked entry. */
    @Test
    void noListGivesNoEntry() {
        CommentedConfig values = CommentedConfig.inMemory();
        values.set("blockedEnchantments.other", List.of("minecraft:mending"));
        assertTrue(JobTradeEnchantments.blockedEntries(values).isEmpty());
    }
}
