package io.github.nicolasgoyon.folkhold.world.village.structure;

import io.github.nicolasgoyon.folkhold.core.sim.village.PlanVersion;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillageBuildings;
import io.github.nicolasgoyon.folkhold.core.sim.village.VillageSize;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Building;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.BuildingType;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.BuildingType.Distances;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.BuildingType.Footprint;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.BuildingType.Preference;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Catalogue;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.FreePlan;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.Plot;
import io.github.nicolasgoyon.folkhold.core.sim.village.freeplan.VillageLevel;
import io.github.nicolasgoyon.folkhold.world.village.VillageBuildingTable;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingPools;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;

/**
 * The buildings that a village with a free outline needs at a level, with their building files.
 *
 * <ul>
 *   <li>The buildings of the level ({@link VillageBuildingTable#get()}), the bank and the rows of the plan
 *       ({@link VillageBuildingTable#plan()}) each get one plot with the footprint of their building file.</li>
 *   <li>Each job post gets a plot with the footprint of its house-workshop.</li>
 *   <li>The homes take the other plots of the size of the village, or more plots when the beds need them. Each
 *       footprint of the homes of the style is a type. Its share of the homes is its share of the weights in the pool.
 *       The footprint with the largest share is the common home. A plot that is too small for the common home can get
 *       the smallest home.</li>
 *   <li>A job of the water (the fisher) gets a plot near the water. On a site with no water in the outer wall or near
 *       it, another job takes its place (see {@link Jobs}).</li>
 * </ul>
 *
 * @param catalogue the types of building of the plan
 * @param level     the needs of the level
 * @param files     the building files of each type, a file more than one time for its weight
 * @param jobs      the jobs of the job posts
 * @param missing   the kinds and the jobs with no building file in the style
 */
