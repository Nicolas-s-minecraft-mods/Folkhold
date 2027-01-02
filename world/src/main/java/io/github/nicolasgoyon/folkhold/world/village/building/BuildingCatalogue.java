package io.github.nicolasgoyon.folkhold.world.village.building;

import com.google.gson.JsonElement;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * The catalogue of the building files: the buildings that the village plan can place (see {@link BuildingMeta}).
 *
 * <ul>
 *   <li>Each file {@code data/<namespace>/folkhold/buildings/<path>.json} is the metadata of one building with the id
 *       {@code <namespace>:<path>}. The built-in pack of the mod and the data packs use this folder. A data pack
 *       replaces a building with a file of the same path. {@code /reload} reads the files again.</li>
 *   <li>A file with an error gives one error line in the log and no building. A warning keeps the building.</li>
 *   <li>The player folder {@code config/folkhold/buildings/} adds the buildings {@code folkhold_local:<name>} (see
 *       {@link BuildingTemplates}).</li>
 *   <li>When the server starts, the catalogue checks each building against its templates (see
 *       {@link BuildingChecks}) and writes one log line for each problem. {@code /folkhold buildings validate} shows
 *       the same problems in the chat.</li>
 * </ul>
 */
public final class BuildingCatalogue extends SimpleJsonResourceReloadListener<JsonElement> {
    /** The folder of the metadata files in a data pack. */
    public static final String DIRECTORY = "folkhold/buildings";

    /** Volatile: the server thread replaces the catalogue at a reload, and the generation threads read it. */
    private static volatile Map<Identifier, BuildingMeta> buildings = Map.of();
    private static volatile Map<Identifier, List<Problem>> fileProblems = Map.of();
    /** The buildings of the data packs and of the mod. */
    private static volatile Map<Identifier, BuildingMeta> packBuildings = Map.of();
    private static volatile Map<Identifier, List<Problem>> packProblems = Map.of();
    /** The buildings of the player folder and the buildings of the packs with prepared templates. */
    private static volatile Map<Identifier, BuildingMeta> localBuildings = Map.of();
    private static volatile Map<Identifier, BuildingMeta> changedBuildings = Map.of();
    private static volatile Map<Identifier, List<Problem>> localProblems = Map.of();
    /** The prepared template of each template of a data pack (see {@link BuildingTemplates}). */
    private static volatile Map<Identifier, Identifier> preparedTemplates = Map.of();
    /** The building type of each template of the buildings, also of each prepared template. */
    private static volatile Map<Identifier, String> templateTypes = Map.of();
    /** The building of each template that a building file gives, also of each prepared template. */
    private static volatile Map<Identifier, BuildingMeta> templateBuildings = Map.of();
    /** The tier of each template of the buildings, also of each prepared template. */
    private static volatile Map<Identifier, TemplateTier> templateTiers = Map.of();
    /** The template with a cellar of each template of a building with the field {@code cellar}. */
    private static volatile Map<Identifier, Identifier> templateCellars = Map.of();

    public BuildingCatalogue() {
        super(ExtraCodecs.JSON, FileToIdConverter.json(DIRECTORY));
    }

    /**
     * A problem of a building file.
     *
     * @param id      the id of the building
     * @param error   true for an error (the building does not load or cannot be placed), false for a warning
     * @param message the problem
     */
    public record Problem(Identifier id, boolean error, String message) {
        /** The text of the problem in the log and in the chat. */
        public String line() {
            return "building " + id + ": " + (error ? "error: " : "warning: ") + message;
        }
    }

    /**
     * The tier of a template (see {@link io.github.nicolasgoyon.folkhold.core.sim.village.BuildingTiers}).
     *
     * @param tier the tier of the template
     * @param next the template of the next tier in the same biome variant, or empty for a building with no next tier
     */
    public record TemplateTier(int tier, Optional<Identifier> next) {
    }

