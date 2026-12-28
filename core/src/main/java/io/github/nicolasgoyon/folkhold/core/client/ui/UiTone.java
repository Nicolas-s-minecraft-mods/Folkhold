package io.github.nicolasgoyon.folkhold.core.client.ui;

/**
 * The meaning of a badge, a status line or a toast, and its colors. A tone never gives the meaning alone: the
 * badge also has a word, and if possible a glyph.
 */
public enum UiTone {
    /** A level, a tier: gold border. */
    GOLD(UiTheme.WOOD_RAISED, UiTheme.GILT, UiTheme.TEXT, "★"),
    /** A good state: calm, active, completed. */
    GOOD(0xFF2F4A2A, 0xFF6E9C4A, UiTheme.TEXT, "✓"),
    /** A warning: alert, stopped caravan. */
    WARN(0xFF5A4114, 0xFFE0A635, UiTheme.TEXT, "!"),
    /** A danger: assault, failed. */
    BAD(0xFF5A1E18, 0xFFE05A47, UiTheme.TEXT, "✕"),
    /** An information: accepted. */
    INFO(0xFF2C3E52, 0xFF5F95C4, UiTheme.TEXT, "i"),
    /** A state that does not count now: ruins. */
    MUTED(0xFF2A231B, 0xFF6E6455, UiTheme.TEXT_MUTED, "–");

    private final int background;
    private final int border;
    private final int text;
    private final String glyph;

    UiTone(int background, int border, int text, String glyph) {
        this.background = background;
        this.border = border;
        this.text = text;
        this.glyph = glyph;
    }

    /** The background of a badge. */
    public int background() {
        return background;
    }

    /** The border of a badge. */
    public int border() {
        return border;
    }

    /** The text of a badge. */
    public int text() {
        return text;
    }

    /** The glyph of the mark of a toast: it gives the tone with no color. */
    public String glyph() {
        return glyph;
    }
}
