package io.github.nicolasgoyon.folkhold.world.admin;

import io.github.nicolasgoyon.folkhold.core.sim.economy.EconomyState;
import io.github.nicolasgoyon.folkhold.core.sim.faction.FactionSpec;
import io.github.nicolasgoyon.folkhold.core.sim.group.MobileGroup;
import io.github.nicolasgoyon.folkhold.core.sim.level.LevelTraits;
import io.github.nicolasgoyon.folkhold.core.sim.settlement.Settlement;
import io.github.nicolasgoyon.folkhold.core.sim.tick.TickScheduler.TickInfo;
import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import io.github.nicolasgoyon.folkhold.world.block.VillageHeartBlockEntity;
import io.github.nicolasgoyon.folkhold.world.config.WorldConfig;
import io.github.nicolasgoyon.folkhold.world.economy.EconomyData;
import io.github.nicolasgoyon.folkhold.world.faction.FactionVisuals;
import io.github.nicolasgoyon.folkhold.world.group.MobileGroupData;
import io.github.nicolasgoyon.folkhold.world.level.ReadyChunks;
import io.github.nicolasgoyon.folkhold.world.network.AdminActionPayload;
import io.github.nicolasgoyon.folkhold.world.network.AdminDetailsPayload;
import io.github.nicolasgoyon.folkhold.world.network.AdminDetailsPayload.Stock;
import io.github.nicolasgoyon.folkhold.world.network.AdminListPayload;
import io.github.nicolasgoyon.folkhold.world.network.AdminListPayload.Summary;
import io.github.nicolasgoyon.folkhold.world.network.AdminResultPayload;
import io.github.nicolasgoyon.folkhold.world.network.ModNetwork;
import io.github.nicolasgoyon.folkhold.world.network.VillageInfoPayload.Row;
import io.github.nicolasgoyon.folkhold.world.network.VillageInfoPayload.Section;
import io.github.nicolasgoyon.folkhold.world.settlement.LevelTables;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementData;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementDiscovery;
import io.github.nicolasgoyon.folkhold.world.settlement.SettlementLevels;
import io.github.nicolasgoyon.folkhold.world.settlement.Settlements;
import io.github.nicolasgoyon.folkhold.world.settlement.SimulationTicker;
import io.github.nicolasgoyon.folkhold.world.village.AlertState;
import io.github.nicolasgoyon.folkhold.world.village.VillageFolk;
import io.github.nicolasgoyon.folkhold.world.village.VillageLife;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;

/**
 * The server side of the admin screen. An operator (permission level 2) sees all settlements of the world, also
 * the settlements that no player found, and can change them.
 *
 * <p>Actions ({@link AdminActionPayload#action()}):
 * <ul>
 *   <li>{@code refresh}: sends the list again.</li>
 *   <li>{@code details}: sends the details of the settlement.</li>
 *   <li>{@code teleport}: moves the player to a safe position near the village heart ({@link #teleportTarget}). The
 *       server does not wait for the chunks of the target (see {@link AdminTeleports}).</li>
 *   <li>{@code level_set}: sets the level to the value, with 0 experience.</li>
 *   <li>{@code experience_add}: adds the value to the experience. The level changes if necessary.</li>
 *   <li>{@code cycle}: runs one economic cycle of the settlement now.</li>
 *   <li>{@code economy_reset}: removes the stock and starts the economy again (population, jobs, start stock).</li>
 *   <li>{@code ruin}: destroys the settlement as in the game ({@link Settlements#ruin}), with no player as
 *       cause.</li>
 *   <li>{@code restore}: makes the settlement active again, with its heart and its bank
 *       ({@link Settlements#restore}). The server does not wait for the chunks of the heart (see
 *       {@link AreaWaits}).</li>
 *   <li>{@code alert}: sets the alert state of the village heart to the {@link AlertState} with the ordinal of the
 *       value. The heart must be loaded.</li>
 *   <li>{@code bells}: rings the bells of the village. The heart must be loaded.</li>
 *   <li>{@code tick_all} and {@code cycle_all}: run one abstract tick or one cycle of all active settlements and
 *       of the world systems (for example the caravans).</li>
 *   <li>{@code discover}: checks now all the placement regions up to {@code adminDiscoveryRadius} blocks in each
 *       direction around the player (see {@link SettlementDiscovery#discoverAround}).</li>
 *   <li>{@code groups}: sends the caravans, the traveling merchants and the quests (see {@link GroupOverview}).
 *       The client shows them in a tabbed screen.</li>
 *   <li>{@code map}: sends the layer of the admin map, and opens the map (see {@link AdminMap}).</li>
 *   <li>{@code map_close}: removes the layer of the admin map. A player who is not an operator can also send it.</li>
 *   <li>{@code teleport_group}: teleports the player to the surface at the position of a caravan or a traveling
 *       merchant. The settlement id is the id of the group. The server does not wait for the chunk of the target
 *       (see {@link AdminTeleports}).</li>
 * </ul>
 * After an action, the server sends the result ({@link AdminResultPayload}), the list and the details of the
 * settlement again. A teleport that waits for its chunks sends only its result later, after the action. A restore that
 * waits for its chunks sends its result and the details later. It does not send the list, because the list opens the
 * screen.
 */