public record FreeNeeds(Catalogue catalogue, VillageLevel level, Map<String, List<File>> files, Jobs jobs,
        List<String> missing) {
    /** The pool of the homes and of the village buildings. */
    private static final String HOUSES = "houses";
    private static final String JOBS = "jobs";
    private static final String BANK = "bank";
    private static final String HOME = "home";
    /** The largest distance of a job of the water to the water, in blocks. */
    private static final int WATER_REACH = 12;
    /** The prefix of the name of a type with a job. */
    static final String JOB = "job_";
    /** The share of the ground of a village under its buildings. */
    private static final double COVER = 0.25;
    /** The smallest radius of the ground in the first wall, in blocks: the plaza and the buildings around it. */
    private static final double MIN_CORE = 40;
    /**
     * The width of a band between 2 walls without the depth of its homes: a street and the free ground at the walls.
     */
    private static final int BAND_MARGIN = 9;
    /** The placement of each kind of building, in the order of the placement. */
    private static final List<Rule> RULES = List.of(
            new Rule("church", 3, Preference.PLAZA, new Distances(0, 45, BuildingType.NO_LIMIT, BuildingType.NO_LIMIT)),
            new Rule("market", 3, Preference.PLAZA, new Distances(0, 45, BuildingType.NO_LIMIT, BuildingType.NO_LIMIT)),
            new Rule("town_hall", 3, Preference.PLAZA,
                    new Distances(0, 60, BuildingType.NO_LIMIT, BuildingType.NO_LIMIT)),
            new Rule("tavern", 3, Preference.PLAZA, new Distances(0, 60, BuildingType.NO_LIMIT, BuildingType.NO_LIMIT)),
            new Rule("manor", 3, Preference.PLAZA, Distances.FREE),
            new Rule("stables", 3, Preference.EDGE,
                    new Distances(30, BuildingType.NO_LIMIT, BuildingType.NO_LIMIT, BuildingType.NO_LIMIT)),
            new Rule("barracks", 2, Preference.GATE,
                    new Distances(0, BuildingType.NO_LIMIT, 30, BuildingType.NO_LIMIT)),
            new Rule("storehouse", 2, Preference.GATE,
                    new Distances(0, BuildingType.NO_LIMIT, 45, BuildingType.NO_LIMIT)),
            new Rule("bank", 3, Preference.PLAZA, new Distances(0, 45, BuildingType.NO_LIMIT, BuildingType.NO_LIMIT)),
            new Rule("farmhouse", 3, Preference.EDGE,
                    new Distances(30, BuildingType.NO_LIMIT, BuildingType.NO_LIMIT, BuildingType.NO_LIMIT)),
            new Rule("windmill", 3, Preference.EDGE,
                    new Distances(30, BuildingType.NO_LIMIT, BuildingType.NO_LIMIT, BuildingType.NO_LIMIT)),
            new Rule("townhouse", 3, Preference.PLAZA, Distances.FREE),
            new Rule("job_", 3, Preference.PLAZA, Distances.FREE),
            new Rule("home", 3, Preference.PLAZA, Distances.FREE));

    /** Copies the lists. */
    public FreeNeeds {
        Map<String, List<File>> copy = new HashMap<>();
        files.forEach((type, list) -> copy.put(type, List.copyOf(list)));
        files = Map.copyOf(copy);
        missing = List.copyOf(missing);
    }

    /**
     * A building file for the plan.
     *
     * @param element   the piece
     * @param footprint the footprint, from the side of the entrance
     * @param beds      the home beds
     * @param job       the job of its job post
     */
    public record File(StructurePoolElement element, Footprint footprint, int beds, Optional<String> job) {
    }

    /**
     * The jobs of the job posts of a village.
     *
     * @param posts the job of each post, those of the buildings of the level first
     * @param water the job of the water in the posts, or empty
     */
    public record Jobs(List<String> posts, Optional<WaterJob> water) {
        /** Copies the list. */
        public Jobs {
            posts = List.copyOf(posts);
        }

        /** The posts with the other job in the place of the job of the water. */
        List<String> dry() {
            return water.map(job -> posts.stream().map(post -> post.equals(job.job()) ? job.dry() : post).toList())
                    .orElse(posts);
        }
    }

    /**
     * A job of the water.
     *
     * @param job the job of a post near the water
     * @param dry the job of this post in a village with no water
     */
    public record WaterJob(String job, String dry) {
    }

    /** The placement of the types with a prefix. */
    private record Rule(String prefix, int slope, Preference prefer, Distances distances) {
    }

    /**
     * The needs of a village.
     *
     * @param pools  the buildings of the style, of the culture and of the biome variant of the village
     * @param level  the level of the village
     * @param size   the size of the village at its tier: its plots and its rings
     * @param jobs   gives the ids of the jobs of all the job posts, from the jobs of the buildings of the level (for
     *               example the rancher of the stables)
     * @param beds   the number of home beds
     * @param random the random source of the choices
     * @return the needs
     */
    public static FreeNeeds of(BuildingPools pools, int level, VillageSize size,
            Function<List<String>, Jobs> jobs, int beds,
            RandomSource random) {
        Builder builder = new Builder(pools, random);
        List<String> kinds = new ArrayList<>(VillageBuildings.kinds(VillageBuildingTable.get(), level));
        kinds.add(BANK);
        Map<String, File> planned = builder.planned(level);
        planned.forEach((kind, file) -> {
            if (atWater(kind)) {
                builder.addOptionalAtWater(kind, file);
            } else {
                kinds.remove(kind);
                builder.add(kind, file);
            }
        });
        kinds.forEach(kind -> builder.add(kind, builder.ofKind(kind)));
        // A building that a village has only near the water does not take the place of a job post.
        List<String> given = builder.files.entrySet().stream().filter(entry -> !atWater(entry.getKey()))
                .flatMap(entry -> entry.getValue().stream()).flatMap(file -> file.job.stream()).sorted().toList();
        Jobs posts = jobs.apply(given);
        Optional<WaterJob> water = posts.water();
        posts.posts().stream().filter(job -> !given.contains(job) && water.filter(w -> w.job().equals(job)).isEmpty())
                .forEach(job -> builder.add(type(job), builder.ofJob(job)));
        water.ifPresent(job -> builder.addAtWater(type(job.job()), builder.ofJob(job.job()), type(job.dry()),
                builder.ofJob(job.dry())));
        builder.addHomes(beds, size.plots() - size.sparePlots(size.plots()));
        return new FreeNeeds(new Catalogue(builder.types, HOME), new VillageLevel(builder.counts, COVER,
                builder.shares(size.rings()), 0, 0), builder.files, posts, builder.missing);
    }

    /** True for the kind of a building that a village has only near the water, for example a watermill. */
    private static boolean atWater(String kind) {
        return VillageBuildingTable.plan().stream().anyMatch(row -> row.water() && row.kind().equals(kind));
    }

    private static String type(String job) {
        return JOB + Identifier.parse(job).getPath();
    }

    /** The needs of a village with no water: the other job takes the place of the job of the water. */
    FreeNeeds dry() {
        if (jobs.water().isEmpty()) {
            return this;
        }
        String wet = type(jobs.water().get().job());
        Map<String, Integer> counts = new HashMap<>(level.counts());
        counts.put(type(jobs.water().get().dry()), counts.getOrDefault(wet, 0));
        counts.put(wet, 0);
        return new FreeNeeds(catalogue,
                new VillageLevel(counts, level.cover(), level.shares(), level.beds(), level.jobs()),
                files, new Jobs(jobs.dry(), Optional.empty()), missing);
    }

    /** True if the plan wants a job of the water and has no plot for it near the water. */
    boolean missesWater(FreePlan plan) {
        return jobs.water().map(job -> type(job.job())).filter(type -> plan.counts().getOrDefault(type, 0) > 0
                && plan.buildings().stream().noneMatch(building -> building.plot().type().equals(type))).isPresent();
    }

    /**
     * The needs with no second post of a job: a building near the water takes the place of the other building with its
     * job. For example, a village with a watermill has no windmill.
     *
     * @param plan the plan of these needs
     * @return the needs without the other buildings, or empty when the plan has no second post
     */
    Optional<FreeNeeds> withoutSecondPost(FreePlan plan) {
        Set<String> wet = waterBuildings(plan).stream().flatMap(type -> files.get(type).stream())
                .flatMap(file -> file.job.stream()).collect(Collectors.toSet());
        List<String> second = files.entrySet().stream().filter(entry -> !atWater(entry.getKey())
                && level.counts().getOrDefault(entry.getKey(), 0) > 0
                && entry.getValue().stream().anyMatch(file -> file.job.filter(wet::contains).isPresent()))
                .map(Map.Entry::getKey).toList();
        if (second.isEmpty()) {
            return Optional.empty();
        }
        Map<String, Integer> counts = new HashMap<>(level.counts());
        second.forEach(type -> counts.put(type, 0));
        return Optional.of(new FreeNeeds(catalogue,
                new VillageLevel(counts, level.cover(), level.shares(), level.beds(), level.jobs()),
                files, jobs, missing));
    }

    /** True if a plan has each building near the water of the other plan. */
    boolean hasWaterBuildings(FreePlan plan, FreePlan other) {
        return waterBuildings(plan).containsAll(waterBuildings(other));
    }

    /** The types of the buildings of a plan that a village has only near the water. */
    private static Set<String> waterBuildings(FreePlan plan) {
        return plan.buildings().stream().map(building -> building.plot().type()).filter(FreeNeeds::atWater)
                .collect(Collectors.toSet());
    }

    /** The jobs of the posts of a plan of these needs. */
    List<String> posts(FreePlan plan) {
        return jobs.water().filter(job -> plan.counts().getOrDefault(type(job.job()), 0) == 0).isPresent() ? jobs.dry()
                : jobs.posts();
    }

    /** The needs with another share of the ground under the buildings: a smaller share gives more ground. */
    FreeNeeds withCover(double cover) {
        return new FreeNeeds(catalogue,
                new VillageLevel(level.counts(), cover, level.shares(), level.beds(), level.jobs()),
                files, jobs, missing);
    }

    /**
     * The number of buildings that a plan does not have: the buildings with a use, and the homes for the beds that the
     * plan does not have. A building that a village has only near the water is not missing.
     *
     * @param plan the plan of these needs
     * @param beds the number of home beds of the village
     */
    int missing(FreePlan plan, int beds) {
        Map<String, Long> placed = plan.buildings().stream()
                .collect(Collectors.groupingBy(building -> building.plot().type(), Collectors.counting()));
        int missing = plan.counts().entrySet().stream().filter(entry -> !entry.getKey().startsWith(HOME)
                        && !atWater(entry.getKey()))
                .mapToInt(entry -> (int) Math.max(0, entry.getValue() - placed.getOrDefault(entry.getKey(), 0L))).sum();
        int found = plan.buildings().stream().mapToInt(building -> file(building).map(File::beds).orElse(0)).sum();
        int common = files.get(HOME).getFirst().beds;
        return missing + Math.ceilDiv(Math.max(0, beds - found), Math.max(1, common));
    }

    /** The number of buildings that a plan of these needs must have. */
    int needed(FreePlan plan) {
        return plan.counts().entrySet().stream().filter(entry -> !atWater(entry.getKey())
                || plan.buildings().stream().anyMatch(building -> building.plot().type().equals(entry.getKey())))
                .mapToInt(Map.Entry::getValue).sum();
    }

    /** The footprint of the common home. */
    public Footprint homeFootprint() {
        return catalogue.type(HOME).footprint();
    }

    /**
     * The building file of a building of the plan. A plot of a home with the small footprint gets a small home.
     *
     * @param building the building
     * @return the piece, or empty when no file fits the plot
     */
    public Optional<StructurePoolElement> element(Building building) {
        return file(building).map(File::element);
    }

    private Optional<File> file(Building building) {
        Plot plot = building.plot();
        boolean alongX = plot.facing().dx() == 0;
        int width = alongX ? plot.sizeX() : plot.sizeZ();
        int depth = alongX ? plot.sizeZ() : plot.sizeX();
        List<File> fits = files.getOrDefault(plot.type(), List.of()).stream()
                .filter(file -> file.footprint.width() <= width && file.footprint.depth() <= depth).toList();
        int largest = fits.stream().mapToInt(file -> file.footprint.area()).max().orElse(0);
        List<File> best = fits.stream().filter(file -> file.footprint.area() == largest).toList();
        return best.isEmpty() ? Optional.empty()
                : Optional.of(best.get(Math.floorMod(plot.x() * 31 + plot.z() * 17, best.size())));
    }

    private static final class Builder {
        private final BuildingPools pools;
        private final RandomSource random;
        private final List<BuildingType> types = new ArrayList<>();
        private final Map<String, Integer> counts = new HashMap<>();
        private final Map<String, List<File>> files = new HashMap<>();
        private final List<String> missing = new ArrayList<>();
        private int beds;

        Builder(BuildingPools pools, RandomSource random) {
            this.pools = pools;
            this.random = random;
        }

        /** The building of each row of the plan that applies to the level. A later row replaces the row of its kind. */
        Map<String, File> planned(int level) {
            Map<String, File> planned = new LinkedHashMap<>();
            for (VillageBuildingTable.PlanRow row : VillageBuildingTable.plan()) {
                if (row.applies(level, VillagePlanVersion.current())) {
                    row.buildings().stream().map(group -> group.stream().map(pools::building).flatMap(Optional::stream)
                                    .toList())
                            .filter(group -> !group.isEmpty()).findFirst()
                            .flatMap(group -> file(group.get(random.nextInt(group.size()))))
                            .ifPresent(file -> planned.put(row.kind(), file));
                }
            }
            return planned;
        }

        /** The building of a kind in its own pool or in the pool of the houses. */
        Optional<File> ofKind(String kind) {
            return first(pools.has(kind) ? kind : HOUSES, meta -> meta.type().equals(kind) && meta.job().isEmpty());
        }

        Optional<File> first(String pool, Predicate<BuildingMeta> filter) {
            return pools.shuffled(pool, random).stream()
                    .filter(element -> pools.meta(element).filter(filter).isPresent())
                    .findFirst().flatMap(this::file);
        }

        void add(String kind, Optional<File> file) {
            file.ifPresentOrElse(found -> add(kind, found), () -> missing.add(kind));
        }

        /** Adds one building of a kind. A second building of the kind gets its own type. */
        void add(String kind, File file) {
            String name = kind;
            for (int k = 2; files.containsKey(name); k++) {
                name = kind + "_" + k;
            }
            add(name, List.of(file), 1, Optional.empty());
        }

        /** The building of a job. The plain house of the job is only for a culture with no other building of it. */
        Optional<File> ofJob(String job) {
            Predicate<BuildingMeta> ofJob = meta -> meta.job().equals(Optional.of(job));
            if (!VillagePlanVersion.atLeast(PlanVersion.JOB_BUILDINGS)) {
                return first(JOBS, ofJob);
            }
            return first(JOBS, ofJob.and(meta -> !meta.isPlain())).or(() -> first(JOBS, ofJob));
        }

        /** Adds a building near the water, and the building that takes its place on a site with no water. */
        void addAtWater(String wet, Optional<File> file, String dry, Optional<File> other) {
            if (file.isEmpty() || other.isEmpty()) {
                add(dry, other);
                return;
            }
            add(dry, List.of(other.get()), 0, Optional.empty());
            Footprint footprint = file.get().footprint;
            types.add(new BuildingType(wet, footprint, Optional.empty(), priority(JOB), 3, Preference.WATER,
                    new Distances(0, BuildingType.NO_LIMIT, BuildingType.NO_LIMIT, WATER_REACH),
                    BuildingType.Avoid.NONE,
                    Optional.of(new BuildingType.Replacement(Optional.of(dry))),
                    List.of(new BuildingType.Tier(file.get().beds, 1))));
            files.put(wet, new ArrayList<>(List.of(file.get())));
            counts.put(wet, 1);
            beds += Math.min(file.get().beds, other.get().beds);
        }

        /** Adds a building near the water. On a site with no water, no building takes its place. */
        void addOptionalAtWater(String kind, File file) {
            types.add(new BuildingType(kind, file.footprint, Optional.empty(), priority(JOB), 3, Preference.WATER,
                    new Distances(0, BuildingType.NO_LIMIT, BuildingType.NO_LIMIT, WATER_REACH),
                    BuildingType.Avoid.NONE, Optional.of(new BuildingType.Replacement(Optional.empty())),
                    List.of(new BuildingType.Tier(file.beds, 0))));
            files.put(kind, List.of(file));
            counts.put(kind, 1);
        }

        private static int priority(String prefix) {
            return IntStream.range(0, RULES.size()).filter(i -> RULES.get(i).prefix.equals(prefix)).findFirst()
                    .orElseThrow();
        }

        private void add(String name, List<File> list, int count, Optional<Footprint> small) {
            Rule rule = RULES.stream().filter(candidate -> name.startsWith(candidate.prefix)).findFirst()
                    .orElse(RULES.getLast());
            Footprint footprint = list.getFirst().footprint;
            types.add(new BuildingType(name, footprint, small, RULES.indexOf(rule), rule.slope, rule.prefer,
                    rule.distances, BuildingType.Avoid.NONE, Optional.empty(),
                    List.of(new BuildingType.Tier(list.getFirst().beds, name.startsWith(JOB) ? 1 : 0))));
            files.put(name, new ArrayList<>(list));
            counts.put(name, count);
            beds += count * list.getFirst().beds;
        }

        /** Adds the homes for the beds that the other buildings do not give, and for the other plots of the village. */
        void addHomes(int wanted, int plots) {
            List<File> homes = pools.shuffled(HOUSES, random).stream().filter(element -> pools.meta(element)
                    .filter(meta -> meta.type().equals(HOME) && meta.job().isEmpty() && meta.beds() > 0).isPresent())
                    .map(this::file).flatMap(Optional::stream).toList();
            if (homes.isEmpty()) {
                throw new IllegalArgumentException("The style has no home");
            }
            Map<Footprint, List<File>> groups = new LinkedHashMap<>();
            homes.forEach(file -> groups.computeIfAbsent(file.footprint, key -> new ArrayList<>()).add(file));
            List<List<File>> order = groups.values().stream()
                    .sorted(Comparator.comparingInt((List<File> list) -> -list.size())
                    .thenComparingInt(list -> list.getFirst().footprint.area())
                    .thenComparingInt(list -> list.getFirst().footprint.width())).toList();
            double meanBeds = homes.stream().mapToInt(File::beds).average().orElse(1);
            int others = counts.values().stream().mapToInt(Integer::intValue).sum();
            int count = Math.max(Math.max(1, plots - others), (int) Math.ceil((wanted - beds) / meanBeds));
            for (List<File> list : order.subList(1, order.size())) {
                Footprint footprint = list.getFirst().footprint;
                add(HOME + "_" + footprint.width() + "x" + footprint.depth(), list,
                        (int) ((double) count * list.size() / homes.size()), Optional.empty());
            }
            List<File> common = new ArrayList<>(order.getFirst());
            Footprint footprint = common.getFirst().footprint;
            Optional<Footprint> small = groups.keySet().stream().filter(other -> other.width() <= footprint.width()
                    && other.depth() <= footprint.depth() && !other.equals(footprint))
                    .min(Comparator.comparingInt(Footprint::area));
            int least = common.stream().mapToInt(File::beds).min().orElse(1);
            int placed = counts.values().stream().mapToInt(Integer::intValue).sum() - others;
            add(HOME, common, Math.max(Math.max(1, count - placed), (int) Math.ceil((wanted - beds) / (double) least)),
                    small);
            small.ifPresent(size -> files.get(HOME).addAll(groups.get(size)));
        }

        /**
         * The shares of the ground in the inner walls. Each band is wide enough for a street and a home. A village with
         * too little ground for all its rings has fewer rings.
         */
        List<Double> shares(int rings) {
            double ground = types.stream().mapToInt(type -> type.footprint().area() * counts.get(type.name()))
                    .sum() / COVER;
            double radius = Math.sqrt(ground / Math.PI);
            int band = files.get(HOME).getFirst().footprint.depth() + BAND_MARGIN;
            List<Double> shares = new ArrayList<>();
            for (int ring = 1; ring <= rings && radius - ring * band >= MIN_CORE; ring++) {
                shares.addFirst(Math.pow(1 - ring * band / radius, 2));
            }
            return shares;
        }

        private Optional<File> file(StructurePoolElement element) {
            return pools.meta(element).flatMap(meta -> meta.entrance().map(entrance -> {
                boolean alongX = entrance.side().getAxis() == Direction.Axis.Z;
                return new File(element, new Footprint(alongX ? meta.width() : meta.depth(),
                        alongX ? meta.depth() : meta.width()), meta.beds(), meta.job());
            }));
        }
    }
}
