package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.Raster;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.function.IntBinaryOperator;
import java.util.stream.Stream;
import javax.imageio.ImageIO;

/**
 * The sites of the tests. The files of {@code freeplan/} come from {@code tools/greedy2d/fixture.py}: an image of each
 * site, and the plan of the 2D prototype for it.
 */
final class TestSites {
    private static final int WATER = 254;
    private static final int CREVASSE = 253;

    private TestSites() {
    }

    /** The names of the sites with a file. */
    static Stream<String> names() {
        return plans().keySet().stream();
    }

    /** The plans of the prototype, by the name of the site. */
    static JsonObject plans() {
        try (InputStream in = open("plans.json"); Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The site of a file. */
    static SiteGrid site(String name) {
        try (InputStream in = open(name + ".png")) {
            Raster raster = ImageIO.read(in).getRaster();
            int size = raster.getWidth();
            int[] heights = new int[size * size];
            boolean[] water = new boolean[size * size];
            boolean[] crevasse = new boolean[size * size];
            for (int i = 0; i < heights.length; i++) {
                heights[i] = raster.getSample(i % size, i / size, 0);
                int ground = raster.getSample(i % size, i / size, 1);
                water[i] = ground == WATER;
                crevasse[i] = ground == CREVASSE;
            }
            return new SiteGrid(size, heights, water, crevasse);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The size of the village of a site. */
    static GroundPlan.Size size(JsonObject plan) {
        List<Double> shares = plan.getAsJsonArray("shares").asList().stream().map(JsonElement::getAsDouble).toList();
        return new GroundPlan.Size(plan.get("area").getAsInt(), shares);
    }

    /** A dry site with a height for each X and Z. */
    static SiteGrid dry(int size, IntBinaryOperator height) {
        int[] heights = new int[size * size];
        for (int i = 0; i < heights.length; i++) {
            heights[i] = height.applyAsInt(i % size, i / size);
        }
        return new SiteGrid(size, heights, new boolean[size * size], new boolean[size * size]);
    }

    private static InputStream open(String file) {
        return Objects.requireNonNull(TestSites.class.getResourceAsStream("/freeplan/" + file), file);
    }
}
