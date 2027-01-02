package io.github.nicolasgoyon.folkhold.world.workshop;

import io.github.nicolasgoyon.folkhold.world.village.building.BuildingFiles;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingTemplates;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.Identifier;

/**
 * What a plot of the workshop is in the villages: the fields of the building file that the player selects (see
 * {@link BuildingMeta}).
 *
 * @param id      the id of the building
 * @param type    the building type (see {@link BuildingFiles#TYPES})
 * @param job     the job id, for a job post
 * @param tier    the tier, from 1 to {@value #MAX_TIER}
 * @param styles  the village styles that use the building
 * @param culture the culture of the villages that use the building, or empty for all the cultures of the styles
 * @param pools   the plot lists of the village plan, with the weight in each list
 * @param palette true if the wood of the building changes with the biome of the village
 * @param author  the author of the building
 * @param source  the source of the building: a URL, or the name of the tool that made it
 * @param license the SPDX id of the license
 */
public record Definition(Identifier id, String type, Optional<String> job, int tier, List<String> styles,
        Optional<String> culture, Map<String, Integer> pools, boolean palette, String author, String source,
        String license) {
    /** The highest tier. */
    public static final int MAX_TIER = 3;
    /** The source of a building of the project that a player changes in the workshop. */
    public static final String SOURCE = "building workshop";
    /** The type of a building with a job. */
    public static final String JOB_POST = "job_post";

    public Definition {
        styles = List.copyOf(styles);
        pools = Map.copyOf(pools);
        if (type.equals(JOB_POST) != job.isPresent()) {
            throw new IllegalArgumentException("A job post needs a job, and another type has no job: " + id);
        }
        if (!BuildingFiles.TYPES.contains(type) || tier < 1 || tier > MAX_TIER) {
            throw new IllegalArgumentException("Bad type or tier: " + id + ", " + type + ", " + tier);
        }
    }

    /** The definition of a building of the catalogue. */
    public static Definition of(BuildingMeta meta) {
        boolean palette = meta.palette().isPresent() || !meta.variants().isEmpty();
        Optional<String> job = meta.type().equals(JOB_POST) ? meta.job() : Optional.empty();
        return new Definition(meta.id(), meta.type(), job, Math.min(meta.tier(), MAX_TIER), meta.styles(),
                meta.culture(), meta.pools(), palette, meta.author(),
                meta.source().equals(BuildingTemplates.SCRIPT_SOURCE) ? SOURCE
                        : meta.source(), meta.license());
    }

    /**
     * The plot lists of a new building: the list of its type, with the weight 1. The steps of a job post have their
     * own lists.
     */
    public static Map<String, Integer> defaultPools(String type, int tier) {
        return BuildingFiles.defaultPool(type).map(pool -> Map.of(
                type.equals(JOB_POST) && tier > 1 ? pool + "_step" + tier : pool, 1)).orElse(Map.of());
    }

    /** The village style of the culture: the culture Ashmark has the base style. */
    public Optional<String> cultureStyle() {
        return culture.map(value -> value.equals("ashmark") ? BuildingFiles.BASE : value);
    }

    /** True if the village plan puts the building on a street, thus the building needs a door marker. */
    public boolean needsDoor() {
        return !type.equals("field") && !type.equals("mill");
    }

    /** The same definition with another author, source and license. */
    Definition withOrigin(String newAuthor, String newSource, String newLicense) {
        return new Definition(id, type, job, tier, styles, culture, pools, palette, newAuthor, newSource, newLicense);
    }

    /** The same definition with blocks that change with the biome, or not. */
    Definition withPalette(boolean value) {
        return new Definition(id, type, job, tier, styles, culture, pools, value, author, source, license);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putString("Id", id.toString());
        tag.putString("Type", type);
        job.ifPresent(value -> tag.putString("Job", value));
        tag.putInt("Tier", tier);
        ListTag styleList = new ListTag();
        styles.forEach(style -> styleList.add(StringTag.valueOf(style)));
        tag.put("Styles", styleList);
        culture.ifPresent(value -> tag.putString("Culture", value));
        CompoundTag weights = new CompoundTag();
        pools.forEach(weights::putInt);
        tag.put("Pools", weights);
        tag.putBoolean("Palette", palette);
        tag.putString("Author", author);
        tag.putString("Source", source);
        tag.putString("License", license);
        return tag;
    }

    public static Definition load(CompoundTag tag) {
        ListTag styleList = tag.getListOrEmpty("Styles");
        CompoundTag weights = tag.getCompoundOrEmpty("Pools");
        Map<String, Integer> pools = new LinkedHashMap<>();
        weights.keySet().forEach(pool -> pools.put(pool, weights.getIntOr(pool, 0)));
        return new Definition(Identifier.parse(tag.getStringOr("Id", "")), tag.getStringOr("Type", ""),
                tag.getString("Job"), tag.getIntOr("Tier", 1),
                styleList.stream().map(style -> style.asString().orElse("")).toList(), tag.getString("Culture"), pools,
                tag.getBooleanOr("Palette", false), tag.getStringOr("Author", ""), tag.getStringOr("Source", ""),
                tag.getStringOr("License", ""));
    }
}
