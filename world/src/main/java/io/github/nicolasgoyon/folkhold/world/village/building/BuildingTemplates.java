package io.github.nicolasgoyon.folkhold.world.village.building;

import com.google.gson.JsonParser;
import io.github.nicolasgoyon.folkhold.core.sim.economy.Job;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.economy.EconomyData;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;

/**
 * The templates of the building files that do not come from the structure script, and the folder of the buildings of
 * the player.
 *
 * <ul>
 *   <li><b>Player folder</b> {@code config/folkhold/buildings/}: each file {@code <name>.json} is a building with the
 *       id {@code folkhold_local:<name>}. Its structure is the file {@code <name>.nbt}, {@code <name>.schem} or
 *       {@code <name>.litematic} next to it. The server reads the folder when it starts, after {@code /reload} and with
 *       {@code /folkhold buildings reload}. The game updates an older structure with the data fixer of its
 *       {@code DataVersion}. Limits: {@value #MAX_FILE_BYTES} bytes for a file, the NBT quota {@value #NBT_QUOTA}
 *       bytes, {@value BuildingFiles#MAX_SIZE} blocks on each axis.</li>
 *   <li><b>Preparation</b>: the template of each building with another source than {@value #SCRIPT_SOURCE} gets these
 *       changes. The forbidden blocks become air and the entities go (see {@link TemplateTags#clean}). The markers of
 *       the structure blocks in the mode DATA give the entrance ({@code folkhold:entrance}) and the sign anchor
 *       ({@code folkhold:sign}) when the metadata does not give them. The building gets the door connector at its
 *       entrance and its sign at the sign anchor when the template does not have them.</li>
 *   <li>A prepared template of a data pack gets the id {@code folkhold_local:pack/<namespace>/<path>} (see
 *       {@link BuildingCatalogue#template}). The template of the data pack does not change. A template that needs no
 *       change keeps its id.</li>
 *   <li>Each problem is one log line. A problem of a file of the player folder also shows in the chat of the command
 *       {@code /folkhold buildings reload}.</li>
 * </ul>
 */
public final class BuildingTemplates {
    /** The namespace of the buildings of the player folder and of the prepared templates. */
    public static final String LOCAL = "folkhold_local";
    /** The source of the buildings of the structure script: their templates have their connectors and signs. */
    public static final String SCRIPT_SOURCE = "tools/structures/village.py";
    /** The largest file of the player folder, in bytes. */
    public static final long MAX_FILE_BYTES = 8L * 1024 * 1024;
    /** The NBT quota of a structure file of the player folder, in bytes. */
    public static final long NBT_QUOTA = 64L * 1024 * 1024;
    /** The folder of the player buildings, in the config folder. */
    public static final String FOLDER = "folkhold/buildings";
    private static final String PACK = "pack/";
    private static final String JSON = ".json";
    private static final String NBT = ".nbt";
    private static final String SCHEM = ".schem";
    private static final String LITEMATIC = ".litematic";
    /** The extensions of the structure files of the player folder, in the order of the search. */
    private static final List<String> EXTENSIONS = List.of(NBT, SCHEM, LITEMATIC);
    /** The job sign block. */
    public static final String JOB_SIGN = "folkhold_blocks:job_sign";
    /** The start of the id of a building sign block. */
    public static final String BUILDING_SIGN = "folkhold_blocks:building_sign_";

    private BuildingTemplates() {
    }

    /** The folder of the buildings of the player. */
    public static Path folder() {
        return FMLPaths.CONFIGDIR.get().resolve(FOLDER);
    }