public final class AdminActions {
    /** The permission level of the admin screen, its actions and the operator commands. */
    public static final int PERMISSION_LEVEL = 2;
    /** The permission of the admin screen, its actions and the operator commands. */
    public static final Permission PERMISSION =
            new Permission.HasCommandLevel(PermissionLevel.byId(PERMISSION_LEVEL));

    private static final String KEY = "screen.folkhold_world.admin.";
    /** The number of stock items that the details show. */
    private static final int DETAIL_STOCKS = 5;
    /** The maximum distance from the heart to the target of the teleport action, in blocks. */
    private static final int TELEPORT_RADIUS = 8;
    private static final AreaWaits RESTORES = AreaWaits.RESTORES;

    private AdminActions() {
    }

    /**
     * The result of an action.
     *
     * @param message the text for the player
     * @param success true if the action occurred
     */
    public record Result(Component message, boolean success) {

        static Result done(String key, Object... args) {
            return new Result(Component.translatable(KEY + "done." + key, args), true);
        }

        static Result refused(String key, Object... args) {
            return new Result(Component.translatable(KEY + key, args), false);
        }
    }

    /** The actions that change the details of a settlement and not the list: the list is not sent again. */
    private static final Set<String> DETAILS_ONLY_ACTIONS = Set.of("details", "alert", "bells");

    /**
     * True if the player can use the admin screen.
     *
     * @param player the player
     * @return true for an operator
     */
    public static boolean isAllowed(ServerPlayer player) {
        return player.permissions().hasPermission(PERMISSION);
    }

    /** Opens the admin screen of the player, or updates it: sends the list of the settlements. */
    public static void sendList(ServerPlayer player) {
        ModNetwork.send(player, list(player.level().getServer(), player.blockPosition()));
    }

    /**
     * Handles an action from the client. A player who is not an operator gets a message and the action does not
     * occur.
     *
     * @param player  the player who sent the action
     * @param payload the action
     */
    public static void handle(ServerPlayer player, AdminActionPayload payload) {
        if (payload.action().equals("map_close")) {
            AdminMap.close(player);
            return;
        }
        if (!isAllowed(player)) {
            player.sendSystemMessage(Component.translatable(KEY + "denied"));
            return;
        }
        if (payload.action().equals("groups")) {
            ModNetwork.send(player, GroupOverview.build(player.level().getServer()));
            return;
        }
        if (payload.action().equals("job_trades")) {
            SettlementData.get(player.level().getServer()).registry().byId(payload.settlementId()).ifPresentOrElse(
                    settlement -> ModNetwork.send(player, JobTradeView.build(player.level().getServer(), settlement)),
                    () -> sendResult(player, Result.refused("unknown")));
            return;
        }
        if (payload.action().equals("map")) {
            AdminMap.open(player);
            return;
        }
        if (payload.action().equals("teleport_group")) {
            sendResult(player, teleportToGroup(player, payload.settlementId()));
            return;
        }
        perform(player.level().getServer(), player, payload).ifPresent(result -> sendResult(player, result));
        if (!DETAILS_ONLY_ACTIONS.contains(payload.action())) {
            sendList(player);
        }
        if (!payload.settlementId().isEmpty()) {
            sendDetails(player, payload.settlementId());
        }
    }

