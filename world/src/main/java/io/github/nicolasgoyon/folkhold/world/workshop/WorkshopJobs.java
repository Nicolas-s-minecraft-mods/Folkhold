package io.github.nicolasgoyon.folkhold.world.workshop;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.network.ModNetwork;
import io.github.nicolasgoyon.folkhold.world.network.WorkshopEntry;
import io.github.nicolasgoyon.folkhold.world.network.WorkshopEntryPayload;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingCatalogue;
import io.github.nicolasgoyon.folkhold.world.village.building.BuildingMeta;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The long work of the building workshop, over many server ticks. One job runs at a time.
 *
 * <ul>
 *   <li><b>Setup</b>, when the server starts: the plots get the buildings of the catalogue. In a new world, all the
 *       plots are new. In another world, a building that the catalogue adds gets a plot after the others. A plot that
 *       no player changed gets the new blocks when the mod has another version of its building. A plot that a player
 *       changed keeps its blocks, until the mod has the building that the player exported.</li>
 *   <li><b>Export</b>: a look at all the plots, then the file {@code folkhold/exports/buildings-<date>.zip} in the
 *       folder of the game, with the files of the changed plots (see {@link WorkshopArchive}).</li>
 *   <li>The players see the progress above their hotbar.</li>
 * </ul>
 *
 * <p>The workshop also looks at the plot of each player each {@value #LOOK_TICKS} ticks, and sends its new state. A
 * new workshop world has no weather, no mob, no random tick, and it is always noon. A player who joins for the first
 * time gets the creative mode.
 */
public final class WorkshopJobs {
    /** The folder of the exports, in the folder of the game. */
    public static final String EXPORTS = "folkhold/exports";
    /** The ticks between 2 looks at the plot of a player. */
    static final int LOOK_TICKS = 10;
    /** The work of a job stops for the tick after this time, in nanoseconds. */
    private static final long TICK_BUDGET_NANOS = 40_000_000L;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss", Locale.ROOT);
    private static final String KEY = "folkhold_world.workshop.progress.";

    /** The job that runs, or null. */
    @Nullable
    private static Job running;
    /** The last plot state that each player got from a look. */
    private static final Map<UUID, WorkshopEntry> SENT = new HashMap<>();

    private WorkshopJobs() {
    }

    /** A work with one step for each plot. */
    private abstract static class Job {
        private final Deque<Runnable> steps = new ArrayDeque<>();
        private int total;

        void add(Runnable step) {
            steps.add(step);
            total++;
        }

        /** The name of the job in the progress text. */
        abstract String name();

        abstract void end();
    }

    /** The folder of the exports. */
    public static Path exports() {
        return FMLPaths.GAMEDIR.get().resolve(EXPORTS);
    }

    /** True while a job runs. */
    public static boolean isRunning() {
        return running != null;
    }

    public static void onServerStarted(ServerStartedEvent event) {
        ServerLevel level = event.getServer().overworld();
        if (Workshop.isWorkshop(level)) {
            prepareWorld(level);
            startSetup(level);
        }
    }

    public static void onServerStopped(ServerStoppedEvent event) {
        running = null;
        SENT.clear();
    }

    /** Gives the creative mode to a player who joins for the first time, then sends the plots. */
    public static void onLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && Workshop.isWorkshop(player.level())) {
            if (!player.entityTags().contains(FolkholdWorld.MOD_ID + ".workshop")) {
                player.addTag(FolkholdWorld.MOD_ID + ".workshop");
                player.setGameMode(GameType.CREATIVE);
                player.sendSystemMessage(Component.translatable("folkhold_world.workshop.welcome",
                        Component.keybind("key.folkhold_world.workshop")));
            }
            if (WorkshopActions.isAllowed(player)) {
                WorkshopActions.sendList(player, false);
            }
        }
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        if (level == null || !Workshop.isWorkshop(level)) {
            return;
        }
        if (running != null) {
            tick(level, running);
        } else if (server.getTickCount() % LOOK_TICKS == 0) {
            level.players().forEach(player -> look(level, player));
        }
    }

    private static void tick(ServerLevel level, Job job) {
        long start = Util.getNanos();
        try {
            while (!job.steps.isEmpty() && Util.getNanos() - start < TICK_BUDGET_NANOS) {
                job.steps.remove().run();
            }
            if (job.steps.isEmpty()) {
                running = null;
                job.end();
                WorkshopData.get(level.getServer()).setDirty();
                WorkshopActions.broadcastList(level);
            }
        } catch (RuntimeException e) {
            running = null;
            FolkholdWorld.LOGGER.error("[Folkhold] building workshop: the job {} stops", job.name(), e);
        }
        Component progress = job.steps.isEmpty() ? Component.empty() : Component.translatable(KEY + job.name(),
                job.total - job.steps.size(), job.total);
        level.players().forEach(player -> player.sendOverlayMessage(progress));
    }

    /** Looks at the plot of a player, and sends its state if it is new. */
    private static void look(ServerLevel level, ServerPlayer player) {
        if (!WorkshopActions.isAllowed(player)) {
            return;
        }
        WorkshopData data = WorkshopData.get(level.getServer());
        data.plot(WorkshopGrid.indexAt(player.getBlockX(), player.getBlockZ())).ifPresent(plot -> {
            Workshop.look(Workshop.area(level, plot.index()), plot);
            WorkshopEntry entry = WorkshopEntry.of(plot);
            if (!entry.equals(SENT.put(player.getUUID(), entry))) {
                data.setDirty();
                ModNetwork.send(player, new WorkshopEntryPayload(entry));
            }
        });
    }

    /** The rules of a new workshop world. */
    private static void prepareWorld(ServerLevel level) {
        MinecraftServer server = level.getServer();
        WorkshopData data = WorkshopData.get(server);
        if (data.isReady()) {
            return;
        }
        GameRules rules = server.getGameRules();
        rules.set(GameRules.ADVANCE_TIME, false, server);
        rules.set(GameRules.ADVANCE_WEATHER, false, server);
        rules.set(GameRules.SPAWN_MOBS, false, server);
        rules.set(GameRules.RANDOM_TICK_SPEED, 0, server);
        rules.set(GameRules.RESPAWN_RADIUS, 0, server);
        rules.set(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0, server);
        rules.set(GameRules.WATER_SOURCE_CONVERSION, false, server);
        server.setDefaultGameType(GameType.CREATIVE);
        server.setDifficulty(Difficulty.PEACEFUL, true);
        CommandSourceStack source = server.createCommandSourceStack().withSuppressedOutput();
        server.getCommands().performPrefixedCommand(source, "time set noon");
        data.setReady();
    }

    private static void startSetup(ServerLevel level) {
        MinecraftServer server = level.getServer();
        WorkshopData data = WorkshopData.get(server);
        Job job = new Job() {
            @Override
            String name() {
                return "setup";
            }

            @Override
            void end() {
                FolkholdWorld.LOGGER.info("Building workshop: {} plots", data.plots().size());
            }
        };
        boolean empty = data.plots().isEmpty();
        Set<Identifier> known = new HashSet<>();
        for (Plot plot : List.copyOf(data.plots())) {
            known.add(plot.definition().id());
            job.add(() -> update(level, data, plot));
        }
        int index = data.nextIndex();
        int style = -1;
        for (BuildingMeta meta : Workshop.buildings()) {
            if (known.contains(meta.id())) {
                continue;
            }
            int order = Workshop.styleOrder(Definition.of(meta));
            if (empty && style >= 0 && order != style && index % WorkshopGrid.COLUMNS != 0) {
                index = WorkshopGrid.nextRow(index);
            }
            style = order;
            Plot plot = new Plot(index++, Definition.of(meta), false);
            job.add(() -> {
                Workshop.placeCatalogue(Workshop.area(level, plot.index()), plot, meta);
                data.put(plot);
            });
        }
        running = job;
    }

    /** Gives a plot the building of the mod when the mod has another version of it. */
    private static void update(ServerLevel level, WorkshopData data, Plot plot) {
        BuildingMeta meta = BuildingCatalogue.all()
                .get(plot.definition().id());
        if (meta == null || (!plot.isCreated() && Workshop.checksum(level.getServer(), meta) == plot.template())) {
            return;
        }
        PlotArea area = Workshop.area(level, plot.index());
        PlotArea.Content content = area.scan();
        if ((plot.isBase(content) && !plot.isChanged()) || Workshop.isIntegrated(plot, content, meta)) {
            Workshop.placeCatalogue(area, plot, meta);
            data.setDirty();
        }
    }

    /**
     * Starts the export of the changed plots.
     *
     * @param level  the workshop
     * @param player the player who gets the result
     * @return false if a job runs already
     */
    static boolean startExport(ServerLevel level, ServerPlayer player) {
        if (running != null) {
            return false;
        }
        WorkshopData data = WorkshopData.get(level.getServer());
        WorkshopArchive archive = new WorkshopArchive();
        List<String> warned = new ArrayList<>();
        Path file = exports().resolve("buildings-" + LocalDateTime.now(ZoneId.systemDefault()).format(DATE) + ".zip");
        Job job = new Job() {
            @Override
            String name() {
                return "export";
            }

            @Override
            void end() {
                finishExport(level.getServer(), player.getUUID(), archive, file, warned);
            }
        };
        for (Plot plot : List.copyOf(data.plots())) {
            job.add(() -> exportPlot(level, plot, archive, warned));
        }
        running = job;
        return true;
    }

    private static void exportPlot(ServerLevel level, Plot plot, WorkshopArchive archive, List<String> warned) {
        PlotArea area = Workshop.area(level, plot.index());
        PlotStatus status = Workshop.look(area, plot);
        if (!status.changed()) {
            return;
        }
        if (!status.warnings().isEmpty()) {
            warned.add(WorkshopActions.shortName(plot.definition().id()));
        }
        Optional<PlotExport> export = Workshop.export(area, plot, status);
        if (export.isPresent()) {
            try {
                archive.add(export.get(), plot.isCreated(), status.warnings());
                plot.setExportHash(area.scan().hash());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    private static void finishExport(MinecraftServer server, UUID playerId, WorkshopArchive archive, Path file,
            List<String> warned) {
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        boolean written = false;
        if (archive.count() > 0) {
            try {
                archive.write(file);
                written = true;
                FolkholdWorld.LOGGER.info("Building workshop: exported {} buildings to {}", archive.count(), file);
            } catch (IOException e) {
                FolkholdWorld.LOGGER.error("[Folkhold] building workshop: cannot write {}", file, e);
            }
        }
        if (player == null) {
            return;
        }
        if (archive.count() == 0) {
            WorkshopActions.result(player, false, -1, "export_nothing");
        } else if (!written) {
            WorkshopActions.result(player, false, -1, "export_failed", file.toString());
        } else if (warned.isEmpty()) {
            WorkshopActions.result(player, true, -1, "export", archive.count(), file.getFileName().toString());
        } else {
            WorkshopActions.result(player, true, -1, "export_warnings", archive.count(),
                    file.getFileName().toString(), warned.size());
        }
    }
}