    /** Prepares the templates before the levels load. */
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        prepare(event.getServer(), folder());
    }

    /** Prepares the templates again after {@code /reload}: the reload clears the templates of the server. */
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null) {
            prepare(event.getPlayerList().getServer(), folder());
        }
    }

    /**
     * Reads the player folder and prepares the templates of the buildings of the data packs and of the player folder.
     *
     * @param server the server
     * @param folder the player folder
     * @return the problems of the player folder and of the preparation
     */
    public static List<BuildingCatalogue.Problem> prepare(MinecraftServer server, Path folder) {
        StructureTemplateManager templates = server.getStructureManager();
        HolderGetter<Block> blocks = server.registryAccess().lookupOrThrow(Registries.BLOCK);
        Map<Identifier, List<BuildingCatalogue.Problem>> problems = new LinkedHashMap<>();
        Map<Identifier, BuildingMeta> local = loadFolder(folder, templates, blocks, problems);
        Map<Identifier, Identifier> prepared = new LinkedHashMap<>();
        Map<Identifier, BuildingMeta> changed = new LinkedHashMap<>();
        for (BuildingMeta meta : BuildingCatalogue.packs().values()) {
            if (meta.source().equals(SCRIPT_SOURCE)) {
                continue;
            }
            BuildingMeta current = meta;
            List<Identifier> ids = new ArrayList<>();
            ids.add(meta.structure());
            ids.addAll(meta.variants().values());
            for (Identifier id : ids) {
                Optional<StructureTemplate> template = templates.get(id);
                if (template.isEmpty()) {
                    continue;
                }
                CompoundTag tag = template.get().save(new CompoundTag());
                CompoundTag source = tag.copy();
                Optional<BuildingMeta> ready = prepareTag(current, tag, problem -> report(problems, problem));
                if (ready.isPresent()) {
                    current = ready.get();
                    if (tag.equals(source)) {
                        // The template has its connector and its sign: the game places it with its own id.
                        continue;
                    }
                    Identifier target = Identifier.fromNamespaceAndPath(LOCAL, PACK + id.getNamespace()
                            + "/" + id.getPath());
                    templates.getOrCreate(target).load(blocks, tag);
                    prepared.put(id, target);
                }
            }
            if (!current.equals(meta)) {
                changed.put(meta.id(), current);
            }
        }
        BuildingCatalogue.replaceLocal(local, changed, prepared, problems);
        List<BuildingCatalogue.Problem> all = new ArrayList<>();
        problems.values().forEach(all::addAll);
        FolkholdWorld.LOGGER.info("Prepared the building files: {} files of the player folder, {} prepared templates,"
                + " {} problems", local.size(), prepared.size(), all.size());
        return all;
    }

    /**
     * Reads the files of a player folder and puts their prepared templates into the templates of the server.
     *
     * @param folder    the folder
     * @param templates the templates of the server
     * @param blocks    the blocks of the server
     * @param problems  receives the problems of each file, by id
     * @return the buildings that load, by id
     */
    static Map<Identifier, BuildingMeta> loadFolder(Path folder, StructureTemplateManager templates,
            HolderGetter<Block> blocks, Map<Identifier, List<BuildingCatalogue.Problem>> problems) {
        Map<Identifier, BuildingMeta> loaded = new LinkedHashMap<>();
        if (!Files.isDirectory(folder)) {
            return loaded;
        }
        List<Path> files;
        try (Stream<Path> walk = Files.walk(folder)) {
            files = walk.filter(path -> path.toString().endsWith(JSON)).sorted().toList();
        } catch (IOException e) {
            FolkholdWorld.LOGGER.error("[Folkhold] cannot read the folder {}: {}", folder, e.getMessage());
            return loaded;
        }
        for (Path file : files) {
            String relative = folder.relativize(file).toString().replace('\\', '/');
            String name = relative.substring(0, relative.length() - JSON.length());
            Identifier id = Identifier.tryBuild(LOCAL, name.toLowerCase(Locale.ROOT));
            if (id == null || !name.equals(id.getPath())) {
                FolkholdWorld.LOGGER.error("[Folkhold] building file {}: the name must have only the characters a-z,"
                        + " 0-9, _, -, . and /", file);
                report(problems, new BuildingCatalogue.Problem(Identifier.fromNamespaceAndPath(LOCAL,
                        "invalid_name"), true, "the name of the file " + relative + " is not valid"));
                continue;
            }
            Consumer<BuildingCatalogue.Problem> sink = problem -> report(problems, problem);
            try {
                BuildingMeta meta = BuildingFiles.parse(id, JsonParser.parseString(Files.readString(file,
                        StandardCharsets.UTF_8)).getAsJsonObject(), warning -> sink.accept(
                                new BuildingCatalogue.Problem(id, false, warning)));
                Path structure = structureFile(folder, name);
                if (!meta.structure().equals(id)) {
                    throw new BuildingFiles.BuildingFileException("the field \"structure\" must be empty in the"
                            + " player folder: the structure is the file " + name + NBT);
                }
                CompoundTag tag = read(structure);
                Optional<BuildingMeta> ready = prepareTag(meta, tag, sink);
                if (ready.isPresent()) {
                    templates.getOrCreate(id).load(blocks, tag);
                    loaded.put(id, ready.get());
                }
            } catch (IOException | RuntimeException e) {
                sink.accept(new BuildingCatalogue.Problem(id, true, String.valueOf(e.getMessage())));
            }
        }
        return loaded;
    }

    /**
     * The structure file of a building of the player folder: the first file that exists of {@code <name>.nbt},
     * {@code <name>.schem} and {@code <name>.litematic}, else the file {@code <name>.nbt}.
     *
     * @param folder the player folder
     * @param name   the name of the building
     * @return the file
     */
    static Path structureFile(Path folder, String name) {
        for (String extension : EXTENSIONS) {
            Path file = folder.resolve(name + extension);
            if (Files.isRegularFile(file)) {
                return file;
            }
        }
        return folder.resolve(name + NBT);
    }

    /**
     * Reads a structure file of the player folder, with the limits, and updates it to the current version of the game.
     * A Sponge schematic ({@code .schem}) and a Litematica file ({@code .litematic}) become a structure first (see
     * {@link SpongeSchematicReader} and {@link LitematicReader}).
     *
     * @param file the file
     * @return the structure tag
     * @throws IOException for a file that the server cannot read
     */
    public static CompoundTag read(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new BuildingFiles.BuildingFileException("no structure file " + file.getFileName());
        }
        if (Files.size(file) > MAX_FILE_BYTES) {
            throw new BuildingFiles.BuildingFileException("the file " + file.getFileName() + " has more than "
                    + MAX_FILE_BYTES + " bytes");
        }
        CompoundTag tag;
        try (InputStream stream = Files.newInputStream(file)) {
            tag = NbtIo.readCompressed(stream, NbtAccounter.create(NBT_QUOTA));
        } catch (IOException | RuntimeException e) {
            throw new BuildingFiles.BuildingFileException("the file " + file.getFileName()
                    + " is not a GZIP NBT structure file: " + e.getMessage());
        }
        String fileName = file.getFileName().toString();
        if (fileName.endsWith(SCHEM)) {
            tag = SpongeSchematicReader.read(tag);
        } else if (fileName.endsWith(LITEMATIC)) {
            tag = LitematicReader.read(tag);
        }
        return DataFixTypes.STRUCTURE.updateToCurrentVersion(DataFixers.getDataFixer(), tag,
                NbtUtils.getDataVersion(tag, 500));
    }

    /**
     * Prepares a structure tag for a building (see the class documentation).
     *
     * @param meta     the metadata
     * @param tag      the structure tag, changed in place
     * @param problems receives the problems
     * @return the metadata with the entrance and the sign of the markers, or empty for an error
     */
    static Optional<BuildingMeta> prepareTag(BuildingMeta meta, CompoundTag tag,
            Consumer<BuildingCatalogue.Problem> problems) {
        if (!TemplateTags.hasPalette(tag)) {
            problems.accept(new BuildingCatalogue.Problem(meta.id(), true, "the structure has no palette"));
            return Optional.empty();
        }
        Vec3i size = TemplateTags.size(tag);
        if (size.getX() != meta.width() || size.getY() != meta.height() || size.getZ() != meta.depth()) {
            problems.accept(new BuildingCatalogue.Problem(meta.id(), true, "the structure has the size "
                    + size.toShortString() + ", the metadata says " + meta.width() + ", " + meta.height() + ", "
                    + meta.depth()));
            return Optional.empty();
        }
        Map<String, BlockPos> markers = TemplateTags.markers(tag);
        TemplateTags.clean(tag).forEach(warning -> problems.accept(new BuildingCatalogue.Problem(meta.id(), false,
                warning)));
        Optional<BuildingMeta.Entrance> entrance = meta.entrance();
        if (entrance.isEmpty() && markers.containsKey("entrance")) {
            BlockPos pos = markers.get("entrance");
            Optional<Direction> side = TemplateTags.edge(pos, size);
            if (side.isEmpty()) {
                problems.accept(new BuildingCatalogue.Problem(meta.id(), true, "the marker folkhold:entrance "
                        + pos.toShortString() + " is not on an edge of the box"));
                return Optional.empty();
            }
            entrance = Optional.of(new BuildingMeta.Entrance(pos, side.get()));
        }
        Optional<BuildingMeta.Sign> sign = meta.sign();
        if (sign.isEmpty() && markers.containsKey("sign")) {
            sign = Optional.of(new BuildingMeta.Sign(markers.get("sign"), entrance.map(BuildingMeta.Entrance::side)
                    .orElse(Direction.NORTH), meta.job().isPresent() ? "job" : "building"));
        }
        if (entrance.isPresent() && !TemplateTags.hasConnector(tag, BuildingChecks.HOUSE_FRONT.toString())) {
            TemplateTags.addConnector(tag, entrance.get().pos(), entrance.get().side(),
                    BuildingChecks.HOUSE_FRONT.toString());
        }
        if (entrance.isEmpty() && BuildingFiles.defaultPool(meta.type()).isPresent()) {
            problems.accept(new BuildingCatalogue.Problem(meta.id(), false, "no entrance and no marker"
                    + " folkhold:entrance: the village plan cannot place the building"));
        }
        sign.ifPresent(anchor -> placeSign(meta, tag, anchor, problems));
        BuildingMeta ready = new BuildingMeta(meta.id(), meta.type(), meta.job(), meta.tier(), meta.steps(),
                meta.cellar(), meta.styles(), meta.culture(), meta.replaces(), meta.structure(), meta.variants(), meta.width(),
                meta.depth(), meta.height(), entrance,
                entrance.map(value -> value.pos().getY()).orElse(meta.groundY()), meta.palette(), meta.paletteKeep(),
                meta.foundation(), sign,
                meta.beds(), meta.workBlocks(), meta.pools(), meta.author(), meta.source(), meta.license());
        return Optional.of(ready);
    }

    /**
     * Puts the job sign or the building sign of a building at its anchor, when the template has no such sign. The
     * mount of the anchor gives the form of the sign, and the style of the building gives the frame (see
     * {@link #signFrame}). The size of the anchor goes on the sign, also on a sign of the template. A new sign with no
     * size in the anchor gets the size of the building type (see {@link BuildingFiles#defaultSignSize}).
     */
    private static void placeSign(BuildingMeta meta, CompoundTag tag, BuildingMeta.Sign anchor,
            Consumer<BuildingCatalogue.Problem> problems) {
        Map<String, String> facing = new HashMap<>(Map.of("facing", anchor.facing().getSerializedName(), "form",
                anchor.mount(), "frame", signFrame(meta.styles())));
        facing.put("size", anchor.size().orElse(BuildingFiles.defaultSignSize(meta.type())));
        if (meta.job().isPresent()) {
            List<BlockPos> signs = TemplateTags.find(tag, JOB_SIGN);
            if (!signs.isEmpty()) {
                anchor.size().ifPresent(size -> signs.forEach(pos -> TemplateTags.setProperty(tag, pos, "size", size)));
                return;
            }
            CompoundTag nbt = new CompoundTag();
            nbt.putString("id", JOB_SIGN);
            nbt.putString("job", meta.job().get());
            Job job = EconomyData.jobs().get(meta.job().get());
            if (job != null && !job.recipe().outputs().isEmpty()) {
                nbt.putString("icon", job.recipe().outputs().get(0).item());
            }
            TemplateTags.setBlock(tag, anchor.pos(), TemplateTags.state(JOB_SIGN, facing), nbt);
            return;
        }
        Optional<String> kind = signKind(meta.type());
        if (kind.isEmpty()) {
            problems.accept(new BuildingCatalogue.Problem(meta.id(), false, "the type " + meta.type()
                    + " has no building sign yet: no sign at the anchor"));
            return;
        }
        String block = BUILDING_SIGN + kind.get();
        List<BlockPos> signs = TemplateTags.find(tag, block);
        if (signs.isEmpty()) {
            TemplateTags.setBlock(tag, anchor.pos(), TemplateTags.state(block, facing), null);
        } else {
            anchor.size().ifPresent(size -> signs.forEach(pos -> TemplateTags.setProperty(tag, pos, "size", size)));
        }
    }

    /**
     * The sign frame of a building: the frame of the culture of its only style ({@code valeholm} or
     * {@code sunreach}), else {@code ashmark}.
     */
    static String signFrame(Collection<String> styles) {
        if (styles.size() == 1) {
            String style = styles.iterator().next();
            if (style.equals("valeholm") || style.equals("sunreach")) {
                return style;
            }
        }
        return "ashmark";
    }

    /** The kind of the building sign of a type, or empty for a type with no building sign. */
    public static Optional<String> signKind(String type) {
        return Optional.ofNullable(switch (type) {
            case "home" -> "house";
            case "storehouse", "barracks", "forge", "market", "bank", "mill", "tavern", "church", "stables",
                    "town_hall" -> type;
            case "field" -> "farm";
            default -> null;
        });
    }

    private static void report(Map<Identifier, List<BuildingCatalogue.Problem>> problems,
            BuildingCatalogue.Problem problem) {
        BuildingCatalogue.log(problem);
        problems.computeIfAbsent(problem.id(), key -> new ArrayList<>()).add(problem);
    }
}
