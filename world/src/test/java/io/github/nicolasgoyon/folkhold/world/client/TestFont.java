package io.github.nicolasgoyon.folkhold.world.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import net.minecraft.client.StringSplitter;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * The text widths of the vanilla font for the layout tests, with no game window.
 *
 * <p>The widths come from the bitmaps of the vanilla font (the files {@code font/include/default.json} and
 * {@code font/include/space.json} of the game resources), with the rule of the game: the advance of a glyph is its
 * last column with pixels, scaled to the line height, plus 1. A bold glyph has 1 more. A character that is not in the
 * bitmaps comes from Unifont in the game: the model gives it 9, the width of a full Unifont glyph.
 *
 * <p>{@link #use(String)} sets the language of the translations: the {@code en_us.json} or {@code fr_fr.json} file
 * of the mod.
 */
final class TestFont {
    /** The advance of a character that the bitmaps do not have. */
    private static final int UNIFONT_ADVANCE = 9;
    private static final Map<Integer, Integer> ADVANCES = load();
    /** The language of the game when the tests start: it gives the visual order of the texts. */
    private static final Language BASE = Language.getInstance();
    /** The splitter of the game with the widths of this model. */
    static final StringSplitter SPLITTER = new StringSplitter(TestFont::advance);

    private TestFont() {
    }

    private static float advance(int codePoint, Style style) {
        int advance = ADVANCES.getOrDefault(codePoint, UNIFONT_ADVANCE);
        return advance + (style.isBold() && codePoint != ' ' ? 1 : 0);
    }

    /** The width of a text, as {@code Font#width} gives it. */
    static int width(FormattedText text) {
        return Mth.ceil(SPLITTER.stringWidth(text));
    }

    /** The width of a string, as {@code Font#width} gives it. */
    static int width(String text) {
        return Mth.ceil(SPLITTER.stringWidth(text));
    }

    /** The width of a sequence, as {@code Font#width} gives it. */
    static int width(FormattedCharSequence text) {
        return Mth.ceil(SPLITTER.stringWidth(text));
    }

    /** The lines of a text in a width, as {@code Font#split} gives them. */
    static List<FormattedText> wrap(FormattedText text, int width) {
        return SPLITTER.splitLines(text, width, Style.EMPTY);
    }

    /**
     * Sets the language of the translations for the next texts.
     *
     * @param code {@code en_us} or {@code fr_fr}
     */
    static void use(String code) {
        Map<String, String> texts = new HashMap<>();
        readLang("/assets/minecraft/lang/" + code + ".json", texts, false);
        readLang("/assets/folkhold_core/lang/" + code + ".json", texts, false);
        readLang("/assets/folkhold_world/lang/" + code + ".json", texts, true);
        Language.inject(new Language() {
            @Override
            public String getOrDefault(String key, String defaultValue) {
                return texts.getOrDefault(key, defaultValue);
            }

            @Override
            public boolean has(String key) {
                return texts.containsKey(key);
            }

            @Override
            public boolean isDefaultRightToLeft() {
                return false;
            }

            @Override
            public FormattedCharSequence getVisualOrder(FormattedText text) {
                return BASE.getVisualOrder(text);
            }
        });
    }

    private static void readLang(String path, Map<String, String> texts, boolean required) {
        try (InputStream in = open(path)) {
            if (in == null) {
                if (required) {
                    throw new IllegalStateException("No language file " + path);
                }
                return;
            }
            JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
                texts.put(entry.getKey(), entry.getValue().getAsString());
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Opens a resource of the game or of a mod. The class loader sees the resources of all the modules. */
    private static InputStream open(String path) {
        ClassLoader loader = TestFont.class.getClassLoader();
        InputStream in = loader.getResourceAsStream(path.substring(1));
        return in != null ? in : Thread.currentThread().getContextClassLoader().getResourceAsStream(path.substring(1));
    }

    private static Map<Integer, Integer> load() {
        Map<Integer, Integer> advances = new HashMap<>();
        for (String file : List.of("space", "default")) {
            JsonObject json = readJson("/assets/minecraft/font/include/" + file + ".json");
            for (JsonElement element : json.getAsJsonArray("providers")) {
                JsonObject provider = element.getAsJsonObject();
                String type = provider.get("type").getAsString();
                if (type.equals("space")) {
                    for (Map.Entry<String, JsonElement> entry : provider.getAsJsonObject("advances").entrySet()) {
                        advances.putIfAbsent(entry.getKey().codePointAt(0), entry.getValue().getAsInt());
                    }
                } else if (type.equals("bitmap")) {
                    readBitmap(provider, advances);
                }
            }
        }
        return advances;
    }

    private static void readBitmap(JsonObject provider, Map<Integer, Integer> advances) {
        String file = provider.get("file").getAsString().replace("minecraft:", "");
        BufferedImage image = readImage("/assets/minecraft/textures/" + file);
        JsonArray rows = provider.getAsJsonArray("chars");
        int[][] chars = new int[rows.size()][];
        for (int r = 0; r < rows.size(); r++) {
            chars[r] = rows.get(r).getAsString().codePoints().toArray();
        }
        int cellWidth = image.getWidth() / chars[0].length;
        int cellHeight = image.getHeight() / chars.length;
        int height = provider.has("height") ? provider.get("height").getAsInt() : 8;
        float scale = (float) height / cellHeight;
        for (int r = 0; r < chars.length; r++) {
            for (int c = 0; c < chars[r].length; c++) {
                int codePoint = chars[r][c];
                if (codePoint == 0 || codePoint == ' ') {
                    continue;
                }
                int actual = actualWidth(image, c * cellWidth, r * cellHeight, cellWidth, cellHeight);
                advances.putIfAbsent(codePoint, (int) (0.5 + actual * scale) + 1);
            }
        }
    }

    /** The last column of a glyph with a pixel that is not transparent, plus 1. */
    private static int actualWidth(BufferedImage image, int x0, int y0, int width, int height) {
        for (int x = width - 1; x >= 0; x--) {
            for (int y = 0; y < height; y++) {
                if ((image.getRGB(x0 + x, y0 + y) >>> 24) != 0) {
                    return x + 1;
                }
            }
        }
        return 0;
    }

    private static JsonObject readJson(String path) {
        try (InputStream in = open(path)) {
            if (in == null) {
                throw new IllegalStateException("No game resource " + path);
            }
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static BufferedImage readImage(String path) {
        try (InputStream in = open(path)) {
            if (in == null) {
                throw new IllegalStateException("No game resource " + path);
            }
            return ImageIO.read(in);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
