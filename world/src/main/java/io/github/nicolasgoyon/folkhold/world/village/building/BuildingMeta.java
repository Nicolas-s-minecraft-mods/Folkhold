package io.github.nicolasgoyon.folkhold.world.village.building;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

/**
 * The metadata of a building file: one JSON file next to the structure file of the building (see
 * {@link BuildingFiles} for the format and {@link BuildingCatalogue} for the sources).
 *
 * @param id         the id of the building, for example {@code folkhold_world:village/valeholm/job_baker}
 * @param type       the building type (see {@link BuildingFiles#TYPES})
 * @param job        the job id of the job sign of the building, or empty for a building with no job
 * @param tier       the tier of the piece: 1, or the step 2 or 3 of a home that grows in place
 * @param steps      the ids of the templates of the next steps, by step
 * @param cellar     the id of the template of the building with a cellar (see {@link BuildingCatalogue#cellarOfTemplate}),
 *                   or empty for a building with no such template
 * @param styles     the village styles that use the building: {@code base}, a culture with a style, or
 *                   {@code maritime}. Empty: all the land styles.
 * @param culture    the culture of the villages that use the building, or empty for all the cultures of the styles
 * @param replaces   the id of the building that this building replaces in the villages that use it, or empty
 * @param structure  the id of the structure template of the base biome variant
 * @param variants   the ids of the structure templates of the other biome variants, by variant name
 * @param width      the size of the box along x
 * @param depth      the size of the box along z
 * @param height     the size of the box along y
 * @param entrance   the entrance of the building, or empty for a building that does not stand on a street plot (a
 *                   field, a mill)
 * @param groundY    the layer of the floor at the door: the Y of the street level in the template
 * @param palette     the palette rule set for a biome variant with no template in {@code variants}, or empty for
 *                    no change of the blocks (see {@link PaletteRules})
 * @param paletteKeep the positions that keep their blocks in all the biome variants
 * @param foundation the rule of the foundation under the building
 * @param sign       the anchor of the job sign or of the building sign, or empty
 * @param beds       the number of home beds of the building: the beds that give places, 0 for a garrison building
 *                   (see {@code VillageBeds#isGarrison})
 * @param workBlocks the number of work blocks of the building
 * @param pools      the plot lists of the village plan that take the building, with the weight in each list
 * @param author     the author of the building
 * @param source     the source of the building: a URL or a path in the repository
 * @param license    the SPDX id of the license of the building
 */
public record BuildingMeta(Identifier id, String type, Optional<String> job, int tier,
        Map<Integer, Identifier> steps, Optional<Identifier> cellar, List<String> styles, Optional<String> culture,
        Optional<Identifier> replaces, Identifier structure, Map<String, Identifier> variants, int width, int depth,
        int height, Optional<Entrance> entrance, int groundY, Optional<Identifier> palette, List<BlockPos> paletteKeep,
        Foundation foundation,
        Optional<Sign> sign, int beds, int workBlocks, Map<String, Integer> pools, String author, String source,
        String license) {
    public BuildingMeta {
        steps = Map.copyOf(steps);
        styles = List.copyOf(styles);
        variants = Map.copyOf(variants);
        pools = Map.copyOf(pools);
        paletteKeep = List.copyOf(paletteKeep);
    }

    /**
     * The entrance of a building: the position of the door connector on the edge of the box, and the side of the box
     * that faces the street.
     *
     * @param pos  the position in the template
     * @param side the side of the box
     */
    public record Entrance(BlockPos pos, Direction side) {
    }

    /**
     * The anchor of a sign.
     *
     * @param pos    the position in the template
     * @param facing the direction of the face of the sign. For the mounts {@code wall} and {@code board}, the direction
     *               away from the wall
     * @param form   {@code job} for a job sign, {@code building} for a building sign
     * @param mount  the form of the frame of the sign (see {@code SignForm} of the blocks library): a sign on the
     *               ground ({@value #POST}), on an arm out of a wall, under the block above, or a board on a wall
     * @param size   the size of the sign (see {@code SignSize} of the blocks library): {@code small},
     *               {@code standard} or {@code large}. Empty: the sign of the template keeps its size.
     */
    public record Sign(BlockPos pos, Direction facing, String form, String mount, Optional<String> size) {
        /** The mount of a sign on the ground. */
        public static final String POST = "post";

        /** An anchor with the mount {@value #POST} and no size. */
        public Sign(BlockPos pos, Direction facing, String form) {
            this(pos, facing, form, POST);
        }

        /** An anchor with no size. */
        public Sign(BlockPos pos, Direction facing, String form, String mount) {
            this(pos, facing, form, mount, Optional.empty());
        }
    }

    /** The rule of the foundation under a building. */
    public enum Foundation {
        /** The generation fills the ground under the building with the foundation block. */
        FILL,
        /** The building stands on posts. */
        STILTS,
        /** The building has no foundation. */
        NONE
    }

    /**
     * True if a village style uses the building.
     *
     * @param style the style: {@code base}, a culture with a style, or {@code maritime}
     */
    public boolean hasStyle(String style) {
        return styles.isEmpty() ? !style.equals(BuildingFiles.MARITIME) : styles.contains(style);
    }

    /**
     * True if a village of a style and a culture uses the building.
     *
     * @param style   the style: {@code base}, a culture with a style, or {@code maritime}
     * @param village the culture of the village, or empty for a village that gets only the buildings of all the
     *                cultures
     */
    public boolean isFor(String style, Optional<String> village) {
        return hasStyle(style) && (culture.isEmpty() || culture.equals(village));
    }

    /**
     * The id of the template of a biome variant: the template of the variant, else the template of the base variant.
     *
     * @param variant the name of the biome variant, or empty for the base variant
     */
    public Identifier structure(Optional<String> variant) {
        return variant.map(variants::get).orElse(structure);
    }
}
