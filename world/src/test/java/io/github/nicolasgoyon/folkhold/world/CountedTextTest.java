package io.github.nicolasgoyon.folkhold.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The key of a text with a count. */
class CountedTextTest {
    /** Only the count 1 has the singular text. */
    @Test
    void onlyOneIsSingular() {
        assertEquals("text", CountedText.key("text", 0));
        assertEquals("text.one", CountedText.key("text", 1));
        assertEquals("text", CountedText.key("text", 2));
    }
}
