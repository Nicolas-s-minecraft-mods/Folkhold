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
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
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
        return json("plans.json");
    }

    /** The building types and the levels of the prototype. */
    static JsonObject buildings() {
        return json("catalogue.json");
    }

    private static JsonObject json(String file) {
        try (InputStream in = open(file); Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The site of a file, for a village that can have ground on 2 banks. */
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
            return new SiteGrid(size, heights, water, crevasse).withTwoBanks();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The size of the village of a site. */
    static GroundPlan.Size size(JsonObject plan) {
        List<Double> shares = plan.getAsJsonArray("shares").asList().stream().map(JsonElement::getAsDouble).toList();
        return new GroundPlan.Size(plan.get("area").getAsInt(), shares);
    }

    /** The building types of the prototype. */
    static Catalogue catalogue() {
        JsonObject data = buildings();
        List<BuildingType> types = data.getAsJsonObject("types").entrySet().stream()
                .map(type -> type(type.getKey(), type.getValue().getAsJsonObject())).toList();
        return new Catalogue(types, data.get("filler").getAsString());
    }

    /** The building types of the prototype with another footprint of the home. */
    static Catalogue catalogue(BuildingType.Footprint home) {
        Catalogue catalogue = catalogue();
        String name = catalogue.home().name();
        return new Catalogue(catalogue.types().stream().map(type -> type.name().equals(name)
                ? new BuildingType(name, home, type.smallFootprint(), type.priority(), type.maxSlope(), type.prefer(),
                        type.distances(), type.avoid(), type.withoutWater(), type.tiers())
                : type).toList(), name);
    }

    private static BuildingType type(String name, JsonObject type) {
        JsonObject rules = type.getAsJsonObject("rules");
        BuildingType.Distances distances = new BuildingType.Distances(number(rules, "min_plaza_distance", 0),
                number(rules, "max_plaza_distance", BuildingType.NO_LIMIT),
                number(rules, "max_gate_distance", BuildingType.NO_LIMIT),
                number(rules, "max_water_distance", BuildingType.NO_LIMIT));
        Optional<BuildingType.Replacement> withoutWater = Optional.ofNullable(type.get("without_water"))
                .map(other -> new BuildingType.Replacement(
                        other.isJsonNull() ? Optional.empty() : Optional.of(other.getAsString())));
        return new BuildingType(name, footprint(type.get("footprint")),
                Optional.ofNullable(type.get("small_footprint")).map(TestSites::footprint),
                type.get("priority").getAsInt(), type.get("max_slope").getAsInt(),
                BuildingType.Preference.valueOf(type.get("prefer").getAsString().toUpperCase(Locale.ROOT)), distances,
                BuildingType.Avoid.NONE, withoutWater,
                type.getAsJsonArray("tiers").asList().stream().map(JsonElement::getAsJsonObject)
                        .map(tier -> new BuildingType.Tier(tier.get("beds").getAsInt(), tier.get("jobs").getAsInt()))
                        .toList());
    }

    private static int number(JsonObject rules, String name, int other) {
        return rules.has(name) ? rules.get(name).getAsInt() : other;
    }

    private static BuildingType.Footprint footprint(JsonElement size) {
        return new BuildingType.Footprint(size.getAsJsonArray().get(0).getAsInt(),
                size.getAsJsonArray().get(1).getAsInt());
    }

    /** The needs of a level of the prototype. */
    static VillageLevel level(String name) {
        JsonObject level = buildings().getAsJsonObject("levels").getAsJsonObject(name);
        Map<String, Integer> counts = new HashMap<>();
        level.getAsJsonObject("counts").entrySet().forEach(e -> counts.put(e.getKey(), e.getValue().getAsInt()));
        List<Double> shares = level.has("ring_share")
                ? level.getAsJsonArray("ring_share").asList().stream().map(JsonElement::getAsDouble).toList()
                : List.of();
        return new VillageLevel(counts, level.get("cover").getAsDouble(), shares,
                level.get("beds").getAsInt(), level.get("jobs").getAsInt());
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
