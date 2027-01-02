package io.github.nicolasgoyon.folkhold.world;

/**
 * The translation key of a text with a count. A text with the count 1 has its own key, with the suffix {@code .one}.
 */
public final class CountedText {
    private static final String ONE = ".one";

    private CountedText() {
    }

    /**
     * The key of a text for a count.
     *
     * @param key   the key of the plural text
     * @param count the count in the text
     * @return the key of the singular text for the count 1, else the given key
     */
    public static String key(String key, long count) {
        return count == 1 ? key + ONE : key;
    }
}
