package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.core.sim.economy.Job;
import io.github.nicolasgoyon.folkhold.core.sim.economy.JobAssignment;
import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillagePlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillageSize;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.FreePlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Plaza;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.WallSurface;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.economy.EconomyData;
import io.github.nicolasgoyon.folkhold.world.economy.Merchants;
import io.github.nicolasgoyon.folkhold.world.faction.CultureMap;
import io.github.nicolasgoyon.folkhold.world.level.TerrainCache;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.village.VillageBeds;
import io.github.nicolasgoyon.folkhold.world.village.VillageSizes;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingPools;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure.GenerationContext;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * The layout of a village with a free outline (see {@link FreePlan}), from the plan version
 * {@link PlanVersion#FREE_OUTLINE}.
 *
 * <ul>
 *   <li>A cave village and a village with no catalogue of buildings keep the plan of street pieces. A maritime
 *       village has a free outline from the plan version {@link PlanVersion#FREE_COAST}.</li>
 *   <li>A maritime village has streets and buildings on stilts on the water near the shore (see
 *       {@link VillageSiteGrid#withStilts}). Its buildings are those of its culture on land, with a fish market near
 *       the water and a smokehouse.</li>
 *   <li>The plaza goes to the best flat ground near the middle of the start chunk (see {@link Plaza}).</li>
 *   <li>When the ground does not hold all the buildings, the homes get more storeys (see {@link TallerHomes}).</li>
 *   <li>All the walls and all the bands are in the pieces of the village structure: the village has no ring
 *       district.</li>
 * </ul>
 */
final class FreeVillage {
    /** The radius of the ground that the search of the plaza reads, in blocks. */
    private static final int PLAZA_RADIUS = 104;
    /** The shares of the ground under the buildings for a village with missing buildings: more ground each time. */
    private static final List<Double> COVERS = List.of(0.2, 0.16, 0.12);

    private FreeVillage() {
    }

    /**
     * True if the village of a start gets the layout with a free outline.
     *
     * @param context the context of the generation
     * @param start   the start
     */
    static boolean applies(GenerationContext context, FortifiedVillageStructure.Start start) {
        return VillagePlanVersion.atLeast(version(start.maritime()))
                && start.cave().isEmpty()
                && pools(context, start.variant(), start.center()).isPresent();
    }

    /** The first plan version with a free outline for a village on the coast or on land. */
    static int version(boolean maritime) {
        return maritime ? PlanVersion.FREE_COAST : PlanVersion.FREE_OUTLINE;
    }

    /** The buildings of the catalogue for a variant, in the culture of the middle of the village. */
    static Optional<BuildingPools> pools(GenerationContext context, FortifiedVillageStructure.Variant variant,
            BlockPos center) {
        Identifier homes = variant.homes().unwrapKey().orElseThrow().identifier();
        String culture = new CultureMap(context.seed(), context.biomeSource(), context.randomState().sampler())
                .cultureAt(center.getX(), center.getZ());
        if (variant.maritime()) {
            return BuildingPools.ofCoast(context.registryAccess(), homes, culture);
        }
        return BuildingPools.of(context.registryAccess(), homes, Optional.of(culture));
    }

    /**
     * The middle of the plaza of a village, on its ground: the best flat ground near the middle of the start chunk.
     *
     * @param terrain the terrain cache of the layout
     * @param chunk   the start chunk
     * @return the position
     */
    static BlockPos plaza(TerrainCache terrain, ChunkPos chunk) {
        VillageSiteGrid site = plazaSite(terrain, chunk);
        return center(site, Plaza.find(site.grid()));
    }

    /** As {@link #plaza}, or empty if the site has too little ground for a village. */
    static Optional<BlockPos> plazaWithGround(TerrainCache terrain, ChunkPos chunk, boolean coast, int ground) {
        VillageSiteGrid site = coast ? plazaSite(terrain, chunk).withStilts() : plazaSite(terrain, chunk);
        return Plaza.findWithGround(site.grid(), ground).map(plaza -> center(site, plaza));
    }

    private static VillageSiteGrid plazaSite(TerrainCache terrain, ChunkPos chunk) {
        return VillageSiteGrid.read(terrain, chunk.getMiddleBlockX(), chunk.getMiddleBlockZ(), PLAZA_RADIUS);
    }

    /** The flat ground that a village of a start level needs, in cells. */
    static int ground(int level) {
        if (!VillagePlanVersion.atLeast(PlanVersion.TIER_GROUND)) {
            return Plaza.MIN_GROUND;
        }
        return Plaza.ground(VillageSizes.forLevel(level).plots(LevelTables.get().traits(level).maxPopulation(),
                VillageBeds.planStaff()));
    }

    /**
     * The key of the plaza of a village in the cache of the hearts: no search of the heart has this shift. The ground
     * that the village needs is in the place of the largest offset.
     */
    static HeartSearch.Key key(GenerationContext context, int ground) {
        return new HeartSearch.Key(context.chunkGenerator(), context.randomState(), context.seed(),
                context.chunkPos().pack(), PLAZA_RADIUS, ground, 0, 0);
    }

    private static BlockPos center(VillageSiteGrid site, Plaza plaza) {
        return new BlockPos(site.minX() + plaza.centerX(), plaza.height(), site.minZ() + plaza.centerZ());
    }

    /**
     * Makes the layout.
     *
     * @param context the context of the generation at the start chunk
     * @param start   the start of the village
     * @param level   the start level
     * @return the layout
     */
    static FortifiedVillageStructure.Layout layout(GenerationContext context, FortifiedVillageStructure.Start start,
            int level) {
        return layout(context, start, level, false);
    }

    /** A plan and the number of buildings that it does not have. */
    private record Planned(FreePlan plan, int missing) {
        /** The plan of the needs. When buildings are missing, a plan with more ground can take its place. */
        static Planned of(VillageSiteGrid site, FreeNeeds needs, int beds) {
            FreePlan plan = FreePlan.of(site.grid(), needs.catalogue(), needs.level());
            int missing = needs.missing(plan, beds);
            for (int i = 0; i < COVERS.size() && missing > 0; i++) {
                FreePlan larger = FreePlan.of(site.grid(), needs.catalogue(), needs.withCover(COVERS.get(i)).level());
                int others = needs.missing(larger, beds);
                if (others < missing) {
                    plan = larger;
                    missing = others;
                }
            }
            return new Planned(plan, missing);
        }
    }

    /** Makes the layout, with no job of the water when {@code dry} is true. */
    private static FortifiedVillageStructure.Layout layout(GenerationContext context,
            FortifiedVillageStructure.Start start,
            int level, boolean dry) {
        StructureTemplateManager templates = context.structureTemplateManager();
        FortifiedVillageStructure.Variant variant = start.variant();
        VillageSize size = VillageSizes.forLevel(level);
        long seed = VillagePlanPieces.seed(context.seed(), context.chunkPos());
        VillagePlanPieces.Posts posts = FortifiedVillageStructure.posts(context, start.center(), level, seed);
        int beds = VillageBeds.planBeds(LevelTables.get().traits(level).maxPopulation());
        FreeNeeds needs = FreeNeeds.of(pools(context, variant, start.center()).orElseThrow(), level, size,
                given -> jobs(posts, given, level), beds,
                RandomSource.create(seed));
        if (dry) {
            needs = needs.dry();
        }
        VillageSiteGrid site = VillageSiteGrid.read(start.terrain(), context.chunkPos().getMiddleBlockX(),
                context.chunkPos().getMiddleBlockZ(), VillageSiteGrid.MAX_RADIUS);
        if (start.maritime()) {
            site = site.withStilts();
        } else if (VillagePlanVersion.atLeast(PlanVersion.TWO_BANKS)) {
            site = site.withTwoBanks();
        }
        Planned planned = Planned.of(site, needs, beds);
        if (needs.missesWater(planned.plan)) {
            return layout(context, start, level, true);
        }
        Optional<FreeNeeds> single = needs.withoutSecondPost(planned.plan);
        if (single.isPresent()) {
            Planned other = Planned.of(site, single.get(), beds);
            if (single.get().hasWaterBuildings(other.plan, planned.plan)) {
                needs = single.get();
                planned = other;
            }
        }
        FreePlan plan = planned.plan;
        int missing = planned.missing;
        List<WallSurface> walls = plan.walls(plan.surface(), FortifiedVillageStructure.towers(size),
                FreeWalls.shortSpace());
        FreeStreetPiece.Materials materials = new FreeStreetPiece.Materials(variant.wall().streetStairs(),
                variant.wall().pier().rail(), Blocks.LANTERN.defaultBlockState(),
                start.maritime() ? Optional.of(variant.wall().pier()) : Optional.empty());
        FreeBuildings.Result buildings = FreeBuildings.of(templates, site, plan, walls, materials, needs::element);

        List<PoolElementStructurePiece> village = new ArrayList<>();
        village.add(FreeBuildings.plaza(templates, site, plan, start.plaza().getElement()));
        TallerHomes homes = TallerHomes.of(context.registryAccess(), templates,
                pools(context, variant, start.center()).orElseThrow(), buildings.buildings(),
                center(site, plan.ground().plaza()), level, posts.count(), beds);
        buildings.buildings().stream().map(homes::piece).forEach(village::add);
        List<StructurePiece> wallPieces = new ArrayList<>();
        FreeWalls.bridge(site, plan.ground(), variant.wall().pier()).ifPresent(wallPieces::add);
        for (WallSurface wall : walls) {
            wallPieces.addAll(FreeWalls.of(templates, site, wall, variant.wall()));
        }
        List<StructurePiece> ground = new ArrayList<>(buildings.streets());
        ground.addAll(buildings.spare());
        ground.add(new FreeOutlinePiece(site, plan.outline(walls.getLast()), new FreeOutlinePiece.Style(walls.size(),
                needs.homeFootprint(), materials)));

        List<String> problems =
                new ArrayList<>(needs.missing().stream().map(kind -> "no building of " + kind).toList());
        buildings.missing().forEach(building -> problems.add("no building for the plot " + building.plot()));
        int needed = needs.needed(plan);
        if (!problems.isEmpty() || missing > 0) {
            FolkholdWorld.LOGGER.warn("The village of the level {} in the start chunk {} has {} missing buildings of "
                    + "{} and these problems: {}", level, context.chunkPos(), missing, needed, problems);
        }
        VillagePlan none = new VillagePlan(List.of(), List.of(), needed, missing, 0, Map.of(), 0,
                VillagePlan.Rules.NONE);
        return new FortifiedVillageStructure.Layout(level, size, FortifiedVillageStructure.styleOf(variant), none,
                center(site, plan.ground().plaza()), village,
                buildings.spare().stream().map(StructurePiece::getBoundingBox).toList(), wallPieces,
                buildings.buildings().size(), buildings.spare().size(), needs.posts(plan), problems, null,
                List.of(), List.of(),
                ground);
    }

    /**
     * The jobs of the job posts, a different job for each post: the given jobs, then other jobs. In a village with 2
     * posts or more, the last of the other jobs is a job of the water. The job that has its place goes on a site with
     * no water.
     */
    private static FreeNeeds.Jobs jobs(VillagePlanPieces.Posts posts, List<String> given, int level) {
        List<String> jobs = new ArrayList<>(given);
        List<Job> eligible = new ArrayList<>(posts.eligible());
        eligible.removeIf(job -> given.contains(job.id()) || job.nearWater());
        while (jobs.size() < posts.count()) {
            Optional<String> job = JobAssignment.next(jobs, eligible, Merchants::trades,
                    JobAssignment.postSeed(posts.seed(), jobs.size()));
            if (job.isEmpty()) {
                break;
            }
            jobs.add(job.get());
            eligible.removeIf(candidate -> candidate.id().equals(job.get()));
        }
        Optional<String> water = EconomyData.jobs().values().stream().filter(job -> job.nearWater()
                && job.minLevel() <= level && !given.contains(job.id())).map(Job::id).sorted().findFirst();
        if (water.isEmpty() || jobs.size() < 2 || jobs.size() == given.size()) {
            return new FreeNeeds.Jobs(jobs, Optional.empty());
        }
        String dry = jobs.set(jobs.size() - 1, water.get());
        return new FreeNeeds.Jobs(jobs, Optional.of(new FreeNeeds.WaterJob(water.get(), dry)));
    }
}