    /** Sends the details of a settlement to the player. The client shows them only in the open admin screen. */
    private static void sendDetails(ServerPlayer player, String id) {
        details(player.level().getServer(), id).ifPresent(details -> ModNetwork.send(player, details));
    }

    /**
     * Sends a result to the player: to the admin screen if the client has the mod, else to the chat. The client shows
     * a result in the chat when the admin screen is not open.
     *
     * @param player the player
     * @param result the result
     */
    public static void sendResult(ServerPlayer player, Result result) {
        if (!ModNetwork.send(player, new AdminResultPayload(result.message(), result.success()))) {
            player.sendSystemMessage(result.message());
        }
    }

    /**
     * Does an action. This method does not check the permission.
     *
     * @param server  the server
     * @param player  the player for the teleport action, or null
     * @param payload the action
     * @return the result for the player, if the action gives one
     */
    public static Optional<Result> perform(MinecraftServer server, @Nullable ServerPlayer player,
            AdminActionPayload payload) {
        SettlementData data = SettlementData.get(server);
        String action = payload.action();
        switch (action) {
            case "refresh", "details" -> {
                return Optional.empty();
            }
            case "tick_all", "cycle_all" -> {
                boolean cycle = action.equals("cycle_all");
                TickInfo tick = new TickInfo(data.tickNumber() + 1, cycle);
                List<Settlement> active = data.registry().all().stream().filter(Settlement::isActive).toList();
                active.forEach(settlement -> SimulationTicker.runSystems(server, settlement, tick));
                SimulationTicker.runWorldSystems(server, tick);
                return Optional.of(Result.done(action, active.size()));
            }
            case "discover" -> {
                if (player == null) {
                    return Optional.empty();
                }
                SettlementDiscovery.Discovery discovery = SettlementDiscovery.discoverAround(server.overworld(),
                        player.blockPosition(), WorldConfig.ADMIN_DISCOVERY_RADIUS.get());
                return Optional.of(Result.done("discover", discovery.inRadius(), discovery.radius(),
                        discovery.found()));
            }
            default -> {
                // The other actions need a settlement.
            }
        }
        Optional<Settlement> found = data.registry().byId(payload.settlementId());
        if (found.isEmpty()) {
            return Optional.of(Result.refused("unknown"));
        }
        Settlement settlement = found.get();
        Component name = Component.literal(settlement.name());
        return switch (action) {
            case "teleport" -> {
                if (player == null) {
                    yield Optional.empty();
                }
                String id = settlement.id();
                yield Optional.of(AdminTeleports.request(player, server.overworld(), teleportArea(settlement),
                        level -> SettlementData.get(level.getServer()).registry().byId(id)
                                .map(current -> teleportTarget(level, current)),
                        Result.done("teleport", name).message()));
            }
            case "level_set" -> {
                int level = LevelTables.get().clamp(payload.value());
                SettlementLevels.setProgress(server, settlement, level, 0);
                yield Optional.of(Result.done("level_set", name, level,
                        SettlementLevels.tierName(level)));
            }
            case "experience_add" -> {
                SettlementLevels.addExperience(server, settlement, payload.value());
                yield Optional.of(Result.done("experience_add", name, payload.value()));
            }
            case "cycle" -> {
                SimulationTicker.runSystems(server, settlement, new TickInfo(data.tickNumber() + 1, true));
                yield Optional.of(Result.done("cycle", name));
            }
            case "economy_reset" -> {
                EconomyState economy = settlement.economy();
                List.copyOf(economy.stock().asMap().keySet()).forEach(item -> economy.stock().set(item, 0));
                economy.setInitialized(false);
                Settlements.startEconomy(server, settlement);
                data.setDirty();
                yield Optional.of(Result.done("economy_reset", name));
            }
            case "ruin" -> {
                if (!settlement.isActive()) {
                    yield Optional.of(Result.refused("already_ruins", name));
                }
                Settlements.ruin(server.overworld(), settlement.id(),
                        new BlockPos(settlement.x(), settlement.heartY(), settlement.z()), null);
                yield Optional.of(Result.done("ruin", name));
            }
            case "restore" -> {
                if (settlement.isActive()) {
                    yield Optional.of(Result.refused("already_active", name));
                }
                yield Optional.of(restore(server, player, settlement));
            }
            case "alert", "bells" -> {
                Optional<VillageHeartBlockEntity> heart = loadedHeart(server, settlement);
                if (heart.isEmpty()) {
                    yield Optional.of(Result.refused("heart_not_loaded", name));
                }
                if (action.equals("bells")) {
                    heart.get().ringBells();
                    yield Optional.of(Result.done("bells", name));
                }
                AlertState state = AlertState.byIndex(payload.value());
                heart.get().setAlertState(state);
                yield Optional.of(Result.done("alert", name, alertName(state)));
            }
            default -> Optional.of(Result.refused("unknown_action", action));
        };
    }

