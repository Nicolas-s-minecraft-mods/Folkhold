package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.core.sim.village.BuildingTiers;
import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.village.TemplateSigns;
import io.github.nicolasgoyon.folkhold.world.village.VillageReference;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingPools;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * The homes with more storeys and with a cellar of a narrow village: a village whose ground does not hold the job
 * posts and the home beds of its level (plan version {@link PlanVersion#NARROW_STOREYS}).
 *
 * <ul>
 *   <li>A home gets the piece of its next tier (see {@link BuildingCatalogue#tierOfTemplate}) with the same origin and
 *       the same turn. The piece has the footprint of the home, thus the plan does not change.</li>
 *   <li>For each missing job post, a house-workshop gets a storey: the storey has a job post of its job and 2
 *       beds.</li>
 *   <li>Then the homes with no job sign give the missing home beds. The house-workshops give them when no other home
 *       can get a storey.</li>
 *   <li>The home with the lowest tier comes first, then the nearest home to the middle of the village. The highest tier
 *       is {@link BuildingTiers#narrowTier}.</li>
 *   <li>When no home can get a storey and home beds are missing, the homes with no job sign get a cellar, the nearest
 *       home first (plan version {@link PlanVersion#CELLARS}, see {@link BuildingCatalogue#cellarOfTemplate}). The
 *       cellar has 2 beds. The piece has the home at the same place: its origin is lower.</li>
 *   <li>A home with no piece of a next tier and no piece with a cellar keeps its piece, for example a cliff house.</li>
 *   <li>The homes of a cave village keep their piece: the rock is above them.</li>
 * </ul>
 */
final class TallerHomes {
    private final RegistryAccess registries;
    private final StructureTemplateManager templates;
    private final int maxTier;
    /** The elements of the buildings of the variant, by template. */
    private final Map<Identifier, StructurePoolElement> elements = new HashMap<>();
    private final IdentityHashMap<StructurePoolElement, TemplateSigns> signs = new IdentityHashMap<>();
    /** The piece of each home with more storeys or with a cellar. */
    private final IdentityHashMap<PoolElementStructurePiece, PoolElementStructurePiece> taller =
            new IdentityHashMap<>();
    /** The job posts and the home beds of the buildings, with the new storeys and the cellars. */
    private int posts;
    private int beds;

    private TallerHomes(RegistryAccess registries, StructureTemplateManager templates, BuildingPools pools,
            int maxTier) {
        this.registries = registries;
        this.templates = templates;
        this.maxTier = maxTier;
        pools.elements().forEach(element -> VillageReference.templateOf(registries, element)
                .ifPresent(id -> elements.put(id, element)));
    }

    /**
     * Gives more storeys and cellars to the homes of a village.
     *
     * @param registries   the registries of the server
     * @param templates    the structure templates of the server
     * @param pools        the buildings of the variant
     * @param buildings    the buildings of the village
     * @param center       the middle of the village
     * @param level        the level of the village
     * @param postTarget   the job posts of the level
     * @param bedTarget    the home beds that the village needs
     * @return the homes with more storeys and with a cellar
     */
    static TallerHomes of(RegistryAccess registries, StructureTemplateManager templates, BuildingPools pools,
            List<PoolElementStructurePiece> buildings, BlockPos center, int level, int postTarget, int bedTarget) {
        TallerHomes result = new TallerHomes(registries, templates, pools,
                BuildingTiers.narrowTier(LevelTables.get(), level));
        if (!VillagePlanVersion.atLeast(PlanVersion.NARROW_STOREYS)) {
            return result;
        }
        for (PoolElementStructurePiece building : buildings) {
            TemplateSigns signs = result.signs(building);
            result.posts += signs.jobs().size();
            result.beds += signs.beds();
        }
        List<PoolElementStructurePiece> nearest = buildings.stream()
                .filter(piece -> result.next(piece).isPresent())
                .sorted(Comparator.comparingDouble(piece -> piece.getBoundingBox().getCenter().distSqr(center)))
                .toList();
        boolean grows = true;
        while (grows && result.posts < postTarget) {
            grows = result.addStorey(nearest, true);
        }
        grows = true;
        while (grows && result.beds < bedTarget) {
            grows = result.addStorey(nearest, false) || result.addStorey(nearest, true);
        }
        if (VillagePlanVersion.atLeast(PlanVersion.CELLARS)) {
            buildings.stream()
                    .sorted(Comparator.comparingDouble(piece -> piece.getBoundingBox().getCenter().distSqr(center)))
                    .takeWhile(piece -> result.beds < bedTarget)
                    .forEach(result::addCellar);
        }
        return result;
    }

    /** The piece of a building with its new storeys and its cellar, or the piece itself. */
    PoolElementStructurePiece piece(PoolElementStructurePiece building) {
        return taller.getOrDefault(building, building);
    }

    /**
     * Gives one more storey to the first home of the lowest tier.
     *
     * @param homes the homes, the nearest to the middle first
     * @param post  true for a home with a job post, false for a home with no job sign
     * @return false if no home can get a storey
     */
    private boolean addStorey(List<PoolElementStructurePiece> homes, boolean post) {
        Optional<PoolElementStructurePiece> lowest = homes.stream()
                .filter(home -> signs(piece(home)).jobs().isEmpty() != post && next(piece(home)).isPresent())
                .min(Comparator.comparingInt(home -> tier(piece(home)).map(BuildingCatalogue.TemplateTier::tier)
                        .orElse(BuildingTiers.FIRST)));
        if (lowest.isEmpty()) {
            return false;
        }
        PoolElementStructurePiece before = piece(lowest.get());
        StructurePoolElement element = next(before).orElseThrow();
        replace(lowest.get(), lowered(before, element, 0));
        return true;
    }

    /** Gives a cellar to a home at its highest tier, when the home has a piece with a cellar. */
    private void addCellar(PoolElementStructurePiece home) {
        PoolElementStructurePiece before = piece(home);
        Optional<Identifier> cellar = next(before).isPresent() ? Optional.empty()
                : VillageReference.templateOf(registries, before.getElement())
                        .flatMap(BuildingCatalogue::cellarOfTemplate);
        cellar.map(elements::get).ifPresent(element -> replace(home, lowered(before, element,
                element.getBoundingBox(templates, BlockPos.ZERO, Rotation.NONE).getYSpan()
                        - before.getBoundingBox().getYSpan())));
    }

    /** The piece of an element with its origin a number of layers below a piece, and with the ground of this piece. */
    private PoolElementStructurePiece lowered(PoolElementStructurePiece before, StructurePoolElement element,
            int layers) {
        BlockPos origin = before.getPosition().below(layers);
        int ground = before.getGroundLevelDelta() + layers;
        if (before instanceof CavePiece) {
            return new CavePiece(templates, element, origin, ground, before.getRotation());
        }
        return new PoolElementStructurePiece(templates, element, origin, ground, before.getRotation(),
                element.getBoundingBox(templates, origin, before.getRotation()), LiquidSettings.APPLY_WATERLOGGING);
    }

    /** Puts a piece in the place of a home, and counts its new job posts and home beds. */
    private void replace(PoolElementStructurePiece home, PoolElementStructurePiece after) {
        PoolElementStructurePiece before = piece(home);
        before.getJunctions().forEach(after::addJunction);
        taller.put(home, after);
        posts += signs(after).jobs().size() - signs(before).jobs().size();
        beds += signs(after).beds() - signs(before).beds();
    }

    private TemplateSigns signs(PoolElementStructurePiece piece) {
        return signs.computeIfAbsent(piece.getElement(), element -> TemplateSigns.ofPlan(registries, templates,
                element));
    }

    private Optional<BuildingCatalogue.TemplateTier> tier(PoolElementStructurePiece piece) {
        return VillageReference.templateOf(registries, piece.getElement()).flatMap(BuildingCatalogue::tierOfTemplate);
    }

    /** The element of the next tier of a home, or empty when the home has the highest tier or no next piece. */
    private Optional<StructurePoolElement> next(PoolElementStructurePiece piece) {
        return tier(piece).filter(tier -> BuildingTiers.grows(true, false, tier.tier(), maxTier))
                .flatMap(BuildingCatalogue.TemplateTier::next).map(elements::get);
    }
}
