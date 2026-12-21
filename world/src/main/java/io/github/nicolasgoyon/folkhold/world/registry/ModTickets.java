package io.github.nicolasgoyon.folkhold.world.registry;

import io.github.nicolasgoyon.folkhold.world.FolkholdWorld;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.TicketType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Chunk ticket types of the world mod.
 *
 * <p>The game keeps one ticket for each type, chunk and level. Two holders that add the same ticket to the same chunk
 * share it: the first removal removes the ticket for the two holders.
 */
public final class ModTickets {
    /** A ticket of a village heart expires after this number of ticks with no refresh. */
    public static final long VILLAGE_LIFESPAN = 600L;

    private static final DeferredRegister<TicketType> TICKETS =
            DeferredRegister.create(Registries.TICKET_TYPE, FolkholdWorld.MOD_ID);

    /**
     * The tickets of a village heart (see {@link io.github.nicolasgoyon.folkhold.world.village.VillageTickets}). They
     * load and simulate the chunks, and expire after {@link #VILLAGE_LIFESPAN} ticks with no refresh.
     */
    public static final DeferredHolder<TicketType, TicketType> VILLAGE = TICKETS.register("village",
            () -> new TicketType(VILLAGE_LIFESPAN, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION));

    /** The tickets of the operator teleports. They load the chunks and do not expire. */
    public static final DeferredHolder<TicketType, TicketType> ADMIN_TELEPORT = TICKETS.register("admin_teleport",
            () -> new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING));

    /** The tickets of the operator restores. They load the chunks and do not expire. */
    public static final DeferredHolder<TicketType, TicketType> ADMIN_RESTORE = TICKETS.register("admin_restore",
            () -> new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING));

    /** The tickets of the village generation command. They load the chunks and do not expire. */
    public static final DeferredHolder<TicketType, TicketType> VILLAGE_GENERATE = TICKETS.register(
            "village_generate", () -> new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING));

    /** The tickets of the debug grid of buildings. They load the chunks and do not expire. */
    public static final DeferredHolder<TicketType, TicketType> DEBUG_BUILDINGS = TICKETS.register(
            "debug_buildings", () -> new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING));

    private ModTickets() {
    }

    /**
     * Registers the ticket types.
     *
     * @param modEventBus the event bus of the mod
     */
    public static void register(IEventBus modEventBus) {
        TICKETS.register(modEventBus);
    }
}