    /**
     * The list of all settlements, nearest to the position first.
     *
     * @param server the server
     * @param pos    the position of the player
     * @return the payload
     */
    public static AdminListPayload list(MinecraftServer server, BlockPos pos) {
        List<Summary> summaries = SettlementData.get(server).registry().all().stream()
                .sorted(Comparator.comparingLong(settlement -> settlement.distanceSquared(pos.getX(), pos.getZ())))
                .map(settlement -> new Summary(settlement.id(), settlement.name(),
                        factionName(server, settlement.factionId()), settlement.level(),
                        SettlementLevels.tierName(settlement.level()), settlement.isActive(), settlement.x(),
                        settlement.z(), settlement.economy().population(),
                        (int) Math.round(Math.sqrt((double) settlement.distanceSquared(pos.getX(), pos.getZ()))),
                        settlement.hasHeart(), settlement.factionId(),
                        FactionVisuals.faction(server, settlement.factionId()).map(FactionSpec::color).orElse(0x808080),
                        FactionVisuals.faction(server, settlement.factionId()).map(FactionSpec::cultureId).orElse("")))
                .toList();
        return new AdminListPayload(summaries);
    }

    /**
     * The details of a settlement: the village, economy and jobs sections, and the largest stocks.
     *
     * @param server       the server
     * @param settlementId the settlement id
     * @return the payload, or empty if the settlement does not exist
     */
    public static Optional<AdminDetailsPayload> details(MinecraftServer server, String settlementId) {
        SettlementData data = SettlementData.get(server);
        return data.registry().byId(settlementId).map(settlement -> {
            EconomyState economy = settlement.economy();
            LevelTraits traits = LevelTables.get().traits(settlement.level());
            Optional<VillageHeartBlockEntity> heart = loadedHeart(server, settlement);

            List<Row> village = new ArrayList<>();
            village.add(Row.bar(label("experience"), fraction(settlement.experience(), traits.experience()),
                    settlement.experience(), traits.experience()));
            village.add(new Row(label("position"), settlement.hasHeart()
                    ? Component.translatable(KEY + "position", settlement.x(), settlement.heartY(), settlement.z())
                    : Component.translatable(KEY + "position_unknown_y", settlement.x(), settlement.z())));
            village.add(new Row(label("heart"),
                    Component.translatable(KEY + (heart.isPresent() ? "heart.loaded" : "heart.unloaded"))));
            village.add(new Row(label("claimed_chunks"),
                    Component.literal(String.valueOf(data.claims().chunkCount(settlement.id())))));
            village.add(Row.bar(label("population"), Component.translatable(KEY + "population_value",
                    economy.population(), traits.maxPopulation(), VillageFolk.inhabitantCount(settlement)),
                    economy.population(), traits.maxPopulation()));

            Map<String, Integer> jobs = new TreeMap<>();
            economy.jobs().forEach(job -> jobs.merge(job, 1, Integer::sum));
            List<Row> economyRows = new ArrayList<>();
            economyRows.add(new Row(label("jobs_working"), Component.translatable(KEY + "jobs_value",
                    Math.round(economy.jobsWorking() * 100), jobs.size())));
            economyRows.add(new Row(label("treasury"),
                    Component.literal(String.valueOf(data.treasury(settlement.factionId())))));
            economyRows.add(Row.bar(label("stock_total"), fraction(economy.stock().total(), traits.stockCapacity()),
                    economy.stock().total(), traits.stockCapacity()));
            if (!EconomyData.isActive()) {
                economyRows.add(new Row(label("economy"), Component.translatable(KEY + "economy.inactive")));
            }

            List<Section> sections = new ArrayList<>();
            sections.add(new Section(Component.translatable(KEY + "section.village"), village));
            sections.add(new Section(Component.translatable(KEY + "section.economy"), economyRows));
            if (!jobs.isEmpty()) {
                List<Row> jobRows = new ArrayList<>();
                jobs.forEach((job, count) -> jobRows.add(new Row(VillageLife.jobName(job),
                        Component.literal(String.valueOf(count)))));
                sections.add(new Section(Component.translatable(KEY + "section.jobs"), jobRows));
            }

            List<Stock> stocks = economy.stock().asMap().entrySet().stream()
                    .filter(entry -> entry.getValue() > 0)
                    .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                    .map(entry -> new Stock(entry.getKey(), entry.getValue()))
                    .toList();
            int alert = heart.map(found -> found.getAlertState().index()).orElse(AdminDetailsPayload.NO_ALERT);
            return new AdminDetailsPayload(settlement.id(), Component.literal(settlement.name()),
                    settlement.isActive(), factionName(server, settlement.factionId()), settlement.biome(),
                    settlement.level(), SettlementLevels.tierName(settlement.level()), alert, settlement.x(),
                    settlement.hasHeart() ? settlement.heartY() : AdminDetailsPayload.NO_Y, settlement.z(),
                    sections, stocks.subList(0, Math.min(DETAIL_STOCKS, stocks.size())),
                    Math.max(0, stocks.size() - DETAIL_STOCKS));
        });
    }

