package io.github.nicolasgoyon.folkhold.world.workshop;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.admin.AdminActions;
import io.github.nicolasgoyon.folkhold.world.economy.EconomyData;
import io.github.nicolasgoyon.folkhold.world.network.ModNetwork;
import io.github.nicolasgoyon.folkhold.world.network.WorkshopActionPayload;
import io.github.nicolasgoyon.folkhold.world.network.WorkshopEntry;
import io.github.nicolasgoyon.folkhold.world.network.WorkshopEntryPayload;
import io.github.nicolasgoyon.folkhold.world.network.WorkshopListPayload;
import io.github.nicolasgoyon.folkhold.world.network.WorkshopResultPayload;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingFiles;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingTemplates;
import io.github.nicolasgoyon.folkhold.world.village.building.TemplateTags;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * The actions of the screen of the building workshop. Each action has a name in {@link WorkshopActionPayload}:
 *
 * <ul>
 *   <li>{@code list}: the plots, the schematics and the jobs, for the screen.</li>
 *   <li>{@code teleport}: the player goes in front of a plot.</li>
 *   <li>{@code load}: puts a schematic ({@code File}) on a plot, in place of its building. The lowest layer of the
 *       schematic is the floor. The author, the source and the license become empty: the player writes them.</li>
 *   <li>{@code rotate}: turns the building by 90 degrees. {@code up} and {@code down}: moves the building by 1
 *       layer.</li>
 *   <li>{@code fit}: makes the box as small as the blocks. {@code door}: puts the door marker at the x of the
 *       player.</li>
 *   <li>{@code clear}: removes the building. {@code reset}: puts the building of the catalogue again.</li>
 *   <li>{@code define}: changes the definition ({@code Definition}). {@code create}: adds a plot for a new building,
 *       with its name ({@code Name}). {@code delete}: removes a plot that a player added.</li>
 *   <li>{@code sign}: gives the sign of the building to the player.</li>
 *   <li>{@code export}: writes the changed buildings (see {@link WorkshopJobs}).</li>
 * </ul>
 *
 * <p>Only an operator, and the owner of a single player world, can use the actions.
 */
public final class WorkshopActions {
    static final String KEY = "screen.folkhold_world.workshop.result.";
    /** The largest length of a text of the definition. */
    private static final int MAX_TEXT = 200;
    /** The largest length of the name of a new building. */
    private static final int MAX_NAME = 40;

    private WorkshopActions() {
    }

    /** True if a player can use the workshop. */
    public static boolean isAllowed(ServerPlayer player) {
        return Workshop.isWorkshop(player.level()) && (AdminActions.isAllowed(player)
                || player.level().getServer().isSingleplayerOwner(player.nameAndId()));
    }

    /** Sends all the plots to a player. */
    public static void sendList(ServerPlayer player, boolean open) {
        WorkshopData data = WorkshopData.get(player.level().getServer());
        ModNetwork.send(player, new WorkshopListPayload(data.plots().stream().map(WorkshopEntry::of).toList(),
                Schematics.list(Schematics.folder()), EconomyData.jobs().keySet().stream().sorted().toList(),
                Workshop.projectAuthor(), open));
    }

    /** Sends the state of a plot to all the players of the workshop. */
    static void broadcast(ServerLevel level, Plot plot) {
        WorkshopEntryPayload payload = new WorkshopEntryPayload(WorkshopEntry.of(plot));
        level.players().stream().filter(WorkshopActions::isAllowed).forEach(player -> ModNetwork.send(player, payload));
    }

    /** Sends all the plots to all the players of the workshop. */
    static void broadcastList(ServerLevel level) {
        level.players().stream().filter(WorkshopActions::isAllowed).forEach(player -> sendList(player, false));
    }

    static void result(ServerPlayer player, boolean success, int select, String key, Object... args) {
        ModNetwork.send(player, new WorkshopResultPayload(Component.translatable(KEY + key, args), success, select));
    }

    /** Does an action. Called by the network handler. */
    public static void handle(ServerPlayer player, WorkshopActionPayload payload) {
        if (!isAllowed(player)) {
            player.sendSystemMessage(Component.translatable(KEY + "denied"));
            return;
        }
        ServerLevel level = player.level();
        WorkshopData data = WorkshopData.get(level.getServer());
        switch (payload.action()) {
            case "list" -> {
                sendList(player, false);
                return;
            }
            case "export" -> {
                boolean started = WorkshopJobs.startExport(level, player);
                result(player, started, -1, started ? "export_started" : "busy");
                return;
            }
            default -> {
            }
        }
        if (WorkshopJobs.isRunning() && !payload.action().equals("teleport")) {
            result(player, false, -1, "busy");
            return;
        }
        if (payload.action().equals("create")) {
            create(player, level, data, payload.data());
            return;
        }
        Optional<Plot> plot = data.plot(payload.index());
        if (plot.isEmpty()) {
            result(player, false, -1, "unknown");
            return;
        }
        try {
            onPlot(player, level, data, plot.get(), payload);
        } catch (IllegalArgumentException e) {
            result(player, false, -1, "invalid", String.valueOf(e.getMessage()));
        }
        data.setDirty();
    }

