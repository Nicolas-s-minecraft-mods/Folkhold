package io.github.nicolasgoyon.folkhold.world.village.building;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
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
public final class BuildingCatalogue extends SimpleJsonResourceReloadListener {
    /** The folder of the metadata files in a data pack. */
    public static final String DIRECTORY = "folkhold/buildings";

    /** Volatile: the server thread replaces the catalogue at a reload, and the generation threads read it. */
    private static volatile Map<ResourceLocation, BuildingMeta> buildings = Map.of();
    private static volatile Map<ResourceLocation, List<Problem>> fileProblems = Map.of();
    /** The buildings of the data packs and of the mod. */
    private static volatile Map<ResourceLocation, BuildingMeta> packBuildings = Map.of();
    private static volatile Map<ResourceLocation, List<Problem>> packProblems = Map.of();
    /** The buildings of the player folder and the buildings of the packs with prepared templates. */
    private static volatile Map<ResourceLocation, BuildingMeta> localBuildings = Map.of();
    private static volatile Map<ResourceLocation, BuildingMeta> changedBuildings = Map.of();
    private static volatile Map<ResourceLocation, List<Problem>> localProblems = Map.of();
    /** The prepared template of each template of a data pack (see {@link BuildingTemplates}). */
    private static volatile Map<ResourceLocation, ResourceLocation> preparedTemplates = Map.of();
    /** The building type of each template of the buildings, also of each prepared template. */
    private static volatile Map<ResourceLocation, String> templateTypes = Map.of();

    public BuildingCatalogue() {
        super(new Gson(), DIRECTORY);
    }

    /**
     * A problem of a building file.
     *
     * @param id      the id of the building
     * @param error   true for an error (the building does not load or cannot be placed), false for a warning
     * @param message the problem
     */
    public record Problem(ResourceLocation id, boolean error, String message) {
        /** The text of the problem in the log and in the chat. */
        public String line() {
            return "building " + id + ": " + (error ? "error: " : "warning: ") + message;
        }
    }

    public static void onAddReloadListener(AddReloadListenerEvent event) {
        event.addListener(new BuildingCatalogue());
    }

    /** Checks the buildings against their templates when the server starts, and logs the problems. */
    public static void onServerStarted(ServerStartedEvent event) {
        List<Problem> problems = validate(event.getServer().getStructureManager());
        long errors = problems.stream().filter(Problem::error).count();
        FolkholdWorld.LOGGER.info("Checked {} building files: {} errors, {} warnings", buildings.size(), errors,
                problems.size() - errors);
    }

    /** All the buildings, by id, in the order of the ids. */
    public static Map<ResourceLocation, BuildingMeta> all() {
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
    public static void replaceAll(Map<ResourceLocation, BuildingMeta> loaded,
            Map<ResourceLocation, List<Problem>> problems) {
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
    public static void replaceLocal(Map<ResourceLocation, BuildingMeta> local,
            Map<ResourceLocation, BuildingMeta> changed, Map<ResourceLocation, ResourceLocation> prepared,
            Map<ResourceLocation, List<Problem>> problems) {
        localBuildings = Collections.unmodifiableMap(new LinkedHashMap<>(local));
        changedBuildings = Collections.unmodifiableMap(new LinkedHashMap<>(changed));
        preparedTemplates = Map.copyOf(prepared);
        localProblems = Collections.unmodifiableMap(new LinkedHashMap<>(problems));
        merge();
    }

    /** The buildings of the data packs and of the mod, by id, as the files give them. */
    public static Map<ResourceLocation, BuildingMeta> packs() {
        return packBuildings;
    }

    /** The buildings of the player folder, by id. */
    public static Map<ResourceLocation, BuildingMeta> local() {
        return localBuildings;
    }

    /**
     * The id of the template that the game places for a template of a building: the prepared template, else the same
     * id.
     *
     * @param template the id of the template in the metadata
     */
    public static ResourceLocation template(ResourceLocation template) {
        return preparedTemplates.getOrDefault(template, template);
    }

    /**
     * The building type of a template: the type of the building file that has the template as its structure, as a
     * biome variant or as a step, or as the source of a prepared template.
     *
     * @param template the id of the template, for example {@code folkhold_world:village/desert/house_barracks}
     * @return the type (see {@link BuildingFiles#TYPES}), or empty for a template of no building file
     */
    public static Optional<String> typeOfTemplate(ResourceLocation template) {
        return Optional.ofNullable(templateTypes.get(template));
    }

    /** Makes the catalogue of all the sources: the packs, with the changes of the preparation, then the player folder. */
    private static void merge() {
        Map<ResourceLocation, BuildingMeta> all = new LinkedHashMap<>();
        packBuildings.forEach((id, meta) -> all.put(id, changedBuildings.getOrDefault(id, meta)));
        all.putAll(localBuildings);
        Map<ResourceLocation, List<Problem>> problems = new LinkedHashMap<>(packProblems);
        localProblems.forEach((id, list) -> problems.merge(id, list, (first, second) -> {
            List<Problem> both = new ArrayList<>(first);
            both.addAll(second);
            return both;
        }));
        fileProblems = Collections.unmodifiableMap(problems);
        Map<ResourceLocation, String> types = new HashMap<>();
        for (BuildingMeta meta : all.values()) {
            types.put(meta.structure(), meta.type());
            meta.variants().values().forEach(template -> types.put(template, meta.type()));
            meta.steps().values().forEach(template -> types.putIfAbsent(template, meta.type()));
        }
        preparedTemplates.forEach((source, prepared) -> Optional.ofNullable(types.get(source))
                .ifPresent(type -> types.put(prepared, type)));
        templateTypes = Map.copyOf(types);
        buildings = Collections.unmodifiableMap(all);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<ResourceLocation, List<Problem>> problems = new LinkedHashMap<>();
        Map<ResourceLocation, BuildingMeta> loaded = load(files, problems);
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
    public static Map<ResourceLocation, BuildingMeta> load(Map<ResourceLocation, JsonElement> files,
            Map<ResourceLocation, List<Problem>> problems) {
        Map<ResourceLocation, BuildingMeta> loaded = new LinkedHashMap<>();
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
    public static List<Problem> validate(ResourceLocation id, StructureTemplateManager templates) {
        List<Problem> problems = new ArrayList<>(fileProblems.getOrDefault(id, List.of()));
        BuildingMeta meta = buildings.get(id);
        if (meta != null) {
            problems.addAll(BuildingChecks.check(meta, templates));
        }
        return problems;
    }

    /** True if the catalogue has a building or a file with this id. */
    public static boolean known(ResourceLocation id) {
        return buildings.containsKey(id) || fileProblems.containsKey(id);
    }

    private static void report(Map<ResourceLocation, List<Problem>> problems, Problem problem) {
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