    public static void onAddReloadListener(AddServerReloadListenersEvent event) {
        event.addListener(Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "building_catalogue"),
                new BuildingCatalogue());
    }

    /** Checks the buildings against their templates when the server starts, and logs the problems. */
    public static void onServerStarted(ServerStartedEvent event) {
        List<Problem> problems = validate(event.getServer().getStructureManager());
        long errors = problems.stream().filter(Problem::error).count();
        FolkholdWorld.LOGGER.info("Checked {} building files: {} errors, {} warnings", buildings.size(), errors,
                problems.size() - errors);
    }

    /** All the buildings, by id, in the order of the ids. */
    public static Map<Identifier, BuildingMeta> all() {
        return buildings;
    }

    /**
     * Replaces all the buildings of the packs. The reload of the data packs calls it. The prepared templates stay until
     * the next preparation (see {@link BuildingTemplates#onDatapackSync}). The GameTests also call it with a test set
     * of buildings, and then with the buildings of before.
     *
     * @param loaded   the buildings, by id
     * @param problems the problems of the files, by id
     */
    public static void replaceAll(Map<Identifier, BuildingMeta> loaded,
            Map<Identifier, List<Problem>> problems) {
        packBuildings = Collections.unmodifiableMap(new LinkedHashMap<>(loaded));
        packProblems = Collections.unmodifiableMap(new LinkedHashMap<>(problems));
        merge();
    }

    /**
     * Replaces the buildings of the player folder and the prepared templates (see {@link BuildingTemplates}).
     *
     * @param local    the buildings of the player folder, by id
     * @param changed  the buildings of the packs with the entrance or the sign of their markers, by id
     * @param prepared the prepared template of each template of a pack
     * @param problems the problems of the player folder and of the preparation, by id
     */
    public static void replaceLocal(Map<Identifier, BuildingMeta> local,
            Map<Identifier, BuildingMeta> changed, Map<Identifier, Identifier> prepared,
            Map<Identifier, List<Problem>> problems) {
        localBuildings = Collections.unmodifiableMap(new LinkedHashMap<>(local));
        changedBuildings = Collections.unmodifiableMap(new LinkedHashMap<>(changed));
        preparedTemplates = Map.copyOf(prepared);
        localProblems = Collections.unmodifiableMap(new LinkedHashMap<>(problems));
        merge();
    }

    /** The buildings of the data packs and of the mod, by id, as the files give them. */
    public static Map<Identifier, BuildingMeta> packs() {
        return packBuildings;
    }

    /** The buildings of the player folder, by id. */
    public static Map<Identifier, BuildingMeta> local() {
        return localBuildings;
    }

    /**
     * The id of the template that the game places for a template of a building: the prepared template, else the same
     * id.
     *
     * @param template the id of the template in the metadata
     */
    public static Identifier template(Identifier template) {
        return preparedTemplates.getOrDefault(template, template);
    }

    /**
     * The building type of a template: the type of the building file that has the template as its structure, as a
     * biome variant or as a step, or as the source of a prepared template.
     *
     * @param template the id of the template, for example {@code folkhold_world:village/desert/house_barracks}
     * @return the type (see {@link BuildingFiles#TYPES}), or empty for a template of no building file
     */
    public static Optional<String> typeOfTemplate(Identifier template) {
        return Optional.ofNullable(templateTypes.get(template));
    }

    /**
     * The building of a template: the building file that has the template as its structure or as a biome variant, or
     * as the source of a prepared template.
     *
     * @param template the id of the template, for example {@code folkhold_world:village/desert/job_baker}
     * @return the building, or empty for a template of no building file
     */
    public static Optional<BuildingMeta> buildingOfTemplate(Identifier template) {
        return Optional.ofNullable(templateBuildings.get(template));
    }

    /**
     * The tier of a template and the template of its next tier. The field {@code steps} of the building file gives the
     * next tier. The building file of the next tier gives its template for each biome variant.
     *
     * @param template the id of the template, for example {@code folkhold_world:village/desert/job_baker}
     * @return the tier, or empty for a template of no building file
     */
    public static Optional<TemplateTier> tierOfTemplate(Identifier template) {
        return Optional.ofNullable(templateTiers.get(template));
    }

    /**
     * The template of a building with a cellar, in the same biome variant. The template has the same footprint. The
     * layers of the cellar are below the building: the building file of the template has a higher {@code ground_y}.
     *
     * @param template the id of the template of the building with no cellar
     * @return the template with a cellar, or empty for a building with no such template
     */
    public static Optional<Identifier> cellarOfTemplate(Identifier template) {
        return Optional.ofNullable(templateCellars.get(template));
    }

    /** The templates with a cellar (see {@link #cellarOfTemplate}). */
    private static Map<Identifier, Identifier> cellars(Map<Identifier, BuildingMeta> all) {
        Map<Identifier, BuildingMeta> byStructure = new HashMap<>();
        all.values().forEach(meta -> byStructure.put(meta.structure(), meta));
        Map<Identifier, Identifier> cellars = new HashMap<>();
        for (BuildingMeta meta : all.values()) {
            Optional<BuildingMeta> cellar = meta.cellar().map(byStructure::get);
            cellar.ifPresent(found -> {
                cellars.put(meta.structure(), template(found.structure()));
                meta.variants().forEach((variant, template) -> Optional.ofNullable(found.variants().get(variant))
                        .ifPresent(id -> cellars.put(template, template(id))));
            });
        }
        preparedTemplates.forEach((source, prepared) -> Optional.ofNullable(cellars.get(source))
                .ifPresent(cellar -> cellars.put(prepared, cellar)));
        return cellars;
    }

    /** The tiers of the templates of the buildings (see {@link #tierOfTemplate}). */
    private static Map<Identifier, TemplateTier> tiers(Map<Identifier, BuildingMeta> all) {
        Map<Identifier, BuildingMeta> byStructure = new HashMap<>();
        all.values().forEach(meta -> byStructure.put(meta.structure(), meta));
        Map<Identifier, TemplateTier> tiers = new HashMap<>();
        // The other tiers of a building with no file of their own have the template of the base biome variant only.
        for (BuildingMeta meta : all.values()) {
            meta.steps().forEach((tier, template) -> tiers.putIfAbsent(template, new TemplateTier(tier,
                    Optional.ofNullable(meta.steps().get(tier + 1)).map(BuildingCatalogue::template))));
        }
        for (BuildingMeta meta : all.values()) {
            // The file of tier 1 gives all its next tiers. The file of a higher tier can have no field steps.
            Optional<Identifier> next = Optional.ofNullable(meta.steps().get(meta.tier() + 1))
                    .or(() -> Optional.ofNullable(tiers.get(meta.structure())).flatMap(TemplateTier::next));
            tiers.put(meta.structure(), new TemplateTier(meta.tier(), next.map(BuildingCatalogue::template)));
            meta.variants().forEach((variant, template) -> tiers.put(template, new TemplateTier(meta.tier(),
                    next.map(byStructure::get).map(nextMeta -> nextMeta.variants().get(variant))
                            .map(BuildingCatalogue::template))));
        }
        preparedTemplates.forEach((source, prepared) -> Optional.ofNullable(tiers.get(source))
                .ifPresent(tier -> tiers.put(prepared, tier)));
        return tiers;
    }

    /**
     * Makes the catalogue of all the sources: the packs, with the changes of the preparation, then the player folder.
     */
    private static void merge() {
        Map<Identifier, BuildingMeta> all = new LinkedHashMap<>();
        packBuildings.forEach((id, meta) -> all.put(id, changedBuildings.getOrDefault(id, meta)));
        all.putAll(localBuildings);
        Map<Identifier, List<Problem>> problems = new LinkedHashMap<>(packProblems);
        localProblems.forEach((id, list) -> problems.merge(id, list, (first, second) -> {
            List<Problem> both = new ArrayList<>(first);
            both.addAll(second);
            return both;
        }));
        fileProblems = Collections.unmodifiableMap(problems);
        Map<Identifier, String> types = new HashMap<>();
        for (BuildingMeta meta : all.values()) {
            types.put(meta.structure(), meta.type());
            meta.variants().values().forEach(template -> types.put(template, meta.type()));
            meta.steps().values().forEach(template -> types.putIfAbsent(template, meta.type()));
        }
        preparedTemplates.forEach((source, prepared) -> Optional.ofNullable(types.get(source))
                .ifPresent(type -> types.put(prepared, type)));
        templateTypes = Map.copyOf(types);
        Map<Identifier, BuildingMeta> byTemplate = new HashMap<>();
        for (BuildingMeta meta : all.values()) {
            byTemplate.put(meta.structure(), meta);
            meta.variants().values().forEach(template -> byTemplate.put(template, meta));
        }
        preparedTemplates.forEach((source, prepared) -> Optional.ofNullable(byTemplate.get(source))
                .ifPresent(meta -> byTemplate.put(prepared, meta)));
        templateBuildings = Map.copyOf(byTemplate);
        templateTiers = Map.copyOf(tiers(all));
        templateCellars = Map.copyOf(cellars(all));
        buildings = Collections.unmodifiableMap(all);
    }

    @Override
    protected void apply(Map<Identifier, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<Identifier, List<Problem>> problems = new LinkedHashMap<>();
        Map<Identifier, BuildingMeta> loaded = load(files, problems);
        replaceAll(loaded, problems);
        FolkholdWorld.LOGGER.info("Loaded {} building files", loaded.size());
    }

    /**
     * Reads the metadata files. Each problem goes to the log and to the map of the problems.
     *
     * @param files    the content of each file, by id
     * @param problems receives the problems of each file, by id
     * @return the buildings that load, by id, in the order of the ids
     */
    public static Map<Identifier, BuildingMeta> load(Map<Identifier, JsonElement> files,
            Map<Identifier, List<Problem>> problems) {
        Map<Identifier, BuildingMeta> loaded = new LinkedHashMap<>();
        files.keySet().stream().sorted().forEach(id -> {
            try {
                if (!files.get(id).isJsonObject()) {
                    throw new BuildingFiles.BuildingFileException("the file is not a JSON object");
                }
                loaded.put(id, BuildingFiles.parse(id, files.get(id).getAsJsonObject(),
                        warning -> report(problems, new Problem(id, false, warning))));
            } catch (RuntimeException e) {
                report(problems, new Problem(id, true, e.getMessage()));
            }
        });
        return loaded;
    }

    /**
     * The problems of all the buildings: the problems of the files, then the problems of the checks against the
     * templates. Each problem of the checks goes to the log.
     *
     * @param templates the structure templates of the server
     * @return the problems, in the order of the ids
     */
    public static List<Problem> validate(StructureTemplateManager templates) {
        List<Problem> problems = new ArrayList<>();
        fileProblems.values().forEach(problems::addAll);
        for (BuildingMeta meta : buildings.values()) {
            for (Problem problem : BuildingChecks.check(meta, templates)) {
                log(problem);
                problems.add(problem);
            }
        }
        problems.sort((a, b) -> a.id().compareTo(b.id()));
        return problems;
    }

    /**
     * The problems of one building: the problems of its file, then the problems of the checks against its templates.
     *
     * @param id        the id of the building
     * @param templates the structure templates of the server
     * @return the problems
     */
    public static List<Problem> validate(Identifier id, StructureTemplateManager templates) {
        List<Problem> problems = new ArrayList<>(fileProblems.getOrDefault(id, List.of()));
        BuildingMeta meta = buildings.get(id);
        if (meta != null) {
            problems.addAll(BuildingChecks.check(meta, templates));
        }
        return problems;
    }

    /** True if the catalogue has a building or a file with this id. */
    public static boolean known(Identifier id) {
        return buildings.containsKey(id) || fileProblems.containsKey(id);
    }

    private static void report(Map<Identifier, List<Problem>> problems, Problem problem) {
        log(problem);
        problems.computeIfAbsent(problem.id(), key -> new ArrayList<>()).add(problem);
    }

    /** Writes a problem to the log. */
    static void log(Problem problem) {
        if (problem.error()) {
            FolkholdWorld.LOGGER.error("[Folkhold] {}", problem.line());
        } else {
            FolkholdWorld.LOGGER.warn("[Folkhold] {}", problem.line());
        }
    }
}