    private static void onPlot(ServerPlayer player, ServerLevel level, WorkshopData data, Plot plot,
            WorkshopActionPayload payload) {
        PlotArea area = Workshop.area(level, plot.index());
        switch (payload.action()) {
            case "teleport" -> {
                teleport(player, area);
                return;
            }
            case "delete" -> {
                if (!plot.isCreated()) {
                    result(player, false, -1, "not_new");
                    return;
                }
                area.clear();
                Workshop.removeSigns(area);
                data.remove(plot.index());
                broadcastList(level);
                result(player, true, -1, "delete", name(plot));
                return;
            }
            case "sign" -> {
                Optional<Block> sign = Workshop.sign(plot.definition());
                sign.ifPresent(block -> player.getInventory().add(new ItemStack(block)));
                result(player, sign.isPresent(), -1, sign.isPresent() ? "sign" : "no_sign");
                return;
            }
            case "load" -> load(player, area, plot, payload.data().getStringOr("File", ""));
            case "rotate" -> move(player, area, plot, Rotation.CLOCKWISE_90, 0);
            case "up" -> move(player, area, plot, Rotation.NONE, 1);
            case "down" -> move(player, area, plot, Rotation.NONE, -1);
            case "fit" -> {
                plot.setBox(Optional.empty());
                result(player, true, -1, "fit");
            }
            case "door" -> door(player, area);
            case "clear" -> {
                area.clear();
                plot.setBox(Optional.empty());
                result(player, true, -1, "clear", name(plot));
            }
            case "reset" -> {
                Optional<BuildingMeta> meta = Workshop.meta(plot);
                meta.ifPresent(value -> Workshop.placeCatalogue(area, plot, value));
                result(player, meta.isPresent(), -1, meta.isPresent() ? "reset" : "no_catalogue", name(plot));
            }
            case "define" -> define(player, area, data, plot, Definition.load(payload.data()));
            default -> result(player, false, -1, "unknown");
        }
        Workshop.look(area, plot);
        broadcast(level, plot);
    }

    private static Component name(Plot plot) {
        return Component.literal(shortName(plot.definition().id()));
    }

    /** The id of a building with no namespace and no first folder. */
    public static String shortName(Identifier id) {
        return id.getPath().substring(id.getPath().indexOf('/') + 1);
    }

