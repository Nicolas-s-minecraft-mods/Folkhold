package io.github.nicolasgoyon.folkhold.world.admin;

import io.github.nicolasgoyon.folkhold.world.admin.AdminActions.Result;
import io.github.nicolasgoyon.folkhold.world.registry.ModTickets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The requests of an operator action that needs the chunks of an area, for example a teleport or a restore. The
 * server thread does not wait for the chunks.
 *
 * <p>When all the chunks of the area are ready ({@link AdminTeleports.Area#isReady}), the action occurs at once.
 * Else:
 * <ol>
 *   <li>The request adds a chunk ticket at the full status to each chunk of the area. The ticket alone starts the
 *       load or the generation of the chunk. The player gets the message {@code <key>loading}.</li>
 *   <li>At the end of each server tick, {@link #onServerTick} checks the area of each request. When the area is
 *       ready, the server checks the player again: the player is online and is an operator. Then the action
 *       occurs, and the player gets its result.</li>
 *   <li>If the area is not ready after the time limit, the request stops with the message {@code <key>timeout}. The
 *       time limit is in real time, not in ticks. The request checks the time limit before the area.</li>
 * </ol>
 *
 * <p>Each action has one instance, with its own ticket type and its own requests. The game keeps one ticket for each
 * type and chunk: the instance counts the requests that hold each chunk, and removes the ticket after the last one.
 * All the instances are static fields of this class, and {@link #ALL} does not change after the initialization of
 * the class: the listeners can read it at all times.
 *
 * <p>A player has a maximum of one request for each instance. A new request of the player cancels the request
 * before it. A request releases its tickets in all cases: action, time limit, logout of the player, and stop of the
 * server. The tickets are released before the action.
 *
 * <p>All the methods run on the server thread.
 */
public final class AreaWaits {
    /** The default maximum time from the request to the action, in seconds. */
    public static final int TIMEOUT_SECONDS = 30;

    /** The distance of the ticket: 0 gives the full status to the chunk of the ticket only. */
    private static final int TICKET_DISTANCE = 0;
    private static final String KEY = "screen.folkhold_world.admin.";

    /** The teleports of the admin screen and of the operator commands (see {@link AdminTeleports}). */
    static final AreaWaits TELEPORTS = new AreaWaits(ModTickets.ADMIN_TELEPORT, KEY + "teleport.");
    /** The restore action of the admin screen (see {@link AdminActions}). */
    static final AreaWaits RESTORES = new AreaWaits(ModTickets.ADMIN_RESTORE, KEY + "restore.");
    /** All the instances. The list does not change after the initialization of this class. */
    private static final List<AreaWaits> ALL = List.of(TELEPORTS, RESTORES);

    private static long nextId;

    /** The type of the ticket that keeps the chunks of a request at the full status. */
    private final Supplier<TicketType> ticket;
    /** The number of requests that hold each chunk, for each level. */
    private final Map<ServerLevel, Map<ChunkPos, Integer>> holders = new HashMap<>();
    private final String key;
    private final Map<UUID, Request> requests = new HashMap<>();

    /** A request that waits for its chunks. */
    private record Request(long id, UUID player, ServerLevel level, AdminTeleports.Area area, List<ChunkPos> chunks,
            Function<ServerPlayer, Result> action, int timeoutSeconds, long deadline) {
    }

    /**
     * Makes the requests of one action.
     *
     * @param ticket the type of the chunk ticket
     * @param key    the prefix of the keys of the messages {@code loading} and {@code timeout}
     */
    private AreaWaits(Supplier<TicketType> ticket, String key) {
        this.ticket = ticket;
        this.key = key;
    }

    /**
     * Does an action that reads or changes the blocks of an area. If the chunks of the area are ready, the action
     * occurs at once. Else the request waits for the chunks with no wait on the server thread, and the player gets
     * the result later (see {@link AdminActions#sendResult}). This request cancels the request of the player before
     * it.
     *
     * @param player         the player
     * @param level          the level of the area
     * @param area           the area with all the blocks that the action reads or changes
     * @param timeoutSeconds the maximum time from the request to the action, in seconds
     * @param action         does the action in the ready area and gives its result. It reads the current state of
     *                       its target, and it does not throw an exception.
     * @return the result for the player now: the result of the action, or the message {@code <key>loading}
     */
    Result request(ServerPlayer player, ServerLevel level, AdminTeleports.Area area, int timeoutSeconds,
            Function<ServerPlayer, Result> action) {
        cancel(player.getUUID());
        if (area.isReady(level)) {
            return action.apply(player);
        }
        Request request = new Request(nextId++, player.getUUID(), level, area, area.chunks(), action, timeoutSeconds,
                Util.getMillis() + timeoutSeconds * 1000L);
        requests.put(request.player(), request);
        for (ChunkPos chunk : request.chunks()) {
            if (holders.computeIfAbsent(level, unused -> new HashMap<>()).merge(chunk, 1, Integer::sum) == 1) {
                level.getChunkSource().addTicketWithRadius(ticket.get(), chunk, TICKET_DISTANCE);
            }
        }
        return new Result(Component.translatable(key + "loading"), true);
    }

    /**
     * True if the player has a request that waits for its chunks.
     *
     * @param player the player
     * @return true if a request of the player waits
     */
    boolean isPending(ServerPlayer player) {
        return requests.containsKey(player.getUUID());
    }

    /** Does the requests with a ready area, and stops the requests after their time limit. */
    public static void onServerTick(ServerTickEvent.Post event) {
        for (AreaWaits waits : ALL) {
            waits.tick(event.getServer());
        }
    }

    /** Stops the requests of a player who logs out. */
    public static void onLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        for (AreaWaits waits : ALL) {
            waits.cancel(event.getEntity().getUUID());
        }
    }

    /** Stops all requests and releases their tickets. */
    public static void onServerStopping(ServerStoppingEvent event) {
        for (AreaWaits waits : ALL) {
            List.copyOf(waits.requests.values()).forEach(waits::release);
        }
    }

    private void tick(MinecraftServer server) {
        if (requests.isEmpty()) {
            return;
        }
        for (Request request : List.copyOf(requests.values())) {
            boolean timeout = Util.getMillis() >= request.deadline();
            if (timeout || request.area().isReady(request.level())) {
                release(request);
                ServerPlayer player = server.getPlayerList().getPlayer(request.player());
                if (player != null) {
                    AdminActions.sendResult(player, timeout ? timeout(request) : complete(request, player));
                }
            }
        }
    }

    /** The result of a request with a ready area: the action, or the refusal for a player who is not an operator. */
    private static Result complete(Request request, ServerPlayer player) {
        if (!AdminActions.isAllowed(player)) {
            return new Result(Component.translatable("screen.folkhold_world.admin.denied"), false);
        }
        return request.action().apply(player);
    }

    private Result timeout(Request request) {
        return new Result(Component.translatable(key + "timeout", request.timeoutSeconds()), false);
    }

    private void cancel(UUID player) {
        Request request = requests.get(player);
        if (request != null) {
            release(request);
        }
    }

    /** Removes the request and its tickets. */
    private void release(Request request) {
        requests.remove(request.player(), request);
        Map<ChunkPos, Integer> counts = holders.get(request.level());
        if (counts == null) {
            return;
        }
        for (ChunkPos chunk : request.chunks()) {
            if (counts.computeIfPresent(chunk, (unused, count) -> count > 1 ? count - 1 : null) == null) {
                request.level().getChunkSource().removeTicketWithRadius(ticket.get(), chunk, TICKET_DISTANCE);
            }
        }
        if (counts.isEmpty()) {
            holders.remove(request.level());
        }
    }
}
