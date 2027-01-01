package io.github.nicolasgoyon.folkhold.world.workshop;

import io.github.nicolasgoyon.folkhold.blocks.registry.ModBlocks;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.command.DebugBuildings;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingFiles;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingTemplates;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingWriter;
import io.github.nicolasgoyon.folkhold.world.village.building.JobSigns;
import io.github.nicolasgoyon.folkhold.world.village.building.TemplateTags;
import io.github.nicolasgoyon.folkhold.world.workshop.PlotStatus.Warning;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.CRC32;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * The building workshop: a flat world with all the buildings of the catalogue, where a player changes the buildings
 * and exports them for the sources of the mod.
 *
 * <ul>
 *   <li>The world preset {@code folkhold_world:building_workshop} makes the world. Its Overworld has the dimension
 *       type {@link #DIMENSION}: only this world has the workshop.</li>
 *   <li>Each building of the mod has a plot (see {@link WorkshopGrid}): its blocks, its door marker and 2 signs. A
 *       player can also add a plot for a new building.</li>
 *   <li>The workshop reads the blocks of a plot (see {@link PlotArea#scan}) to find the size of the building and to
 *       know if it is different from the catalogue.</li>
 *   <li>The box of a building contains all its blocks. It becomes larger with the building. It does not become smaller
 *       until the player asks for it (see {@link WorkshopActions}).</li>
 *   <li>The export gives the files of the changed plots (see {@link PlotExport} and {@link WorkshopArchive}).</li>
 * </ul>
 *
 * <p>All the methods run on the server thread.
 */
public final class Workshop {
    /** The dimension type of the Overworld of a workshop world. */
    public static final ResourceKey<DimensionType> DIMENSION = ResourceKey.create(Registries.DIMENSION_TYPE,
            Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, "building_workshop"));
    /** The layers of the flat world: bedrock, the filler of the plots and the grass. */
    static final int LAYERS = 17;
    /** The layers of ground under the floor that a building can use. */
    static final int DEPTH = LAYERS - 3;
    /** The signs of a plot stand this number of blocks in front of the area. */
    static final int SIGN_DISTANCE = WorkshopGrid.STREET + 1;
    /** The order of the styles: each style starts a new row of plots. */
    public static final List<String> STYLES = List.of(BuildingFiles.BASE, "valeholm", "sunreach",
            BuildingFiles.MARITIME);
    /** The ids of the new buildings start with this folder. */
    public static final String NEW_FOLDER = "catalogue/";

    private Workshop() {
    }

    /** True for the Overworld of a workshop world, on the server and on the client. */
    public static boolean isWorkshop(Level level) {
        return level.dimensionTypeRegistration().is(DIMENSION);
    }

    /** The Y of the top layer of the ground: the layer 0 of the plots. */
    public static int ground(Level level) {
        return level.getMinY() + LAYERS - 1;
    }

    /** The blocks of a plot. */
    public static PlotArea area(ServerLevel level, int index) {
        return new PlotArea(level, WorkshopGrid.corner(index, ground(level)), DEPTH);
    }

    /** The buildings of the mod, by style, then by type, then by id. */
    static List<BuildingMeta> buildings() {
        return BuildingCatalogue.all().values().stream().filter(meta -> BuildingFiles.builtIn(meta.id()))
                .sorted(Comparator.comparingInt((BuildingMeta meta) -> styleOrder(Definition.of(meta)))
                        .thenComparing(BuildingMeta::type).thenComparing(BuildingMeta::id)).toList();
    }

    static int styleOrder(Definition definition) {
        int order = definition.styles().isEmpty() ? 0 : STYLES.indexOf(definition.styles().get(0));
        return order < 0 ? STYLES.size() : order;
    }

    /** The building of the catalogue on a plot, or empty for a building that a player made. */
    static Optional<BuildingMeta> meta(Plot plot) {
        return plot.isCreated() ? Optional.empty()
                : Optional.ofNullable(BuildingCatalogue.all().get(plot.definition().id()));
    }

    /** The building of the catalogue on a plot, with its template. */
    static Optional<PlotExport.Original> original(MinecraftServer server, Plot plot) {
        return meta(plot).flatMap(meta -> template(server, meta.structure()).map(tag -> {
            Map<String, CompoundTag> variants = new HashMap<>();
            meta.variants().forEach((variant, id) -> template(server, id).ifPresent(found -> variants.put(variant,
                    found)));
            return new PlotExport.Original(meta, tag, variants, PlotExport.origin(meta));
        }));
    }

    private static Optional<CompoundTag> template(MinecraftServer server, Identifier id) {
        return server.getStructureManager().get(BuildingCatalogue.template(id))
                .map(template -> template.save(new CompoundTag()));
    }

    /** The checksum of the structure file and of the metadata of a building, to find a change of the mod. */
    static long checksum(MinecraftServer server, BuildingMeta meta) {
        CRC32 crc = new CRC32();
        Identifier file = meta.structure().withPath(path -> "structure/" + path + ".nbt");
        try (InputStream stream = server.getResourceManager().open(file)) {
            crc.update(stream.readAllBytes());
        } catch (IOException e) {
            FolkholdWorld.LOGGER.warn("[Folkhold] building workshop: cannot read {}: {}", file, e.getMessage());
        }
        crc.update(BuildingWriter.write(meta).toString().getBytes(StandardCharsets.UTF_8));
        return crc.getValue();
    }

    /**
     * Puts a building of the catalogue on a plot, in place of all its blocks.
     *
     * @param area the blocks of the plot
     * @param plot the plot
     * @param meta the building
     */
    public static void placeCatalogue(PlotArea area, Plot plot, BuildingMeta meta) {
        MinecraftServer server = area.level().getServer();
        area.clear();
        BlockPos origin = PlotExport.origin(meta);
        template(server, meta.structure()).ifPresent(tag -> area.place(tag, origin, Rotation.NONE));
        area.setDoor(meta.entrance().map(entrance -> OptionalInt.of(origin.getX() + entrance.pos().getX()))
                .orElse(OptionalInt.empty()));
        plot.setDefinition(Definition.of(meta));
        plot.setBox(Optional.of(boxOf(meta)));
        plot.setBase(area.scan(), checksum(server, meta));
        placeSigns(area, plot);
    }

    /** The box of a building of the catalogue on its plot. */
    public static BoundingBox boxOf(BuildingMeta meta) {
        BlockPos origin = PlotExport.origin(meta);
        return new BoundingBox(origin.getX(), origin.getY(), origin.getZ(), origin.getX() + meta.width() - 1,
                origin.getY() + meta.height() - 1, origin.getZ() + meta.depth() - 1);
    }

    /**
     * Reads the blocks of a plot and updates its box and its state.
     *
     * @param area the blocks of the plot
     * @param plot the plot
     * @return the state
     */
    public static PlotStatus look(PlotArea area, Plot plot) {
        PlotArea.Content content = area.scan();
        Optional<BuildingMeta> meta = meta(plot);
        Optional<BoundingBox> box = content.bounds().map(bounds -> plot.box()
                .map(old -> BoundingBox.encapsulating(old, bounds)).orElse(bounds));
        plot.setBox(box);
        plot.setChanged(!plot.isBase(content) || meta.isEmpty()
                || !Definition.of(meta.get()).equals(plot.definition()));
        List<Warning> warnings = plot.isChanged() ? warnings(area, plot, content, meta) : List.of();
        plot.setDoor(content.door());
        plot.setWarnings(warnings);
        return new PlotStatus(box, content.door(), plot.isChanged(), warnings);
    }

    private static List<Warning> warnings(PlotArea area, Plot plot, PlotArea.Content content,
            Optional<BuildingMeta> meta) {
        Definition definition = plot.definition();
        if (content.bounds().isEmpty()) {
            return List.of(Warning.EMPTY);
        }
        List<Warning> warnings = new ArrayList<>();
        BoundingBox box = plot.box().orElseThrow();
        if (area.hasBlocksOutside()) {
            warnings.add(Warning.OUTSIDE);
        }
        if (PlotExport.withFloor(box).getYSpan() > BuildingFiles.MAX_SIZE) {
            warnings.add(Warning.TOO_HIGH);
        }
        boolean hasDoor = content.door().isPresent() && content.door().getAsInt() >= box.minX()
                && content.door().getAsInt() <= box.maxX();
        if (!hasDoor && definition.needsDoor() && meta.filter(value -> value.entrance().isEmpty()).isEmpty()) {
            warnings.add(Warning.NO_DOOR);
        }
        if (PlotExport.signBlock(definition).filter(sign -> !hasSign(content.blocks(), sign)).isPresent()
                && meta.filter(value -> value.sign().isEmpty()).isEmpty()) {
            warnings.add(Warning.NO_SIGN);
        }
        if (content.blocks().stream().anyMatch(Workshop::isOtherMod)) {
            warnings.add(Warning.OTHER_MODS);
        }
        if (meta.filter(value -> box.getXSpan() > value.width() || box.getZSpan() > value.depth()).isPresent()) {
            warnings.add(Warning.LARGER);
        }
        if (meta.filter(value -> hasSteps(value) && (box.getXSpan() != value.width()
                || box.getZSpan() != value.depth())).isPresent()) {
            warnings.add(Warning.STEPS);
        }
        if (definition.author().isBlank() || definition.source().isBlank()
                || !BuildingFiles.LICENSES.contains(definition.license())) {
            warnings.add(Warning.LICENSE);
        }
        return warnings;
    }

    /** True for a building that is a step of a home, or that has next steps. */
    private static boolean hasSteps(BuildingMeta meta) {
        return meta.tier() > 1 || !meta.steps().isEmpty();
    }

    /** True with the sign of a building. A building with a job can have any job sign: the export changes its job. */
    private static boolean hasSign(Set<Block> blocks, String sign) {
        return blocks.stream().map(block -> BuiltInRegistries.BLOCK.getKey(block).toString()).anyMatch(id ->
                id.equals(sign) || (JobSigns.isJobSign(sign) && JobSigns.isJobSign(id)));
    }

    /** True for a block that a player of the mod can miss: it is not of the game and not of Folkhold. */
    private static boolean isOtherMod(Block block) {
        String namespace = BuiltInRegistries.BLOCK.getKey(block).getNamespace();
        return !namespace.equals(Identifier.DEFAULT_NAMESPACE) && !namespace.startsWith("folkhold");
    }

    /** The files of the building of a plot. The box and the state of the plot must be up to date. */
    public static Optional<PlotExport> export(PlotArea area, Plot plot, PlotStatus status) {
        return status.box().map(box -> PlotExport.of(area, box, status.door(), plot.definition(),
                original(area.level().getServer(), plot)));
    }

    /**
     * Puts a structure on a plot in place of its building. The lowest layer of the structure is the floor.
     *
     * @param area     the blocks of the plot
     * @param plot     the plot
     * @param tag      the structure tag
     * @param rotation the rotation of the structure
     * @param floor    the layer of the plot for the lowest layer of the structure
     * @return false if the structure is too large for the plot, or too high above it: the plot does not change
     */
    public static boolean replace(PlotArea area, Plot plot, CompoundTag tag, Rotation rotation, int floor) {
        Vec3i size = TemplateTags.size(tag);
        boolean turned = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        int width = turned ? size.getZ() : size.getX();
        int depth = turned ? size.getX() : size.getZ();
        if (width > WorkshopGrid.AREA || depth > WorkshopGrid.AREA
                || size.getY() + Math.max(floor, 0) > BuildingFiles.MAX_SIZE
                || floor < -area.depth() || width < 1 || depth < 1) {
            return false;
        }
        area.clear();
        area.place(tag, new BlockPos((WorkshopGrid.AREA - width) / 2, floor, 0), rotation);
        plot.setBox(Optional.empty());
        area.setDoor(area.findDoor());
        placeSigns(area, plot);
        return true;
    }

    /** Puts the 2 signs of a plot at the side of its street: the name, then the type, the job and the tier. */
    static void placeSigns(PlotArea area, Plot plot) {
        Definition definition = plot.definition();
        int middle = WorkshopGrid.AREA / 2;
        String path = definition.id().getPath();
        List<Component> name = new ArrayList<>();
        for (String line : signLines(path.substring(path.indexOf('/') + 1))) {
            name.add(Component.literal(line));
        }
        placeSign(area, middle - 1, name);
        placeSign(area, middle, List.of(typeName(definition.type()),
                definition.job().<Component>map(Workshop::jobName).orElse(Component.empty()),
                Component.translatable("folkhold_world.workshop.tier", definition.tier())));
    }

    /** The lines of a name on a sign: a part of the name ends after a {@code /} or before a {@code _}. */
    static List<String> signLines(String name) {
        return DebugBuildings.signLines(name, SignText.LINES);
    }

    /** The name of a building type. */
    public static Component typeName(String type) {
        return Component.translatable("folkhold_world.workshop.type." + type);
    }

    /** The name of a job. */
    public static Component jobName(String job) {
        Identifier id = Identifier.parse(job);
        return Component.translatable("job." + id.getNamespace() + "." + id.getPath());
    }

    private static void placeSign(PlotArea area, int x, List<Component> lines) {
        ServerLevel level = area.level();
        BlockPos pos = area.corner().offset(x, 1, -SIGN_DISTANCE);
        BlockState state = Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, 8);
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
            SignText text = new SignText();
            for (int i = 0; i < lines.size(); i++) {
                text = text.setMessage(i, lines.get(i));
            }
            sign.setText(text, true);
            sign.setWaxed(true);
            sign.setChanged();
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }

    /** Removes the signs of a plot. */
    static void removeSigns(PlotArea area) {
        for (int x = WorkshopGrid.AREA / 2 - 1; x <= WorkshopGrid.AREA / 2; x++) {
            area.level().setBlock(area.corner().offset(x, 1, -SIGN_DISTANCE), Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_CLIENTS);
        }
    }

    /** The block of the sign that a building needs, or empty for a type with no sign. */
    static Optional<Block> sign(Definition definition) {
        if (definition.job().isPresent()) {
            return definition.job().map(ModBlocks::jobSign);
        }
        return PlotExport.signBlock(definition).flatMap(id -> BuiltInRegistries.BLOCK.getOptional(
                Identifier.parse(id)));
    }

    /** The author of the buildings of the mod: the author of the largest number of buildings of the catalogue. */
    static String projectAuthor() {
        Map<String, Long> authors = BuildingCatalogue.all().values().stream().filter(meta ->
                BuildingFiles.builtIn(meta.id())).collect(Collectors.groupingBy(BuildingMeta::author,
                        Collectors.counting()));
        return authors.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("");
    }

    /** True if the mod now has the building that the player exported from the plot. */
    static boolean isIntegrated(Plot plot, PlotArea.Content content, BuildingMeta meta) {
        return plot.exportHash() != 0 && plot.exportHash() == content.hash()
                && !meta.source().equals(BuildingTemplates.SCRIPT_SOURCE);
    }
}