    /**
     * Makes a settlement in ruins active again when the chunks of {@link #restoreArea} are ready. With a
     * player, the request waits for the chunk with no wait on the server thread (see {@link AreaWaits}). With no
     * player, the chunk must be ready now.
     */
    private static Result restore(MinecraftServer server, @Nullable ServerPlayer player, Settlement settlement) {
        String id = settlement.id();
        AdminTeleports.Area area = restoreArea(settlement);
        if (player == null) {
            return area.isReady(server.overworld()) ? restoreNow(server, id)
                    : Result.refused("heart_not_loaded", Component.literal(settlement.name()));
        }
        boolean waits = !area.isReady(server.overworld());
        return RESTORES.request(player, server.overworld(), area, AreaWaits.TIMEOUT_SECONDS, current -> {
            Result result = restoreNow(server, id);
            if (waits) {
                sendDetails(current, id);
            }
            return result;
        });
    }

    /** Finds the settlement again by its id and restores it. The chunks of {@link #restoreArea} must be ready. */
    private static Result restoreNow(MinecraftServer server, String id) {
        Optional<Settlement> found = SettlementData.get(server).registry().byId(id);
        if (found.isEmpty()) {
            return Result.refused("unknown");
        }
        Settlement settlement = found.get();
        Component name = Component.literal(settlement.name());
        if (settlement.isActive()) {
            return Result.refused("already_active", name);
        }
        try {
            Settlements.restore(server.overworld(), settlement);
            return Result.done("restore", name);
        } catch (RuntimeException e) {
            FolkholdWorld.LOGGER.error("The admin restore of {} failed", settlement, e);
            return Result.refused("restore.error");
        }
    }

    /**
     * The area that {@link Settlements#restore} reads and changes: the column of the heart and the columns next to it.
     * The new heart updates its neighbors, and on the edge of a chunk a neighbor is in another chunk.
     *
     * @param settlement the settlement
     * @return the area
     */
    public static AdminTeleports.Area restoreArea(Settlement settlement) {
        return AdminTeleports.Area.around(settlement.x(), settlement.z(), 1);
    }

    /**
     * True if the player has a restore request that waits for its chunks.
     *
     * @param player the player
     * @return true if a restore request of the player waits
     */
    public static boolean isRestorePending(ServerPlayer player) {
        return RESTORES.isPending(player);
    }