    /** The player goes to the street of a plot, with the face to the building. */
    static void teleport(ServerPlayer player, PlotArea area) {
        BlockPos pos = area.corner().offset(WorkshopGrid.AREA / 2, 1, -WorkshopGrid.STREET);
        player.teleportTo(area.level(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.of(), 0.0F, 0.0F, false);
    }

    private static void door(ServerPlayer player, PlotArea area) {
        int x = player.blockPosition().getX() - area.corner().getX();
        boolean inside = x >= 0 && x < WorkshopGrid.AREA;
        if (inside) {
            area.setDoor(OptionalInt.of(x));
        }
        result(player, inside, -1, inside ? "door" : "door_outside");
    }

    /** Turns or moves the building of a plot. The plot does not change if there is no space. */
    private static void move(ServerPlayer player, PlotArea area, Plot plot, Rotation rotation, int layers) {
        Optional<BoundingBox> bounds = area.scan().bounds();
        if (bounds.isEmpty()) {
            result(player, false, -1, "empty");
            return;
        }
        BoundingBox box = bounds.get();
        OptionalInt door = area.door();
        CompoundTag tag = area.capture(box);
        if (!Workshop.replace(area, plot, tag, rotation, box.minY() + layers)) {
            result(player, false, -1, "no_space");
            return;
        }
        if (layers != 0 && door.isPresent()) {
            // The building goes to the middle of the plot: the door goes with it.
            int moved = (WorkshopGrid.AREA - box.getXSpan()) / 2 - box.minX();
            area.setDoor(OptionalInt.of(Math.clamp(door.getAsInt() + (long) moved, 0, WorkshopGrid.AREA - 1)));
        }
        result(player, true, -1, "moved");
    }

    private static void load(ServerPlayer player, PlotArea area, Plot plot, String name) {
        Optional<Path> file = Schematics.file(Schematics.folder(), name);
        if (file.isEmpty()) {
            result(player, false, -1, "no_file", name);
            return;
        }
        CompoundTag tag;
        try {
            tag = BuildingTemplates.read(file.get());
        } catch (IOException | RuntimeException e) {
            FolkholdWorld.LOGGER.warn("[Folkhold] building workshop: cannot read {}: {}", name, e.getMessage());
            result(player, false, -1, "bad_file", name, String.valueOf(e.getMessage()));
            return;
        }
        long unknown = TemplateTags.entries(tag).stream().map(entry -> entry.state().getStringOr("Name", ""))
                .filter(block -> !BuiltInRegistries.BLOCK.containsKey(Identifier.parse(block))).count();
        Vec3i size = TemplateTags.size(tag);
        if (!Workshop.replace(area, plot, tag, Rotation.NONE, 0)) {
            result(player, false, -1, "too_large", size.getX(), size.getZ(), size.getY(), WorkshopGrid.AREA);
            return;
        }
        plot.setDefinition(plot.definition().withPalette(false).withOrigin("", "", ""));
        if (unknown > 0) {
            result(player, false, -1, "load_unknown", name, unknown);
        } else {
            // The size without the empty layers of the file.
            Vec3i built = area.scan().bounds().<Vec3i>map(box -> new Vec3i(box.getXSpan(), box.getYSpan(),
                    box.getZSpan())).orElse(size);
            result(player, true, -1, "load", name, built.getX(), built.getZ(), built.getY());
        }
    }

    private static void define(ServerPlayer player, PlotArea area, WorkshopData data, Plot plot, Definition asked) {
        Definition old = plot.definition();
        Identifier id = old.id();
        if (plot.isCreated()) {
            String path = old.id().getPath();
            id = newId(asked, path.substring(path.lastIndexOf('/') + 1));
            if (!id.equals(old.id()) && isUsed(data, id)) {
                result(player, false, -1, "used", id.getPath());
                return;
            }
        }
        plot.setDefinition(checked(asked, id, old));
        Workshop.placeSigns(area, plot);
        result(player, true, -1, "define", name(plot));
    }

    private static void create(ServerPlayer player, ServerLevel level, WorkshopData data, CompoundTag tag) {
        String name = tag.getStringOr("Name", "").trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_");
        if (name.isEmpty() || name.length() > MAX_NAME) {
            result(player, false, -1, "bad_name");
            return;
        }
        Definition definition;
        try {
            Definition asked = Definition.load(tag.getCompoundOrEmpty("Definition"));
            Identifier id = newId(asked, name);
            if (isUsed(data, id)) {
                result(player, false, -1, "used", id.getPath());
                return;
            }
            definition = checked(asked, id, null);
        } catch (IllegalArgumentException e) {
            result(player, false, -1, "invalid", String.valueOf(e.getMessage()));
            return;
        }
        Plot plot = new Plot(data.nextIndex(), definition, true);
        PlotArea area = Workshop.area(level, plot.index());
        area.clear();
        area.setDoor(OptionalInt.of(WorkshopGrid.AREA / 2));
        Workshop.placeSigns(area, plot);
        Workshop.look(area, plot);
        data.put(plot);
        broadcastList(level);
        teleport(player, area);
        result(player, true, plot.index(), "create", name(plot));
    }

    /** The id of a new building: the folder of its first style, the folder of its type, then its name. */
    static Identifier newId(Definition definition, String name) {
        String first = definition.styles().isEmpty() ? BuildingFiles.BASE : definition.styles().get(0);
        // The folder of the base style has the name of its culture.
        String style = first.equals(BuildingFiles.BASE) ? "ashmark" : first;
        return Identifier.fromNamespaceAndPath(FolkholdWorld.MOD_ID, Workshop.NEW_FOLDER + style + "/"
                + definition.type() + "/" + name);
    }

    private static boolean isUsed(WorkshopData data, Identifier id) {
        return data.find(id).isPresent() || BuildingCatalogue.known(id);
    }

    /**
     * The definition that a player asks for, with valid values. The plot lists change only when the type or the tier
     * changes.
     */
    private static Definition checked(Definition asked, Identifier id, @Nullable Definition old) {
        if (asked.job().filter(job -> !EconomyData.jobs().containsKey(job)).isPresent()) {
            throw new IllegalArgumentException("unknown job " + asked.job().get());
        }
        List<String> styles = asked.styles().stream().filter(Workshop.STYLES::contains).distinct().toList();
        if (styles.isEmpty()) {
            throw new IllegalArgumentException("no style");
        }
        boolean same = old != null && old.type().equals(asked.type()) && old.tier() == asked.tier();
        Map<String, Integer> pools = same ? old.pools() : Definition.defaultPools(asked.type(), asked.tier());
        return new Definition(id, asked.type(), asked.job(), asked.tier(), styles,
                old == null ? Optional.empty() : old.culture(), pools, asked.palette(), text(asked.author()),
                text(asked.source()), text(asked.license()));
    }

    private static String text(String value) {
        String line = value.replaceAll("\\p{Cntrl}", " ").trim();
        return line.substring(0, Math.min(line.length(), MAX_TEXT));
    }
}