    /** The village heart of the settlement, if its chunk is ready (see {@link ReadyChunks}). */
    private static Optional<VillageHeartBlockEntity> loadedHeart(MinecraftServer server, Settlement settlement) {
        if (!settlement.hasHeart()) {
            return Optional.empty();
        }
        ServerLevel level = server.overworld();
        BlockPos pos = new BlockPos(settlement.x(), settlement.heartY(), settlement.z());
        if (!ReadyChunks.isReady(level, pos)) {
            return Optional.empty();
        }
        return level.getBlockEntity(pos) instanceof VillageHeartBlockEntity heart
                ? Optional.of(heart) : Optional.empty();
    }

    /** Teleports a player to the surface at the position of a caravan or a traveling merchant of the admin map. */
    public static Result teleportToGroup(ServerPlayer player, String id) {
        Optional<MobileGroup> group = MobileGroupData.get(player.level().getServer()).groups().byId(id);
        if (group.isEmpty()) {
            return Result.refused("group_unknown");
        }
        int x = (int) Math.floor(group.get().position().x());
        int z = (int) Math.floor(group.get().position().z());
        return AdminTeleports.request(player, player.level().getServer().overworld(),
                new AdminTeleports.Area(x, z, x, z),
                level -> Optional.of(AdminTeleports.surface(level, x, z)),
                Result.done("teleport_group", x, z).message());
    }

    /**
     * The area that {@link #teleportTarget} reads: the blocks at most {@link #TELEPORT_RADIUS} blocks from the heart.
     *
     * @param settlement the settlement
     * @return the area
     */
    public static AdminTeleports.Area teleportArea(Settlement settlement) {
        return AdminTeleports.Area.around(settlement.x(), settlement.z(), TELEPORT_RADIUS);
    }

    /**
     * A safe position near the village heart, for the teleport action.
     *
     * <p>The chunks of {@link #teleportArea} must be ready (see {@link ReadyChunks}). The method does not load them.
     *
     * <ul>
     *   <li>If the heart position is known, the method finds the nearest free position at the level of the heart:
     *       a solid floor and two free blocks above it, at most {@link #TELEPORT_RADIUS} blocks from the heart.</li>
     *   <li>If there is no such position, the target is the top of the terrain, 2 blocks from the heart.</li>
     * </ul>
     *
     * @param level      the level
     * @param settlement the settlement
     * @return the position of the feet of the player
     */
    public static BlockPos teleportTarget(ServerLevel level, Settlement settlement) {
        int x = settlement.x();
        int z = settlement.z();
        if (settlement.hasHeart()) {
            Optional<BlockPos> free = freePositionNear(level, new BlockPos(x, settlement.heartY(), z));
            if (free.isPresent()) {
                return free.get();
            }
        }
        return AdminTeleports.surface(level, x + 2, z + 2);
    }

    /** The nearest free position around the heart, by rings of growing distance. */
    private static Optional<BlockPos> freePositionNear(ServerLevel level, BlockPos heart) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int radius = 1; radius <= TELEPORT_RADIUS; radius++) {
            for (int dy : new int[] {0, 1, -1, 2, -2, 3}) {
                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
                            continue;
                        }
                        pos.set(heart.getX() + dx, heart.getY() + dy, heart.getZ() + dz);
                        if (canStand(level, pos)) {
                            return Optional.of(pos.immutable());
                        }
                    }
                }
            }
        }
        return Optional.empty();
    }

    /** True if a player can stand at the position: a solid floor below, two free blocks, no liquid. */
    private static boolean canStand(ServerLevel level, BlockPos feet) {
        BlockPos below = feet.below();
        BlockPos head = feet.above();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)
                && level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(head).getCollisionShape(level, head).isEmpty()
                && level.getFluidState(feet).isEmpty()
                && level.getFluidState(head).isEmpty();
    }

    private static Component factionName(MinecraftServer server, String factionId) {
        return FactionVisuals.faction(server, factionId).<Component>map(FactionVisuals::name)
                .orElse(Component.literal(factionId));
    }

    private static Component alertName(AlertState state) {
        return Component.translatable(KEY + "alert." + state.name().toLowerCase(Locale.ROOT));
    }

    private static Component label(String key) {
        return Component.translatable(KEY + "row." + key);
    }

    private static Component fraction(int value, int max) {
        return Component.translatable(KEY + "fraction", value, max);
    }
}
